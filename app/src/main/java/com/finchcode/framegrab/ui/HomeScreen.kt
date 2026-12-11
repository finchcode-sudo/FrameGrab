package com.finchcode.framegrab.ui

import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.finchcode.framegrab.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.finchcode.framegrab.core.Mode
import com.finchcode.framegrab.core.MotionPhoto
import com.finchcode.framegrab.core.Session
import com.finchcode.framegrab.core.Sessions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    version: Int,
    onOpen: (Uri, Mode, String?) -> Unit,
    onAlbum: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingMode by remember { mutableStateOf(Mode.MANUAL) }
    var sessions by remember { mutableStateOf(emptyList<Session>()) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(version) { sessions = withContext(Dispatchers.IO) { Sessions.all(ctx) } }

    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) onOpen(u, pendingMode, null)
    }
    val browse = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) onOpen(u, pendingMode, null)
    }
    val pickMotion = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) scope.launch {
            busy = true
            val f = withContext(Dispatchers.IO) { runCatching { MotionPhoto.extract(ctx, u) }.getOrNull() }
            busy = false
            if (f == null) Toast.makeText(ctx, "这张照片里没有动态视频", Toast.LENGTH_SHORT).show()
            else onOpen(Uri.fromFile(f), pendingMode, "动态照片_${f.nameWithoutExtension.substringAfter('_')}.mp4")
        }
    }
    fun chooseVideo(m: Mode) {
        pendingMode = m
        pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    }

    val bars = WindowInsets.systemBars.asPaddingValues()
    Box(Modifier.fillMaxSize().background(Fg.Bg)) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF1B1235), Fg.Bg), endY = size.height * 0.6f))
            drawCircle(
                Brush.radialGradient(listOf(Fg.Violet.copy(alpha = 0.28f), Color.Transparent), Offset(size.width * 0.9f, size.height * 0.08f), size.width * 0.8f),
                size.width * 0.8f, Offset(size.width * 0.9f, size.height * 0.08f),
            )
            drawCircle(
                Brush.radialGradient(listOf(Fg.Coral.copy(alpha = 0.14f), Color.Transparent), Offset(0f, size.height * 0.55f), size.width * 0.7f),
                size.width * 0.7f, Offset(0f, size.height * 0.55f),
            )
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp, end = 18.dp,
                top = bars.calculateTopPadding() + 8.dp,
                bottom = bars.calculateBottomPadding() + 28.dp,
            ),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painterResource(R.drawable.logo), null,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("帧取", color = Fg.Text, fontSize = 24.sp, fontWeight = FontWeight.Black)
                        Text("FRAMEGRAB", color = Fg.Sub, fontSize = 10.sp, letterSpacing = 3.sp)
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Rounded.Settings, "设置", tint = Fg.Sub)
                    }
                }
                Spacer(Modifier.height(18.dp))
            }

            item {
                Hero(
                    onPick = { chooseVideo(Mode.MANUAL) },
                    onBrowse = { pendingMode = Mode.MANUAL; browse.launch(arrayOf("video/*")) },
                    onMotion = {
                        pendingMode = Mode.MANUAL
                        pickMotion.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                )
            }

            item { SectionTitle("六种取图方式") }
            items(Mode.entries.chunked(2)) { row ->
                Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { m -> ModeCard(m, Modifier.weight(1f)) { chooseVideo(m) } }
                }
            }

            item { SectionTitle("你的照片") }
            if (sessions.isEmpty()) {
                item {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                            .border(1.dp, Fg.Line, RoundedCornerShape(20.dp)).padding(26.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("导出的照片会出现在这里", color = Fg.Sub, fontSize = 14.sp) }
                }
            } else {
                items(sessions, key = { it.id }) { s ->
                    SessionRow(s) { onAlbum(s.id) }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }

        if (busy) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(color = Fg.Amber) }
        }
    }
}

@Composable
private fun Hero(onPick: () -> Unit, onBrowse: () -> Unit, onMotion: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF3A2670), Color(0xFF26194A), Color(0xFF171028))))
            .border(1.dp, Color.White.copy(alpha = 0.06f), shape),
    ) {
        // glow + film perforations
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                Brush.radialGradient(
                    listOf(Fg.Coral.copy(alpha = 0.40f), Color.Transparent),
                    center = Offset(size.width * 0.95f, 0f), radius = size.width * 0.7f,
                ),
                radius = size.width * 0.7f, center = Offset(size.width * 0.95f, 0f),
            )
            val hole = Size(14.dp.toPx(), 8.dp.toPx())
            val gap = 24.dp.toPx()
            var x = 18.dp.toPx()
            while (x < size.width - hole.width) {
                for (y in listOf(10.dp.toPx(), size.height - 18.dp.toPx())) {
                    drawRoundRect(
                        Color.White.copy(alpha = 0.07f), Offset(x, y), hole,
                        CornerRadius(2.dp.toPx()),
                    )
                }
                x += gap
            }
        }
        Column(Modifier.padding(horizontal = 22.dp, vertical = 34.dp)) {
            Text("把视频拆成照片", color = Fg.Text, fontSize = 30.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(8.dp))
            Text(
                "逐帧挑出完美一刻，或几秒内导出上百张原画质照片。全部在本机完成，不联网。",
                color = Fg.Text.copy(alpha = 0.7f), fontSize = 14.sp, lineHeight = 21.sp,
            )
            Spacer(Modifier.height(22.dp))
            HotButton("选择视频", Icons.Rounded.VideoLibrary, onPick, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("浏览文件", Icons.Rounded.FolderOpen, onBrowse, Modifier.weight(1f))
                GhostButton("动态照片", Icons.Rounded.MotionPhotosOn, onMotion, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ModeCard(m: Mode, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .clip(shape)
            .background(Fg.Surface)
            .border(1.dp, Fg.Line, shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        IconBadge(m.icon, m.color)
        Spacer(Modifier.height(14.dp))
        Text(m.title, color = Fg.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(m.desc, color = Fg.Sub, fontSize = 13.sp, lineHeight = 18.sp, minLines = 2)
    }
}

@Composable
private fun SessionRow(s: Session, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Fg.Surface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = s.items.firstOrNull()?.let { Uri.parse(it) },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Fg.Surface2),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                s.video, color = Fg.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text("${s.items.size} 张照片 · ${Mode.of(s.mode).short}", color = Fg.Sub, fontSize = 13.sp)
            Text(
                "${DateUtils.getRelativeTimeSpanString(s.created)} · ${Formatter.formatShortFileSize(ctx, s.bytes)}",
                color = Fg.Sub, fontSize = 12.sp,
            )
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Fg.Sub)
    }
}
