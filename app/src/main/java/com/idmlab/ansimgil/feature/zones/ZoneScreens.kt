package com.idmlab.ansimgil.feature.zones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.domain.CautionZone
import com.idmlab.ansimgil.domain.DemoScenario
import com.idmlab.ansimgil.domain.TripState
import com.idmlab.ansimgil.domain.VoiceChoice
import com.idmlab.ansimgil.domain.ZoneField
import com.idmlab.ansimgil.domain.ZoneReason
import com.idmlab.ansimgil.domain.ZoneRules
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.AnsimDimens
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.ConfirmDialog
import com.idmlab.ansimgil.ui.DiagramRoute
import com.idmlab.ansimgil.ui.DiagramZone
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.RadioRow
import com.idmlab.ansimgil.ui.RoadDiagram
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SecondaryButton
import com.idmlab.ansimgil.ui.SectionTitle
import com.idmlab.ansimgil.ui.SwitchRow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val DRIVING_BLOCK = "정차 후 이용해 주세요"

@Composable
fun ZoneListScreen(onBack: () -> Unit, onAdd: () -> Unit, onEdit: (String) -> Unit) {
    val container = appContainer()
    val zones by container.zoneRepository.zones.collectAsStateWithLifecycle(initialValue = emptyList())
    val trip by container.tripController.snapshot.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var toDelete by remember { mutableStateOf<CautionZone?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val driving = trip.state == TripState.RUNNING

    ScreenColumn(title = "주의 구간", onBack = onBack) {
        if (driving) Text(DRIVING_BLOCK, style = MaterialTheme.typography.titleMedium, color = AnsimColors.Caution)
        BigButton("새 주의 구간 등록", onClick = onAdd, enabled = !driving)
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub) }
        if (zones.isEmpty()) {
            Text("등록한 구간이 없어요.", style = MaterialTheme.typography.bodyLarge)
        }
        zones.forEach { z ->
            InfoCard {
                Text(z.name, style = MaterialTheme.typography.titleMedium)
                Text("이유: ${z.reasonText}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "우회 ${if (z.avoidEnabled) "켜짐" else "꺼짐"} · 접근 안내 ${if (z.guidanceEnabled) "켜짐" else "꺼짐"} · ${z.voiceChoice.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AnsimColors.TextSub,
                )
                if (z.memo.isNotBlank()) Text("메모: ${z.memo}", style = MaterialTheme.typography.bodySmall, color = AnsimColors.TextSub)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onEdit(z.id) }, enabled = !driving, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
                        Text("편집", style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(onClick = { toDelete = z }, enabled = !driving, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
                        Text("삭제", style = MaterialTheme.typography.labelLarge, color = AnsimColors.Error)
                    }
                }
            }
        }
    }
    toDelete?.let { z ->
        ConfirmDialog(
            title = "구간 삭제",
            message = "'${z.name}'을(를) 삭제할까요? 다음 경로와 안내에서 바로 빠져요. 지난 주행 기록은 그대로 남아요.",
            confirmText = "삭제",
            onConfirm = {
                toDelete = null
                scope.launch {
                    message = if (container.zoneRepository.delete(z.id)) "'${z.name}'을(를) 삭제했어요" else "삭제하지 못했어요. 다시 시도해 주세요"
                }
            },
            onDismiss = { toDelete = null },
        )
    }
}

