package com.idmlab.ansimgil.feature.history

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.domain.DataOrigin
import com.idmlab.ansimgil.domain.TripEndStatus
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.OriginTag
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.formatKm
import com.idmlab.ansimgil.ui.formatMinutes
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("M월 d일 (E) a h:mm", Locale.KOREAN)

@Composable
fun HistoryScreen() {
    val container = appContainer()
    val trips by container.tripRepository.trips.collectAsStateWithLifecycle(initialValue = emptyList())

    ScreenColumn(title = "내 기록") {
        if (trips.isEmpty()) {
            Text("아직 기록이 없어요. 모의주행을 마치면 여기에 남아요.", style = MaterialTheme.typography.bodyLarge)
        }
        trips.forEach { t ->
            InfoCard {
                OriginTag(if (t.origin == DataOrigin.SIMULATION) "모의주행 · 실제 운전 아님" else "실제 기록")
                Text(t.endedAt.atZone(container.clock.zone).format(dateFormat), style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
                Text("${t.destinationName} · ${t.routeKind.title}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${if (t.status == TripEndStatus.ARRIVED) "도착" else "중간 종료"} · ${formatKm(t.distanceMeters)} · ${formatMinutes(t.scenarioSeconds.toDouble())}(예시 시간)",
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (t.avoidedZoneNames.isNotEmpty()) Text("피한 구간: ${t.avoidedZoneNames.joinToString(", ")}", style = MaterialTheme.typography.bodyMedium)
                if (t.passedZoneNames.isNotEmpty()) Text("지난 구간: ${t.passedZoneNames.joinToString(", ")}", style = MaterialTheme.typography.bodyMedium)
                Text("주의 구간 안내 ${t.cueCount}회", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
