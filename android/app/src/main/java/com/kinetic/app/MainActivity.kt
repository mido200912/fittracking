package com.kinetic.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.kinetic.app.v3.KineticAppRoot
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.i18n.stringsFor
import com.kinetic.app.v3.data.AppSessionViewModel
import com.kinetic.app.v3.data.KineticRepository

class MainActivity : ComponentActivity() {

    private lateinit var sessionViewModel: AppSessionViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val repo = KineticRepository(applicationContext)
        sessionViewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AppSessionViewModel(repo) as T
                }
            },
        )[AppSessionViewModel::class.java]

        handleIncomingIntent(intent)

        setContent {
            KineticAppRoot(sessionViewModel = sessionViewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val openRoute = intent.getStringExtra("open_route")
        if (!openRoute.isNullOrBlank()) {
            sessionViewModel.setPendingStartTab(openRoute)
        }
        val data = intent.data
        if (data != null && data.scheme == "kinetic") {
            val lang = AppLanguage.fromCode(sessionViewModel.repository.tokenStore.language)
            val errMsg = stringsFor(lang).authGoogleStateMismatch
            sessionViewModel.handleDeepLink(data, errMsg)
        }
    }
}
