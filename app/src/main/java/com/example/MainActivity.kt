package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.example.ui.MapApp
import com.example.ui.theme.MAPTheme

class MainActivity : ComponentActivity() {
    private val deepLinkCodeState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLinkCodeState.value = extractShareCode(intent)
        setContent {
            MAPTheme {
                MapApp(
                    deepLinkCode = deepLinkCodeState.value,
                    onDeepLinkConsumed = { deepLinkCodeState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractShareCode(intent)?.let { code ->
            deepLinkCodeState.value = code
        }
    }

    private fun extractShareCode(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (data.scheme == "maptracker" && data.host == "share") {
            return data.getQueryParameter("code")?.trim()?.uppercase()
        }
        return null
    }
}
