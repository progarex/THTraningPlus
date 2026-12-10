package dev.trainingplus

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import dagger.hilt.android.AndroidEntryPoint
import dev.trainingplus.feature.gps.TrackingViewModel
import dev.trainingplus.feature.support.TipJarStartup
import dev.trainingplus.feature.workouts.ExchangeViewModel
import dev.trainingplus.feature.workouts.LibraryViewModel
import dev.trainingplus.feature.workouts.OpenTrainingApp
import dev.trainingplus.feature.workouts.SearchViewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val library: LibraryViewModel by viewModels()
    private val search: SearchViewModel by viewModels()
    private val tracking: TrackingViewModel by viewModels()
    private val exchange: ExchangeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }
        if (savedInstanceState == null) {
            openAppLink(intent)
            // Finishes a tip paid while the app was closed; a no-op (no Google Play call) when none is outstanding.
            TipJarStartup.reconcileIfNeeded(this)
        }
        setContent { OpenTrainingApp(library) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openAppLink(intent)
    }

    private fun openAppLink(intent: Intent) {
        val uri = intent.data
        when {
            intent.action == Intent.ACTION_SEND -> openShared(intent)
            uri == null -> Unit
            intent.action == Intent.ACTION_VIEW && uri.scheme in setOf("content", "file") ->
                exchange.openUri(uri, "file", external = true)
            uri.scheme != "opentraining" -> Unit
            uri.host == "tracking" -> openTrackingLink(uri)
            uri.host == "search" -> openSearchLink(uri)
            uri.host == "import" -> exchange.openLink(uri.getQueryParameter("d").orEmpty())
        }
    }

    /** Text or a file shared from another app (for example an AI chat reply). Always opens the import preview. */
    private fun openShared(intent: Intent) {
        @Suppress("DEPRECATION")
        val stream =
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim()
        when {
            stream != null -> exchange.openUri(stream, "share", external = true)
            text != null -> exchange.openShared(text)
        }
    }

    private fun openTrackingLink(uri: Uri) {
        tracking.openTracking()
        if (uri.getQueryParameter("confirmFinish") == "true") {
            val id = uri.getQueryParameter("trackId")
            if (id != null && id.matches(Regex("[A-Za-z0-9_-]{1,128}"))) {
                tracking.requestFinish(id)
            } else {
                val message = getString(dev.trainingplus.feature.gps.R.string.gps_missing)
                tracking.report(IllegalArgumentException(message))
            }
        }
    }

    private fun openSearchLink(uri: Uri) {
        val category = uri.getQueryParameter("category")
        try {
            search.deepLink(category)
        } catch (error: IllegalArgumentException) {
            android.util.Log.w("OpenTrainingLink", "Unsupported search category: $category", error)
            android.widget.Toast.makeText(
                this,
                getString(R.string.invalid_search_link),
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }
}
