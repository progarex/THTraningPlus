@file:Suppress("UnsafeOptInUsageError")

package dev.trainingplus.feature.share

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.io.File

/** Graphics & Media Engineer: local looping clipped preview, released on page/background disposal. */
@Composable
internal fun VideoStudioPreview(
    data: ShareCardData,
    background: Background,
    ratio: AspectRatio,
    layout: ShareLayout,
    file: File,
    trim: ClipTrim,
    mute: Boolean,
    spanish: Boolean,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var error by remember { mutableStateOf(false) }
    val player =
        remember(file.absolutePath, trim, ratio, background.zoom, background.panX, background.panY) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(clippedItem(file, trim))
                setVideoEffects(videoCropEffects(ratio, background))
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (mute) 0f else 1f
                addListener(
                    object : Player.Listener {
                        override fun onPlayerError(exception: PlaybackException) {
                            android.util.Log.e("ShareStudio", "Local preview playback failed", exception)
                            error = true
                        }
                    },
                )
                prepare()
                playWhenReady = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            }
        }
    player.volume = if (mute) 0f else 1f
    DisposableEffect(player, lifecycle) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> player.play()
                    Lifecycle.Event.ON_PAUSE -> player.pause()
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.release()
        }
    }
    StudioPreviewFrame(ratio, modifier) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                }
            },
            update = { it.player = player },
            modifier = Modifier.matchParentSize(),
        )
        CardPreview(data, background, ratio, layout, spanish, videoOverlay = true)
        if (error) Text(shareResources(context, spanish).getString(R.string.studio_preview_error))
    }
}
