package com.idmlab.ansimgil.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 디자인 토큰. 색을 바꿀 때는 여기만 수정한다.
 * 2026-11-29 '따뜻하고 친근하게' 시안 반영: 크림색 바탕, 부드러운 짙은 초록, 살구색 강조.
 * 글자 대비: Text 14:1, TextSub 6.9:1, Caution 7:1 이상(바탕 기준).
 */
object AnsimColors {
    val Background = Color(0xFFFBF6EE)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceAlt = Color(0xFFEFE6D8)
    val Primary = Color(0xFF1F5F5B)
    val OnPrimary = Color(0xFFFFFFFF)
    val PrimaryContainer = Color(0xFFDCEBE7)
    val OnPrimaryContainer = Color(0xFF174744)
    val Text = Color(0xFF2B2420)
    val TextSub = Color(0xFF5E534A)
    val Outline = Color(0xFF8A7B6B)
    val Caution = Color(0xFF9A3A0B)
    val CautionContainer = Color(0xFFFDE7D3)
    val CautionBorder = Color(0xFFC2410C)
    val Error = Color(0xFFB3261E)
    val Road = Color(0xFFD5DDD2)
    val RouteBase = Color(0xFF8A7B6B)
    val RouteDetour = Color(0xFF1F5F5B)
    val Car = Color(0xFF2B2420)
    val MapBackground = Color(0xFFEEF3EC)
    val CardBorder = Color(0xFFEADFCF)
    val ButtonBorder = Color(0xFFCFC2B0)
    val Warm = Color(0xFFFFF1E2)
    val TagBackground = Color(0xFFEFE6D8)
}

object AnsimDimens {
    val ButtonHeight = 64.dp
    val MinTouch = 56.dp
    val ScreenPadding = 20.dp
    val Gap = 12.dp
    val ButtonRadius = 18.dp
    val SecondaryRadius = 16.dp
    val CardRadius = 22.dp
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
    secondaryContainer = AnsimColors.PrimaryContainer,
    onSecondaryContainer = AnsimColors.OnPrimaryContainer,
    outline = AnsimColors.Outline,
    outlineVariant = AnsimColors.CardBorder,
    error = AnsimColors.Error,
    surfaceContainer = AnsimColors.Surface,
    surfaceContainerHigh = AnsimColors.Surface,
    surfaceContainerHighest = AnsimColors.Surface,
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** 본문 20sp 전후, 핵심 안내 32~48sp. sp 단위라 시스템 글자 크기 확대를 따른다. */
private val typography = Typography(
    displayLarge = TextStyle(fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.ExtraBold),
    displayMedium = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold),
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold),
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
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
}
