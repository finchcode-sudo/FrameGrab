package com.finchcode.framegrab.ui

import android.graphics.Color as AColor
import android.graphics.Bitmap
import android.net.Uri
import android.view.TextureView
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.finchcode.framegrab.core.Exporter
import com.finchcode.framegrab.core.FrameProvider
import com.finchcode.framegrab.core.FrameSource
import com.finchcode.framegrab.core.Grabber
import com.finchcode.framegrab.core.Mode
import com.finchcode.framegrab.core.Params
import com.finchcode.framegrab.core.Planner
import com.finchcode.framegrab.core.Session
import com.finchcode.framegrab.core.Smart
import com.finchcode.framegrab.core.VideoInfo
import com.finchcode.framegrab.core.Prefs
import com.finchcode.framegrab.core.clock
import com.finchcode.framegrab.core.clock1
import com.finchcode.framegrab.core.duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.max
import kotlin.math.roundToInt

private const val THUMBS = 12

private data class TaskState(val label: String, val done: Int, val total: Int, val percent: Boolean = false)

@Composable
fun EditorScreen(
    uri: Uri,
    nameOverride: String?,
    initialMode: Mode,
    active: Boolean,
    onBack: () -> Unit,
    onAlbum: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val ctx = LocalContext.current
    val result by produceState<Result<VideoInfo>?>(null, uri) {
        value = withContext(Dispatchers.IO) { runCatching { VideoInfo.load(ctx, uri, nameOverride) } }
    }
    val r = result
    if (r == null) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Fg.Amber)
        }
    } else if (r.isFailure) {
        Column(
            Modifier.fillMaxSize().background(Fg.Bg).padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("打不开这个视频", color = Fg.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(r.exceptionOrNull()?.message ?: "", color = Fg.Sub, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            HotButton("返回", Icons.Rounded.ArrowBack, onBack)
        }
    } else {
        Editor(r.getOrThrow(), initialMode, active, onBack, onAlbum, onSettings)
    }
}

@Composable
private fun Editor(
    info: VideoInfo,
    initialMode: Mode,
    active: Boolean,
    onBack: () -> Unit,
    onAlbum: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }

    val src = remember(info) { FrameSource(ctx, info) }
    DisposableEffect(src) { onDispose { src.close() } }

    val player = remember(info) {
        ExoPlayer.Builder(ctx).build().apply {
            setSeekParameters(SeekParameters.EXACT)
            setMediaItem(MediaItem.fromUri(info.uri))
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    // Photos are taken from the player's own picture, so what you see is what gets saved.
    val tvHolder = remember { arrayOfNulls<TextureView>(1) }
    val grabber = remember(player) { Grabber(player, tvHolder, info) }
    LaunchedEffect(active) { if (!active) player.pause() }
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) player.pause() }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }

    var posMs by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(player) {
        while (isActive) {
            posMs = player.currentPosition
            playing = player.isPlaying
            delay(30)
        }
    }

    val last = info.frameCount - 1
    val frame = info.frameAt(posMs).coerceIn(0, last)
    fun seekMs(ms: Long) {
        val t = ms.coerceIn(0L, info.durationMs)
        player.seekTo(t)
        posMs = t
    }
    fun seekFrame(i: Int) = seekMs(Math.ceil(info.timeUs(i.coerceIn(0, last)) / 1000.0).toLong())
    val durF = max(1L, info.durationMs).toFloat()

    var mode by remember { mutableStateOf(initialMode) }
    var params by remember { mutableStateOf(Params()) }
    var rangeStart by remember { mutableIntStateOf(0) }
    var rangeEnd by remember { mutableIntStateOf(last) }
    var task by remember { mutableStateOf<TaskState?>(null) }
    val cancel = remember { AtomicBoolean(false) }
    var manualSession by remember { mutableStateOf<Session?>(null) }
    var lastUri by remember { mutableStateOf<String?>(null) }
    var lastSession by remember { mutableStateOf<String?>(null) }
    val flash = remember { Animatable(0f) }
    val prefs = remember { Prefs(ctx) }

    val thumbs = remember(info) { mutableStateListOf<ImageBitmap?>().apply { repeat(THUMBS) { add(null) } } }
    LaunchedEffect(info) {
        for (i in 0 until THUMBS) {
            val us = info.durationMs * 1000L * (2 * i + 1) / (2 * THUMBS)
            val b = withContext(Dispatchers.IO) { src.thumb(us, 200) }
            if (b != null) thumbs[i] = b.asImageBitmap()
        }
    }

    val planned = when (mode) {
        Mode.MANUAL -> 1
        Mode.SMART -> min(params.smart, rangeEnd - rangeStart + 1)
        else -> Planner.plan(mode, params, info, rangeStart, rangeEnd, frame).size
    }

    fun shoot() {
        if (task != null) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        cancel.set(false)
        if (mode == Mode.MANUAL) {
            scope.launch {
                // grab what is on screen right now, then save it
                val bmp = grabber.current()
                val idx = info.frameAt(player.currentPosition).coerceIn(0, last)
                if (bmp == null) {
                    snackbar.showSnackbar("保存失败")
                    return@launch
                }
                launch { flash.snapTo(0.85f); flash.animateTo(0f, tween(380)) }
                val one = object : FrameProvider {
                    override fun full(frame: Int): Bitmap? = bmp
                    override fun small(frame: Int, side: Int): Bitmap? = null
                }
                val base = manualSession ?: Session.new(info.name, Mode.MANUAL)
                val s = withContext(Dispatchers.IO) { Exporter.run(ctx, one, info, listOf(idx), base, cancel) {} }
                if (s.items.size > base.items.size) {
                    manualSession = s
                    lastUri = s.items.last()
                    lastSession = s.id
                } else snackbar.showSnackbar("保存失败")
            }
            return
        }
        player.pause()
        val m = mode
        val p = params
        val a = rangeStart
        val b = rangeEnd
        val cur = frame
        val pos0 = player.currentPosition
        scope.launch {
            val frames = if (m == Mode.SMART) {
                task = TaskState("正在分析画面…", 0, 100, true)
                withContext(Dispatchers.IO) {
                    Smart.pick(grabber, a..b, p.smart, p.diversity, p.facePref, { task = TaskState("正在分析画面…", (it * 100).toInt(), 100, true) }, { cancel.get() })
                }
            } else Planner.plan(m, p, info, a, b, cur)
            if (cancel.get() || frames.isEmpty()) {
                task = null
                return@launch
            }
            task = TaskState("正在导出照片", 0, frames.size)
            val s = withContext(Dispatchers.IO) {
                Exporter.run(ctx, grabber, info, frames, Session.new(info.name, m), cancel) {
                    task = TaskState("正在导出照片", it, frames.size)
                }
            }
            task = null
            player.seekTo(pos0)
            if (s.items.isNotEmpty()) {
                lastUri = s.items.last()
                lastSession = s.id
                val res = snackbar.showSnackbar("已保存 ${s.items.size} 张照片", actionLabel = "查看")
                if (res == SnackbarResult.ActionPerformed) onAlbum(s.id)
            } else snackbar.showSnackbar("没有保存任何照片")
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            // top bar
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "返回", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(
                        info.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${info.width}×${info.height} · ${info.fpsLabel} fps · ${duration(info.durationMs)}",
                        color = Fg.Sub, fontSize = 12.sp,
                    )
                }
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Tune, "设置", tint = Color.White) }
            }

            // video
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Box(Modifier.align(Alignment.Center).aspectRatio(info.width.toFloat() / info.height)) {
                AndroidView(
                    factory = {
                        TextureView(it).also { v ->
                            tvHolder[0] = v
                            player.setVideoTextureView(v)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                }
                Row(
                    Modifier
                        .padding(12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(clock(info.timeOf(frame)), color = Color.White, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                    Text("  ·  ", color = Fg.Sub, fontSize = 13.sp)
                    Text("第 ${frame + 1} 帧", color = Fg.Amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                if (flash.value > 0f) {
                    Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
                }
            }

            // control panel
            Column(
                Modifier
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.64f).dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Fg.Surface)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp)
                        .clip(CircleShape).background(Fg.Line),
                )
                Spacer(Modifier.height(12.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Timeline(
                    thumbs = thumbs,
                    fraction = (posMs / durF).coerceIn(0f, 1f),
                    start = if (rangeStart <= 0) 0f else (info.timeUs(rangeStart) / 1000f / durF).coerceIn(0f, 1f),
                    end = if (rangeEnd >= last) 1f else (info.timeUs(rangeEnd) / 1000f / durF).coerceIn(0f, 1f),
                    showRange = mode.usesRange,
                    onSeek = { f -> player.pause(); seekMs((f * durF).toLong()) },
                    onRange = { a, b ->
                        rangeStart = if (a <= 0f) 0 else info.frameAt((a * durF).toLong())
                        rangeEnd = if (b >= 1f) last else info.frameAt((b * durF).toLong())
                    },
                )
                Spacer(Modifier.height(12.dp))

                // transport
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StepButton(Icons.Rounded.KeyboardDoubleArrowLeft, "1s") { player.pause(); seekMs(info.timeOf(frame) - 1000) }
                    StepButton(Icons.Rounded.ChevronLeft, "1f") { player.pause(); seekFrame(frame - 1) }
                    val src2 = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .pressScale(src2)
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Fg.Violet, Fg.Coral)))
                            .clickable(interactionSource = src2, indication = null) {
                                if (player.isPlaying) player.pause() else {
                                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                                    player.play()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "播放",
                            tint = Color.White, modifier = Modifier.size(28.dp),
                        )
                    }
                    StepButton(Icons.Rounded.ChevronRight, "1f") { player.pause(); seekFrame(frame + 1) }
                    StepButton(Icons.Rounded.KeyboardDoubleArrowRight, "1s") { player.pause(); seekMs(info.timeOf(frame) + 1000) }
                }
                Spacer(Modifier.height(8.dp))

                // modes
                ModeTabs(mode) { mode = it }
                Spacer(Modifier.height(10.dp))

                Column(Modifier.fillMaxWidth().animateContentSize()) {
                    Options(mode, params, info) { params = it }
                    if (mode.usesRange) {
                        Spacer(Modifier.height(6.dp))
                        RangeRow(
                            info, rangeStart, rangeEnd,
                            onStart = { rangeStart = frame; if (rangeEnd < frame) rangeEnd = last },
                            onEnd = { rangeEnd = frame; if (rangeStart > frame) rangeStart = 0 },
                            onReset = { rangeStart = 0; rangeEnd = last },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))

                }
                Spacer(Modifier.height(8.dp))
                // shutter row
                if (mode != Mode.MANUAL) ExtractBar(
                    mode, planned,
                    "${info.width * prefs.scale / 100}×${info.height * prefs.scale / 100} · ${prefs.format.label}",
                ) { shoot() } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Box(
                            Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Fg.Surface2)
                                .border(1.dp, Fg.Line, RoundedCornerShape(14.dp))
                                .clickable(enabled = lastSession != null) { lastSession?.let(onAlbum) },
                        ) {
                            lastUri?.let { u ->
                                AsyncImage(
                                    model = Uri.parse(u), contentDescription = "最近照片",
                                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                    Shutter(if (mode == Mode.MANUAL) Icons.Rounded.PhotoCamera else Icons.Rounded.Download) { shoot() }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        if (mode == Mode.MANUAL) {
                            Text("本次已截", color = Fg.Sub, fontSize = 12.sp)
                            Text("${manualSession?.items?.size ?: 0} 张", color = Fg.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text("将导出", color = Fg.Sub, fontSize = 12.sp)
                            Text("$planned 张", color = mode.color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 110.dp))

        task?.let { t ->
            AlertDialog(
                onDismissRequest = {},
                containerColor = Fg.Surface2,
                title = { Text(t.label, color = Fg.Text) },
                text = {
                    Column {
                        LinearProgressIndicator(
                            progress = { if (t.total > 0) t.done / t.total.toFloat() else 0f },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                            color = Fg.Amber,
                            trackColor = Fg.Line,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (t.percent) "${t.done}%" else "${t.done} / ${t.total}",
                            color = Fg.Sub, fontFamily = FontFamily.Monospace,
                        )
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { cancel.set(true) }) { Text("停止", color = Fg.Coral) } },
            )
        }
    }
}

@Composable
private fun Timeline(
    thumbs: List<ImageBitmap?>,
    fraction: Float,
    start: Float,
    end: Float,
    showRange: Boolean,
    onSeek: (Float) -> Unit,
    onRange: (Float, Float) -> Unit,
) {
    val seek by rememberUpdatedState(onSeek)
    val range by rememberUpdatedState(onRange)
    val s0 by rememberUpdatedState(start)
    val e0 by rememberUpdatedState(end)
    val show by rememberUpdatedState(showRange)
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Fg.Surface2)
            .pointerInput(Unit) {
                detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                var target = 0
                detectDragGestures(
                    onDragStart = { o ->
                        val f = (o.x / size.width).coerceIn(0f, 1f)
                        val slop = 32.dp.toPx() / size.width
                        target = when {
                            show && abs(f - s0) < slop && abs(f - s0) <= abs(f - e0) -> 1
                            show && abs(f - e0) < slop -> 2
                            else -> 0
                        }
                        if (target == 0) seek(f)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width).coerceIn(0f, 1f)
                        val gap = 0.003f
                        when (target) {
                            1 -> range(maxOf(0f, minOf(f, e0 - gap)), e0)
                            2 -> range(s0, minOf(1f, maxOf(f, s0 + gap)))
                            else -> seek(f)
                        }
                    },
                )
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            thumbs.forEach { t ->
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (t != null) Image(t, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (showRange) {
                val shade = Color.Black.copy(alpha = 0.62f)
                drawRect(shade, Offset.Zero, Size(w * start, h))
                drawRect(shade, Offset(w * end, 0f), Size(w * (1 - end), h))
                val line = 2.dp.toPx()
                drawRect(Fg.Amber, Offset(w * start, 0f), Size(w * (end - start), line))
                drawRect(Fg.Amber, Offset(w * start, h - line), Size(w * (end - start), line))
                val hw = 14.dp.toPx()
                val r = CornerRadius(8.dp.toPx())
                drawRoundRect(Fg.Coral, Offset(w * start, 0f), Size(hw, h), r)
                drawRoundRect(Fg.Coral, Offset(w * end - hw, 0f), Size(hw, h), r)
                val gl = 3.dp.toPx()
                val gh = h * 0.45f
                drawRoundRect(Color.White, Offset(w * start + hw / 2 - gl / 2, (h - gh) / 2), Size(gl, gh), CornerRadius(gl / 2))
                drawRoundRect(Color.White, Offset(w * end - hw / 2 - gl / 2, (h - gh) / 2), Size(gl, gh), CornerRadius(gl / 2))
            }
            val pw = 4.dp.toPx()
            val x = (w * fraction - pw / 2).coerceIn(0f, w - pw)
            drawRoundRect(Color.Black.copy(alpha = 0.5f), Offset(x - 1.dp.toPx(), 0f), Size(pw + 2.dp.toPx(), h), CornerRadius(pw))
            drawRoundRect(Color.White, Offset(x, 0f), Size(pw, h), CornerRadius(pw / 2))
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .pressScale(src)
                .size(40.dp)
                .clip(CircleShape)
                .background(Fg.Surface2)
                .clickable(interactionSource = src, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = Fg.Text, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Fg.Sub, fontSize = 11.sp)
    }
}

@Composable
private fun Shutter(icon: ImageVector, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        Modifier
            .pressScale(src)
            .size(80.dp)
            .clip(CircleShape)
            .background(Brush.sweepGradient(listOf(Fg.Amber, Fg.Coral, Fg.Violet, Fg.Amber)))
            .padding(4.dp)
            .clip(CircleShape)
            .background(Fg.Surface)
            .padding(5.dp)
            .clip(CircleShape)
            .background(Fg.Hot)
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, "快门", tint = Fg.Ink, modifier = Modifier.size(30.dp)) }
}

