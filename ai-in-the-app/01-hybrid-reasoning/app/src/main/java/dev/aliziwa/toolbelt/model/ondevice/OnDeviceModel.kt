package dev.aliziwa.toolbelt.model.ondevice

import dev.aliziwa.toolbelt.model.LanguageModel
import dev.aliziwa.toolbelt.model.ModelReply
import dev.aliziwa.toolbelt.model.ModelRequest

/**
 * The smallest possible view of a local model: system text and a prompt in, text out.
 * [LiteRtLmCompleter] is the real one. Tests use a fake that returns canned text.
 */
interface TextCompleter {
    val name: String

    /** Throws [dev.aliziwa.toolbelt.model.ModelException] when the model cannot run. */
    suspend fun complete(systemPrompt: String, prompt: String): String
}

/**
 * The on-device backend. The model has no tool support of its own, so [PromptToolProtocol] turns
 * the request into a transcript with instructions and reads the JSON the model writes back.
 */
class OnDeviceModel(private val completer: TextCompleter) : LanguageModel {

    override val name: String = completer.name

    override suspend fun respond(request: ModelRequest): ModelReply {
        val raw = completer.complete(
            systemPrompt = PromptToolProtocol.systemPrompt(request.system, request.tools),
            prompt = PromptToolProtocol.transcript(request.messages),
        )
        return PromptToolProtocol.parse(raw, callId = "local-${request.messages.size}")
    }
}
