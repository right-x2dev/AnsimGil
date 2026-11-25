package com.idmlab.ansimgil.feature.family

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.domain.BaselineCalculator
import com.idmlab.ansimgil.domain.BaselineComparison
import com.idmlab.ansimgil.domain.ExampleRecords
import com.idmlab.ansimgil.domain.RouteKind
import com.idmlab.ansimgil.domain.TripEndStatus
import com.idmlab.ansimgil.service.report.PlanShareSelection
import com.idmlab.ansimgil.service.report.PlanShareSource
import com.idmlab.ansimgil.service.report.ReportShareSource
import com.idmlab.ansimgil.service.report.ShareComposer
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.OriginTag
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SectionTitle
import kotlinx.coroutines.launch

/**
 * 가족 공유(F10). 운전자만 공유 항목을 바꿀 수 있고 기본값은 모두 꺼짐이다.
 * 원격 가족 연결·위치 추적·자동 전송은 하지 않는다. '가족 보기 예시'는 같은 기기에서 공유 결과를 보여준다.
 */
@Composable
fun FamilyScreen() {
    val container = appContainer()
    val trips by container.tripRepository.trips.collectAsStateWithLifecycle(initialValue = emptyList())
    val zones by container.zoneRepository.zones.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()

    val last = trips.firstOrNull { it.status == TripEndStatus.ARRIVED }
    val plan = last?.let { t ->
        val related = if (t.routeKind == RouteKind.AVOIDANCE) t.avoidedZoneNames else t.passedZoneNames
        PlanShareSource(
            routeKind = t.routeKind,
            destinationName = t.destinationName,
            avoidedZones = related.map { name -> name to (zones.firstOrNull { it.name == name }?.reasonText ?: "이유 정보 없음") },
        )
    }
    // 월간 리포트: 실제 측정 기록이 아직 없어 예시 자료로만 보여준다. 출처를 함께 표시한다.
    val report = (BaselineCalculator.compare(ExampleRecords.previous, ExampleRecords.recent) as? BaselineComparison.Compared)
        ?.let { ReportShareSource("예시 자료", it) }
    val selection = settings?.planShare ?: PlanShareSelection()

    ScreenColumn(title = "가족 공유") {
        Text(
            "가족에게 보낼 내용은 내가 정해요. 앱이 자동으로 보내지 않고, 공유하기를 눌렀을 때만 내가 고른 곳으로 보내요.",
            style = MaterialTheme.typography.bodyLarge,
        )
        if (plan == null) {
            Text("이동 계획은 모의주행으로 도착하면 함께 고를 수 있어요.",
                style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
        }
        SectionTitle("보낼 항목 고르기")
        PlanSharePanel(
            source = plan,
            selection = selection,
            onSelectionChange = { sel -> scope.launch { container.settingsRepository.setPlanShare(sel) } },
            report = report,
        )

        SectionTitle("가족 보기 예시")
        val payload = ShareComposer.compose(selection, plan, report)
        InfoCard(container = AnsimColors.SurfaceAlt) {
            OriginTag("같은 휴대폰에서 보는 예시 화면")
            if (payload == null) {
                Text("가족에게 보이는 내용이 없어요", style = MaterialTheme.typography.bodyLarge, color = AnsimColors.TextSub)
            } else {
                payload.lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
        }
        if (selection.periodChange && report != null) {
            InfoCard(container = AnsimColors.PrimaryContainer) {
                OriginTag("예시 알림")
                Text("최근 기록을 함께 살펴보세요", style = MaterialTheme.typography.titleMedium)
                Text("변화가 크면 가족이 함께 이야기해 볼 수 있도록 이런 카드를 보여줄 예정이에요. 지금은 실제로 보내지 않아요.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