private fun fmtSec(f: Float): String = if (f % 1f == 0f) "${f.toInt()} s" else "$f s"

@Composable
private fun Options(mode: Mode, p: Params, info: VideoInfo, onChange: (Params) -> Unit) {
    when (mode) {
        Mode.MANUAL -> Hint("暂停在想要的画面并按快门，播放时也可以按。照片保持视频的完整分辨率。")
        Mode.SMART -> {
            Label("精选数量")
            ChipRow(Params.SMARTS.map { "$it" }, Params.SMARTS.indexOf(p.smart)) { onChange(p.copy(smart = Params.SMARTS[it])) }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("差异度", color = Fg.Sub, fontSize = 15.sp, modifier = Modifier.padding(end = 14.dp))
                Segmented(listOf("低", "中", "高"), p.diversity, Modifier.weight(1f)) { onChange(p.copy(diversity = it)) }
            }
            Spacer(Modifier.height(10.dp))
            GradToggle("睁眼和微笑优先", p.facePref) { onChange(p.copy(facePref = !p.facePref)) }
        }
        Mode.INTERVAL -> {
            Label("每隔多久一张")
            ChipRow(Params.INTERVALS.map { fmtSec(it) }, p.intervalIdx) { onChange(p.copy(intervalIdx = it)) }
        }
        Mode.PER_SECOND -> {
            Label("每秒张数")
            val fpsI = max(1, info.fps.roundToInt())
            val opts = (Params.PER_SEC.filter { it < fpsI } + fpsI).distinct()
            val sel = opts.indexOfFirst { it >= p.perSecond }.let { if (it < 0) opts.lastIndex else it }
            ChipRow(opts.map { if (it == fpsI) "每帧" else "$it" }, sel) { onChange(p.copy(perSecond = opts[it])) }
        }
        Mode.COUNT -> {
            Label("照片数量")
            ChipRow(Params.COUNTS.map { "$it" }, Params.COUNTS.indexOf(p.count)) { onChange(p.copy(count = Params.COUNTS[it])) }
        }
        Mode.BURST -> {
            Label("当前位置前后的每一帧")
            ChipRow(Params.BURSTS.map { "±" + fmtSec(it) }, p.burstIdx) { onChange(p.copy(burstIdx = it)) }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Fg.Sub, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
private fun Label(text: String) {
    Text(text, color = Fg.Sub, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
}

@Composable
private fun ChipRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { i, l -> GradChip(l, i == selected) { onSelect(i) } }
    }
}

@Composable
private fun Segmented(items: List<String>, selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.clip(RoundedCornerShape(24.dp)).background(Fg.Surface2).padding(4.dp)) {
        items.forEachIndexed { i, t ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (on) Color.White else Color.Transparent)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(t, color = if (on) Fg.Ink else Fg.Sub, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun GradToggle(text: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .height(42.dp)
            .clip(RoundedCornerShape(21.dp))
            .then(if (on) Modifier.background(Fg.Hot) else Modifier.background(Fg.Surface2))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Face, null, tint = if (on) Color.White else Fg.Sub, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = if (on) Color.White else Fg.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ModeTabs(mode: Mode, onSelect: (Mode) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Mode.entries.forEach { m ->
            val sel = m == mode
            Column(
                Modifier
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(m) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(m.icon, null, tint = if (sel) Fg.Text else Fg.Sub, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        m.short, color = if (sel) Fg.Text else Fg.Sub, fontSize = 16.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .width(32.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .then(if (sel) Modifier.background(Fg.Hot) else Modifier),
                )
            }
        }
    }
}

@Composable
private fun ExtractBar(mode: Mode, planned: Int, spec: String, onExtract: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                if (mode == Mode.SMART) "最多 $planned 张照片" else "≈ $planned 张照片",
                color = Fg.Text, fontSize = 21.sp, fontWeight = FontWeight.Black,
            )
            Text(spec, color = Fg.Sub, fontSize = 13.sp)
        }
        val src = remember { MutableInteractionSource() }
        Row(
            Modifier
                .pressScale(src)
                .height(54.dp)
                .clip(RoundedCornerShape(27.dp))
                .background(Fg.Hot)
                .clickable(interactionSource = src, indication = null, onClick = onExtract)
                .padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.PhotoLibrary, null, tint = Color.White, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Text("提取", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RangeRow(info: VideoInfo, start: Int, end: Int, onStart: () -> Unit, onEnd: () -> Unit, onReset: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RangeBtn(Icons.Rounded.SkipPrevious, "开始 ${clock1(info.timeOf(start))}", Modifier.weight(1f), onStart)
        RangeBtn(Icons.Rounded.SkipNext, "结束 ${clock1(info.timeOf(end))}", Modifier.weight(1f), onEnd)
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(Fg.Surface2).clickable(onClick = onReset),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.RestartAlt, "全片", tint = Fg.Sub, modifier = Modifier.size(24.dp)) }
    }
}

@Composable
private fun RangeBtn(icon: ImageVector, text: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Fg.Surface2)
            .border(1.dp, Fg.Line, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Fg.Text, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Fg.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}
