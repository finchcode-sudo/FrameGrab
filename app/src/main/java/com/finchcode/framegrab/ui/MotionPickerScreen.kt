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
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Row2(val id: Long, val uri: Uri, val mod: Long, val special: Boolean)

/** Only jpeg/heic, skips tiny files and screenshots (they can never hold a video). */
private fun queryImages(ctx: Context): List<Row2> {
    val coll = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val out = ArrayList<Row2>()
    fun run(withSpecial: Boolean): Boolean = try {
        out.clear()
        val proj = mutableListOf(
            MediaStore.Images.Media._ID, MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.DATE_MODIFIED, MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.RELATIVE_PATH,
        )
        if (withSpecial) proj += "_special_format"
        ctx.contentResolver.query(coll, proj.toTypedArray(), null, null, MediaStore.Images.Media.DATE_ADDED + " DESC")?.use { c ->
            while (c.moveToNext() && out.size < 6000) {
                val mime = c.getString(1) ?: ""
                if (!(mime.contains("jpeg") || mime.contains("heic") || mime.contains("heif"))) continue
                if (c.getLong(3) < 200 * 1024) continue
                val name = c.getString(4) ?: ""
                val path = c.getString(5) ?: ""
                if (name.startsWith("Screenshot", true) || path.contains("Screenshot", true) || path.contains("Screenrecord", true)) continue
                val sp = withSpecial && !c.isNull(6) && c.getInt(6) == 3
                val id = c.getLong(0)
                out += Row2(id, android.content.ContentUris.withAppendedId(coll, id), c.getLong(2), sp)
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

/** Persistent scan results so the next visit is instant. */
private class Index(ctx: Context) {
    private val file = File(ctx.filesDir, "motion_index.txt")
    private val map = HashMap<Long, Pair<Long, Boolean>>()
    private var w: java.io.BufferedWriter? = null

    init {
        runCatching {
            file.forEachLine { l ->
                val p = l.split(',')
                if (p.size == 3) map[p[0].toLong()] = p[1].toLong() to (p[2] == "1")
            }
        }
    }

    fun get(r: Row2): Boolean? = map[r.id]?.takeIf { it.first == r.mod }?.second

    @Synchronized
    fun put(r: Row2, v: Boolean) {
        map[r.id] = r.mod to v
        val bw = w ?: java.io.BufferedWriter(java.io.FileWriter(file, true)).also { w = it }
        bw.write("${r.id},${r.mod},${if (v) 1 else 0}\n")
    }

    @Synchronized
    fun flush() { runCatching { w?.flush() } }

    @Synchronized
    fun close() { runCatching { w?.close() }; w = null }
}

private fun readAt(ch: FileChannel, pos: Long, len: Int): ByteArray {
    if (len <= 0) return ByteArray(0)
    val bb = ByteBuffer.allocate(len)
    var p = pos
    while (bb.hasRemaining()) {
        val r = ch.read(bb, p)
        if (r <= 0) break
        p += r
    }
    return bb.array().copyOf(bb.position())
}

/** Walks JPEG segment headers and returns the XMP packet, reading only a few KB. */
private fun jpegXmp(ch: FileChannel): String? {
    var pos = 2L
    repeat(64) {
        val h = readAt(ch, pos, 4)
        if (h.size < 4 || (h[0].toInt() and 0xFF) != 0xFF) return null
        val m = h[1].toInt() and 0xFF
        if (m == 0xDA || m == 0xD9) return null
        val len = ((h[2].toInt() and 0xFF) shl 8) or (h[3].toInt() and 0xFF)
        if (m == 0xE1) {
            val t = String(readAt(ch, pos + 4, len - 2), Charsets.ISO_8859_1)
            if (t.startsWith("http://ns.adobe.com/xap/1.0/")) return t
        }
        pos += 2 + len
    }
    return null
}

private fun xmpSaysMotion(t: String) =
    t.contains("MotionPhoto=\"1\"") || t.contains("MicroVideo=\"1\"") ||
        t.contains("Semantic=\"MotionPhoto\"") || t.contains("MotionPhoto>1<")

private fun videoLen(t: String): Long? =
    Regex("MicroVideoOffset=\"(\\d+)\"").find(t)?.groupValues?.get(1)?.toLongOrNull()
        ?: Regex("Semantic=\"MotionPhoto\"[^>]*?Length=\"(\\d+)\"").find(t)?.groupValues?.get(1)?.toLongOrNull()
        ?: Regex("Length=\"(\\d+)\"[^>]*?Semantic=\"MotionPhoto\"").find(t)?.groupValues?.get(1)?.toLongOrNull()

private fun isMotion(ctx: Context, uri: Uri): Boolean = try {
    ctx.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
        val ch = FileInputStream(pfd.fileDescriptor).channel
        val size = ch.size()
        val sig = readAt(ch, 0, 2)
        val isJpeg = sig.size == 2 && (sig[0].toInt() and 0xFF) == 0xFF && (sig[1].toInt() and 0xFF) == 0xD8
        val xmp = if (isJpeg) jpegXmp(ch) else String(readAt(ch, 0, 256 * 1024), Charsets.ISO_8859_1)
        if (xmp == null || !xmpSaysMotion(xmp)) false
        else {
            // the XMP flag can outlive a deleted video, so confirm an mp4 really sits at the end
            val len = videoLen(xmp)
            if (len == null || len <= 0 || len >= size) true
            else {
                val at = readAt(ch, size - len, 8)
                if (at.size == 8 && String(at, 4, 4, Charsets.ISO_8859_1) == "ftyp") true
                else {
                    val from = maxOf(0L, size - len - 4096)
                    String(readAt(ch, from, (size - from).toInt()), Charsets.ISO_8859_1).contains("ftyp")
                }
            }
        }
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
        val index = Index(ctx)
        try {
            val rows = withContext(Dispatchers.IO) { queryImages(ctx) }
            total = rows.size
            val todo = ArrayList<Row2>()
            for (r in rows) {
                val known = if (r.special) true else index.get(r)
                if (known == null) todo += r else {
                    if (known) found += r.uri
                    scanned++
                }
            }
            for (batch in todo.chunked(8)) {
                val res = coroutineScope {
                    batch.map { r -> async(Dispatchers.IO) { isMotion(ctx, r.uri) } }.awaitAll()
                }
                batch.forEachIndexed { i, r ->
                    index.put(r, res[i])
                    if (res[i]) found += r.uri
                }
                index.flush()
                scanned += batch.size
            }
        } finally {
            index.close()
            scanning = false
        }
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
