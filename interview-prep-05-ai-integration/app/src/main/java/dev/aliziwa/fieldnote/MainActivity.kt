package dev.aliziwa.fieldnote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.viewmodel.compose.viewModel
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The fake assistant answers in process, so this URL is never reached.
        val client = AssistantClient(
            baseUrl = "https://assistant.example/".toHttpUrl(),
            http = OkHttpClient.Builder().addInterceptor(FakeAssistant()).build(),
        )

        setContent {
            MaterialTheme {
                val viewModel: SummaryViewModel = viewModel(factory = SummaryViewModel.factory(client))
                SummaryScreen(viewModel)
            }
        }
    }
}
