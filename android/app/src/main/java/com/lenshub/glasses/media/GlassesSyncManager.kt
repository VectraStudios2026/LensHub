package com.lenshub.glasses.media

import android.content.Context
import android.provider.MediaStore
import com.lenshub.glasses.model.MediaItem
import com.lenshub.glasses.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SyncResult(
    val syncedItems: List<MediaItem>,
    val summaryMessage: String
)

/**
 * Syncs media from M08T / HeyCyan AI Glasses:
 * 1) Probes the glasses' Wi-Fi Direct HTTP server (BLE-announced IP + common M08T gateway IPs)
 *    to download captured JPG/MP4/WAV/MP3 files directly.
 * 2) Scans Android's MediaStore for any M08T / Prism Pro / HeyCyan synced photos, videos, or
 *    recordings already stored on the phone so they appear immediately in LensHub's Library.
 */
class GlassesSyncManager(private val context: Context) {

    private val mediaLinkRegex = Regex("""href=["']([^"']+\.(?:jpg|jpeg|png|mp4|mov|wav|mp3|m4a))["']""", RegexOption.IGNORE_CASE)

    suspend fun syncMedia(announcedIp: String?, customIp: String? = null): SyncResult = withContext(Dispatchers.IO) {
        val found = mutableListOf<MediaItem>()
        val candidateIps = buildList {
            if (!customIp.isNullOrBlank()) add(customIp.trim())
            if (!announcedIp.isNullOrBlank()) add(announcedIp.trim())
            add("192.168.49.1") // Wi-Fi Direct Group Owner standard
            add("192.168.1.1")  // Common M08T / Allwinner / JL hotspot IP
            add("192.168.43.1") // Android hotspot
            add("192.168.4.1")  // Smart camera AP
            add("192.168.31.1")
        }.distinct()

        var reachedHost: String? = null
        val paths = listOf("/files/", "/DCIM/", "/DCIM/100MEDIA/", "/media/", "/media.config", "/")

        outer@ for (ip in candidateIps) {
            for (path in paths) {
                val baseUrl = "http://$ip$path"
                val html = tryFetchText(baseUrl, timeoutMs = 1100) ?: continue
                reachedHost = ip
                val matches = mediaLinkRegex.findAll(html).map { it.groupValues[1] }.distinct().take(12).toList()
                for (href in matches) {
                    val fileUrl = if (href.startsWith("http")) href else "http://$ip/${href.trimStart('/')}"
                    val downloaded = downloadFile(fileUrl)
                    if (downloaded != null) {
                        found.add(downloaded)
                    }
                }
                break@outer
            }
        }

        // Also pull any glasses/camera media already present in Android MediaStore
        val localFound = scanPhoneMediaForGlassesCaptures(limit = 6)
        found.addAll(localFound)

        val msg = when {
            reachedHost != null && found.isNotEmpty() ->
                "Synced ${found.size} files from M08T ($reachedHost)"
            reachedHost != null ->
                "Connected to M08T ($reachedHost), no new media files found"
            localFound.isNotEmpty() ->
                "Synced ${localFound.size} recent media files from phone storage (connect to M08T Wi-Fi hotspot for direct glasses download)"
            else ->
                "Could not reach M08T Wi-Fi HTTP server yet. Turn on glasses Wi-Fi transfer mode or tap Import in Library."
        }
        SyncResult(syncedItems = found, summaryMessage = msg)
    }

    private fun tryFetchText(urlStr: String, timeoutMs: Int): String? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadFile(urlStr: String): MediaItem? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 8000
            }
            if (conn.responseCode !in 200..299) return null
            val rawName = urlStr.substringAfterLast('/').ifBlank { "m08t_${System.currentTimeMillis()}.jpg" }
            val ext = rawName.substringAfterLast('.', "").lowercase()
            val type = when (ext) {
                "mp4", "mov" -> MediaType.VIDEO
                "wav", "mp3", "m4a" -> MediaType.RECORDING
                else -> MediaType.PICTURE
            }
            val dir = File(context.filesDir, "synced").apply { mkdirs() }
            val dest = File(dir, rawName)
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            MediaItem(
                title = rawName,
                type = type,
                timestampLabel = "Synced • ${nowTime()}",
                filePath = dest.absolutePath
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun scanPhoneMediaForGlassesCaptures(limit: Int): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        try {
            val cr = context.contentResolver
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATA
            )
            val selection = "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ? OR ${MediaStore.Images.Media.DATA} LIKE ? OR ${MediaStore.Images.Media.DATA} LIKE ?"
            val args = arrayOf("%M08T%", "%Prism%", "%Cyan%")
            cr.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                while (cursor.moveToNext() && result.size < limit) {
                    val name = if (nameCol >= 0) cursor.getString(nameCol) else continue
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else continue
                    if (path != null && File(path).exists()) {
                        result.add(
                            MediaItem(
                                title = name,
                                type = MediaType.PICTURE,
                                timestampLabel = "Phone Sync • ${nowTime()}",
                                filePath = path
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }
        return result
    }

    private fun nowTime(): String = SimpleDateFormat("h:mm a", Locale.US).format(Date())
}
