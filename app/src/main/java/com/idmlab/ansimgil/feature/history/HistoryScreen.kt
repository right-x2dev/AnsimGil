package com.idmlab.ansimgil.feature.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.domain.BaselineCalculator
import com.idmlab.ansimgil.domain.BaselineComparison
import com.idmlab.ansimgil.domain.ConditionQuestion
import com.idmlab.ansimgil.domain.DataOrigin
import com.idmlab.ansimgil.domain.ExampleRecords
import com.idmlab.ansimgil.domain.TripEndStatus
import com.idmlab.ansimgil.service.report.ShareComposer
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.OriginTag
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SectionTitle
import com.idmlab.ansimgil.ui.formatKm
import com.idmlab.ansimgil.ui.formatMinutes
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("M월 d일 (E) a h:mm", Locale.KOREAN)
private val dayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("M월 d일", Locale.KOREAN)

@Composable
fun HistoryScreen() {
    val container = appContainer()
    val trips by container.tripRepository.trips.collectAsStateWithLifecycle(initialValue = emptyList())
    val conditions by container.conditionRepository.recent.collectAsStateWithLifecycle(initialValue = emptyList())
    val measured = trips.filter { it.origin == DataOrigin.MEASURED }
    val simulated = trips.filter { it.origin == DataOrigin.SIMULATION }

    ScreenColumn(title = "내 기록") {
        SectionTitle("개인 기준선")
        InfoCard {
            OriginTag("실제 기록")
            if (measured.isEmpty()) {
                Text("기록을 모으는 중이에요.", style = MaterialTheme.typography.titleMedium)
                Text("실제 위치를 연결한 뒤 첫 기록일부터 30일을 내 기준선으로 삼아요. 모의주행은 기준선에 넣지 않아요.",
                    style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
            } else {
                val first = measured.minOf { it.startedAt }.atZone(container.clock.zone).toLocalDate()
                val period = BaselineCalculator.baselinePeriod(first)
                Text("기준선 기간: ${period?.start?.format(dayFormat)} ~ ${period?.endInclusive?.format(dayFormat)}",
                    style = MaterialTheme.typography.bodyLarge)
            }
        }

        SectionTitle("예시 자료로 보는 비교")
        ExampleComparisonCard(today = container.clock.now().atZone(container.clock.zone).toLocalDate())

        SectionTitle("모의주행 기록")
        if (simulated.isEmpty()) {
            Text("아직 기록이 없어요. 모의주행을 마치면 여기에 남아요.", style = MaterialTheme.typography.bodyLarge)
        } else {
            Text("모의주행 ${simulated.size}회 · ${formatKm(simulated.sumOf { it.distanceMeters })}",
                style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
        }
        simulated.forEach { t ->
            InfoCard {
                OriginTag("모의주행 · 실제 운전 아님")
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

        SectionTitle("컨디션 체크")
        if (conditions.isEmpty()) {
            Text("아직 기록이 없어요. 출발 준비에서 30초 체크를 할 수 있어요.", style = MaterialTheme.typography.bodyLarge)
        }
        conditions.take(5).forEach { c ->
            InfoCard {
                OriginTag("직접 답한 내용")
                Text(c.createdAt.atZone(container.clock.zone).format(dateFormat), style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
                if (c.answers.skipped) {
                    Text("건너뛰었어요", style = MaterialTheme.typography.bodyLarge)
                } else {
                    ConditionQuestion.entries.forEach { q ->
                        val a = c.answers.answers[q]
                        Text("${q.text} ${a?.let { q.options.getOrNull(it) } ?: "답하지 않음"}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExampleComparisonCard(today: LocalDate) {
    val cmp = BaselineCalculator.compare(ExampleRecords.previousFor(today), ExampleRecords.recentFor(today))
    InfoCard {
        OriginTag("예시 자료 · 실제 기록 아님")
        if (cmp !is BaselineComparison.Compared) {
            Text("출처가 달라 비교하지 않아요", style = MaterialTheme.typography.bodyLarge)
            return@InfoCard
        }
        val p = cmp.previous
        val r = cmp.recent
        Text("${p.label} ${p.start.format(dayFormat)}~${p.endInclusive.format(dayFormat)} · ${p.distanceKm.toInt()}km",
            style = MaterialTheme.typography.bodyMedium)
        Text("${r.label} ${r.start.format(dayFormat)}~${r.endInclusive.format(dayFormat)} · ${r.distanceKm.toInt()}km",
            style = MaterialTheme.typography.bodyMedium)
        val maxRate = cmp.metrics.maxOf { maxOf(it.previousPer100 ?: 0.0, it.recentPer100 ?: 0.0) }.coerceAtLeast(1.0)
        cmp.metrics.forEach { m ->
            Text("${m.name} (100km당)", style = MaterialTheme.typography.titleMedium)
            Bar("이전", m.previousPer100, maxRate, AnsimColors.Outline, "${m.previousCount}회")
            Bar("최근", m.recentPer100, maxRate, AnsimColors.Primary, "${m.recentCount}회")
            Text(ShareComposer.describeChange(m.change, m.previousPer100, m.recentPer100), style = MaterialTheme.typography.bodyLarge)
        }
        val pn = p.nightRatio
        val rn = r.nightRatio
        if (pn != null && rn != null) {
            Text("야간 주행 비율: ${(pn * 100).toInt()}% → ${(rn * 100).toInt()}%", style = MaterialTheme.typography.bodyLarge)
        }
        Text("본인의 이전 기록과만 비교해요. 다른 운전자와 비교하거나 운전 능력을 판정하지 않아요.",
            style = MaterialTheme.typography.bodySmall, color = AnsimColors.TextSub)
    }
}

@Composable
private fun Bar(label: String, value: Double?, max: Double, color: Color, countText: String) {
    val text = if (value == null) "$label 자료 없음" else "$label ${"%.1f".format(value)}회 ($countText)"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = text },
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(48.dp))
        Column(Modifier.weight(1f)) {
            val fraction = ((value ?: 0.0) / max).toFloat().coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                    .height(18.dp)
                    .background(color),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(if (value == null) "-" else "%.1f".format(value), style = MaterialTheme.typography.bodyMedium)
    }
}
