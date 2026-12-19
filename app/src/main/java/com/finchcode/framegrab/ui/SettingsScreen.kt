package com.finchcode.framegrab.ui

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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finchcode.framegrab.core.ImgFormat
import com.finchcode.framegrab.core.Prefs
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(onBack: () -> Unit, onLicenses: () -> Unit) {
    val appCtx = LocalContext.current
    val prefs = remember { Prefs(appCtx) }
    val appVer = remember { runCatching { appCtx.packageManager.getPackageInfo(appCtx.packageName, 0).versionName }.getOrNull() ?: "" }
    var format by remember { mutableStateOf(prefs.format) }
    var quality by remember { mutableIntStateOf(prefs.quality) }
    var scale by remember { mutableIntStateOf(prefs.scale) }
    var sub by remember { mutableStateOf(prefs.subfolder) }

    Column(Modifier.fillMaxSize().background(Fg.Bg)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "返回", tint = Fg.Text) }
            Text("设置", color = Fg.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).navigationBarsPadding(),
        ) {
            SectionTitle("照片格式")
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImgFormat.entries.forEach { f ->
                        Pill(f.label, format == f) { format = f; prefs.format = f }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("画质", color = Fg.Sub, fontSize = 14.sp, modifier = Modifier.padding(end = 12.dp))
                    Slider(
                        value = quality.toFloat(),
                        onValueChange = { quality = it.roundToInt() },
                        onValueChangeFinished = { prefs.quality = quality },
                        valueRange = 50f..100f,
                        enabled = format != ImgFormat.PNG,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Fg.Amber, activeTrackColor = Fg.Amber, inactiveTrackColor = Fg.Line),
                    )
                    Text(
                        if (format == ImgFormat.PNG) "无损" else "$quality",
                        color = Fg.Text, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }

            SectionTitle("输出尺寸")
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(100, 75, 50, 25).forEach { v ->
                        Pill(if (v == 100) "原始" else "$v%", scale == v) { scale = v; prefs.scale = v }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("“原始”保持视频的完整分辨率。", color = Fg.Sub, fontSize = 12.sp)
            }

            SectionTitle("保存位置")
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("按视频分文件夹", color = Fg.Text, fontSize = 15.sp)
                        Text(
                            "Pictures/${Prefs.FOLDER}" + if (sub) "/视频名" else "",
                            color = Fg.Sub, fontSize = 12.sp,
                        )
                    }
                    Switch(
                        checked = sub,
                        onCheckedChange = { sub = it; prefs.subfolder = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Fg.Amber, checkedThumbColor = Fg.Ink),
                    )
                }
            }

            SectionTitle("关于")
            Card {
                Text("帧取 $appVer", color = Fg.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "所有处理都在手机本地完成，应用没有联网权限。",
                    color = Fg.Sub, fontSize = 13.sp,
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onLicenses).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("开源许可与致谢", color = Fg.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, null, tint = Fg.Sub)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Fg.Surface).padding(16.dp),
    ) { content() }
}
