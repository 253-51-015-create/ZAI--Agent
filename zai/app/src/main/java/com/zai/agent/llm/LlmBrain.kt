package com.zai.agent.llm

import com.zai.agent.ZaiApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * ZAI's brain. When internet is available, any command that is not a known
 * device action goes here for a real conversation answer.
 *
 * Works with any OpenAI-compatible API:
 *  - OpenAI      https://api.openai.com/v1/chat/completions   (gpt-4o-mini)
 *  - OpenRouter  https://openrouter.ai/api/v1/chat/completions (free models available)
 *  - Groq        https://api.groq.com/openai/v1/chat/completions (free, fast)
 *
 * Put your key + URL in ZAI app settings (persisted in SharedPreferences).
 * If no internet / no key → ZAI answers from the offline skill set only.
 */
class LlmBrain {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun ask(prompt: String): String? = withContext(Dispatchers.IO) {
        val prefs = ZaiApp.instance.getSharedPreferences("zai", 0)
        val key = prefs.getString("llm_key", null)?.trim().orEmpty()
        val baseUrl = prefs.getString("llm_url", "https://api.openai.com/v1")!!.trimEnd('/')
        val model = prefs.getString("llm_model", "gpt-4o-mini")!!
        if (key.isEmpty()) return@withContext null

        val body = JSONObject().apply {
            put("model", model)
            put("max_tokens", 400)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put(
                    "content",
                    "You are ZAI, a helpful personal assistant on the user's Android phone. " +
                    "Reply in the SAME language the user used: English, Bangla, or Banglish. " +
                    "Keep answers short and conversational unless asked for detail."
                ))
                put(JSONObject().put("role", "user").put("content", prompt))
            })
        }.toString().toRequestBody("application/json".toMediaType())

        runCatching {
            http.newCall(
                Request.Builder()
                    .url("$baseUrl/chat/completions")
                    .header("Authorization", "Bearer $key")
                    .header("Content-Type", "application/json")
                    .post(body)
                    .build()
            ).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body!!.string())
                    .getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content")
            }
        }.getOrNull()
    }
}
