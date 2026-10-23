package dev.trainingplus

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dagger.hilt.android.AndroidEntryPoint
import dev.trainingplus.feature.gps.TrackingViewModel
import dev.trainingplus.feature.workouts.LibraryViewModel
import dev.trainingplus.feature.workouts.OpenTrainingApp
import dev.trainingplus.feature.workouts.SearchViewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val library: LibraryViewModel by viewModels()
    private val search: SearchViewModel by viewModels()
    private val tracking: TrackingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) openAppLink(intent)
        setContent { OpenTrainingApp(library) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openAppLink(intent)
    }

    private fun openAppLink(intent: Intent) {
        val uri = intent.data?.takeIf { it.scheme == "opentraining" } ?: return
        when (uri.host) {
            "tracking" -> openTrackingLink(uri)
            "search" -> openSearchLink(uri)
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
                this, getString(R.string.invalid_search_link), android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }
}
