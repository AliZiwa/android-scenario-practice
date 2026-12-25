package dev.aliziwa.roster

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The one place the real dependencies are built. The fake service answers in process, so
        // this URL is never reached. Pass `api` to your ViewModel through a factory; see how
        // assignments 06 and 08 did it if you need a reminder.
        val api: RosterApi = HttpRosterApi(
            baseUrl = "https://roster.example/".toHttpUrl(),
            http = OkHttpClient.Builder().addInterceptor(FakeRosterService()).build(),
        )

        setContent {
            MaterialTheme {
                // Replace this with your screen. Everything else in this file can stay.
                Text("Build the roster screen here")
            }
        }
    }
}
