package com.finchcode.framegrab.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.finchcode.framegrab.core.MotionPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HEAD = 192 * 1024

private data class Row2(val uri: Uri, val special: Boolean)

private fun queryImages(ctx: Context): List<Row2> {
    val out = ArrayList<Row2>()
    fun run(withSpecial: Boolean): Boolean = try {
        val proj = if (withSpecial) arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.MIME_TYPE, "_special_format")
        else arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.MIME_TYPE)
        out.clear()
        ctx.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, proj, null, null,
            MediaStore.Images.Media.DATE_ADDED + " DESC",
        )?.use { c ->
            while (c.moveToNext() && out.size < 4000) {
                val mime = c.getString(1) ?: ""
                if (!(mime.contains("jpeg") || mime.contains("heic") || mime.contains("heif"))) continue
                val sp = withSpecial && !c.isNull(2) && c.getInt(2) == 3
                out += Row2(android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0)), sp)
            }
        }
        true
    } catch (_: Exception) {
        false
    }
    if (Build.VERSION.SDK_INT >= 33) {
        if (!run(true)) run(false)
    } else run(false)
    return out
}

private fun isMotion(ctx: Context, uri: Uri): Boolean = try {
    ctx.contentResolver.openInputStream(uri)?.use { ins ->
        val buf = ByteArray(HEAD)
        var n = 0
        while (n < HEAD) {
            val r = ins.read(buf, n, HEAD - n)
            if (r <= 0) break
            n += r
        }
        val t = String(buf, 0, n, Charsets.ISO_8859_1)
        t.contains("MotionPhoto=\"1\"") || t.contains("MicroVideo=\"1\"") ||
            t.contains("Semantic=\"MotionPhoto\"") || t.contains("MotionPhoto>1<")
    } ?: false
} catch (_: Exception) {
    false
}

@Composable
fun MotionPickerScreen(onBack: () -> Unit, onPicked: (Uri, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
    else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    val found = remember { mutableStateListOf<Uri>() }
    var scanned by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(granted) {
        if (!granted) return@LaunchedEffect
        scanning = true
        val rows = withContext(Dispatchers.IO) { queryImages(ctx) }
        total = rows.size
        for (batch in rows.chunked(24)) {
            val hits = withContext(Dispatchers.IO) { batch.filter { it.special || isMotion(ctx, it.uri) } }
            found.addAll(hits.map { it.uri })
            scanned += batch.size
        }
        scanning = false
    }

    fun pick(u: Uri) {
        if (busy) return
        busy = true
        scope.launch {
            val f = withContext(Dispatchers.IO) { runCatching { MotionPhoto.extract(ctx, u) }.getOrNull() }
            busy = false
            if (f == null) Toast.makeText(ctx, "这张照片里没有动态视频", Toast.LENGTH_SHORT).show()
            else onPicked(Uri.fromFile(f), "动态照片_${f.nameWithoutExtension.substringAfter('_')}.mp4")
        }
    }

    Box(Modifier.fillMaxSize().background(Fg.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "返回", tint = Fg.Text) }
                Column(Modifier.weight(1f)) {
                    Text("选择动态照片", color = Fg.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    if (granted) Text(
                        if (scanning) "正在查找… $scanned / $total · 已找到 ${found.size} 张"
                        else "共找到 ${found.size} 张动态照片",
                        color = Fg.Sub, fontSize = 12.sp,
                    )
                }
            }
            if (!granted) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.MotionPhotosOn, null, tint = Fg.Amber, modifier = Modifier.height(48.dp))
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "需要读取照片的权限，才能只列出动态照片。照片不会离开你的手机。",
                        color = Fg.Sub, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 21.sp,
                    )
                    Spacer(Modifier.height(20.dp))
                    HotButton("授予权限", Icons.Rounded.MotionPhotosOn, { ask.launch(perm) })
                }
            } else {
                if (scanning) LinearProgressIndicator(
                    progress = { if (total > 0) scanned / total.toFloat() else 0f },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = Fg.Amber, trackColor = Fg.Line,
                )
                if (!scanning && found.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "没有找到动态照片。仅支持带内嵌视频的 JPEG/HEIC 动态照片。",
                            color = Fg.Sub, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 21.sp,
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(
                        start = 12.dp, end = 12.dp, top = 8.dp,
                        bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(found, key = { it.toString() }) { u ->
                        AsyncImage(
                            model = u, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Fg.Surface2)
                                .clickable { pick(u) },
                        )
                    }
                }
            }
        }
        if (busy) Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(enabled = false) {},
            contentAlignment = Alignment.Center,
        ) { CircularProgressIndicator(color = Fg.Amber) }
    }
}
