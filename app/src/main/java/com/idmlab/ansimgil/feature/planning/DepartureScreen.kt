package com.idmlab.ansimgil.feature.planning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.domain.ConditionQuestion
import com.idmlab.ansimgil.domain.DepartureAdvice
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.AnsimDimens
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.OriginTag
import com.idmlab.ansimgil.ui.RadioRow
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SecondaryButton
import com.idmlab.ansimgil.ui.SectionTitle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val hm: DateTimeFormatter = DateTimeFormatter.ofPattern("M월 d일 a h:mm", Locale.KOREAN)
private val hOnly: DateTimeFormatter = DateTimeFormatter.ofPattern("a h시", Locale.KOREAN)

@Composable
fun DepartureScreen(onBack: () -> Unit, onCompare: () -> Unit) {
    val container = appContainer()
    val vm: DepartureViewModel = viewModel(factory = viewModelFactory { initializer { DepartureViewModel(container) } })
    val s by vm.state.collectAsStateWithLifecycle()
    val zone = container.clock.zone
    fun f(t: Instant) = t.atZone(zone).format(hm)

    ScreenColumn(title = "출발 준비", onBack = onBack) {
        if (s.loading) {
            Text("불러오는 중이에요", style = MaterialTheme.typography.bodyLarge)
            return@ScreenColumn
        }
        s.message?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = AnsimColors.Primary) }

        SectionTitle("1. 언제 출발할까요?")
        if (s.routeMinutes > 0) {
            Text("${s.destinationLabel} · ${s.routeTitle} ${s.routeMinutes}분 기준 (예시 소요시간)",
                style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
        }
        Text("${f(s.departure)} 출발", style = MaterialTheme.typography.headlineMedium)
        s.result?.let { Text("${f(it.advice.arrival)} 도착 예정", style = MaterialTheme.typography.titleMedium) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(-10L to "-10분", 10L to "+10분", 60L to "+1시간").forEach { (m, label) ->
                OutlinedButton(onClick = { vm.shift(m) }, modifier = Modifier.weight(1f).heightIn(min = AnsimDimens.MinTouch)) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        SecondaryButton("지금 출발로 맞추기", onClick = vm::setNow)

        s.result?.let { r ->
            AdviceCard(r.advice, zone, f = ::fmt, onApply = vm::setDeparture)
            InfoCard {
                OriginTag(if (r.weatherIsExample) "예시 날씨" else "날씨")
                if (r.advice is DepartureAdvice.NoWeather) {
                    Text("날씨 정보를 가져오지 못했어요", style = MaterialTheme.typography.bodyLarge)
                } else {
                    s.sunset?.let { Text("해 지는 시각 ${f(it)}", style = MaterialTheme.typography.bodyLarge) }
                    val rain = r.precipitationDuringTrip
                    if (rain.isNullOrEmpty()) {
                        Text("가는 동안 비·눈 예보는 없어요", style = MaterialTheme.typography.bodyLarge)
                    } else {
                        Text("가는 동안 비·눈 예보가 있어요 (${rain.joinToString(", ") { it.atZone(zone).format(hOnly) }})",
                            style = MaterialTheme.typography.bodyLarge, color = AnsimColors.Caution)
                    }
                    r.weatherObservedAt?.let {
                        Text("자료 시각 ${f(it)}", style = MaterialTheme.typography.bodySmall, color = AnsimColors.TextSub)
                    }
                }
            }
        }

        SectionTitle("2. 30초 컨디션 체크")
        Text("답은 기록용이에요. 몸 상태를 판정하지 않아요.", style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
        ConditionQuestion.entries.forEach { q ->
            Text(q.text, style = MaterialTheme.typography.titleMedium)
            q.options.forEachIndexed { i, label ->
                RadioRow(label, selected = s.answers[q] == i, onSelect = { vm.answer(q, i) })
            }
        }
        val saved = s.conditionSaved
        if (saved != null && saved.suggestRest) {
            InfoCard(container = AnsimColors.CautionContainer) {
                Text("오늘은 충분히 쉬고 나중에 출발하는 것도 좋아요.", style = MaterialTheme.typography.bodyLarge)
                Text("가족과 함께 가거나 다른 이동 방법도 생각해 보세요.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        BigButton("컨디션 저장", onClick = { vm.saveCondition(skip = false) }, enabled = s.answers.values.any { it != null })
        SecondaryButton("이번에는 건너뛰기", onClick = { vm.saveCondition(skip = true) })

        if (s.routeMinutes > 0) {
            SecondaryButton("경로 비교로 가기", onClick = onCompare)
        }
    }
}

private fun fmt(t: Instant, zone: ZoneId): String = t.atZone(zone).format(hm)

@Composable
private fun AdviceCard(
    advice: DepartureAdvice,
    zone: ZoneId,
    f: (Instant, ZoneId) -> String,
    onApply: (Instant) -> Unit,
) {
    when (advice) {
        is DepartureAdvice.Fine -> InfoCard(container = AnsimColors.PrimaryContainer) {
            Text("해 지기 30분 전까지 도착해요", style = MaterialTheme.typography.titleMedium)
        }
        is DepartureAdvice.LeaveEarlier -> InfoCard(container = AnsimColors.CautionContainer) {
            Text("지금 계획이면 해 질 무렵 도착해요", style = MaterialTheme.typography.titleMedium)
            Text("${advice.minutesEarlier}분 일찍, ${f(advice.recommended, zone)}에 출발하면 밝을 때 도착해요.",
                style = MaterialTheme.typography.bodyLarge)
            SecondaryButton("이 시각으로 바꾸기", onClick = { onApply(advice.recommended) })
        }
        is DepartureAdvice.LeaveLater -> InfoCard(container = AnsimColors.CautionContainer) {
            Text("해 뜨기 전이에요", style = MaterialTheme.typography.titleMedium)
            Text("${f(advice.recommended, zone)} 이후에 출발하면 밝을 때 운전할 수 있어요.", style = MaterialTheme.typography.bodyLarge)
            SecondaryButton("이 시각으로 바꾸기", onClick = { onApply(advice.recommended) })
        }
        is DepartureAdvice.TooLateToday -> InfoCard(container = AnsimColors.CautionContainer) {
            Text("오늘은 해 지기 전 도착이 어려워요", style = MaterialTheme.typography.titleMedium)
            Text("다른 시간대도 살펴보세요.", style = MaterialTheme.typography.bodyLarge)
        }
        is DepartureAdvice.NoWeather -> InfoCard {
            Text(advice.reason, style = MaterialTheme.typography.titleMedium)
            Text("해 지는 시각을 알 수 없어 출발 시각을 추천하지 않아요.", style = MaterialTheme.typography.bodyLarge)
        }
    }
}
