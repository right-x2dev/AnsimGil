package com.idmlab.ansimgil.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 디자인 토큰. 색을 바꿀 때는 여기만 수정한다. */
object AnsimColors {
    val Background = Color(0xFFF6F7F5)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceAlt = Color(0xFFE9EEEC)
    val Primary = Color(0xFF00616A)
    val OnPrimary = Color(0xFFFFFFFF)
    val PrimaryContainer = Color(0xFFCDE8EA)
    val OnPrimaryContainer = Color(0xFF00363B)
    val Text = Color(0xFF1B1F1F)
    val TextSub = Color(0xFF4A5452)
    val Outline = Color(0xFF7A8583)
    val Caution = Color(0xFF9A4A00)
    val CautionContainer = Color(0xFFFFE3C9)
    val Error = Color(0xFFB3261E)
    val Road = Color(0xFFB9C2C0)
    val RouteBase = Color(0xFF6B4FA0)
    val RouteDetour = Color(0xFF00616A)
    val Car = Color(0xFF1B1F1F)
}

object AnsimDimens {
    val ButtonHeight = 64.dp
    val MinTouch = 56.dp
    val ScreenPadding = 20.dp
    val Gap = 12.dp
}

private val scheme = lightColorScheme(
    primary = AnsimColors.Primary,
    onPrimary = AnsimColors.OnPrimary,
    primaryContainer = AnsimColors.PrimaryContainer,
    onPrimaryContainer = AnsimColors.OnPrimaryContainer,
    secondary = AnsimColors.Primary,
    onSecondary = AnsimColors.OnPrimary,
    background = AnsimColors.Background,
    onBackground = AnsimColors.Text,
    surface = AnsimColors.Surface,
    onSurface = AnsimColors.Text,
    surfaceVariant = AnsimColors.SurfaceAlt,
    onSurfaceVariant = AnsimColors.TextSub,
    outline = AnsimColors.Outline,
    error = AnsimColors.Error,
)

/** 본문 20sp 전후, 핵심 안내 32~48sp. sp 단위라 시스템 글자 크기 확대를 따른다. */
private val typography = Typography(
    displayLarge = TextStyle(fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold),
    displayMedium = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp),
    bodyMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp),
    bodySmall = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun AnsimGilTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
