package com.finchcode.framegrab.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Fg {
    val Bg = Color(0xFF0D0A17)
    val Surface = Color(0xFF171225)
    val Surface2 = Color(0xFF221B33)
    val Line = Color(0xFF30274A)
    val Text = Color(0xFFF4F0FF)
    val Sub = Color(0xFFA59CBF)
    val Ink = Color(0xFF140B2B)

    val Amber = Color(0xFFB69CFF)
    val Coral = Color(0xFFFF7EB6)
    val Violet = Color(0xFF8C7CFF)
    val Sky = Color(0xFF5AB8FF)
    val Teal = Color(0xFF3DD9C1)
    val Lime = Color(0xFFB6E35A)

    val Hot = Brush.linearGradient(listOf(Amber, Coral))
}

@Composable
fun FrameGrabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Fg.Amber,
            onPrimary = Fg.Ink,
            secondary = Fg.Coral,
            onSecondary = Fg.Ink,
            background = Fg.Bg,
            onBackground = Fg.Text,
            surface = Fg.Surface,
            onSurface = Fg.Text,
            surfaceVariant = Fg.Surface2,
            onSurfaceVariant = Fg.Sub,
            outline = Fg.Line,
            surfaceContainer = Fg.Surface,
            surfaceContainerHigh = Fg.Surface2,
            surfaceContainerHighest = Fg.Surface2,
            inverseSurface = Fg.Text,
            inverseOnSurface = Fg.Bg,
        ),
        content = content,
    )
}

@Composable
fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.95f else 1f, label = "press")
    return this.scale(s)
}

@Composable
fun HotButton(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(src)
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Fg.Hot)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Fg.Ink, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Fg.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GhostButton(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(src)
            .height(50.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)), RoundedCornerShape(16.dp))
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Fg.Text, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = Fg.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Int = 44) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.32f).dp))
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size((size * 0.5f).dp))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(top = 26.dp, bottom = 12.dp, start = 4.dp),
        color = Fg.Sub,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
    )
}

@Composable
fun Pill(text: String, selected: Boolean, color: Color = Fg.Amber, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) color.copy(alpha = 0.16f) else Fg.Surface2)
            .border(1.dp, if (selected) color.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) color else Fg.Sub, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = if (selected) color else Fg.Text,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
fun GradChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(46.dp)
            .widthIn(min = 56.dp)
            .clip(RoundedCornerShape(23.dp))
            .then(if (selected) Modifier.background(Fg.Hot) else Modifier.background(Fg.Surface2))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Color.White else Fg.Text,
            fontSize = 17.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}
