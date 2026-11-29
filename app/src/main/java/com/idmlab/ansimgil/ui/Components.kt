package com.idmlab.ansimgil.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AnsimDimens.ButtonHeight),
        shape = RoundedCornerShape(AnsimDimens.ButtonRadius),
        colors = ButtonDefaults.buttonColors(containerColor = AnsimColors.Primary, contentColor = AnsimColors.OnPrimary),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AnsimDimens.MinTouch),
        shape = RoundedCornerShape(AnsimDimens.SecondaryRadius),
        border = BorderStroke(2.dp, if (enabled) AnsimColors.ButtonBorder else AnsimColors.CardBorder),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = AnsimColors.Surface, contentColor = AnsimColors.Text),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        modifier = modifier
            .padding(top = 8.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
fun InfoCard(
    modifier: Modifier = Modifier,
    container: Color = AnsimColors.Surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 그림자 대신 테두리로 구분한다. 주의 카드는 진한 테두리로 색 말고도 구분되게 한다.
    val border = when (container) {
        AnsimColors.Surface -> BorderStroke(2.dp, AnsimColors.CardBorder)
        AnsimColors.CautionContainer -> BorderStroke(3.dp, AnsimColors.CautionBorder)
        else -> null
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AnsimDimens.CardRadius),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = border,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** 글자와 함께 쓰는 스위치 줄. 전체 줄을 눌러도 바뀌고 TalkBack이 상태를 읽는다. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AnsimDimens.MinTouch)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = AnsimColors.TextSub)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(if (checked) "켜짐" else "꺼짐", style = MaterialTheme.typography.labelMedium, color = AnsimColors.TextSub)
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** 예시·모의 자료 표시 꼬리표. 실제 측정 자료와 구분한다. */
@Composable
fun OriginTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = AnsimColors.TextSub,
        modifier = modifier
            .background(AnsimColors.TagBackground, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

fun formatKm(meters: Double): String {
    val km = meters / 1000.0
    return if (km >= 10) String.format(java.util.Locale.KOREA, "%.0fkm", km)
    else String.format(java.util.Locale.KOREA, "%.1fkm", km)
}

fun formatDistance(meters: Double): String =
    if (meters >= 1000) formatKm(meters) else "${(meters / 10).toInt() * 10}m"

fun formatMinutes(seconds: Double): String {
    val m = kotlin.math.ceil(seconds / 60.0).toInt()
    return "${m}분"
}

/** 세로 스크롤 화면 틀. 제목과 뒤로 버튼(글자 포함)을 둔다. */
@Composable
fun ScreenColumn(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AnsimDimens.ScreenPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(AnsimDimens.Gap),
    ) {
        if (onBack != null) {
            TextButton(onClick = onBack, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
                Text("← 뒤로", style = MaterialTheme.typography.labelLarge)
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        content()
        Spacer(Modifier.height(24.dp))
    }
}

/** 확인 창. 삭제처럼 되돌리기 어려운 동작 앞에 쓴다. */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
                Text(confirmText, style = MaterialTheme.typography.labelLarge, color = AnsimColors.Error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
                Text("취소", style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}

/** 글자와 함께 쓰는 단일 선택 줄. */
@Composable
fun RadioRow(
    text: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AnsimDimens.MinTouch)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
