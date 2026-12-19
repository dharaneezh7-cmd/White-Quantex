package com.whitequantex.app

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.data.config.AppSettingsStore
import com.whitequantex.app.data.remote.WqSocketManager
import com.whitequantex.app.data.repository.WqChatRepository
import com.whitequantex.app.data.repository.WqRepository
import com.whitequantex.app.ui.navigation.WqAppShell
import com.whitequantex.app.ui.theme.WhiteQuantexTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

/**
 * Single-activity entry point for the White Quantex app.
 *
 * Hosts the shared [WqMainViewModel] and the dual-mode (Investment / Community)
 * shell. Theme preference is owned by the ViewModel, persisted through
 * [AppSettingsStore] and restored on cold start.
 */
class MainActivity : ComponentActivity() {

    private val settings by lazy { AppSettingsStore(applicationContext) }

    private val repository by lazy { WqRepository(settings) }

    private val socketManager by lazy { WqSocketManager(settings) }

    private val chatRepository by lazy { WqChatRepository(repository.networkClient, socketManager, settings) }

    private val viewModel: WqMainViewModel by viewModels {
        val systemDark = (resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        WqMainViewModel.Factory(
            repository = repository,
            chatRepository = chatRepository,
            settings = settings,
            initialDarkTheme = systemDark,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val darkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()

            WhiteQuantexTheme(darkTheme = darkTheme) {
                WqAppShell(viewModel = viewModel)
            }
        }
    }
}
