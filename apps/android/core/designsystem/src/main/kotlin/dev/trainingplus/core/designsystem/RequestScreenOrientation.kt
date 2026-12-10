package dev.trainingplus.core.designsystem

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext

@Composable
fun RequestScreenOrientation(orientation: Int?) {
    val activity = requireNotNull(LocalContext.current.orientationActivity())
    val original = rememberSaveable { activity.requestedOrientation }
    LaunchedEffect(activity, orientation) {
        activity.requestedOrientation = orientation ?: original
    }
    DisposableEffect(activity) {
        onDispose {
            // Keep the original value across the recreation caused by our own request.
            if (!activity.isChangingConfigurations) activity.requestedOrientation = original
        }
    }
}

private tailrec fun Context.orientationActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.takeUnless { it === this }?.orientationActivity()
        else -> null
    }
