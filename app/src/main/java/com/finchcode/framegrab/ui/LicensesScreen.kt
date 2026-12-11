package com.finchcode.framegrab.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Credit(val name: String, val license: String, val desc: String, val url: String)

private val CREDITS = listOf(
    Credit("Kotlin · Jetpack Compose · AndroidX", "Apache-2.0", "语言与界面框架、Material 3、Material Icons", "github.com/androidx/androidx"),
    Credit("AndroidX Media3 · ExoPlayer", "Apache-2.0", "视频播放与逐帧定位", "github.com/androidx/media"),
    Credit("Coil", "Apache-2.0", "相册与缩略图的图片加载", "github.com/coil-kt/coil"),
    Credit("Google ML Kit · 人脸检测", "ML Kit 条款", "智能模式里“睁眼和微笑优先”的离线人脸检测，模型随应用打包，不联网", "developers.google.com/ml-kit"),
    Credit("Android 平台组件", "Apache-2.0", "MediaMetadataRetriever、MediaCodec、MediaStore 等系统 API", "source.android.com"),
)

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    fun open(u: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://$u"))) }
    }
    Column(Modifier.fillMaxSize().background(Fg.Bg)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "返回", tint = Fg.Text) }
            Text("开源许可与致谢", color = Fg.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).navigationBarsPadding(),
        ) {
            SectionTitle("本应用")
            Box2 {
                Text(
                    "帧取 FrameGrab 的源码托管在 github.com/finchcode-sudo/FrameGrab。" +
                        "应用完全在本机处理视频，不收集也不上传任何数据。",
                    color = Fg.Text.copy(alpha = 0.85f), fontSize = 14.sp, lineHeight = 22.sp,
                )
                Spacer(Modifier.height(10.dp))
                Link("github.com/finchcode-sudo/FrameGrab") { open("github.com/finchcode-sudo/FrameGrab") }
            }

            SectionTitle("致谢组件")
            Box2 {
                Text(
                    "帧取站在以下开源项目的肩膀上，特此致谢；点击链接可跳转上游。",
                    color = Fg.Sub, fontSize = 14.sp, lineHeight = 21.sp,
                )
                Spacer(Modifier.height(8.dp))
                CREDITS.forEachIndexed { i, c ->
                    if (i > 0) HorizontalDivider(color = Fg.Line, modifier = Modifier.padding(vertical = 12.dp))
                    else Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(c.name, color = Fg.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                        Text(
                            c.license, color = Fg.Teal, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Fg.Teal.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(c.desc, color = Fg.Sub, fontSize = 13.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(2.dp))
                    Link(c.url) { open(c.url) }
                }
            }

            SectionTitle("说明")
            Box2 {
                Text(
                    "界面布局与功能思路参考了同类应用 Video to Pictures，本应用与其开发者无关，代码为独立编写。" +
                        "上述组件的版权归各自作者所有，使用时遵循其各自的许可证。",
                    color = Fg.Sub, fontSize = 13.sp, lineHeight = 20.sp,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Link(text: String, onClick: () -> Unit) {
    Text(
        text, color = Fg.Violet, fontSize = 13.sp, textDecoration = TextDecoration.Underline,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 2.dp),
    )
}

@Composable
private fun Box2(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Fg.Surface).padding(16.dp),
    ) { content() }
}
