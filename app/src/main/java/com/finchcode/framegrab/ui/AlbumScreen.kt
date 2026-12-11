package com.finchcode.framegrab.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.finchcode.framegrab.core.Mode
import com.finchcode.framegrab.core.Session
import com.finchcode.framegrab.core.Sessions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun shareImages(ctx: Context, uris: List<Uri>) {
    if (uris.isEmpty()) return
    val list = uris.take(300)
    val i = if (list.size == 1) Intent(Intent.ACTION_SEND).apply {
        type = "image/*"
        putExtra(Intent.EXTRA_STREAM, list[0])
    } else Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(list))
    }
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(i, "分享"))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumScreen(id: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by produceState<Session?>(null, id) {
        value = withContext(Dispatchers.IO) { Sessions.load(ctx, id) }
    }
    var viewer by remember { mutableStateOf<Int?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val s = session
    val uris = s?.items?.map { Uri.parse(it) }.orEmpty()

    Column(Modifier.fillMaxSize().background(Fg.Bg)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "返回", tint = Fg.Text) }
            Column(Modifier.weight(1f)) {
                Text(
                    s?.video ?: "", color = Fg.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (s != null) Text(
                    "${s.items.size} 张 · ${Mode.of(s.mode).short} · ${Formatter.formatShortFileSize(ctx, s.bytes)}",
                    color = Fg.Sub, fontSize = 12.sp,
                )
            }
            IconButton(onClick = { shareImages(ctx, uris) }) { Icon(Icons.Rounded.Share, "全部分享", tint = Fg.Text) }
            IconButton(onClick = { confirm = true }) { Icon(Icons.Rounded.Delete, "删除", tint = Fg.Coral) }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp, top = 4.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(uris) { i, u ->
                AsyncImage(
                    model = u, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Fg.Surface2)
                        .clickable { viewer = i },
                )
            }
        }
    }

    viewer?.let { start ->
        BackHandler { viewer = null }
        val pager = rememberPagerState(initialPage = start) { uris.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                AsyncImage(
                    model = uris[page], contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                )
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { viewer = null }) { Icon(Icons.Rounded.Close, "关闭", tint = Color.White) }
                Text(
                    "${pager.currentPage + 1} / ${uris.size}", color = Color.White, fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { uris.getOrNull(pager.currentPage)?.let { shareImages(ctx, listOf(it)) } }) {
                    Icon(Icons.Rounded.Share, "分享", tint = Color.White)
                }
            }
        }
    }

    if (confirm && s != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = Fg.Surface2,
            title = { Text("删除这组照片？", color = Fg.Text) },
            text = { Text("${s.items.size} 张照片会从相册中删除。", color = Fg.Sub) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            uris.forEach { runCatching { ctx.contentResolver.delete(it, null, null) } }
                            Sessions.delete(ctx, s.id)
                        }
                        onBack()
                    }
                }) { Text("删除", color = Fg.Coral) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消", color = Fg.Text) } },
        )
    }
}
