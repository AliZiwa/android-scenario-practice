package dev.aliziwa.parceltrack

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

        // The one place the real dependencies are built. The fake carrier answers in process,
        // so this URL is never reached.
        val api = TrackingApi(
            baseUrl = "https://carrier.example/".toHttpUrl(),
            http = OkHttpClient.Builder().addInterceptor(FakeCarrier()).build(),
        )

        setContent {
            MaterialTheme {
                val viewModel: TrackingViewModel = viewModel(factory = TrackingViewModel.factory(api))
                TrackingScreen(viewModel)
            }
        }
    }
}
