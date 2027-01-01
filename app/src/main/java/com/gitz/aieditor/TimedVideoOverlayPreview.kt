package com.gitz.aieditor

import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

/**
 * A single active video overlay synchronized to the editor's global preview clock.
 * The player is created only while its clip is on the playhead, limiting decoder
 * and memory use on API 27 devices.
 */
@Composable
@OptIn(UnstableApi::class)
internal fun TimedVideoOverlayPreview(
    clip: OverlayClip,
    timelinePositionMs: Long,
    isMainPlaying: Boolean,
    isClipActive: Boolean,
    showSurface: Boolean = isClipActive,
    holdLastFrame: Boolean = false,
    onFirstFrameRendered: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uri = remember(clip.sourceUri) { Uri.parse(clip.sourceUri) }
    val player = remember(clip.id, clip.sourceUri, clip.removeBackground) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
            volume = if (clip.muted) 0f else clip.volume.coerceIn(0f, 1f)
            setMediaItem(MediaItem.fromUri(uri))
        }
    }

    LaunchedEffect(clip.id, clip.sourceUri, clip.removeBackground) {
        player.setVideoEffects(
            if (clip.removeBackground) listOf(OverlayPersonSegmentationEffect()) else emptyList()
        )
        player.prepare()
        player.seekTo(clip.trimStartMs)
    }

    // Keep the secondary decoder aligned with the main editor playhead without
    // issuing a seek for every small clock difference (which causes visible stutter).
    LaunchedEffect(clip.id, timelinePositionMs, isClipActive, holdLastFrame) {
        if (isClipActive) {
            val sourceTarget = (clip.trimStartMs + timelinePositionMs - clip.positionMs)
                .coerceIn(clip.trimStartMs, clip.trimEndMs)
            if (kotlin.math.abs(player.currentPosition - sourceTarget) > 450L) {
                player.seekTo(sourceTarget)
            }
        } else if (holdLastFrame) {
            // Freeze on a decodable frame just before OUT. Seeking to the exact
            // duration can produce ENDED and clear the outgoing TextureView.
            val lastVisibleFrameMs = (clip.trimEndMs - 80L).coerceAtLeast(clip.trimStartMs)
            if (kotlin.math.abs(player.currentPosition - lastVisibleFrameMs) > 40L) {
                player.seekTo(lastVisibleFrameMs)
            }
            player.pause()
            player.playWhenReady = false
        }
    }

    LaunchedEffect(clip.id, isMainPlaying, isClipActive) {
        if (isMainPlaying && isClipActive) {
            player.playWhenReady = true
            player.play()
        } else {
            player.pause()
            player.playWhenReady = false
        }
    }

    LaunchedEffect(clip.id) {
        while (true) {
            val sourceEnd = clip.trimEndMs
            if (player.currentPosition >= sourceEnd) {
                player.pause()
                player.playWhenReady = false
            }
            delay(100L)
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                onFirstFrameRendered?.invoke()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.pause()
            player.release()
        }
    }

    Box(modifier = modifier.clipToBounds()) {
        // Keep the TextureView attached during pre-roll so ExoPlayer can render
        // and cache B's first frame before the timeline reaches its start.
        // Alpha hides the preloaded surface without delaying decoder/surface setup.
        AndroidView(
            factory = { viewContext ->
                (android.view.LayoutInflater.from(viewContext)
                    .inflate(R.layout.player_preview, null, false) as PlayerView).apply {
                    // Disable the XML controller before attaching the player.
                    // Otherwise PlayerView briefly creates its central Play button.
                    useController = false
                    controllerAutoShow = false
                    hideController()
                    this.player = player
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                }
            },
            update = { view ->
                view.useController = false
                view.controllerAutoShow = false
                view.hideController()
                view.player = player
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                view.setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                view.setBackgroundColor(AndroidColor.TRANSPARENT)
            },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                alpha = if (showSurface) clip.opacity.coerceIn(0f, 1f) else 0f
                scaleX = clip.scale
                scaleY = clip.scale
                translationX = clip.offsetX * size.width
                translationY = clip.offsetY * size.height
            }
        )
    }
}
