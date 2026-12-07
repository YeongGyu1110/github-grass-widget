package com.ghwidget.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.data.ThemeMode
import com.ghwidget.app.data.WidgetStyle
import com.ghwidget.app.R
import com.ghwidget.app.ui.components.AppButton
import com.ghwidget.app.ui.components.AppDivider
import com.ghwidget.app.ui.components.AppSlider
import com.ghwidget.app.ui.components.FieldLabel
import com.ghwidget.app.ui.components.ListGroup
import com.ghwidget.app.ui.components.ListRow
import com.ghwidget.app.ui.components.PagePadding
import com.ghwidget.app.ui.components.SegmentedControl
import com.ghwidget.app.ui.components.TopBar
import com.ghwidget.app.ui.theme.AppTheme

/**
 * 위젯 설정 (홈 화면에서 위젯을 길게 누르고 '설정'). 그 위젯 하나의 모양만 바꾼다.
 * 미리보기는 위에 고정해 두어, 아래 설정을 바꾸면서 바로 볼 수 있다.
 */
@Composable
fun WidgetSettingsScreen(
    style: WidgetStyle,
    data: ContributionData?,
    /** 홈 화면에 놓인 이 위젯의 크기 */
    widthDp: Float,
    heightDp: Float,
    onChange: (WidgetStyle) -> Unit,
    onClose: () -> Unit,
) {
    // 불투명도는 드래그하는 동안 미리보기에만 반영하고, 손을 떼면 저장·위젯 반영
    var opacity by remember(style.bgOpacity) { mutableFloatStateOf(style.bgOpacity.toFloat()) }
    Column(Modifier.fillMaxSize().background(AppTheme.colors.background)) {
        TopBar(stringResource(R.string.widget_settings_title), onBack = onClose)
        Column(Modifier.padding(horizontal = PagePadding).padding(top = 4.dp, bottom = 8.dp)) {
            WidgetStage(style.copy(bgOpacity = opacity.toInt()), data, widthDp, heightDp, maxHeight = 200.dp)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PagePadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FieldLabel(stringResource(R.string.field_theme))
                val themes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
                SegmentedControl(
                    listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
                    themes.indexOf(style.theme),
                    { onChange(style.copy(theme = themes[it])) },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FieldLabel(stringResource(R.string.field_color))
                PalettePicker(
                    PaletteId.entries.map { stringResource(it.label) to it },
                    PaletteId.entries.indexOf(style.palette),
                ) { onChange(style.copy(palette = PaletteId.entries[it])) }
            }

            Column {
                val percent = "${opacity.toInt()}%"
                FieldLabel(stringResource(R.string.field_bg_opacity), trailing = percent)
                AppSlider(
                    value = opacity,
                    onValueChange = { opacity = it },
                    onValueChangeFinished = { onChange(style.copy(bgOpacity = opacity.toInt())) },
                    steps = 19,
                    range = 0f..100f,
                    modifier = Modifier.semantics { stateDescription = percent },
                )
            }

            ListGroup(stringResource(R.string.display_title)) {
                ListRow(
                    stringResource(R.string.display_header),
                    description = stringResource(R.string.display_header_desc),
                    checked = style.showHeader,
                    onCheckedChange = { onChange(style.copy(showHeader = it)) },
                )
                AppDivider()
                ListRow(
                    stringResource(R.string.display_months),
                    checked = style.showMonths,
                    onCheckedChange = { onChange(style.copy(showMonths = it)) },
                )
            }
        }
        // 바꾼 것은 바로 위젯에 반영되지만, 처음 위젯을 놓고 열린 사람에게는 끝내는 자리가 필요하다.
        // 엄지가 닿는 맨 아래에 고정 (왼쪽 위 뒤로 버튼과 같은 일)
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = PagePadding, vertical = 12.dp),
        ) {
            AppButton(stringResource(R.string.done), onClose, modifier = Modifier.fillMaxWidth())
        }
    }
}
