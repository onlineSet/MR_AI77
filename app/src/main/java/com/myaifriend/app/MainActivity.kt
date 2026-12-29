package com.myaifriend.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myaifriend.app.ui.MainScreen
import com.myaifriend.app.ui.VoiceViewModel
import com.myaifriend.app.ui.theme.MyAIFriendTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyAIFriendTheme {
                val vm: VoiceViewModel = viewModel()
                val uiState by vm.uiState.collectAsState()

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted) {
                        vm.startConversation()
                    } else {
                        vm.onPermissionDenied()
                    }
                }

                val requestStart = {
                    val granted = ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        vm.startConversation()
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }

                MainScreen(
                    uiState = uiState,
                    onStart = requestStart,
                    onEnd = vm::endConversation,
                    onToggleMute = vm::toggleMute,
                    onInterrupt = vm::interrupt,
                )
            }
        }
    }
}
