package com.example

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.core.configureAppCheck
import com.example.ui.screens.CameraStudioScreen
import com.example.ui.theme.OptikStudioTheme
import com.example.ui.viewmodel.CameraViewModel

class MainActivity : ComponentActivity() {

    private lateinit var cameraViewModel: CameraViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        cameraViewModel = ViewModelProvider(this)[CameraViewModel::class.java]

        setContent {
            OptikStudioTheme {
                CameraStudioScreen(viewModel = cameraViewModel)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) &&
            event?.repeatCount == 0 &&
            ::cameraViewModel.isInitialized
        ) {
            cameraViewModel.captureShutter()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
