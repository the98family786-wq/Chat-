package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.example.authentication.AuthRepository
import com.example.notifications.The98MessagingService
import com.example.ui.navigation.The98AppRoot
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private var deepLinkType by mutableStateOf<String?>(null)
    private var deepLinkTargetId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractDeepLink(intent)

        setContent {
            The98AppRoot(
                deepLinkType = deepLinkType,
                deepLinkTargetId = deepLinkTargetId
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch {
            AuthRepository(applicationContext).updatePresence(online = true)
        }
    }

    override fun onStop() {
        super.onStop()
        lifecycleScope.launch {
            AuthRepository(applicationContext).updatePresence(online = false)
        }
    }

    private fun extractDeepLink(intent: Intent?) {
        deepLinkType = intent?.getStringExtra(The98MessagingService.EXTRA_NOTIFICATION_TYPE)
        deepLinkTargetId = intent?.getStringExtra(The98MessagingService.EXTRA_TARGET_ID)
    }
}
