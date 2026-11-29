package com.idmlab.ansimgil.feature.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.domain.Geometry
import com.idmlab.ansimgil.domain.RouteKind
import com.idmlab.ansimgil.domain.TripState
import com.idmlab.ansimgil.domain.TripStateMachine
import com.idmlab.ansimgil.domain.TurnDirection
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.AnsimDimens
import com.idmlab.ansimgil.ui.BigArrow
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.ConfirmDialog
import com.idmlab.ansimgil.ui.DiagramRoute
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.OriginTag
import com.idmlab.ansimgil.ui.RoadDiagram
import com.idmlab.ansimgil.ui.SecondaryButton
import com.idmlab.ansimgil.ui.formatDistance
import com.idmlab.ansimgil.ui.formatMinutes
import java.time.format.DateTimeFormatter

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("a h:mm", java.util.Locale.KOREAN)

/**
 * 길안내(모의주행) 화면. 탭을 감추고 운전에 필요한 정보만 보여준다.
 * 광고·상품·설정 편집을 넣지 않는다. 모의주행 제어 버튼은 예외로 둔다.
 */
@Composable
fun DriveScreen(onArrived: () -> Unit, onExit: () -> Unit) {
    val container = appContainer()
    val trip by container.tripController.snapshot.collectAsStateWithLifecycle()
    val speaking by container.audioService.speaking.collectAsStateWithLifecycle()
    var confirmExit by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var toolMessage by remember { mutableStateOf<String?>(null) }
    val controller = container.tripController

    LaunchedEffect(trip.state) {
        if (trip.state == TripState.ARRIVED) onArrived()
    }
    BackHandler(enabled = TripStateMachine.isActive(trip.state)) {
        controller.pause()
        confirmExit = true
    }

    val plan = trip.plan
    if (plan == null || trip.state == TripState.IDLE) {
        Column(Modifier.padding(AnsimDimens.ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("준비된 주행이 없어요", style = MaterialTheme.typography.headlineMedium)
            BigButton("홈으로", onClick = onExit)
        }
        return
    }

    val maneuver = trip.nextManeuver
    val toManeuver = ((maneuver?.alongMeters ?: trip.lengthMeters) - trip.progressMeters).coerceAtLeast(0.0)
    val direction = maneuver?.direction ?: TurnDirection.ARRIVE
    val actionText = when (direction) {
        TurnDirection.ARRIVE -> "${formatDistance(toManeuver)} 앞 목적지"
        else -> "${formatDistance(toManeuver)} 앞 ${direction.label}"
    }
    val cue = trip.lastCue
    // 화면의 안내 문장은 해당 구간을 지나기 전까지만 보여준다.
    val cueZoneAlong = trip.lastCueZoneAlong
    val cueVisible = cue != null && cue.sessionId == trip.sessionId &&
        cueZoneAlong != null && trip.progressMeters <= cueZoneAlong + 60.0
    val eta = trip.startedAt?.plusSeconds(trip.totalScenarioSeconds.toLong())?.atZone(container.clock.zone)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AnsimDimens.ScreenPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OriginTag("모의주행 · ${plan.kind.title} · 예시 도로")

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(AnsimColors.Primary, RoundedCornerShape(28.dp))
                .padding(20.dp),
        ) {
            BigArrow(direction, size = 112.dp, color = AnsimColors.OnPrimary)
            Spacer(Modifier.width(16.dp))
            Text(actionText, style = MaterialTheme.typography.headlineLarge, color = AnsimColors.OnPrimary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("남은 거리 ${formatDistance(trip.remainingMeters)}", style = MaterialTheme.typography.titleMedium)
            Text("남은 시간 약 ${formatMinutes(trip.remainingScenarioSeconds)}", style = MaterialTheme.typography.titleMedium)
            if (eta != null) Text("도착 예정 ${eta.format(timeFormat)} (예시 시간)", style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
        }

        if (cueVisible) {
            InfoCard(
                container = AnsimColors.CautionContainer,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text("! ${cue.zoneName}", style = MaterialTheme.typography.titleMedium, color = AnsimColors.Caution)
                Text(cue.text, style = MaterialTheme.typography.headlineMedium)
                val src = speaking?.takeIf { it.key == cue.key }?.source?.label
                if (src != null) Text("$src 재생 중", style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
            }
        } else if (plan.kind == RouteKind.AVOIDANCE && plan.avoidedZoneIds.isNotEmpty()) {
            InfoCard {
                Text("등록한 구간을 피해 가는 길이에요", style = MaterialTheme.typography.bodyLarge)
            }
        }

        if (trip.restNoticeShown) {
            InfoCard(container = AnsimColors.PrimaryContainer) {
                Text("두 시간 동안 운전했어요", style = MaterialTheme.typography.titleMedium)
                Text("안전한 곳에 멈춘 뒤 쉬어 가세요.", style = MaterialTheme.typography.bodyLarge)
                if (trip.continuousOffsetSeconds > 0) {
                    Text("시연용 가상 시간이에요", style = MaterialTheme.typography.bodySmall, color = AnsimColors.TextSub)
                }
            }
        }

        RoadDiagram(
            routes = listOf(
                DiagramRoute(
                    plan.candidate.points,
                    if (plan.kind == RouteKind.AVOIDANCE) AnsimColors.RouteDetour else AnsimColors.RouteBase,
                    dashed = plan.kind == RouteKind.BASELINE,
                    label = null,
                ),
            ),
            zones = emptyList(),
            carPosition = Geometry.pointAt(plan.candidate.points, trip.progressMeters),
            contentDescription = "현재 위치 그림. ${formatDistance(trip.remainingMeters)} 남았어요",
            height = 150.dp,
        )

        when (trip.state) {
            TripState.READY -> BigButton("출발하기", onClick = controller::start)
            TripState.RUNNING -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = controller::pause, modifier = Modifier.weight(1f).heightIn(min = AnsimDimens.ButtonHeight)) {
                    Text("잠시 멈춤", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(onClick = { controller.pause(); confirmExit = true }, modifier = Modifier.weight(1f).heightIn(min = AnsimDimens.ButtonHeight)) {
                    Text("주행 종료", style = MaterialTheme.typography.labelLarge)
                }
            }
            TripState.PAUSED -> {
                Text("멈춘 상태예요. 위치와 안내가 진행되지 않아요.", style = MaterialTheme.typography.bodyLarge)
                BigButton("다시 출발", onClick = controller::resume)
                SecondaryButton("주행 종료", onClick = { confirmExit = true })
            }
            TripState.CANCELLED -> {
                Text("주행을 종료했어요", style = MaterialTheme.typography.titleLarge)
                BigButton("처음부터 다시", onClick = controller::restart)
                SecondaryButton("홈으로", onClick = { controller.clear(); onExit() })
            }
            TripState.ARRIVED, TripState.IDLE -> Unit
        }
        if (trip.state != TripState.CANCELLED) {
            SecondaryButton("처음부터 다시", onClick = controller::restart)
        }

        Text("재생 속도 ${trip.speed}배 (설정에서 바꿀 수 있어요)", style = MaterialTheme.typography.bodySmall, color = AnsimColors.TextSub)
        TextButton(onClick = { showTools = !showTools }, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
            Text(if (showTools) "시연 도구 닫기" else "시연 도구", style = MaterialTheme.typography.labelMedium)
        }
        if (showTools) {
            InfoCard {
                Text("발표 시연용 도구예요.", style = MaterialTheme.typography.bodySmall, color = AnsimColors.TextSub)
                SecondaryButton("다음 안내 지점 직전으로 이동", onClick = {
                    toolMessage = if (controller.jumpToNextCue()) "다음 안내 지점 바로 앞으로 옮겼어요"
                    else "이 경로에서 남은 안내가 없어요"
                }, enabled = TripStateMachine.isActive(trip.state))
                SecondaryButton("주의 구간 바로 앞으로 건너뛰기", onClick = {
                    toolMessage = if (controller.skipAheadPastCues()) "구간 150m 앞으로 건너뛰었어요. 지나친 안내는 생략돼요"
                    else "이 경로에서 건너뛸 안내 지점이 없어요"
                }, enabled = TripStateMachine.isActive(trip.state))
                SecondaryButton("연속 운전 2시간 직전으로 가정", onClick = {
                    toolMessage = if (controller.simulateNearTwoHours()) "가상 시간으로 1시간 59분 50초 운전한 것으로 두었어요"
                    else "이번 주행에서는 이미 휴식 안내가 나왔거나 주행 중이 아니에요"
                }, enabled = TripStateMachine.isActive(trip.state))
                Text("안내 대상 구간 ${trip.guidanceTargetCount}곳 · 지금까지 안내 ${trip.cueHistory.size}회",
                    style = MaterialTheme.typography.bodySmall)
                toolMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Spacer(Modifier.fillMaxWidth().heightIn(min = 16.dp))
    }

    if (confirmExit) {
        ConfirmDialog(
            title = "주행 종료",
            message = "모의주행을 끝낼까요? 지금까지의 기록은 '종료한 주행'으로 남아요.",
            confirmText = "종료",
            onConfirm = {
                confirmExit = false
                controller.cancel()
            },
            onDismiss = { confirmExit = false },
        )
    }
}
