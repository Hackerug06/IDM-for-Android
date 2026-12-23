package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.VoltDmAppShell
import com.example.ui.VoltDmViewModel
import com.example.ui.theme.VoltDmTheme

class MainActivity : ComponentActivity() {
    private val viewModel: VoltDmViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            VoltDmTheme(themeMode = settings.themeMode) {
                VoltDmAppShell(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // Auto-detect downloadable URLs copied from Chrome or any other browser when returning
        window.decorView.post {
            viewModel.checkClipboardForDownloadUrl(this, forcePrompt = false)
        }
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val capturedExtra = intent.getStringExtra("captured_url")
        if (!capturedExtra.isNullOrBlank()) {
            val source = intent.getStringExtra("captured_source") ?: "Floating Capture"
            viewModel.handleIncomingIntentUrl(capturedExtra, source)
            intent.removeExtra("captured_url")
            return
        }
        if (intent.getBooleanExtra("open_add_url", false)) {
            viewModel.openAddUrlDialog()
            intent.removeExtra("open_add_url")
            return
        }
        val taskExtra = intent.getLongExtra("open_task_id", -1L)
        if (taskExtra > 0L) {
            viewModel.openProgressDialog(taskExtra)
            intent.removeExtra("open_task_id")
            return
        }
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                viewModel.handleIncomingIntentUrl(shared, "Browser Share")
                intent.action = Intent.ACTION_MAIN
            }
            Intent.ACTION_PROCESS_TEXT -> {
                val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                viewModel.handleIncomingIntentUrl(selected, "Browser Selection")
                intent.action = Intent.ACTION_MAIN
            }
            Intent.ACTION_VIEW -> {
                val dataUrl = intent.dataString
                if (!dataUrl.isNullOrBlank() && (dataUrl.startsWith("http://", true) || dataUrl.startsWith("https://", true))) {
                    viewModel.handleIncomingIntentUrl(dataUrl, "Browser Link")
                    intent.action = Intent.ACTION_MAIN
                }
            }
        }
    }
}
