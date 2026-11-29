package com.idmlab.ansimgil.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idmlab.ansimgil.app.Routes
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.data.StartMode
import com.idmlab.ansimgil.domain.DemoScenario
import com.idmlab.ansimgil.domain.Place
import com.idmlab.ansimgil.domain.TripStateMachine
import com.idmlab.ansimgil.domain.TripState
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.OriginTag
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SecondaryButton
import com.idmlab.ansimgil.ui.SectionTitle

@Composable
fun HomeScreen(
    onWhereTo: () -> Unit,
    onCompare: () -> Unit,
    onZones: () -> Unit,
    onResumeDrive: () -> Unit,
    onDeparture: () -> Unit,
) {
    val container = appContainer()
    val zones by container.zoneRepository.zones.collectAsStateWithLifecycle(initialValue = emptyList())
    val trip by container.tripController.snapshot.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    var message by remember { mutableStateOf<String?>(null) }

    fun choose(place: Place) {
        if (place.id == DemoScenario.HOSPITAL.id) {
            container.planning.chooseDestination(place, place.name)
            onCompare()
        } else {
            message = "${place.name}은(는) 아직 예시 경로가 없어요. 예시 병원으로 연습해 보세요."
        }
    }

    ScreenColumn(title = "안녕하세요") {
        if (settings?.startMode == StartMode.DEMO) OriginTag("예시로 둘러보는 중")
        if (TripStateMachine.isActive(trip.state)) {
            InfoCard(container = AnsimColors.PrimaryContainer) {
                Text("진행 중인 모의주행이 있어요", style = MaterialTheme.typography.titleMedium)
                BigButton("모의주행으로 돌아가기", onClick = onResumeDrive)
            }
        } else if (trip.state == TripState.READY) {
            // 길안내 화면만 열고 출발하지 않은 주행은 '진행 중'으로 표시하지 않는다.
            InfoCard(container = AnsimColors.PrimaryContainer) {
                Text("출발 전인 모의주행이 있어요", style = MaterialTheme.typography.titleMedium)
                SecondaryButton("길안내 화면으로 가기", onClick = onResumeDrive)
            }
        }
        BigButton("어디로 갈까요?", onClick = onWhereTo, modifier = Modifier.heightIn(min = 88.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(DemoScenario.HOSPITAL to "병원", DemoScenario.MARKET to "시장", DemoScenario.HOME to "집").forEach { (place, label) ->
                OutlinedButton(
                    onClick = { choose(place) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 84.dp),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(2.dp, AnsimColors.CardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = AnsimColors.Surface, contentColor = AnsimColors.Text),
                ) { Text(label, style = MaterialTheme.typography.labelLarge) }
            }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = AnsimColors.Caution) }

        InfoCard(container = AnsimColors.Warm) {
            Text("출발 전 안내", style = MaterialTheme.typography.titleMedium)
            Text("해 지기 전에 도착하는 출발 시각과 오늘 컨디션을 확인해요.", style = MaterialTheme.typography.bodyMedium)
            SecondaryButton("출발 시간·컨디션 확인", onClick = onDeparture)
        }

        SectionTitle("내가 등록한 주의 구간")
        if (zones.isEmpty()) {
            Text("아직 등록한 구간이 없어요. 부담되는 길을 등록하면 다음 외출에서 피하거나 미리 안내해 드려요.",
                style = MaterialTheme.typography.bodyLarge)
        } else {
            zones.forEach { z ->
                InfoCard {
                    Text(z.name, style = MaterialTheme.typography.titleMedium)
                    Text("${z.reasonText} · 우회 ${if (z.avoidEnabled) "켜짐" else "꺼짐"} · 안내 ${if (z.guidanceEnabled) "켜짐" else "꺼짐"}",
                        style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
                }
            }
        }
        SecondaryButton("주의 구간 관리", onClick = onZones)
    }
}

@Composable
fun MoreScreen(onOpen: (String) -> Unit) {
    ScreenColumn(title = "더보기") {
        SectionTitle("운전 준비")
        SecondaryButton("주의 구간 관리", onClick = { onOpen(Routes.ZONES) })
        SecondaryButton("출발 시간·컨디션", onClick = { onOpen(Routes.DEPARTURE) })
        SecondaryButton("운전 약속", onClick = { onOpen(Routes.PLEDGES) })
        SecondaryButton("음성 관리", onClick = { onOpen(Routes.VOICE) })
        SectionTitle("서비스 안내")
        SecondaryButton("요금제 안내", onClick = { onOpen(Routes.SUBSCRIPTION) })
        SecondaryButton("안심 노력 혜택 구상", onClick = { onOpen(Routes.BENEFITS) })
        SecondaryButton("쉬운 주차장 (예시)", onClick = { onOpen(Routes.PARKING) })
        SecondaryButton("안전용품·이동 지원", onClick = { onOpen(Routes.STORE) })
        SectionTitle("앱")
        SecondaryButton("설정", onClick = { onOpen(Routes.SETTINGS) })
    }
}
