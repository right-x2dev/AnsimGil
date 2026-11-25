package com.idmlab.ansimgil.feature.navigation

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.domain.RouteKind
import com.idmlab.ansimgil.domain.TripState
import com.idmlab.ansimgil.feature.family.PlanSharePanel
import com.idmlab.ansimgil.service.report.PlanShareSelection
import com.idmlab.ansimgil.service.report.PlanShareSource
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.OriginTag
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SecondaryButton
import com.idmlab.ansimgil.ui.SectionTitle
import com.idmlab.ansimgil.ui.formatKm
import com.idmlab.ansimgil.ui.formatMinutes
import kotlinx.coroutines.launch

@Composable
fun ArrivalScreen(onHistory: () -> Unit, onHome: () -> Unit) {
    val container = appContainer()
    val trip by container.tripController.snapshot.collectAsStateWithLifecycle()
    val zones by container.zoneRepository.zones.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()

    fun goHome() {
        container.tripController.clear()
        container.planning.reset()
        onHome()
    }

    val plan = trip.plan
    ScreenColumn(title = "도착했어요") {
        if (plan == null || trip.state != TripState.ARRIVED) {
            Text("표시할 주행이 없어요", style = MaterialTheme.typography.bodyLarge)
            BigButton("홈으로", onClick = ::goHome)
            return@ScreenColumn
        }
        OriginTag("모의주행 기록 · 예시 도로")
        val names = zones.associate { it.id to it.name }
        InfoCard {
            Text(trip.destinationName, style = MaterialTheme.typography.titleLarge)
            Text("선택한 경로: ${plan.kind.title}", style = MaterialTheme.typography.bodyLarge)
            Text("소요시간: ${formatMinutes(trip.scenarioElapsedSeconds)} (예시 시간)", style = MaterialTheme.typography.bodyLarge)
            Text("거리: ${formatKm(trip.progressMeters)}", style = MaterialTheme.typography.bodyLarge)
            val avoided = plan.avoidedZoneIds.mapNotNull { names[it] }
            val passed = plan.passedZoneIds.mapNotNull { names[it] }
            if (plan.kind == RouteKind.AVOIDANCE && avoided.isNotEmpty()) {
                Text("피한 구간: ${avoided.joinToString(", ")}", style = MaterialTheme.typography.bodyLarge)
            }
            if (passed.isNotEmpty()) {
                Text("지난 구간: ${passed.joinToString(", ")}", style = MaterialTheme.typography.bodyLarge)
            }
            Text("주의 구간 안내: ${trip.cueHistory.size}회", style = MaterialTheme.typography.bodyLarge)
            Text(
                if (trip.savedRecordId != null) "기록을 저장했어요" else "기록을 저장하는 중이에요",
                style = MaterialTheme.typography.bodyMedium,
                color = AnsimColors.TextSub,
            )
        }
        SecondaryButton("기록 보기", onClick = onHistory)

        SectionTitle("가족에게 이동 계획 알리기")
        Text("보낼 항목을 직접 골라 주세요. 처음에는 모두 꺼져 있어요.", style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
        val source = PlanShareSource(
            routeKind = plan.kind,
            destinationName = trip.destinationName,
            avoidedZones = (if (plan.kind == RouteKind.AVOIDANCE) plan.avoidedZoneIds else plan.passedZoneIds)
                .mapNotNull { id -> zones.firstOrNull { it.id == id }?.let { it.name to it.reasonText } },
        )
        PlanSharePanel(
            source = source,
            selection = settings?.planShare ?: PlanShareSelection(),
            onSelectionChange = { sel -> scope.launch { container.settingsRepository.setPlanShare(sel) } },
        )
        SecondaryButton("홈으로", onClick = ::goHome)
    }
}
