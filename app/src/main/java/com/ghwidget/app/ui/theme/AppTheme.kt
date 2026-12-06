package com.ghwidget.app.ui.theme

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.widget.Palette

/**
 * 색은 GitHub 화면(Primer)과 같은 값을 쓴다. 위젯 팔레트(widget/Palette)도 같은 바탕·글자색이라
 * 앱과 위젯이 한 제품처럼 보인다.
 *
 * - background: 화면 바탕 (라이트 흰색, 다크 #0D1117)
 * - surface: 한 단계 들어간 면 (미리보기 바탕, 선택 컨트롤 바탕)
 * - accent: GitHub 잔디 초록. 주요 버튼·스위치·슬라이더에만 쓴다
 */
@Immutable
data class AppColors(
    val background: Color,
    val foreground: Color,
    val surface: Color,
    val border: Color,
    val mutedForeground: Color,
    val accent: Color,
    val onAccent: Color,
    val destructive: Color,
    val destructiveMuted: Color,
    val isDark: Boolean,
)

private fun light(accent: Color) = AppColors(
    background = Color(0xFFFFFFFF),
    foreground = Color(0xFF1F2328),
    surface = Color(0xFFF6F8FA),
    border = Color(0xFFD1D9E0),
    mutedForeground = Color(0xFF59636E),
    accent = accent,
    onAccent = Color.White,
    destructive = Color(0xFFD1242F),
    destructiveMuted = Color(0xFFFFEBE9),
    isDark = false,
)

private fun dark(accent: Color) = AppColors(
    background = Color(0xFF0D1117),
    foreground = Color(0xFFE6EDF3),
    surface = Color(0xFF151B23),
    border = Color(0xFF3D444D),
    mutedForeground = Color(0xFF9198A1),
    accent = accent,
    onAccent = Color(0xFF0D1117),
    destructive = Color(0xFFF85149),
    destructiveMuted = Color(0xFF25171C),
    isDark = true,
)

val LocalAppColors = staticCompositionLocalOf { light(Color(0xFF216E39)) }

object AppTheme {
    val colors: AppColors @Composable get() = LocalAppColors.current
}

object Radius {
    val card = RoundedCornerShape(12.dp)
    val control = RoundedCornerShape(8.dp)
    val pill = RoundedCornerShape(percent = 50)
}

/** 숫자는 자릿수 폭을 맞춰 바뀌어도 흔들리지 않게 */
const val TABULAR = "tnum"

/** 한국어도 어절 단위로 줄을 바꿔 "권
한" 처럼 낱말이 갈라지지 않게 (Android 13+) */
private val paragraph = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase)

private val typography = Typography().let { t ->
    t.copy(
        headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp, lineBreak = paragraph),
        headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
        titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
        titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
        bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, lineBreak = paragraph),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, lineBreak = paragraph),
        bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, lineBreak = paragraph),
        labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
        labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
    )
}

/**
 * 강조색: GitHub 잔디 초록. 라이트는 가장 진한 단계(흰 글자), 다크는 3단계(짙은 글자). 둘 다 글자와 대비 4.5:1 이상.
 * 색을 고르는 건 배경화면에 맞춰야 하는 위젯뿐이고, 앱 화면은 GitHub 색 그대로 둔다
 */
private fun accentOf(dark: Boolean): Color =
    Color(Palette.of(PaletteId.GREEN, dark).levels[if (dark) 3 else 4])

/** 상태 표시줄·내비게이션 바는 투명하게, 아이콘 색은 화면 밝기에 맞춘다 */
fun ComponentActivity.matchSystemBars(dark: Boolean) {
    val transparent = android.graphics.Color.TRANSPARENT
    val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
}

/** 앱 화면은 휴대폰의 라이트/다크 설정을 따른다 */
@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val c = remember(darkTheme) {
        val accent = accentOf(darkTheme)
        if (darkTheme) dark(accent) else light(accent)
    }
    // Material 컴포넌트(대화상자, 진행 표시 등)도 같은 색을 쓰도록 맞춘다. 동적 색상(Material You)은 쓰지 않음
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.onAccent,
            secondary = c.mutedForeground, onSecondary = c.foreground,
            background = c.background, onBackground = c.foreground,
            surface = c.background, onSurface = c.foreground,
            surfaceVariant = c.surface, onSurfaceVariant = c.mutedForeground,
            surfaceContainerHigh = c.surface, surfaceContainerHighest = c.border,
            outline = c.border, outlineVariant = c.border,
            error = c.destructive,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.onAccent,
            secondary = c.mutedForeground, onSecondary = c.foreground,
            background = c.background, onBackground = c.foreground,
            surface = c.background, onSurface = c.foreground,
            surfaceVariant = c.surface, onSurfaceVariant = c.mutedForeground,
            surfaceContainerHigh = c.background, surfaceContainerHighest = c.border,
            outline = c.border, outlineVariant = c.border,
            error = c.destructive,
        )
    }
    CompositionLocalProvider(LocalAppColors provides c) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = Shapes(small = Radius.control, medium = Radius.control, large = Radius.card),
            content = content,
        )
    }
}
