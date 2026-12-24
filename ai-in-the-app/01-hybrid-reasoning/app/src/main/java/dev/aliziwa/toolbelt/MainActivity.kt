package dev.aliziwa.toolbelt

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.aliziwa.toolbelt.ui.AgentScreen
import dev.aliziwa.toolbelt.ui.AgentViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val assembly = Assembly(Assembly.androidConnectivity(applicationContext))
        setContent {
            MaterialTheme {
                val viewModel: AgentViewModel = viewModel(factory = AgentViewModel.factory(assembly::ready))
                AgentScreen(viewModel)
            }
        }
    }
}
