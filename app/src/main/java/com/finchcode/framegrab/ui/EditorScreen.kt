package com.finchcode.framegrab.ui

import android.graphics.Color as AColor
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.finchcode.framegrab.core.FrameSource
import com.finchcode.framegrab.core.Mode
import com.finchcode.framegrab.core.Params
import com.finchcode.framegrab.core.Planner
import com.finchcode.framegrab.core.Session
import com.finchcode.framegrab.core.Smart
import com.finchcode.framegrab.core.VideoInfo
import com.finchcode.framegrab.core.clock
import com.finchcode.framegrab.core.duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.floor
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
    val frame = ((posMs * info.fps) / 1000.0).roundToInt().coerceIn(0, last)
    fun seekFrame(i: Int) {
        val t = floor(i.coerceIn(0, last) * 1000.0 / info.fps).toLong()
        player.seekTo(t)
        posMs = t
    }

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
        Mode.SMART -> params.smart
        else -> Planner.plan(mode, params, info, rangeStart, rangeEnd, frame).size
    }

    fun shoot() {
        if (task != null) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        cancel.set(false)
        if (mode == Mode.MANUAL) {
            val idx = frame
            scope.launch {
                launch { flash.snapTo(0.85f); flash.animateTo(0f, tween(380)) }
                val base = manualSession ?: Session.new(info.name, Mode.MANUAL)
                val s = withContext(Dispatchers.IO) { Exporter.run(ctx, src, info, listOf(idx), base, cancel) {} }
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
        scope.launch {
            val frames = if (m == Mode.SMART) {
                task = TaskState("正在分析画面…", 0, 100, true)
                withContext(Dispatchers.IO) {
                    Smart.pick(src, a..b, p.smart, { task = TaskState("正在分析画面…", (it * 100).toInt(), 100, true) }, { cancel.get() })
                }
            } else Planner.plan(m, p, info, a, b, cur)
            if (cancel.get() || frames.isEmpty()) {
                task = null
                return@launch
            }
            task = TaskState("正在导出照片", 0, frames.size)
            val s = withContext(Dispatchers.IO) {
                Exporter.run(ctx, src, info, frames, Session.new(info.name, m), cancel) {
                    task = TaskState("正在导出照片", it, frames.size)
                }
            }
            task = null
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
                AndroidView(
                    factory = {
                        PlayerView(it).apply {
                            useController = false
                            setShutterBackgroundColor(AColor.BLACK)
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            this.player = player
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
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
                Timeline(
                    thumbs = thumbs,
                    fraction = if (last > 0) frame / last.toFloat() else 0f,
                    start = if (last > 0) rangeStart / last.toFloat() else 0f,
                    end = if (last > 0) rangeEnd / last.toFloat() else 1f,
                    showRange = mode.usesRange,
                    onSeek = { f -> player.pause(); seekFrame((f * last).roundToInt()) },
                )
                Spacer(Modifier.height(12.dp))

                // transport
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val sec = max(1, info.fps.roundToInt())
                    StepButton(Icons.Rounded.KeyboardDoubleArrowLeft, "1s") { player.pause(); seekFrame(frame - sec) }
                    StepButton(Icons.Rounded.ChevronLeft, "1f") { player.pause(); seekFrame(frame - 1) }
                    val src2 = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .pressScale(src2)
                            .size(58.dp)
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
                            tint = Color.White, modifier = Modifier.size(32.dp),
                        )
                    }
                    StepButton(Icons.Rounded.ChevronRight, "1f") { player.pause(); seekFrame(frame + 1) }
                    StepButton(Icons.Rounded.KeyboardDoubleArrowRight, "1s") { player.pause(); seekFrame(frame + sec) }
                }
                Spacer(Modifier.height(14.dp))

                // modes
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Mode.entries.forEach { m ->
                        Pill(m.short, mode == m, m.color, m.icon) { mode = m }
                    }
                }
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

                // shutter row
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
) {
    val seek by rememberUpdatedState(onSeek)
    Box(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Fg.Surface2)
            .pointerInput(Unit) {
                detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { seek((it.x / size.width).coerceIn(0f, 1f)) },
                ) { change, _ ->
                    change.consume()
                    seek((change.position.x / size.width).coerceIn(0f, 1f))
                }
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
                val bw = 3.dp.toPx()
                drawRect(Fg.Amber, Offset(w * start, 0f), Size(bw, h))
                drawRect(Fg.Amber, Offset(w * end - bw, 0f), Size(bw, h))
                drawRect(Fg.Amber, Offset(w * start, 0f), Size(w * (end - start), 2.dp.toPx()))
                drawRect(Fg.Amber, Offset(w * start, h - 2.dp.toPx()), Size(w * (end - start), 2.dp.toPx()))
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
                .size(46.dp)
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

@Composable
private fun Options(mode: Mode, p: Params, info: VideoInfo, onChange: (Params) -> Unit) {
    when (mode) {
        Mode.MANUAL -> Hint("暂停在想要的画面按快门，播放中也可以按。照片保持视频原始分辨率。")
        Mode.SMART -> {
            Hint("在区间内分析清晰度与相似度，自动挑出最清晰、最不重复的画面。")
            ValueSlider("挑选数量", "${p.smart} 张", p.smart.toFloat(), 3f..60f, 0, mode.color) {
                onChange(p.copy(smart = it.roundToInt()))
            }
        }
        Mode.INTERVAL -> {
            val sec = p.intervalSec
            val label = if (sec < 1f) "0.5 秒一张" else "${sec.roundToInt()} 秒一张"
            ValueSlider("间隔", label, p.intervalIdx.toFloat(), 0f..Params.INTERVALS.lastIndex.toFloat(), Params.INTERVALS.size - 2, mode.color) {
                onChange(p.copy(intervalIdx = it.roundToInt()))
            }
        }
        Mode.PER_SECOND -> {
            val maxN = max(2, info.fps.roundToInt())
            val n = p.perSecond.coerceIn(1, maxN)
            val label = if (n >= maxN) "每秒 $n 张（每一帧）" else "每秒 $n 张"
            ValueSlider("密度", label, n.toFloat(), 1f..maxN.toFloat(), maxN - 2, mode.color) {
                onChange(p.copy(perSecond = it.roundToInt()))
            }
        }
        Mode.COUNT -> ValueSlider("总数", "共 ${p.count} 张", p.count.toFloat(), 2f..300f, 0, mode.color) {
            onChange(p.copy(count = it.roundToInt()))
        }
        Mode.BURST -> {
            ValueSlider("之前", "${p.before} 帧", p.before.toFloat(), 0f..90f, 0, mode.color) {
                onChange(p.copy(before = it.roundToInt()))
            }
            ValueSlider("之后", "${p.after} 帧", p.after.toFloat(), 0f..90f, 0, mode.color) {
                onChange(p.copy(after = it.roundToInt()))
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Fg.Sub, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun ValueSlider(
    title: String,
    value: String,
    v: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    color: Color,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Fg.Sub, fontSize = 13.sp, modifier = Modifier.width(56.dp))
        Slider(
            value = v.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps.coerceAtLeast(0),
            modifier = Modifier.weight(1f).height(36.dp),
            colors = SliderDefaults.colors(
                thumbColor = color,
                activeTrackColor = color,
                inactiveTrackColor = Fg.Line,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
        Text(
            value, color = Fg.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End, modifier = Modifier.width(112.dp),
        )
    }
}

@Composable
private fun RangeRow(info: VideoInfo, start: Int, end: Int, onStart: () -> Unit, onEnd: () -> Unit, onReset: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${duration(info.timeOf(start))} – ${duration(info.timeOf(end))}",
            color = Fg.Amber, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
        )
        SmallChip("起点", onStart)
        Spacer(Modifier.width(6.dp))
        SmallChip("终点", onEnd)
        Spacer(Modifier.width(6.dp))
        SmallChip("全片", onReset)
    }
}

@Composable
private fun SmallChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Fg.Surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) { Text(text, color = Fg.Text, fontSize = 13.sp) }
}
