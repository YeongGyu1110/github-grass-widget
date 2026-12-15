package com.ghwidget.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ghwidget.app.R
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.Radius

/** 화면 좌우 여백. 목록 행은 이만큼 밖으로 넓혀 눌림 표시가 화면 끝까지 닿게 한다 */
val PagePadding = 20.dp

/** 부모 여백을 무시하고 좌우로 horizontal 만큼 넓힌다 (목록 행의 눌림 표시용) */
fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = horizontal.roundToPx() * 2
    if (!constraints.hasBoundedWidth) {
        val p = measurable.measure(constraints)
        return@layout layout(p.width, p.height) { p.place(0, 0) }
    }
    val p = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(p.width - extra, p.height) { p.place(-extra / 2, 0) }
}

@Composable
fun AppDivider(modifier: Modifier = Modifier) = HorizontalDivider(modifier, thickness = 1.dp, color = AppTheme.colors.border)

/** 화면 안의 구역 제목 (화면 읽기 프로그램에는 제목으로 알림) */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = AppTheme.colors.foreground,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (trailing != null) trailing()
    }
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = AppTheme.colors.foreground, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.mutedForeground)
        }
    }
}

// ------------------------------------------------------------------ 버튼

enum class ButtonVariant { Primary, Outline, Ghost }

@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Primary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    destructive: Boolean = false,
    /** 글자 뒤에 붙는 아이콘 (다음으로 넘어가는 버튼의 › 등) */
    trailingIcon: ImageVector? = null,
    /** 아이콘을 화면 읽기 프로그램이 읽을 말 (글자만으로 뜻이 부족할 때. 예: 이전 달) */
    iconDescription: String? = null,
) {
    val c = AppTheme.colors
    val padding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    val content: @Composable RowScope.() -> Unit = {
        if (loading) {
            Spinner(size = 14.dp, color = buttonContentColor(variant, destructive))
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = iconDescription, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        if (trailingIcon != null) {
            Spacer(Modifier.width(8.dp))
            Icon(trailingIcon, contentDescription = iconDescription, modifier = Modifier.size(18.dp))
        }
    }
    val m = modifier.heightIn(min = 48.dp)
    when (variant) {
        ButtonVariant.Primary -> {
            val bg = if (destructive) c.destructive else c.accent
            val fg = if (destructive) c.background else c.onAccent
            Button(
                onClick = onClick, modifier = m, enabled = enabled && !loading, shape = Radius.control,
                contentPadding = padding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = bg, contentColor = fg,
                    disabledContainerColor = bg.copy(alpha = 0.5f), disabledContentColor = fg.copy(alpha = 0.8f),
                ),
                elevation = null,
                content = content,
            )
        }
        ButtonVariant.Outline -> OutlinedButton(
            onClick = onClick, modifier = m, enabled = enabled && !loading, shape = Radius.control,
            contentPadding = padding,
            border = BorderStroke(1.dp, c.border),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = c.surface,
                contentColor = if (destructive) c.destructive else c.foreground,
                disabledContainerColor = c.surface,
                disabledContentColor = c.mutedForeground,
            ),
            content = content,
        )
        ButtonVariant.Ghost -> TextButton(
            onClick = onClick, modifier = m, enabled = enabled && !loading, shape = Radius.control,
            contentPadding = padding,
            colors = ButtonDefaults.textButtonColors(
                contentColor = if (destructive) c.destructive else c.mutedForeground,
            ),
            content = content,
        )
    }
}

@Composable
private fun buttonContentColor(variant: ButtonVariant, destructive: Boolean): Color {
    val c = AppTheme.colors
    return when (variant) {
        ButtonVariant.Primary -> if (destructive) c.background else c.onAccent
        else -> if (destructive) c.destructive else c.foreground
    }
}

@Composable
fun Spinner(size: Dp = 16.dp, color: Color = AppTheme.colors.mutedForeground) {
    CircularProgressIndicator(Modifier.size(size), color = color, strokeWidth = 2.dp)
}

// ------------------------------------------------------------------ 입력

/** 하나만 고르는 컨트롤. 화면 읽기 프로그램에는 라디오 버튼 묶음으로 알린다 */
@Composable
fun SegmentedControl(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(Radius.control)
            .background(c.surface)
            .border(1.dp, c.border, Radius.control)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { i, label ->
            val selected = i == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(shape)
                    .then(
                        if (selected) Modifier
                            .background(if (c.isDark) c.border else c.background)
                            .border(1.dp, c.border, shape)
                        else Modifier,
                    )
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(i) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (selected) c.foreground else c.mutedForeground,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?) {
    val c = AppTheme.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.onAccent,
            checkedTrackColor = c.accent,
            checkedBorderColor = c.accent,
            uncheckedThumbColor = c.mutedForeground,
            uncheckedTrackColor = c.surface,
            uncheckedBorderColor = c.border,
        ),
    )
}