@Composable
fun ZoneEditScreen(zoneId: String?, onDone: () -> Unit) {
    val container = appContainer()
    val vm: ZoneEditViewModel = viewModel(
        key = "zone_edit_${zoneId ?: "new"}",
        factory = viewModelFactory { initializer { ZoneEditViewModel(container, zoneId) } },
    )
    val d by vm.draft.collectAsStateWithLifecycle()
    val trip by container.tripController.snapshot.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(d.saved, d.deleted) {
        if (d.saved || d.deleted) onDone()
    }

    val title = if (zoneId == null) "주의 구간 등록" else "주의 구간 편집"
    ScreenColumn(title = title, onBack = onDone) {
        if (trip.state == TripState.RUNNING) {
            Text(DRIVING_BLOCK, style = MaterialTheme.typography.titleLarge, color = AnsimColors.Caution)
            SecondaryButton("돌아가기", onClick = onDone)
            return@ScreenColumn
        }
        if (d.loading) {
            Text("불러오는 중이에요", style = MaterialTheme.typography.bodyLarge)
            return@ScreenColumn
        }

        SectionTitle("1. 위치")
        Text("도로 그림에서 부담되는 곳을 눌러 주세요.", style = MaterialTheme.typography.bodyLarge)
        RoadDiagram(
            routes = listOf(DiagramRoute(DemoScenario.R01.points, AnsimColors.RouteBase, dashed = true, label = null, emphasized = false)),
            zones = d.point?.let { listOf(DiagramZone(it, d.radius, d.name.ifBlank { "선택한 위치" }, active = true)) } ?: emptyList(),
            selectedPoint = d.point,
            contentDescription = if (d.point == null) "예시 도로 그림. 위치를 아직 고르지 않았어요" else "예시 도로 그림. 위치를 골랐어요",
            height = 240.dp,
            onTap = vm::tapDiagram,
        )
        SecondaryButton("예시 위치 쓰기: ${DemoScenario.J01_NAME}", onClick = vm::useExampleLocation)
        val locationMsg = d.errors[ZoneField.LOCATION] ?: d.locationHint
        if (locationMsg != null) Text(locationMsg, color = AnsimColors.Error, style = MaterialTheme.typography.bodyMedium)
        else if (d.point != null) Text("위치를 골랐어요", style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)

        SectionTitle("2. 이름")
        OutlinedTextField(
            value = d.name,
            onValueChange = vm::setName,
            label = { Text("구간 이름") },
            isError = d.errors.containsKey(ZoneField.NAME),
            supportingText = { Text(d.errors[ZoneField.NAME] ?: "${d.name.length}/${ZoneRules.NAME_MAX}") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionTitle("3. 이유")
        ZoneReason.entries.forEach { r ->
            RadioRow(r.label, selected = d.reason == r, onSelect = { vm.setReason(r) })
        }
        if (d.reason == ZoneReason.CUSTOM) {
            OutlinedTextField(
                value = d.customReason,
                onValueChange = vm::setCustomReason,
                label = { Text("이유 직접 입력") },
                isError = d.errors.containsKey(ZoneField.CUSTOM_REASON),
                supportingText = { Text(d.errors[ZoneField.CUSTOM_REASON] ?: "${d.customReason.length}/${ZoneRules.CUSTOM_REASON_MAX}") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SectionTitle("4. 범위")
        val radiusText = "반경 ${d.radius.roundToInt()}m"
        Text(radiusText, style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = d.radius.toFloat(),
            onValueChange = { vm.setRadius(((it / 50f).roundToInt() * 50).toDouble()) },
            valueRange = ZoneRules.MIN_RADIUS.toFloat()..ZoneRules.MAX_RADIUS.toFloat(),
            steps = 4,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { stateDescription = radiusText },
        )

        SectionTitle("5. 우회와 안내")
        SwitchRow("이 구간 피해서 가기", d.avoidEnabled, vm::setAvoid, description = "경로를 고를 때 이 구간을 지나지 않는 길을 찾아요")
        SwitchRow("가까워지면 미리 알려주기", d.guidanceEnabled, vm::setGuidance, description = "이 구간을 지나는 경로에서만 안내해요")
        if (d.guidanceEnabled) {
            Text("바로 앞(200m) 안내 음성", style = MaterialTheme.typography.bodyLarge)
            VoiceChoice.entries.forEach { v ->
                RadioRow(v.label, selected = d.voiceChoice == v, onSelect = { vm.setVoice(v) })
            }
            if (d.voiceChoice == VoiceChoice.FAMILY) {
                Text("가족 녹음이 없으면 기본 음성으로 안내해요. 녹음은 더보기 > 음성 관리에서 할 수 있어요.",
                    style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
            }
        }

        SectionTitle("6. 메모 (선택)")
        OutlinedTextField(
            value = d.memo,
            onValueChange = vm::setMemo,
            label = { Text("메모") },
            isError = d.errors.containsKey(ZoneField.MEMO),
            supportingText = { Text(d.errors[ZoneField.MEMO] ?: "${d.memo.length}/${ZoneRules.MEMO_MAX}") },
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth(),
        )

        d.saveError?.let { Text(it, color = AnsimColors.Error, style = MaterialTheme.typography.bodyLarge) }
        if (d.errors.isNotEmpty()) {
            Text("빠진 항목을 확인해 주세요", color = AnsimColors.Error, style = MaterialTheme.typography.bodyLarge)
        }
        BigButton(if (d.saving) "저장하는 중" else "저장", onClick = vm::save, enabled = !d.saving)
        SecondaryButton("취소", onClick = onDone)
        if (d.existingId != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
                    Text("이 구간 삭제", style = MaterialTheme.typography.labelLarge, color = AnsimColors.Error)
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "구간 삭제",
            message = "'${d.name}'을(를) 삭제할까요? 다음 경로와 안내에서 바로 빠져요.",
            confirmText = "삭제",
            onConfirm = {
                confirmDelete = false
                vm.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
