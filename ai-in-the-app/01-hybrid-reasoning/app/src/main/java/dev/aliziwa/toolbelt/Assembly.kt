package dev.aliziwa.toolbelt

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dev.aliziwa.toolbelt.agent.ReasoningAgent
import dev.aliziwa.toolbelt.agent.Tool
import dev.aliziwa.toolbelt.agent.tools.CalculatorTool
import dev.aliziwa.toolbelt.agent.tools.JobsTool
import dev.aliziwa.toolbelt.agent.tools.PartsPriceTool
import dev.aliziwa.toolbelt.agent.tools.TodayTool
import dev.aliziwa.toolbelt.model.Backend
import dev.aliziwa.toolbelt.model.BackendChoice
import dev.aliziwa.toolbelt.model.Connectivity
import dev.aliziwa.toolbelt.model.LanguageModel
import dev.aliziwa.toolbelt.model.ScriptedModel
import dev.aliziwa.toolbelt.model.anthropic.AnthropicModel
import dev.aliziwa.toolbelt.model.chooseBackend
import dev.aliziwa.toolbelt.model.ondevice.LiteRtLmCompleter
import dev.aliziwa.toolbelt.model.ondevice.OnDeviceModel
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** What the user can change at run time. Kept in memory on purpose: an API key does not belong in plain storage. */
data class Settings(
    val apiKey: String = "",
    val modelPath: String = DEFAULT_MODEL_PATH,
) {
    companion object {
        /** Where `adb push` puts the model. See the README for the exact command. */
        const val DEFAULT_MODEL_PATH = "/data/local/tmp/llm/model.litertlm"
    }
}

/** One built agent and the reason this backend was chosen. */
data class Ready(val choice: BackendChoice, val agent: ReasoningAgent)

/**
 * The composition root: the only place that knows about OkHttp, LiteRT-LM and Android connectivity.
 * The ViewModel gets a function `(Settings) -> Ready` and nothing else, so tests pass a lambda.
 */
class Assembly(private val connectivity: Connectivity) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val tools: List<Tool> = listOf(JobsTool(), PartsPriceTool(), CalculatorTool(), TodayTool())

    /** The loaded on-device engine, kept across questions. Rebuilt when the path changes. */
    private var onDevice: Pair<String, LiteRtLmCompleter>? = null

    fun ready(settings: Settings): Ready {
        val choice = chooseBackend(
            hasApiKey = settings.apiKey.isNotBlank(),
            online = connectivity.isOnline(),
            modelFileExists = File(settings.modelPath).exists(),
        )
        val model: LanguageModel = when (choice.backend) {
            Backend.FRONTIER -> AnthropicModel(apiKey = settings.apiKey.trim(), http = http)
            Backend.ON_DEVICE -> OnDeviceModel(completerFor(settings.modelPath))
            Backend.DEMO -> ScriptedModel()
        }
        return Ready(choice, ReasoningAgent(model, tools))
    }

    private fun completerFor(path: String): LiteRtLmCompleter {
        onDevice?.let { (loadedPath, completer) ->
            if (loadedPath == path) return completer
            completer.close()
        }
        return LiteRtLmCompleter(path).also { onDevice = path to it }
    }

    companion object {
        fun androidConnectivity(context: Context) = Connectivity {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return@Connectivity false
            val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return@Connectivity false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
    }
}
