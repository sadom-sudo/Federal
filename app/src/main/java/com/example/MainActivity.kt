package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.navigation.FotoFixAppRoot
import com.example.ui.theme.FotoFixTheme
import com.example.ui.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {

    private val studioViewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val preferences by studioViewModel.userPreferences.collectAsStateWithLifecycle()

            FotoFixTheme(themeMode = preferences.themeMode) {
                FotoFixAppRoot(viewModel = studioViewModel)
            }
        }
    }
}
