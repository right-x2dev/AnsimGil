package com.idmlab.ansimgil.feature.family

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.domain.RouteKind
import com.idmlab.ansimgil.domain.TripEndStatus
import com.idmlab.ansimgil.service.report.PlanShareSelection
import com.idmlab.ansimgil.service.report.PlanShareSource
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SectionTitle
import kotlinx.coroutines.launch

/** 가족 공유. 운전자만 공유 항목을 바꿀 수 있고 기본값은 모두 꺼짐이다. 원격 전송은 하지 않는다. */
@Composable
fun FamilyScreen() {
    val container = appContainer()
    val trips by container.tripRepository.trips.collectAsStateWithLifecycle(initialValue = emptyList())
    val zones by container.zoneRepository.zones.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()

    ScreenColumn(title = "가족 공유") {
        Text(
            "가족에게 보낼 내용은 내가 정해요. 앱이 자동으로 보내지 않고, 공유하기를 눌렀을 때만 내가 고른 곳으로 보내요.",
            style = MaterialTheme.typography.bodyLarge,
        )
        SectionTitle("최근 이동 계획")
        val last = trips.firstOrNull { it.status == TripEndStatus.ARRIVED }
        if (last == null) {
            Text("아직 도착한 주행이 없어요. 모의주행을 마치면 계획을 공유할 수 있어요.",
                style = MaterialTheme.typography.bodyLarge, color = AnsimColors.TextSub)
            return@ScreenColumn
        }
        val related = if (last.routeKind == RouteKind.AVOIDANCE) last.avoidedZoneNames else last.passedZoneNames
        val source = PlanShareSource(
            routeKind = last.routeKind,
            destinationName = last.destinationName,
            avoidedZones = related.map { name ->
                name to (zones.firstOrNull { it.name == name }?.reasonText ?: "이유 정보 없음")
            },
        )
        PlanSharePanel(
            source = source,
            selection = settings?.planShare ?: PlanShareSelection(),
            onSelectionChange = { sel -> scope.launch { container.settingsRepository.setPlanShare(sel) } },
        )
    }
}
