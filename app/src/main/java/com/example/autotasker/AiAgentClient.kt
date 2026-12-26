package com.example.autotasker

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class AiDecision(
    val action: String,
    val target: String = "",
    val index: Int? = null,
    val text: String = "",
    val phone: String = "",
    val submit: Boolean = false,
    val ms: Long = 1500,
    val reason: String = "",
    val summary: String = ""
)

/**
 * Zero-dependency HTTP client supporting both Google Gemini API (default: gemini-3.5-flash-lite)
 * and any OpenAI-compatible API (OpenAI, OpenRouter, Groq, Ollama, LM Studio).
 */
object AiAgentClient {

    private const val SYSTEM_PROMPT = """
You are AutoTasker, an Android UI automation agent running on a Samsung Galaxy S26 Ultra.
Given the user's goal, recent actions taken, and the live screen UI elements list, output ONLY ONE valid JSON object describing the single NEXT action.
No markdown fences, no extra prose.

Available actions:
1. {"action":"open_app","target":"package_or_app_name","reason":"..."}
2. {"action":"whatsapp_phone","phone":"96279...","text":"optional message","reason":"..."}
3. {"action":"click_index","index":12,"reason":"..."}
4. {"action":"click_text","text":"button or contact label","reason":"..."}
5. {"action":"type","index":5,"text":"text to enter","submit":true,"reason":"..."}
6. {"action":"scroll_down","reason":"..."}
7. {"action":"scroll_up","reason":"..."}
8. {"action":"back","reason":"..."}
9. {"action":"home","reason":"..."}
10. {"action":"wait","ms":1500,"reason":"..."}
11. {"action":"done","summary":"brief Arabic summary of completion"}
12. {"action":"fail","summary":"brief Arabic explanation of why task cannot proceed"}

Rules:
- For WhatsApp phone numbers (even unsaved), prefer "whatsapp_phone" with country code digits.
- For WhatsApp contacts/groups, tap the Search icon, type the name, click the matching chat result.
- Prefer "click_index" using exact index from the UI dump when visible.
- Stop with "done" as soon as the user's goal is achieved (e.g., message/location sent).
"""

    fun decideNextAction(
        config: AiConfig,
        goal: String,
        screenDump: String,
        history: List<String>
    ): AiDecision {
        val userPrompt = buildString {
            append("Goal: ").append(goal).append('\n')
            append("Default Country Code: ").append(config.defaultCountryCode).append('\n')
            if (history.isNotEmpty()) {
                append("Recent Actions:\n")
                history.takeLast(6).forEach { append("- ").append(it).append('\n') }
            }
            append("\nCurrent Screen UI Elements:\n")
            append(screenDump.take(4500))
        }

        val rawResponse = when (config.provider) {
            AiProvider.GEMINI -> callGemini(config, SYSTEM_PROMPT, userPrompt)
            AiProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(config, SYSTEM_PROMPT, userPrompt)
        }
        return parseDecision(rawResponse)
    }

    fun testConnection(config: AiConfig): Pair<Boolean, String> {
        return try {
            val reply = when (config.provider) {
                AiProvider.GEMINI -> callGemini(
                    config,
                    "Reply with exactly: OK",
                    "Connection test"
                )
                AiProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(
                    config,
                    "Reply with exactly: OK",
                    "Connection test"
                )
            }
            if (reply.isNotBlank()) true to "تم الاتصال بنجاح! (${config.modelName})"
            else false to "استجابة فارغة من الخادم"
        } catch (e: Exception) {
            false to "فشل الاتصال: ${e.message?.take(140) ?: "خطأ غير معروف"}"
        }
    }

    private fun callGemini(config: AiConfig, systemPrompt: String, userPrompt: String): String {
        val endpoint =
            "https://generativelanguage.googleapis.com/v1beta/models/${config.modelName}:generateContent?key=${config.apiKey}"
        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("maxOutputTokens", 300)
            })
        }

        val text = httpPostJson(endpoint, body.toString(), headers = emptyMap())
        val root = JSONObject(text)
        val candidates = root.optJSONArray("candidates") ?: throw IllegalStateException("No candidates in Gemini response")
        val first = candidates.getJSONObject(0)
        val parts = first.getJSONObject("content").getJSONArray("parts")
        return parts.getJSONObject(0).getString("text")
    }

    private fun callOpenAiCompatible(config: AiConfig, systemPrompt: String, userPrompt: String): String {
        val base = config.customBaseUrl.trimEnd('/')
        val endpoint = "$base/chat/completions"
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", systemPrompt))
            .put(JSONObject().put("role", "user").put("content", userPrompt))

        val body = JSONObject().apply {
            put("model", config.modelName)
            put("messages", messages)
            put("temperature", 0.1)
            put("max_tokens", 300)
        }

        val headers = mutableMapOf<String, String>()
        if (config.apiKey.isNotBlank()) {
            headers["Authorization"] = "Bearer ${config.apiKey}"
        }

        val text = httpPostJson(endpoint, body.toString(), headers)
        val root = JSONObject(text)
        return root.getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
    }

    private fun httpPostJson(urlStr: String, jsonBody: String, headers: Map<String, String>): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 25000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }

        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bodyText = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: ${bodyText.take(220)}")
            }
            bodyText
        } finally {
            conn.disconnect()
        }
    }

    private fun parseDecision(raw: String): AiDecision {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        val jsonStr = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
        val obj = JSONObject(jsonStr)
        return AiDecision(
            action = obj.optString("action", "wait").lowercase(),
            target = obj.optString("target", ""),
            index = if (obj.has("index") && !obj.isNull("index")) obj.optInt("index") else null,
            text = obj.optString("text", ""),
            phone = obj.optString("phone", ""),
            submit = obj.optBoolean("submit", false),
            ms = obj.optLong("ms", 1500L).coerceIn(300L, 5000L),
            reason = obj.optString("reason", ""),
            summary = obj.optString("summary", "")
        )
    }
}
