package com.finchcode.framegrab.core

import android.content.Context
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.finchcode.framegrab.ui.Fg
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

enum class Mode(
    val title: String,
    val desc: String,
    val icon: ImageVector,
    val color: Color,
    val usesRange: Boolean,
) {
    MANUAL("手动截取", "在想要的那一帧按下快门", Icons.Rounded.PhotoCamera, Fg.Coral, false),
    SMART("智能", "最清晰、最不重复的瞬间", Icons.Rounded.AutoAwesome, Fg.Violet, true),
    INTERVAL("定时", "每隔几秒一张", Icons.Rounded.Timer, Fg.Sky, true),
    PER_SECOND("每秒", "每秒多张，最多每一帧", Icons.Rounded.GridView, Fg.Teal, true),
    COUNT("按数量", "均匀分布在整段视频", Icons.Rounded.FormatListNumbered, Fg.Amber, true),
    BURST("连拍", "某一瞬间前后的每一帧", Icons.Rounded.BurstMode, Fg.Lime, false);

    val short: String get() = title

    companion object {
        fun of(name: String): Mode = entries.firstOrNull { it.name == name } ?: MANUAL
    }
}

object Exporter {
    /** Saves [frames] into [session]; blocking, call off the main thread. */
    fun run(
        ctx: Context,
        src: FrameSource,
        info: VideoInfo,
        frames: List<Int>,
        session: Session,
        cancel: AtomicBoolean,
        atMs: Long? = null,
        progress: (Int) -> Unit,
    ): Session {
        val prefs = Prefs(ctx)
        val items = session.items.toMutableList()
        var bytes = session.bytes
        for ((n, idx) in frames.withIndex()) {
            if (cancel.get()) break
            val bmp = (if (atMs != null) src.fullAtTime(atMs) else src.full(idx)) ?: continue
            val t = atMs ?: info.timeOf(idx)
            val name = String.format(
                Locale.US, "%s_%06d_%02dm%02ds%03d",
                info.baseName, idx + 1, t / 60000, (t / 1000) % 60, t % 1000,
            )
            Saver.save(ctx, bmp, name, prefs, info.baseName)?.let { (u: Uri, b: Long) ->
                items += u.toString()
                bytes += b
            }
            bmp.recycle()
            progress(n + 1)
        }
        val out = session.copy(items = items, bytes = bytes)
        if (out.items.isNotEmpty()) Sessions.save(ctx, out)
        return out
    }
}
