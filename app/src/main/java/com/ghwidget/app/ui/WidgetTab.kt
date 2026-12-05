package com.ghwidget.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.data.ThemeMode
import com.ghwidget.app.R
import com.ghwidget.app.ui.components.AppButton
import com.ghwidget.app.ui.components.AppDivider
import com.ghwidget.app.ui.components.AppIcons
import com.ghwidget.app.ui.components.AppSlider
import com.ghwidget.app.ui.components.FieldLabel
import com.ghwidget.app.ui.components.ListGroup
import com.ghwidget.app.ui.components.ListRow
import com.ghwidget.app.ui.components.PageHeader
import com.ghwidget.app.ui.components.SegmentedControl
import com.ghwidget.app.ui.theme.AppTheme

@Composable
fun WidgetTab(state: HomeState, actions: HomeActions) {
    val settings = state.settings
    val update = actions.onSettingsChange
    var previewSize by rememberSaveable { mutableStateOf(PreviewSize.S4x2) }

    TabPage {
        PageHeader(stringResource(R.string.widget_title))

        // 미리보기 + 크기 전환
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WidgetStage(
                settings,
                state.data,
                if (state.data == null) (state.error ?: stringResource(R.string.loading)) else null,
                state.systemDark,
                previewSize,
            )
            SegmentedControl(
                PreviewSize.entries.map { it.label },
                previewSize.ordinal,
                { previewSize = PreviewSize.entries[it] },
            )
        }

        // 아직 홈 화면에 위젯이 없을 때만 추가 방법을 알려준다
        if (!state.widgetPlaced) {
            if (state.canPinWidget) {
                AppButton(stringResource(R.string.add_widget), actions.onPinWidget, icon = AppIcons.Plus, modifier = Modifier.fillMaxWidth())
            } else {
                Text(stringResource(R.string.add_widget_manual), style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.mutedForeground)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FieldLabel(stringResource(R.string.field_theme))
            val themes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
            SegmentedControl(
                listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
                themes.indexOf(settings.theme),
                { update(settings.copy(theme = themes[it])) },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FieldLabel(stringResource(R.string.field_color))
            PalettePicker(
                PaletteId.entries.map { stringResource(it.label) to it },
                PaletteId.entries.indexOf(settings.palette),
            ) { update(settings.copy(palette = PaletteId.entries[it])) }
        }

        Column {
            // 드래그 중에는 화면에서만 바꾸고, 손을 떼면 저장·위젯 반영
            var opacity by remember(settings.bgOpacity) { mutableFloatStateOf(settings.bgOpacity.toFloat()) }
            val percent = "${opacity.toInt()}%"
            FieldLabel(stringResource(R.string.field_bg_opacity), trailing = percent)
            AppSlider(
                value = opacity,
                onValueChange = { opacity = it },
                onValueChangeFinished = { update(settings.copy(bgOpacity = opacity.toInt())) },
                steps = 19,
                range = 0f..100f,
                modifier = Modifier.semantics { stateDescription = percent },
            )
        }

        ListGroup(stringResource(R.string.display_title)) {
            ListRow(
                stringResource(R.string.display_header),
                description = stringResource(R.string.display_header_desc),
                checked = settings.showHeader,
                onCheckedChange = { update(settings.copy(showHeader = it)) },
            )
            AppDivider()
            ListRow(
                stringResource(R.string.display_months),
                checked = settings.showMonths,
                onCheckedChange = { update(settings.copy(showMonths = it)) },
            )
        }
    }
}
