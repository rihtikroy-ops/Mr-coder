package com.example.llama

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional local OpenAI-compatible HTTP client for llama-server (default 127.0.0.1:8080/v1).
 * Mutable baseUrl applies endpoint changes immediately without restart.
 */
class LlamaServerClient(
    @Volatile var baseUrl: String = "http://127.0.0.1:8080/v1",
) {
    fun health(): Result<String> = runCatching {
        val root = baseUrl.trimEnd('/').removeSuffix("/v1")
        val conn = (URL("$root/health").openConnection() as HttpURLConnection).apply {
            connectTimeout = 1500
            readTimeout = 2000
            requestMethod = "GET"
        }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) error("HTTP $code")
        body.ifBlank { "ok" }
    }

    fun isReachable(): Boolean = health().isSuccess

    fun chat(
        messages: List<Pair<String, String>>,
        maxTokens: Int = 2048,
        temperature: Double = 0.2,
    ): Result<String> = runCatching {
        val arr = JSONArray()
        messages.forEach { (role, content) ->
            arr.put(JSONObject().apply {
                put("role", role)
                put("content", content)
            })
        }
        val payload = JSONObject().apply {
            put("messages", arr)
            put("max_tokens", maxTokens)
            put("temperature", temperature)
            put("stream", false)
        }
        val conn = (URL("${baseUrl.trimEnd('/')}/chat/completions").openConnection() as HttpURLConnection).apply {
            connectTimeout = 3000
            readTimeout = 90_000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) error("llama-server HTTP $code: ${text.take(200)}")
        val json = JSONObject(text)
        val choice = json.optJSONArray("choices")?.optJSONObject(0)
            ?: error("No choices in llama-server response")
        choice.optJSONObject("message")?.optString("content").orEmpty()
    }
}
