package dev.aliziwa.dispatchfeed

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.viewmodel.compose.viewModel
import okhttp3.OkHttpClient

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The one place the real dependencies are built. The fake server runs in this process, so
        // the URL is http://localhost:<port>/feed. OkHttp accepts http URLs for WebSockets.
        // This is the only file that knows the ViewModel talks to OkHttp.
        val socket = OkHttpDispatchSocket(OkHttpClient(), FakeDispatchServer.url)

        setContent {
            MaterialTheme {
                val viewModel: FeedViewModel = viewModel(factory = FeedViewModel.factory(socket))
                FeedScreen(viewModel)
            }
        }
    }
}
