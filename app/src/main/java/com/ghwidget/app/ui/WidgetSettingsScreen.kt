package com.ghwidget.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.ghwidget.app.ui.components.ConfirmDialog
import com.ghwidget.app.ui.components.FieldLabel
import com.ghwidget.app.ui.components.ListGroup
import com.ghwidget.app.ui.components.ListRow
import com.ghwidget.app.ui.components.PagePadding
import com.ghwidget.app.ui.components.SegmentedControl
import com.ghwidget.app.ui.components.TopBar
import com.ghwidget.app.ui.theme.AppTheme

/**
 * 위젯 설정 (홈 화면에서 위젯을 길게 누르고 '설정', 또는 잔디 화면의 홈 화면 위젯 목록).
 * 그 위젯 하나의 모양만 바꾼다. 미리보기는 위에 고정해 두어, 아래 설정을 바꾸면서 바로 볼 수 있다.
 * 바꾼 것은 '완료'(onDone)를 눌러야 위젯에 반영되고, 뒤로 나가면(onCancel) 버린다.
 * 다만 바꾼 게 있으면(changed) 버리기 전에 한 번 묻는다: 안드로이드에서는 뒤로 가기로 설정을 나가는 게
 * 습관이라, 말없이 버리면 고친 것을 잃었다는 것도 모르고 지나간다.
 */
@Composable
fun WidgetSettingsScreen(
    style: WidgetStyle,
    data: ContributionData?,
    /** 홈 화면에 놓인 이 위젯의 크기 */
    widthDp: Float,
    heightDp: Float,
    /** 고르는 중인 모양이 바뀜 (미리보기에만) */
    onChange: (WidgetStyle) -> Unit,
    /** 저장하고 닫기 */
    onDone: () -> Unit,
    /** 바꾼 것을 버리고 닫기 */
    onCancel: () -> Unit,
    /** 저장된 모양과 다르게 고른 게 있음: 뒤로 나갈 때 버릴지 묻는다 */
    changed: Boolean = false,
) {
    // 불투명도는 드래그하는 동안 미리보기에만 반영하고, 손을 떼면 고르는 중인 모양에 넣는다
    var opacity by remember(style.bgOpacity) { mutableFloatStateOf(style.bgOpacity.toFloat()) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    // 왼쪽 위 뒤로 버튼과 휴대폰의 뒤로 가기가 같은 길로
    val leave = { if (changed) confirmDiscard = true else onCancel() }
    BackHandler(enabled = changed) { confirmDiscard = true }
    if (confirmDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.discard_changes_title),
            body = stringResource(R.string.discard_changes_body),
            confirm = stringResource(R.string.discard),
            onConfirm = { confirmDiscard = false; onCancel() },
            dismiss = stringResource(R.string.keep_editing),
            onDismiss = { confirmDiscard = false },
            destructive = true,
        )
    }
    Column(Modifier.fillMaxSize().background(AppTheme.colors.background)) {
        TopBar(stringResource(R.string.widget_settings_title), onBack = leave)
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
        // 바꾼 것을 위젯에 반영하는 유일한 자리. 엄지가 닿는 맨 아래에 고정
        // (왼쪽 위 뒤로 버튼과 휴대폰의 뒤로 가기는 취소)
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = PagePadding, vertical = 12.dp),
        ) {
            AppButton(stringResource(R.string.done), onDone, modifier = Modifier.fillMaxWidth())
        }
    }
}
