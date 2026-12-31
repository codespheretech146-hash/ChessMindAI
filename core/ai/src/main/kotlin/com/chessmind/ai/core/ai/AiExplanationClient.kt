package com.chessmind.ai.core.ai

import com.chessmind.ai.core.engine.model.AnalysisSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class AiExplanationClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun explainPosition(
        config: AiConfig,
        snapshot: AnalysisSnapshot,
    ): Result<AiExplanationResult> = withContext(Dispatchers.IO) {
        if (!config.enabled) {
            return@withContext Result.failure(IllegalStateException("AI explanations are disabled in Settings."))
        }
        if (config.apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No API key configured. Add your key in Settings."))
        }
        val prompt = AiPromptBuilder.buildPositionPrompt(snapshot)
        executePrompt(config, prompt)
    }

    suspend fun testConnection(config: AiConfig): Result<AiExplanationResult> = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Enter an API key first."))
        }
        val pingConfig = config.copy(enabled = true, maxTokens = 48, temperature = 0f)
        executePrompt(pingConfig, "Reply with the single line: ChessMind AI connection verified.")
    }

    private fun executePrompt(config: AiConfig, userPrompt: String): Result<AiExplanationResult> {
        val started = System.currentTimeMillis()
        val base = config.baseUrl.trim().trimEnd('/')
        return runCatching {
            val request = when (config.provider) {
                AiProvider.GEMINI -> buildGeminiRequest(base, config, userPrompt)
                AiProvider.OPENAI_COMPATIBLE -> buildOpenAiRequest(base, config, userPrompt)
                AiProvider.ANTHROPIC -> buildAnthropicRequest(base, config, userPrompt)
            }
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw mapHttpError(response.code, config.provider, body)
                }
                val text = when (config.provider) {
                    AiProvider.GEMINI -> parseGeminiResponse(body)
                    AiProvider.OPENAI_COMPATIBLE -> parseOpenAiResponse(body)
                    AiProvider.ANTHROPIC -> parseAnthropicResponse(body)
                }.trim()
                if (text.isEmpty()) {
                    throw IllegalStateException("Provider returned an empty response.")
                }
                AiExplanationResult(
                    text = text,
                    provider = config.provider,
                    model = config.model,
                    latencyMs = System.currentTimeMillis() - started,
                )
            }
        }
    }

    private fun buildGeminiRequest(base: String, config: AiConfig, userPrompt: String): Request {
        val url = "$base/models/${config.model}:generateContent"
        val payload = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", AiPromptBuilder.SYSTEM_INSTRUCTION) })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", userPrompt) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", config.temperature.toDouble())
                put("maxOutputTokens", config.maxTokens)
            })
        }
        return Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", config.apiKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
    }

    private fun buildOpenAiRequest(base: String, config: AiConfig, userPrompt: String): Request {
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val payload = buildJsonObject {
            put("model", config.model.trim())
            put("temperature", config.temperature.toDouble())
            put("max_tokens", config.maxTokens)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", AiPromptBuilder.SYSTEM_INSTRUCTION)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }
        return Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
    }

    private fun buildAnthropicRequest(base: String, config: AiConfig, userPrompt: String): Request {
        val url = if (base.endsWith("/messages")) base else "$base/messages"
        val payload = buildJsonObject {
            put("model", config.model.trim())
            put("max_tokens", config.maxTokens)
            put("temperature", config.temperature.toDouble())
            put("system", AiPromptBuilder.SYSTEM_INSTRUCTION)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }
        return Request.Builder()
            .url(url)
            .addHeader("x-api-key", config.apiKey.trim())
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
    }

    private fun parseGeminiResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val candidates = root["candidates"]?.jsonArray ?: return ""
        val first = candidates.firstOrNull()?.jsonObject ?: return ""
        val parts = first["content"]?.jsonObject?.get("parts")?.jsonArray ?: return ""
        return parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("\n")
    }

    private fun parseOpenAiResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val choices = root["choices"]?.jsonArray ?: return ""
        val message = choices.firstOrNull()?.jsonObject?.get("message")?.jsonObject ?: return ""
        return when (val content = message["content"]) {
            is JsonPrimitive -> content.contentOrNull.orEmpty()
            is JsonArray -> content.mapNotNull {
                (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
            }.joinToString("\n")
            else -> ""
        }
    }

    private fun parseAnthropicResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val content = root["content"]?.jsonArray ?: return ""
        return content.mapNotNull { block ->
            val obj = block.jsonObject
            if (obj["type"]?.jsonPrimitive?.contentOrNull == "text") {
                obj["text"]?.jsonPrimitive?.contentOrNull
            } else null
        }.joinToString("\n")
    }

    private fun mapHttpError(code: Int, provider: AiProvider, rawBody: String): IOException {
        val snippet = rawBody.replace(Regex("\\s+"), " ").take(180)
        val message = when (code) {
            401, 403 -> "${provider.displayName} rejected the API key ($code). Check your key in Settings."
            404 -> "Endpoint or model not found ($code). Verify Base URL and Model name."
            429 -> "Rate limit or quota reached ($code). Try again shortly."
            in 500..599 -> "${provider.displayName} service error ($code)."
            else -> "HTTP $code from ${provider.displayName}: $snippet"
        }
        return IOException(message)
    }
}
