package com.ghwidget.app.ui

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.PluralsRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.ContributionDay
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.data.WidgetStyle
import com.ghwidget.app.data.ThemeMode
import com.ghwidget.app.R
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.Radius
import com.ghwidget.app.widget.GraphRenderer
import com.ghwidget.app.widget.Palette
import java.time.LocalDate
import kotlin.random.Random

/** 2x2 잔디 칸 로고 (실행 화면 로고와 같은 배치) */
@Composable
fun LogoMark(size: Dp = 40.dp) {
    val levels = Palette.of(PaletteId.GREEN, dark = AppTheme.colors.isDark).levels
    Canvas(Modifier.size(size)) {
        val cell = this.size.width * 0.44f
        val gap = this.size.width - cell * 2
        listOf(levels[4], levels[2], levels[1], levels[3]).forEachIndexed { i, col ->
            drawRoundRect(
                color = Color(col),
                topLeft = Offset((i % 2) * (cell + gap), (i / 2) * (cell + gap)),
                size = Size(cell, cell),
                cornerRadius = CornerRadius(cell * 0.22f),
            )
        }
    }
}

/** GitHub 프로필 이미지. 아직 없으면 계정 이름 첫 글자 */
@Composable
fun Avatar(login: String?, image: ImageBitmap? = null, size: Dp = 40.dp) {
    val c = AppTheme.colors
    Box(
        Modifier.size(size).clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(image, contentDescription = stringResource(R.string.profile_image), contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().clip(CircleShape))
            return@Box
        }
        Text(
            login?.firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.titleMedium.copy(fontSize = (size.value * 0.4f).sp),
            color = c.foreground,
        )
    }
}

/**
 * 위젯 미리보기의 바탕: 홈 화면의 배경화면 자리를 대신하는 중간 톤의 회색 그러데이션 (앱 테마에 맞춰).
 * 위젯 바탕(다크 #0D1117, 라이트 #FFFFFF)이 앱 화면 색과 같아 그 위에 바로 그리면 위젯 테두리가 사라지고,
 * 다크 모드의 빈 칸(#161B22)도 앱의 면 색(#151B23)에 묻히며, 배경 불투명도를 낮춰도 무엇이 비치는지 알 수 없다.
 * 실제 배경화면 색을 가져오면 배경화면에 따라 앱과 너무 어울리지 않아, 라이트·다크 위젯 어느 쪽과도
 * 구별되는 차분한 회색을 쓴다. 위에서 왼쪽이 조금 밝아 평평한 카드 면이 아니라 뒤에 깔린 바탕으로 보이게
 */
@Composable
fun rememberHomeBackdrop(): Brush {
    val dark = AppTheme.colors.isDark
    return remember(dark) { Brush.linearGradient(if (dark) DARK_BACKDROP else LIGHT_BACKDROP) }
}

private val DARK_BACKDROP = listOf(Color(0xFF373E47), Color(0xFF262C34))
private val LIGHT_BACKDROP = listOf(Color(0xFFC9D1D9), Color(0xFFAEB7C0))

/**
 * 위젯 미리보기. 실제 위젯과 같은 GraphRenderer 로 그린 그림을 홈 화면 바탕 위에 올린다 (rememberHomeBackdrop).
 * 위젯 크기(dp) 그대로 보여주되, 자리가 모자라면 비율을 지킨 채 줄인다.
 */
@Composable
fun WidgetStage(
    style: WidgetStyle,
    data: ContributionData?,
    widthDp: Float = 340f,
    heightDp: Float = 160f,
    maxHeight: Dp = 240.dp,
) {
    val c = AppTheme.colors
    val density = LocalDensity.current.density
    val dark = when (style.theme) {
        ThemeMode.SYSTEM -> c.isDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val res = LocalContext.current.resources
    val bmp = remember(style, data, dark, density, widthDp, heightDp, res) {
        GraphRenderer.render(res, widthDp, heightDp, density, dark, style, data, null).asImageBitmap()
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(Radius.card)
            .background(rememberHomeBackdrop())
            .border(1.dp, c.border, Radius.card)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = bmp,
            contentDescription = stringResource(R.string.widget_preview),
            modifier = Modifier
                .sizeIn(maxWidth = widthDp.dp, maxHeight = minOf(heightDp.dp, maxHeight))
                .aspectRatio(widthDp / heightDp),
        )
    }
}

/** 위젯 색 고르기: 각 색을 2x2 잔디 칸으로 보여주고 이름을 아래에 */
@Composable
fun PalettePicker(options: List<Pair<String, PaletteId>>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, (label, p) ->
            val isSelected = i == selectedIndex
            val levels = Palette.of(p, dark = c.isDark).levels
            Column(
                Modifier
                    .weight(1f)
                    .clip(Radius.control)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) c.foreground else c.border, Radius.control)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(i) })
                    .padding(top = 12.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(listOf(4, 2), listOf(1, 3)).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            row.forEach { lv ->
                                Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(Color(levels[lv])))
                            }
                        }
                    }
                }
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (isSelected) c.foreground else c.mutedForeground,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 복수형 문자열 (영어 1 contribution / 2 contributions). 한국어는 항상 같은 형태 */
@Composable
fun pluralResource(@PluralsRes id: Int, count: Int, vararg args: Any): String {
    LocalConfiguration.current // 언어가 바뀌면 다시 그리도록
    return LocalContext.current.resources.getQuantityString(id, count, *args)
}

/** "5분 전에 동기화했어요". 1분 안쪽은 "0분 전에" 대신 "방금 동기화했어요" */
fun syncedText(context: Context, epochMs: Long): String {
    val now = System.currentTimeMillis()
    if (now - epochMs in 0 until DateUtils.MINUTE_IN_MILLIS) return context.getString(R.string.dashboard_synced_just_now)
    return context.getString(R.string.dashboard_synced, DateUtils.getRelativeTimeSpanString(epochMs, now, DateUtils.MINUTE_IN_MILLIS))
}

/** 로그인 전 소개 화면에 쓰는 보기용 데이터 (항상 같은 모양) */
fun sampleContributions(login: String = "you"): ContributionData {
    val rnd = Random(11)
    val today = LocalDate.now()
    val days = (0L until 371L).map { i ->
        val date = today.minusDays(370 - i)
        val weekday = date.dayOfWeek.value % 7
        val busy = if (weekday in 1..5) 3 else 1
        val level = (rnd.nextInt(busy + 4) - 2).coerceIn(0, 4)
        ContributionDay(date, if (level == 0) 0 else level * 2 + rnd.nextInt(3), level)
    }
    return ContributionData(login, days, days.sumOf { it.count }, System.currentTimeMillis())
}
