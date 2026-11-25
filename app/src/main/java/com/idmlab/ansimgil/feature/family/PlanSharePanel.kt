package com.idmlab.ansimgil.feature.family

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.idmlab.ansimgil.service.report.PlanShareSelection
import com.idmlab.ansimgil.service.report.PlanShareSource
import com.idmlab.ansimgil.service.report.ReportShareSource
import com.idmlab.ansimgil.service.report.ShareComposer
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.ConfirmDialog
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.SwitchRow

/**
 * 이동 계획 공유. 미리보기와 실제 공유가 같은 생성 함수(ShareComposer)의 결과를 쓴다.
 * 공유 창은 사용자가 직접 열고 받는 곳을 고른다. 앱이 자동으로 보내지 않는다.
 */
@Composable
fun PlanSharePanel(
    source: PlanShareSource?,
    selection: PlanShareSelection,
    onSelectionChange: (PlanShareSelection) -> Unit,
    report: ReportShareSource? = null,
) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // 원본이 없는 항목은 화면에도 보이지 않고 출력에도 들어가지 않는다.
    val payload = ShareComposer.compose(selection, source, report)

    if (source != null) {
        SwitchRow("어떤 길로 가는지", selection.routeChoice, { onSelectionChange(selection.copy(routeChoice = it)) })
        SwitchRow("주의 구간 이름", selection.zoneNames, { onSelectionChange(selection.copy(zoneNames = it)) })
        SwitchRow("주의하는 이유", selection.zoneReasons, { onSelectionChange(selection.copy(zoneReasons = it)) })
        SwitchRow("목적지 이름", selection.destinationName, { onSelectionChange(selection.copy(destinationName = it)) })
    }
    if (report != null) {
        SwitchRow("월간 운전 요약", selection.monthlySummary, { onSelectionChange(selection.copy(monthlySummary = it)) },
            description = report.originLabel)
        SwitchRow("이전 기간 대비 변화", selection.periodChange, { onSelectionChange(selection.copy(periodChange = it)) },
            description = report.originLabel)
    }

    InfoCard {
        Text("보낼 내용 미리보기", style = MaterialTheme.typography.titleMedium)
        if (payload == null) {
            Text("공유할 내용을 선택해 주세요", style = MaterialTheme.typography.bodyLarge, color = AnsimColors.TextSub)
        } else {
            Text(payload.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
    error?.let { Text(it, color = AnsimColors.Error, style = MaterialTheme.typography.bodyMedium) }
    BigButton("공유하기", onClick = { confirm = true }, enabled = payload != null)

    if (confirm && payload != null) {
        ConfirmDialog(
            title = "공유 전에 확인해 주세요",
            message = "보낸 내용은 받는 쪽에 남아서 앱에서 되돌릴 수 없어요. 미리보기에 보이는 내용만 보내요.",
            confirmText = "공유 창 열기",
            onConfirm = {
                confirm = false
                error = if (openShareSheet(context, payload.text)) null else "공유할 수 있는 앱이 없어요"
            },
            onDismiss = { confirm = false },
        )
    }
}

private fun openShareSheet(context: Context, text: String): Boolean {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    return try {
        context.startActivity(Intent.createChooser(send, "공유할 곳 고르기"))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
