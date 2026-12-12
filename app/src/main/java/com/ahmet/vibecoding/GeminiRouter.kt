package com.ahmet.vibecoding

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object GeminiRouter {
    data class ModelTier(
        val apiId: String,
        val uiName: String,
        val creditMultiplier: Int
    )

    val TIER_TURBO = ModelTier("gemini-3.5-flash-lite", "Ahmet 4.1 Turbo", 1)
    val TIER_PRO = ModelTier("gemini-4-hydrogen", "Ahmet 4.2 Pro", 2)
    val TIER_ULTRA = ModelTier("gemini-3.8-flash", "Ahmet 4.5 Ultra", 3)

    val AUTO_ORDER = listOf(TIER_PRO, TIER_ULTRA, TIER_TURBO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    data class RouteResult(
        val keyIndex: Int,
        val tier: ModelTier,
        val json: JSONObject,
        val creditsUsed: Int
    )

    fun callAuto(
        apiKeys: List<String>,
        preferredOrder: List<ModelTier>,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double = 0.55
    ): Result<RouteResult> {
        if (apiKeys.isEmpty()) return Result.failure(Exception("API anahtari tanimli degil."))
        val errors = mutableListOf<String>()
        apiKeys.forEachIndexed { keyIdx, apiKey ->
            for (tier in preferredOrder) {
                try {
                    val url = "https://generativelanguage.googleapis.com/v1beta/models/${tier.apiId}:generateContent"
                    val payload = JSONObject().apply {
                        put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
                        put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))))
                        put("generationConfig", JSONObject().apply {
                            put("responseMimeType", "application/json")
                            put("temperature", temperature)
                            put("maxOutputTokens", 8192)
                        })
                    }
                    val req = Request.Builder()
                        .url(url)
                        .addHeader("x-goog-api-key", apiKey)
                        .post(payload.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        val bodyStr = resp.body?.string() ?: ""
                        if (!resp.isSuccessful) {
                            errors.add("K${keyIdx + 1}/${tier.uiName}: HTTP ${resp.code}")
                            return@use
                        }
                        val root = JSONObject(bodyStr)
                        val totalTokens = root.optJSONObject("usageMetadata")?.optInt("totalTokenCount", 1200) ?: 1200
                        val creditsUsed = (totalTokens * tier.creditMultiplier).coerceAtLeast(250)
                        val text = root
                            .getJSONArray("candidates")
                            .getJSONObject(0)
                            .getJSONObject("content")
                            .getJSONArray("parts")
                            .getJSONObject(0)
                            .getString("text")
                            .trim()
                            .removePrefix("```json")
                            .removePrefix("```")
                            .removeSuffix("```")
                            .trim()
                        return Result.success(RouteResult(keyIdx + 1, tier, JSONObject(text), creditsUsed))
                    }
                } catch (e: Exception) {
                    errors.add("K${keyIdx + 1}/${tier.uiName}: ${e.message ?: "Hata"}")
                }
            }
        }
        return Result.failure(
            Exception("Tum anahtarlar ve modeller basarisiz:\n" + errors.takeLast(6).joinToString("\n"))
        )
    }
}
