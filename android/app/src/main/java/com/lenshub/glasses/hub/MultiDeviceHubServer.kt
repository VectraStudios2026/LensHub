package com.lenshub.glasses.hub

import android.content.Context
import android.util.Base64
import com.lenshub.glasses.audio.AudioMixer
import com.lenshub.glasses.model.ConnectedDevice
import com.lenshub.glasses.model.DeviceCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight embedded HTTP + RFC 6455 WebSocket server running inside the Android app.
 * - Serves the Companion Web Client at http://<phone-ip>:<port>/ so PCs, laptops,
 *   second phones, tablets, other AI glasses, or radio bridges can join instantly.
 * - Streams incoming PCM-16 audio from ALL connected devices into AudioMixer.
 * - Routes outgoing Glasses Mic PCM-16 audio EXCLUSIVELY to the active PTT target device.
 */
class MultiDeviceHubServer(
    private val context: Context,
    private val mixer: AudioMixer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private data class ClientSession(
        val id: String,
        val socket: Socket,
        val output: OutputStream,
        val writeLock: Any = Any(),
        var device: ConnectedDevice
    )

    private val sessions = ConcurrentHashMap<String, ClientSession>()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _hubUrl = MutableStateFlow("http://127.0.0.1:8765")
    val hubUrl: StateFlow<String> = _hubUrl.asStateFlow()

    private val _remoteDevices = MutableStateFlow<List<ConnectedDevice>>(emptyList())
    val remoteDevices: StateFlow<List<ConnectedDevice>> = _remoteDevices.asStateFlow()

    private val _roomMessages = MutableStateFlow<List<String>>(emptyList())
    val roomMessages: StateFlow<List<String>> = _roomMessages.asStateFlow()

    fun start(port: Int = 8765) {
        if (_isRunning.value) return
        val ip = resolveLocalIpv4()
        _hubUrl.value = "http://$ip:$port"

        acceptJob = scope.launch {
            try {
                val ss = ServerSocket(port)
                serverSocket = ss
                _isRunning.value = true
                while (isActive && !ss.isClosed) {
                    val client = try {
                        ss.accept()
                    } catch (_: IOException) {
                        break
                    }
                    launch { handleConnection(client) }
                }
            } catch (_: Exception) {
                _isRunning.value = false
            }
        }
    }

    fun stop() {
        _isRunning.value = false
        acceptJob?.cancel()
        sessions.values.forEach {
            try {
                it.socket.close()
            } catch (_: Exception) {
            }
            mixer.removeChannel(it.id)
        }
        sessions.clear()
        publishDevices()
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
    }

    /**
     * Sends glasses microphone PCM-16 audio EXCLUSIVELY to the selected PTT target device.
     */
    fun sendPttAudio(targetDeviceId: String, pcmBytes: ByteArray) {
        val session = sessions[targetDeviceId] ?: return
        try {
            synchronized(session.writeLock) {
                writeWsFrame(session.output, opcode = 0x2, payload = pcmBytes)
            }
        } catch (_: Exception) {
            removeSession(targetDeviceId)
        }
    }

    /**
     * Broadcasts which device is currently receiving Push-to-Talk mic audio so each client's UI
     * clearly displays whether it is being spoken to or muted.
     */
    fun broadcastPttState(activeTargetId: String?, activeTargetName: String?) {
        sessions.values.forEach { session ->
            val talkingToYou = activeTargetId != null && session.id == activeTargetId
            val json = JSONObject().apply {
                put("type", "ptt_state")
                put("talkingToYou", talkingToYou)
                put("activeTargetName", activeTargetName ?: "")
            }.toString()
            try {
                synchronized(session.writeLock) {
                    writeWsFrame(session.output, opcode = 0x1, payload = json.toByteArray(Charsets.UTF_8))
                }
            } catch (_: Exception) {
                removeSession(session.id)
            }
        }
    }

    fun broadcastRoomMessage(sender: String, text: String) {
        val entry = "$sender: $text"
        _roomMessages.value = (_roomMessages.value + entry).takeLast(50)
        val json = JSONObject().apply {
            put("type", "chat")
            put("sender", sender)
            put("text", text)
        }.toString()
        sessions.values.forEach { session ->
            try {
                synchronized(session.writeLock) {
                    writeWsFrame(session.output, opcode = 0x1, payload = json.toByteArray(Charsets.UTF_8))
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun handleConnection(socket: Socket) {
        socket.tcpNoDelay = true
        val input = BufferedInputStream(socket.getInputStream())
        val output = socket.getOutputStream()

        val requestHeaders = readHttpHeaders(input) ?: run {
            socket.close()
            return
        }
        val requestLine = requestHeaders.firstOrNull() ?: run {
            socket.close()
            return
        }
        val headersMap = mutableMapOf<String, String>()
        for (i in 1 until requestHeaders.size) {
            val idx = requestHeaders[i].indexOf(':')
            if (idx > 0) {
                val k = requestHeaders[i].substring(0, idx).trim().lowercase()
                val v = requestHeaders[i].substring(idx + 1).trim()
                headersMap[k] = v
            }
        }

        val isUpgrade = headersMap["upgrade"]?.equals("websocket", ignoreCase = true) == true
        val wsKey = headersMap["sec-websocket-key"]

        if (isUpgrade && wsKey != null) {
            val acceptKey = computeWebSocketAccept(wsKey)
            val handshake = buildString {
                append("HTTP/1.1 101 Switching Protocols\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Accept: $acceptKey\r\n\r\n")
            }
            output.write(handshake.toByteArray(Charsets.UTF_8))
            output.flush()
            runWebSocketLoop(socket, input, output)
        } else {
            val html = loadCompanionWebHtml()
            val body = html.toByteArray(Charsets.UTF_8)
            val response = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: text/html; charset=utf-8\r\n")
                append("Content-Length: ${body.size}\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(response.toByteArray(Charsets.UTF_8))
            output.write(body)
            output.flush()
            socket.close()
        }
    }

    private fun runWebSocketLoop(socket: Socket, input: InputStream, output: OutputStream) {
        val deviceId = "dev-" + UUID.randomUUID().toString().take(6)
        val remoteIp = socket.inetAddress?.hostAddress ?: "Wi-Fi"
        val initialDevice = ConnectedDevice(
            id = deviceId,
            name = "Device ($remoteIp)",
            category = DeviceCategory.PC_LAPTOP,
            ipAddress = remoteIp,
            isOnline = true,
            isSimulated = false
        )
        val session = ClientSession(deviceId, socket, output, device = initialDevice)
        sessions[deviceId] = session
        mixer.updateChannel(deviceId, initialDevice.volume, initialDevice.isMuted)
        publishDevices()

        try {
            while (!socket.isClosed) {
                val frame = readWsFrame(input) ?: break
                when (frame.opcode) {
                    0x1 -> { // Text JSON control frame
                        val text = String(frame.payload, Charsets.UTF_8)
                        handleControlJson(session, text)
                    }
                    0x2 -> { // Binary 16kHz PCM-16 audio from remote device -> Glasses speakers
                        mixer.submitPcm16(deviceId, frame.payload)
                    }
                    0x8 -> break // Close
                    0x9 -> { // Ping -> Pong
                        synchronized(session.writeLock) {
                            writeWsFrame(output, opcode = 0xA, payload = frame.payload)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            removeSession(deviceId)
        }
    }

    private fun handleControlJson(session: ClientSession, raw: String) {
        try {
            val obj = JSONObject(raw)
            when (obj.optString("type")) {
                "register" -> {
                    val name = obj.optString("name").ifBlank { session.device.name }
                    val catStr = obj.optString("category", "PC_LAPTOP")
                    val cat = DeviceCategory.entries.find { it.name == catStr } ?: DeviceCategory.PC_LAPTOP
                    session.device = session.device.copy(name = name, category = cat)
                    publishDevices()
                    val ack = JSONObject().apply {
                        put("type", "registered")
                        put("deviceId", session.id)
                        put("hubName", "LensHub M08T")
                    }.toString()
                    synchronized(session.writeLock) {
                        writeWsFrame(session.output, opcode = 0x1, payload = ack.toByteArray(Charsets.UTF_8))
                    }
                }
                "chat" -> {
                    val msg = obj.optString("text")
                    if (msg.isNotBlank()) {
                        broadcastRoomMessage(session.device.name, msg)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun removeSession(deviceId: String) {
        val removed = sessions.remove(deviceId)
        mixer.removeChannel(deviceId)
        try {
            removed?.socket?.close()
        } catch (_: Exception) {
        }
        publishDevices()
    }

    private fun publishDevices() {
        _remoteDevices.value = sessions.values.map { it.device }
    }

    private fun loadCompanionWebHtml(): String {
        return try {
            context.assets.open("web/index.html").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            "<html><body style='background:#0b0e14;color:#fff;font-family:sans-serif;padding:24px'><h2>LensHub Audio Bridge</h2><p>Companion web client asset not found.</p></body></html>"
        }
    }

    private fun readHttpHeaders(input: InputStream): List<String>? {
        val lines = mutableListOf<String>()
        val buf = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return if (lines.isEmpty()) null else lines
            if (prev == '\r'.code && b == '\n'.code) {
                val lineBytes = buf.toByteArray()
                val line = String(lineBytes, 0, (lineBytes.size - 1).coerceAtLeast(0), Charsets.UTF_8)
                buf.reset()
                if (line.isEmpty()) break
                lines.add(line)
            } else {
                buf.write(b)
            }
            prev = b
        }
        return lines
    }

    private data class WsFrame(val opcode: Int, val payload: ByteArray)

    private fun readWsFrame(input: InputStream): WsFrame? {
        val b0 = input.read()
        if (b0 == -1) return null
        val b1 = input.read()
        if (b1 == -1) return null

        val opcode = b0 and 0x0F
        val masked = (b1 and 0x80) != 0
        var length = (b1 and 0x7F).toLong()
        if (length == 126L) {
            val h = input.read()
            val l = input.read()
            if (h == -1 || l == -1) return null
            length = ((h shl 8) or l).toLong()
        } else if (length == 127L) {
            length = 0L
            for (i in 0 until 8) {
                val v = input.read()
                if (v == -1) return null
                length = (length shl 8) or v.toLong()
            }
        }
        if (length > 2_000_000L) return null

        val maskKey = if (masked) {
            ByteArray(4).also { if (!readFully(input, it)) return null }
        } else null

        val payload = ByteArray(length.toInt())
        if (!readFully(input, payload)) return null
        if (maskKey != null) {
            for (i in payload.indices) {
                payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
            }
        }
        return WsFrame(opcode, payload)
    }

    private fun writeWsFrame(output: OutputStream, opcode: Int, payload: ByteArray) {
        output.write(0x80 or (opcode and 0x0F))
        val len = payload.size
        when {
            len <= 125 -> output.write(len)
            len <= 65535 -> {
                output.write(126)
                output.write((len ushr 8) and 0xFF)
                output.write(len and 0xFF)
            }
            else -> {
                output.write(127)
                for (i in 7 downTo 0) {
                    output.write(((len.toLong() ushr (i * 8)) and 0xFFL).toInt())
                }
            }
        }
        output.write(payload)
        output.flush()
    }

    private fun readFully(input: InputStream, target: ByteArray): Boolean {
        var offset = 0
        while (offset < target.size) {
            val read = input.read(target, offset, target.size - offset)
            if (read == -1) return false
            offset += read
        }
        return true
    }

    private fun computeWebSocketAccept(key: String): String {
        val sha1 = MessageDigest.getInstance("SHA-1")
        val digest = sha1.digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    private fun resolveLocalIpv4(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
            "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }
}
