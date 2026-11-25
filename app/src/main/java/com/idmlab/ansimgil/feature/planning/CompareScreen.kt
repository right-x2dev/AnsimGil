package com.idmlab.ansimgil.feature.planning

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.domain.AvoidanceStatus
import com.idmlab.ansimgil.domain.CautionZone
import com.idmlab.ansimgil.domain.RoutePlan
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.DiagramRoute
import com.idmlab.ansimgil.ui.DiagramZone
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.OriginTag
import com.idmlab.ansimgil.ui.RoadDiagram
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SecondaryButton
import com.idmlab.ansimgil.ui.formatKm
import kotlinx.coroutines.launch

@Composable
fun CompareScreen(
    onBack: () -> Unit,
    onDrive: () -> Unit,
    onAddZone: () -> Unit,
    onChangeDestination: () -> Unit,
    onDeparture: () -> Unit,
) {
    val container = appContainer()
    val vm: CompareViewModel = viewModel(factory = viewModelFactory { initializer { CompareViewModel(container) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    fun go(plan: RoutePlan, zones: List<CautionZone>, label: String) {
        scope.launch {
            vm.choose(plan, zones, label)
            onDrive()
        }
    }

    ScreenColumn(title = "경로 비교", onBack = onBack) {
        when (val s = state) {
            CompareUiState.Loading -> Text("경로를 살펴보는 중이에요", style = MaterialTheme.typography.bodyLarge)
            CompareUiState.NoDestination -> {
                Text("먼저 목적지를 골라 주세요.", style = MaterialTheme.typography.bodyLarge)
                BigButton("목적지 고르기", onClick = onChangeDestination)
            }
            is CompareUiState.NoRoute -> {
                Text(s.message, style = MaterialTheme.typography.bodyLarge)
                BigButton("목적지 바꾸기", onClick = onChangeDestination)
            }
            is CompareUiState.Ready -> {
                val cmp = s.comparison
                val names = s.zones.associate { it.id to it.name }
                val avoid = cmp.avoidance
                Text("${s.destinationLabel}까지", style = MaterialTheme.typography.titleLarge)
                OriginTag("예시 도로 · 예시 소요시간(교통 예측 아님)")
                SecondaryButton("출발 시간·컨디션 확인", onClick = onDeparture)

                val routes = buildList {
                    add(DiagramRoute(cmp.baseline.candidate.points, AnsimColors.RouteBase, dashed = true, label = "기존"))
                    if (avoid is AvoidanceStatus.Found) {
                        add(DiagramRoute(avoid.plan.candidate.points, AnsimColors.RouteDetour, dashed = false, label = "우회"))
                    }
                }
                val diagramZones = s.zones.mapNotNull { z ->
                    z.diagramPoint?.let { DiagramZone(it, z.radiusMeters, z.name, active = z.avoidEnabled || z.guidanceEnabled) }
                }
                RoadDiagram(
                    routes = routes,
                    zones = diagramZones,
                    contentDescription = "경로 그림. 점선은 기존 경로, 실선은 등록 구간 우회 경로예요",
                    height = 230.dp,
                )

                RouteCard(
                    plan = cmp.baseline,
                    lines = buildList {
                        val passed = cmp.baseline.passedZoneIds.mapNotNull { names[it] }
                        add(if (passed.isEmpty()) "지나는 등록 구간: 없음" else "지나는 등록 구간: ${passed.joinToString(", ")}")
                    },
                    buttonText = "기존 경로로 가기",
                    onSelect = { go(cmp.baseline, s.zones, s.destinationLabel) },
                )

                when (avoid) {
                    is AvoidanceStatus.Found -> RouteCard(
                        plan = avoid.plan,
                        lines = listOf(
                            "추가 시간: ${avoid.extraMinutes}분 · 추가 거리: ${formatKm(avoid.extraMeters)}",
                            "피하는 구간: ${cmp.zonesToAvoid.joinToString(", ") { it.name }}",
                        ),
                        buttonText = "우회 경로로 가기",
                        onSelect = { go(avoid.plan, s.zones, s.destinationLabel) },
                    )
                    AvoidanceStatus.NotFound -> InfoCard(container = AnsimColors.CautionContainer) {
                        Text("이 구간을 피하는 경로를 찾지 못했어요", style = MaterialTheme.typography.titleMedium)
                        Text("피하려는 구간: ${cmp.zonesToAvoid.joinToString(", ") { it.name }}", style = MaterialTheme.typography.bodyMedium)
                        SecondaryButton("기존 경로 보기", onClick = { go(cmp.baseline, s.zones, s.destinationLabel) })
                        SecondaryButton("목적지 바꾸기", onClick = onChangeDestination)
                    }
                    AvoidanceStatus.NotNeeded -> InfoCard {
                        Text(
                            if (s.zones.any { it.avoidEnabled }) "피하도록 등록한 구간이 이 경로에 없어요."
                            else "피하도록 설정한 주의 구간이 없어요.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        SecondaryButton("주의 구간 등록", onClick = onAddZone)
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteCard(plan: RoutePlan, lines: List<String>, buttonText: String, onSelect: () -> Unit) {
    InfoCard {
        Text(plan.kind.title, style = MaterialTheme.typography.titleLarge)
        Text("${plan.minutes}분 · ${formatKm(plan.lengthMeters)}", style = MaterialTheme.typography.headlineMedium)
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        BigButton(buttonText, onClick = onSelect)
    }
}
