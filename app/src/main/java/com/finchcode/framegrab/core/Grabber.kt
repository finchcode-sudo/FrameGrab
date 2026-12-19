package com.finchcode.framegrab.core

import android.graphics.Bitmap
import android.view.TextureView
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ceil
import kotlin.math.max

/**
 * Takes pictures from the player itself, so a saved photo is exactly the frame that is shown on screen.
 * (MediaMetadataRetriever can return a different frame than the player on some devices/videos.)
 */
class Grabber(
    private val player: ExoPlayer,
    private val holder: Array<TextureView?>,
    private val info: VideoInfo,
) : FrameProvider {

    /** The picture on screen right now. Call on the main thread. */
    fun current(w: Int = info.width, h: Int = info.height): Bitmap? {
        val tv = holder[0] ?: return null
        if (!tv.isAvailable) return null
        return runCatching { tv.getBitmap(max(1, w), max(1, h)) }.getOrNull()
    }

    /** Seeks to [frame], waits until it is on screen, then grabs it. Main thread only. */
    suspend fun grabAt(frame: Int, w: Int, h: Int): Bitmap? {
        val f = frame.coerceIn(0, info.frameCount - 1)
        val t = ceil(info.timeUs(f) / 1000.0).toLong().coerceIn(0L, info.durationMs)
        player.pause()
        player.seekTo(t)
        withTimeoutOrNull(10_000) {
            while (true) {
                val s = player.playbackState
                if (s == Player.STATE_READY || s == Player.STATE_ENDED) break
                delay(10)
            }
        }
        // let the texture pick up the frame that was just rendered
        delay(80)
        return current(w, h)
    }

    // The export and analysis code runs on a background thread; the player lives on the main thread.
    override fun full(frame: Int): Bitmap? =
        runBlocking(Dispatchers.Main) { grabAt(frame, info.width, info.height) }

    override fun small(frame: Int, side: Int): Bitmap? {
        val w: Int
        val h: Int
        if (info.width >= info.height) {
            w = side
            h = max(1, side * info.height / info.width)
        } else {
            w = max(1, side * info.width / info.height)
            h = side
        }
        return runBlocking(Dispatchers.Main) { grabAt(frame, w, h) }
    }
}
