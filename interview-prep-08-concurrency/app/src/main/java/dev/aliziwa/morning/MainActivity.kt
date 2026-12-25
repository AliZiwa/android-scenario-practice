package dev.aliziwa.morning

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

        // The one place the real dependencies are built. The fake service answers in process,
        // so this URL is never reached.
        val api = HttpBoardApi(
            baseUrl = "https://board.example/".toHttpUrl(),
            http = OkHttpClient.Builder().addInterceptor(FakeBoardService()).build(),
        )

        setContent {
            MaterialTheme {
                val viewModel: BoardViewModel = viewModel(factory = BoardViewModel.factory(api))
                BoardScreen(viewModel)
            }
        }
    }
}
