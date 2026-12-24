package dev.aliziwa.toolbelt.model.ondevice

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import dev.aliziwa.toolbelt.model.ModelException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Runs a Gemma `.litertlm` file on the phone with LiteRT-LM, Google's on-device LLM runtime.
 * This is the only file that imports the runtime. If its API changes, the change stays here.
 *
 * The engine loads the model once (it can take several seconds) and is reused. Each [complete]
 * opens a fresh conversation with the system prompt, sends the transcript, and closes it, so one
 * question's history never leaks into the next.
 *
 * To get a model file: download a Gemma `.litertlm` from the `litert-community` organisation on
 * Hugging Face and push it to the path in [modelPath], for example
 * `adb push gemma-3n-E2B-it-int4.litertlm /data/local/tmp/llm/model.litertlm`.
 */
class LiteRtLmCompleter(
    private val modelPath: String,
    private val backend: Backend = Backend.CPU(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : TextCompleter {

    override val name: String = "On-device (${File(modelPath).name})"

    private val lock = Mutex()
    private var engine: Engine? = null

    override suspend fun complete(systemPrompt: String, prompt: String): String = withContext(io) {
        val ready = lock.withLock { engine ?: load().also { engine = it } }
        val config = ConversationConfig(
            systemInstruction = Contents.of(systemPrompt),
            samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.2),
        )
        try {
            ready.createConversation(config).use { conversation ->
                conversation.sendMessage(prompt).text
            }
        } catch (e: ModelException) {
            throw e
        } catch (e: RuntimeException) {
            throw ModelException("The on-device model failed: ${e.message}", e)
        }
    }

    private fun load(): Engine {
        if (!File(modelPath).exists()) throw ModelException("No model file at $modelPath.")
        return try {
            Engine(EngineConfig(modelPath = modelPath, backend = backend)).also { it.initialize() }
        } catch (e: RuntimeException) {
            throw ModelException("Could not load the on-device model: ${e.message}", e)
        }
    }

    fun close() {
        engine?.close()
        engine = null
    }
}
