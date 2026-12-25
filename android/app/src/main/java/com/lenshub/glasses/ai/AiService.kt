package com.lenshub.glasses.ai

import com.lenshub.glasses.model.AiProvider
import com.lenshub.glasses.model.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Bring-your-own-API-key client for Google Gemini and OpenAI, with automatic offline
 * demo fallback whenever no API key is configured or offline mode is selected.
 */
class AiService {

    suspend fun askAssistant(
        prompt: String,
        settings: AppSettings,
        imageBase64: String? = null
    ): String = withContext(Dispatchers.IO) {
        val key = settings.apiKey.trim()
        if (settings.aiProvider == AiProvider.OFFLINE || key.isEmpty()) {
            return@withContext offlineAssistantReply(prompt, hasImage = imageBase64 != null)
        }
        return@withContext try {
            when (settings.aiProvider) {
                AiProvider.GEMINI -> callGemini(key, settings.modelName.ifBlank { "gemini-2.5-flash" }, prompt, imageBase64)
                AiProvider.OPENAI -> callOpenAi(key, settings.modelName.ifBlank { "gpt-4o-mini" }, prompt, imageBase64)
                AiProvider.OFFLINE -> offlineAssistantReply(prompt, hasImage = imageBase64 != null)
            }
        } catch (e: Exception) {
            "API request failed (${e.message ?: "network error"}).\n\nFallback response: ${offlineAssistantReply(prompt, hasImage = imageBase64 != null)}"
        }
    }

    suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        settings: AppSettings
    ): String = withContext(Dispatchers.IO) {
        val key = settings.apiKey.trim()
        if (settings.aiProvider == AiProvider.OFFLINE || key.isEmpty()) {
            return@withContext offlineTranslate(text, targetLang)
        }
        val prompt = "Translate the following from $sourceLang to $targetLang. Return ONLY the translated text without quotes or commentary:\n$text"
        return@withContext askAssistant(prompt, settings)
    }

    private fun callGemini(apiKey: String, model: String, prompt: String, imageBase64: String?): String {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            if (!imageBase64.isNullOrBlank()) {
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", imageBase64)
                    )
                )
            }
        }
        val body = JSONObject().put(
            "contents",
            JSONArray().put(JSONObject().put("parts", parts))
        )
        val responseStr = postJson(endpoint, body.toString(), emptyMap())
        val json = JSONObject(responseStr)
        return json.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.takeIf { it.isNotBlank() }
            ?: "No response returned from Gemini."
    }

    private fun callOpenAi(apiKey: String, model: String, prompt: String, imageBase64: String?): String {
        val endpoint = "https://api.openai.com/v1/chat/completions"
        val content = if (!imageBase64.isNullOrBlank()) {
            JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", prompt))
                put(
                    JSONObject().put("type", "image_url").put(
                        "image_url",
                        JSONObject().put("url", "data:image/jpeg;base64,$imageBase64")
                    )
                )
            }
        } else {
            prompt
        }
        val body = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", content)
                )
            )
        val responseStr = postJson(endpoint, body.toString(), mapOf("Authorization" to "Bearer $apiKey"))
        val json = JSONObject(responseStr)
        return json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.takeIf { it.isNotBlank() }
            ?: "No response returned from OpenAI."
    }

    private fun postJson(urlStr: String, body: String, headers: Map<String, String>): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = stream.bufferedReader().use { it.readText() }
        if (conn.responseCode !in 200..299) {
            throw IllegalStateException("HTTP ${conn.responseCode}: ${text.take(180)}")
        }
        return text
    }

    private fun offlineAssistantReply(prompt: String, hasImage: Boolean): String {
        val lower = prompt.lowercase()
        return when {
            hasImage || "recognize" in lower || "looking at" in lower || "animal" in lower ->
                "[Offline Vision Demo] Captured frame analyzed: sharp indoor lighting, main subject centered in frame. Add your Gemini or OpenAI API key in Settings -> AI Provider for live multimodal Smart Image Recognition."
            "battery" in lower ->
                "Your M08T_F2B7 glasses are connected via LensHub. You can view live battery percentage on the Hub and Glasses tabs."
            "translate" in lower ->
                "AI Translation is ready across 139+ languages. Open Glasses -> AI Translation or add your API key in Settings for live neural translation."
            else ->
                "[Offline Demo Mode] Heard: \"$prompt\". Add a Gemini or OpenAI API key in Settings to enable full live AI responses through your glasses."
        }
    }

    private fun offlineTranslate(text: String, targetLang: String): String {
        val lower = text.trim().lowercase()
        val phrasebook = mapOf(
            "hello, what's your name?" to mapOf(
                "Spanish" to "Hola, ¿cómo te llamas?",
                "French" to "Bonjour, comment tu t'appelles ?",
                "Japanese" to "こんにちは、お名前は何ですか？",
                "German" to "Hallo, wie heißt du?",
                "Chinese (Mandarin)" to "你好，你叫什么名字？",
                "Korean" to "안녕하세요, 이름이 무엇인가요?"
            ),
            "where is the nearest station?" to mapOf(
                "Spanish" to "¿Dónde está la estación más cercana?",
                "French" to "Où est la gare la plus proche ?",
                "Japanese" to "一番近い駅はどこですか？",
                "German" to "Wo ist der nächste Bahnhof?",
                "Chinese (Mandarin)" to "最近的车站在哪里？",
                "Korean" to "가장 가까운 역이 어디인가요?"
            )
        )
        return phrasebook[lower]?.get(targetLang)
            ?: "[$targetLang Demo Translation] $text (Add Gemini/OpenAI key in Settings for live translation)"
    }
}
