package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.StillnessApp
import com.example.ui.WellnessViewModel
import com.example.ui.theme.StillnessTheme
import com.example.ui.theme.isThemeDark

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        val app = application as StillnessApplication

        setContent {
            val wellnessViewModel: WellnessViewModel = viewModel(
                factory = WellnessViewModel.Factory(app)
            )
            val themeConfig by wellnessViewModel.themeConfig.collectAsStateWithLifecycle()
            val themeMode = themeConfig.first
            val accentPalette = themeConfig.second
            val dark = isThemeDark(themeMode)

            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) {
                        SystemBarStyle.dark(Color.BLACK)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (dark) {
                        SystemBarStyle.dark(Color.BLACK)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            StillnessTheme(
                themeMode = themeMode,
                accentPalette = accentPalette
            ) {
                StillnessApp(viewModel = wellnessViewModel)
            }
        }
    }
}