/** 얇은 트랙 + 동그란 손잡이 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    steps: Int,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
) {
    val c = AppTheme.colors
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = range,
        steps = steps,
        modifier = modifier,
        thumb = {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(c.background)
                    .border(2.dp, c.accent, CircleShape),
            )
        },
        track = { state ->
            val span = state.valueRange.endInclusive - state.valueRange.start
            val fraction = if (span <= 0f) 0f else ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(4.dp).clip(Radius.pill).background(c.border)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(Radius.pill).background(c.accent))
            }
        },
    )
}

// ------------------------------------------------------------------ 표시

/** 문제 안내: 무엇이 잘못됐는지 한 줄 + 이유 */
@Composable
fun Alert(title: String, message: String, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(Radius.control)
            .background(c.destructiveMuted)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(AppIcons.AlertCircle, null, tint = c.destructive, modifier = Modifier.padding(top = 2.dp).size(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = c.destructive)
            Text(message, style = MaterialTheme.typography.bodySmall, color = c.foreground)
        }
    }
}

/**
 * 되돌릴 수 없는 일을 하기 전에 한 번 묻는 창: 제목 + 설명, 오른쪽에 하는 버튼, 왼쪽에 그만두는 버튼.
 * destructive 면 하는 버튼이 빨강 (로그아웃, 바꾼 것 버리기)
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    dismiss: String,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    val c = AppTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.background,
        shape = Radius.card,
        title = { Text(title, style = MaterialTheme.typography.titleMedium, color = c.foreground) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = c.mutedForeground) },
        confirmButton = { AppButton(confirm, onConfirm, destructive = destructive) },
        dismissButton = { AppButton(dismiss, onDismiss, variant = ButtonVariant.Ghost) },
    )
}

// ------------------------------------------------------------------ 페이지 구조

/**
 * 다른 화면 위로 열리는 화면의 맨 윗줄: 뒤로 + 제목 (+ 오른쪽 아이콘 버튼들). 상태 표시줄 아래에 놓인다
 */
@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: (@Composable RowScope.() -> Unit)? = null) {
    val c = AppTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .heightIn(min = 56.dp)
            // 48dp 누를 자리의 아이콘이 화면 여백(20dp)에 맞도록 살짝 당긴다
            .padding(start = 8.dp, end = if (actions != null) 8.dp else PagePadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(AppIcons.ArrowLeft, stringResource(R.string.back), tint = c.foreground, modifier = Modifier.size(24.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = c.foreground,
            maxLines = 1,
            modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
        )
        actions?.invoke(this)
    }
}

/** 목록 묶음: 작은 제목 + 구분선으로 나뉜 행들 (테두리 상자 없이) */
@Composable
fun ListGroup(title: String?, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = AppTheme.colors
    Column {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = c.mutedForeground,
                modifier = Modifier.padding(bottom = 2.dp).semantics { heading() },
            )
        }
        Column(content = content)
        if (footer != null) {
            Text(footer, style = MaterialTheme.typography.bodySmall, color = c.mutedForeground, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

/** 목록 한 행: 제목/설명 + 오른쪽 값 또는 컨트롤. 눌림 표시는 화면 끝까지 */
@Composable
fun ListRow(
    title: String,
    description: String? = null,
    value: String? = null,
    destructive: Boolean = false,
    showChevron: Boolean = false,
    /** 오른쪽 끝 아이콘 (바깥 링크 등). showChevron 대신 */
    trailingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    /** 누르면 무엇을 하는지 화면 읽기 프로그램이 읽을 말 (제목만으로 알기 어려울 때. 예: 위젯 설정) */
    onClickLabel: String? = null,
    /** 설명 줄 색 (경고 등). 없으면 흐린 글자색 */
    descriptionColor: Color? = null,
    /** 켜고 끄는 줄: 값을 주면 오른쪽에 스위치를 두고 줄 전체를 눌러도 바뀐다 */
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** 제목·설명 아래에 덧붙이는 것 (비율 막대 등) */
    below: (@Composable () -> Unit)? = null,
    /**
     * 앞 아이콘과 값을 가운데가 아니라 제목 첫 줄에 맞춘다.
     * 제목이 여러 줄로 바뀌거나 아래에 무엇이 붙는 줄에서 아이콘이 첫 줄 옆에 서게 (GitHub 목록처럼)
     */
    alignTop: Boolean = false,
) {
    val c = AppTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .bleed(PagePadding)
            .then(
                when {
                    checked != null && onCheckedChange != null ->
                        Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                    onClick != null -> Modifier.clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
                    else -> Modifier
                },
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = PagePadding, vertical = 12.dp),
        verticalAlignment = if (alignTop) Alignment.Top else Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (destructive) c.destructive else c.foreground)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = descriptionColor ?: c.mutedForeground)
            below?.invoke()
        }
        if (value != null) {
            Spacer(Modifier.width(12.dp))
            // 제목(줄 높이 22)과 값(20)의 글자가 같은 높이에 서게
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = c.mutedForeground,
                modifier = if (alignTop) Modifier.padding(top = 1.dp) else Modifier,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
        if (checked != null) {
            Spacer(Modifier.width(12.dp))
            AppSwitch(checked, onCheckedChange = null)
        }
        val endIcon = trailingIcon ?: AppIcons.ChevronRight.takeIf { showChevron }
        if (endIcon != null) {
            Spacer(Modifier.width(8.dp))
            Icon(endIcon, null, tint = c.mutedForeground, modifier = Modifier.size(18.dp))
        }
    }
}
