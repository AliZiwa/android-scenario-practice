package dev.aliziwa.toolbelt.model.anthropic

import dev.aliziwa.toolbelt.model.ChatMessage
import dev.aliziwa.toolbelt.model.LanguageModel
import dev.aliziwa.toolbelt.model.ModelException
import dev.aliziwa.toolbelt.model.ModelReply
import dev.aliziwa.toolbelt.model.ModelRequest
import dev.aliziwa.toolbelt.model.ToolCall
import dev.aliziwa.toolbelt.model.ToolSpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * The frontier backend: Claude through the Messages API, `POST /v1/messages`, with native tool use.
 * The model returns `tool_use` content blocks; the app sends `tool_result` blocks back.
 *
 * All JSON is built and read with `JsonObject`, not data classes, because the API has many optional
 * block types and the app only needs three of them: `text`, `tool_use` and `tool_result`.
 */
class AnthropicModel(
    private val apiKey: String,
    private val http: OkHttpClient,
    private val baseUrl: HttpUrl = "https://api.anthropic.com/".toHttpUrl(),
    private val modelId: String = DEFAULT_MODEL,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : LanguageModel {

    override val name: String = "Claude ($modelId)"

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun respond(request: ModelRequest): ModelReply = withContext(io) {
        val httpRequest = Request.Builder()
            .url(baseUrl.resolve("v1/messages")!!)
            .header("x-api-key", apiKey)
            .header("anthropic-version", API_VERSION)
            .post(buildBody(request).toString().toRequestBody(JSON))
            .build()

        val response = try {
            http.newCall(httpRequest).execute()
        } catch (e: IOException) {
            throw ModelException("No connection to the model service.", e)
        }
        response.use { r ->
            val text = r.body.string()
            if (!r.isSuccessful) throw ModelException(errorMessage(r.code, text))
            parseReply(text)
        }
    }

    /** The request body. Internal so the test can check the exact shape without a server. */
    internal fun buildBody(request: ModelRequest): JsonObject = buildJsonObject {
        put("model", modelId)
        put("max_tokens", MAX_TOKENS)
        put("system", request.system)
        putJsonArray("messages") { request.messages.forEach { add(toApiMessage(it)) } }
        if (request.tools.isNotEmpty()) {
            putJsonArray("tools") { request.tools.forEach { add(toApiTool(it)) } }
        }
    }

    private fun toApiMessage(message: ChatMessage): JsonObject = when (message) {
        is ChatMessage.User -> buildJsonObject {
            put("role", "user")
            put("content", message.text)
        }
        is ChatMessage.Assistant -> buildJsonObject {
            put("role", "assistant")
            putJsonArray("content") {
                val text = message.text?.trim().orEmpty()
                // The API rejects an empty content list and an empty text block.
                if (text.isNotEmpty() || message.toolCalls.isEmpty()) {
                    addJsonObject {
                        put("type", "text")
                        put("text", text.ifEmpty { "(no text)" })
                    }
                }
                message.toolCalls.forEach { call ->
                    addJsonObject {
                        put("type", "tool_use")
                        put("id", call.id)
                        put("name", call.name)
                        put("input", call.input)
                    }
                }
            }
        }
        is ChatMessage.ToolResults -> buildJsonObject {
            put("role", "user")
            putJsonArray("content") {
                message.results.forEach { result ->
                    addJsonObject {
                        put("type", "tool_result")
                        put("tool_use_id", result.callId)
                        put("content", result.output)
                        if (result.isError) put("is_error", true)
                    }
                }
            }
        }
    }

    private fun toApiTool(tool: ToolSpec): JsonObject = buildJsonObject {
        put("name", tool.name)
        put("description", tool.description)
        putJsonObject("input_schema") {
            put("type", "object")
            putJsonObject("properties") {
                tool.parameters.forEach { param ->
                    putJsonObject(param.name) {
                        put("type", param.type)
                        put("description", param.description)
                    }
                }
            }
            put("required", buildJsonArray { tool.parameters.filter { it.required }.forEach { add(it.name) } })
        }
    }

    /** Reads `content[]`: text blocks become the text, `tool_use` blocks become tool calls. */
    internal fun parseReply(body: String): ModelReply {
        val root = try {
            json.parseToJsonElement(body).jsonObject
        } catch (e: SerializationException) {
            throw ModelException("Could not read the model service's reply.", e)
        } catch (e: IllegalArgumentException) {
            throw ModelException("Could not read the model service's reply.", e)
        }
        val content: JsonArray = root["content"] as? JsonArray
            ?: throw ModelException("The model service's reply has no content.")

        val texts = mutableListOf<String>()
        val calls = mutableListOf<ToolCall>()
        for (block in content) {
            val obj = block as? JsonObject ?: continue
            when (obj.string("type")) {
                "text" -> obj.string("text")?.let { texts += it }
                "tool_use" -> {
                    val id = obj.string("id") ?: throw ModelException("A tool call has no id.")
                    val name = obj.string("name") ?: throw ModelException("A tool call has no name.")
                    val input = obj["input"] as? JsonObject ?: JsonObject(emptyMap())
                    calls += ToolCall(id, name, input)
                }
            }
        }
        return ModelReply(text = texts.joinToString("\n").ifBlank { null }, toolCalls = calls)
    }

    private fun errorMessage(code: Int, body: String): String {
        val detail = runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.string("message")
        }.getOrNull()
        val base = when (code) {
            401 -> "The API key was rejected (401)."
            429 -> "The model service is busy (429). Try again in a moment."
            529 -> "The model service is overloaded (529). Try again in a moment."
            else -> "Model service error $code."
        }
        return if (detail.isNullOrBlank()) base else "$base $detail"
    }

    private fun JsonObject.string(key: String): String? =
        this[key]?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }

    companion object {
        const val DEFAULT_MODEL = "claude-haiku-5-5"
        const val API_VERSION = "2023-06-01"
        const val MAX_TOKENS = 1024
        private val JSON = "application/json".toMediaType()
    }
}
