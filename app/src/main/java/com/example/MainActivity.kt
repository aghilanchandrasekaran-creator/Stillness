package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.StillnessApp
import com.example.ui.WellnessViewModel
import com.example.ui.theme.StillnessTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        val app = application as StillnessApplication

        setContent {
            StillnessTheme {
                val wellnessViewModel: WellnessViewModel = viewModel(
                    factory = WellnessViewModel.Factory(app)
                )
                StillnessApp(viewModel = wellnessViewModel)
            }
        }
    }
}
