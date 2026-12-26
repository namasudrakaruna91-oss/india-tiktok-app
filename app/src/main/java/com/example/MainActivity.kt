package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.IndiaTikTokApp
import com.example.ui.theme.IndiaTikTokTheme
import com.example.ui.util.MediaDownloader

class MainActivity : ComponentActivity() {
    private var pendingSharedVideoId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.data.UploadCrashLogStore.installUncaughtExceptionLogger(applicationContext)
        handleIncomingIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            IndiaTikTokTheme {
                IndiaTikTokApp(
                    pendingVideoId = pendingSharedVideoId,
                    onDeepLinkConsumed = { pendingSharedVideoId = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val extracted = MediaDownloader.extractSharedVideoId(intent.data)
            if (!extracted.isNullOrBlank()) {
                pendingSharedVideoId = extracted
            }
        }
    }
}
