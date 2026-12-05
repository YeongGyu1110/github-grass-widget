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
import com.ghwidget.app.data.Settings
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

/** 미리보기용 위젯 크기 (런처 칸 수 기준 대략적인 dp) */
enum class PreviewSize(val label: String, val widthDp: Float, val heightDp: Float) {
    S2x1("2×1", 170f, 80f),
    S4x1("4×1", 340f, 80f),
    S4x2("4×2", 340f, 160f),
    S5x3("5×3", 420f, 240f),
}

/**
 * 위젯 미리보기. 실제 위젯과 같은 GraphRenderer 로 그린 그림을 한 단계 들어간 면 위에 올린다.
 * 미리보기 면의 높이는 가장 큰 크기에 맞춰 두어, 크기를 바꿔도 아래 설정이 들썩이지 않는다.
 */
@Composable
fun WidgetStage(
    settings: Settings,
    data: ContributionData?,
    message: String?,
    systemDark: Boolean,
    size: PreviewSize = PreviewSize.S4x2,
    /** 크기를 바꿀 수 있는 곳에서는 가장 큰 크기만큼 자리를 잡아 둔다. 아니면 위젯에 딱 맞게 */
    reserveLargest: Boolean = true,
) {
    val c = AppTheme.colors
    val density = LocalDensity.current.density
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val res = LocalContext.current.resources
    val bmp = remember(settings, data, message, dark, density, size, res) {
        GraphRenderer.render(res, size.widthDp, size.heightDp, density, dark, settings, data, message).asImageBitmap()
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(Radius.card)
            .background(c.surface)
            .border(1.dp, c.border, Radius.card)
            .padding(if (reserveLargest) 16.dp else 20.dp)
            .then(if (reserveLargest) Modifier.aspectRatio(PreviewSize.S5x3.widthDp / PreviewSize.S5x3.heightDp) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = bmp,
            contentDescription = stringResource(R.string.widget_preview),
            modifier = Modifier
                .fillMaxWidth(if (reserveLargest) size.widthDp / PreviewSize.S5x3.widthDp else 1f)
                .aspectRatio(size.widthDp / size.heightDp),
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

fun relativeTime(context: Context, epochMs: Long): String {
    val now = System.currentTimeMillis()
    // 1분 안쪽은 "0분 전" 대신 "방금 전"
    if (now - epochMs in 0 until DateUtils.MINUTE_IN_MILLIS) return context.getString(R.string.just_now)
    return DateUtils.getRelativeTimeSpanString(epochMs, now, DateUtils.MINUTE_IN_MILLIS).toString()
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
