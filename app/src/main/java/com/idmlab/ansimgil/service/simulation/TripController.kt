package com.idmlab.ansimgil.service.simulation

import com.idmlab.ansimgil.data.TripRepository
import com.idmlab.ansimgil.domain.AppClock
import com.idmlab.ansimgil.domain.CautionZone
import com.idmlab.ansimgil.domain.DataOrigin
import com.idmlab.ansimgil.domain.Geometry
import com.idmlab.ansimgil.domain.GuidanceCue
import com.idmlab.ansimgil.domain.GuidanceEngine
import com.idmlab.ansimgil.domain.Maneuver
import com.idmlab.ansimgil.domain.PhraseId
import com.idmlab.ansimgil.domain.RestReminder
import com.idmlab.ansimgil.domain.RoutePlan
import com.idmlab.ansimgil.domain.SimulationMath
import com.idmlab.ansimgil.domain.TripEndStatus
import com.idmlab.ansimgil.domain.TripRecord
import com.idmlab.ansimgil.domain.TripState
import com.idmlab.ansimgil.domain.TripStateMachine
import com.idmlab.ansimgil.domain.VoiceChoice
import com.idmlab.ansimgil.service.audio.AudioService
import com.idmlab.ansimgil.service.audio.GuidanceVoice
import com.idmlab.ansimgil.service.audio.VoiceRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

data class TripSnapshot(
    val sessionId: String? = null,
    val state: TripState = TripState.IDLE,
    val plan: RoutePlan? = null,
    val destinationName: String = "",
    val progressMeters: Double = 0.0,
    val scenarioElapsedSeconds: Double = 0.0,
    val speed: Int = 10,
    val lastCue: GuidanceCue? = null,
    /** 마지막 안내 구간의 경로상 위치(m). 구간을 지나면 화면 안내를 내린다. */
    val lastCueZoneAlong: Double? = null,
    val cueHistory: List<GuidanceCue> = emptyList(),
    val startedAt: Instant? = null,
    val savedRecordId: String? = null,
    val guidanceTargetCount: Int = 0,
    val maneuvers: List<Maneuver> = emptyList(),
    /** 시연 도구로 더한 '이미 연속 운전한 시간'(초). 실제 운전 시간이 아니다. */
    val continuousOffsetSeconds: Double = 0.0,
    val restNoticeShown: Boolean = false,
) {
    val continuousDrivingSeconds: Double get() = continuousOffsetSeconds + scenarioElapsedSeconds

    val lengthMeters: Double get() = plan?.lengthMeters ?: 0.0
    val totalScenarioSeconds: Double get() = (plan?.minutes ?: 0) * 60.0
    val remainingMeters: Double get() = (lengthMeters - progressMeters).coerceAtLeast(0.0)
    val remainingScenarioSeconds: Double get() = (totalScenarioSeconds - scenarioElapsedSeconds).coerceAtLeast(0.0)
    val nextManeuver: Maneuver? get() = Geometry.nextManeuver(maneuvers, progressMeters)
}

/**
 * 모의주행의 원본 상태. 화면 재구성·회전과 무관하게 앱 범위에서 하나만 존재한다.
 * 모의주행 기록은 SIMULATION 출처로만 저장하고 실제 운전으로 표시하지 않는다.
 */
class TripController(
    private val scope: CoroutineScope,
    private val voice: GuidanceVoice,
    private val tripRepository: TripRepository,
    private val clock: AppClock,
) {
    private val _snapshot = MutableStateFlow(TripSnapshot())
    val snapshot: StateFlow<TripSnapshot> = _snapshot.asStateFlow()

    private var engine: GuidanceEngine? = null
    private var ticker: Job? = null
    private var preparedZones: List<CautionZone> = emptyList()

    fun prepare(plan: RoutePlan, zones: List<CautionZone>, destinationName: String, speed: Int) {
        stopTicker()
        voice.stopAll()
        val sessionId = UUID.randomUUID().toString()
        preparedZones = zones
        val targets = GuidanceEngine.targetsFor(plan.candidate.points, zones)
        engine = GuidanceEngine(sessionId, targets)
        _snapshot.value = TripSnapshot(
            sessionId = sessionId,
            state = TripState.READY,
            plan = plan,
            destinationName = destinationName,
            speed = speed,
            guidanceTargetCount = targets.size,
            maneuvers = Geometry.maneuvers(plan.candidate.points),
        )
    }

    fun start() {
        val s = _snapshot.value
        if (!TripStateMachine.canMove(s.state, TripState.RUNNING) || s.state != TripState.READY) return
        _snapshot.value = s.copy(state = TripState.RUNNING, startedAt = clock.now())
        voice.play(VoiceRequest("start-${s.sessionId}", PhraseId.TRIP_START, VoiceChoice.DEFAULT, AudioService.PRIORITY_GENERAL))
        startTicker()
    }

    fun pause() {
        val s = _snapshot.value
        if (s.state != TripState.RUNNING) return
        stopTicker()
        voice.stopAll()
        _snapshot.value = s.copy(state = TripState.PAUSED)
    }

    fun resume() {
        val s = _snapshot.value
        if (s.state != TripState.PAUSED) return
        _snapshot.value = s.copy(state = TripState.RUNNING)
        startTicker()
    }

    /** 주행 종료(중단). 시작한 주행이면 기록을 한 번 저장한다. */
    fun cancel() {
        val s = _snapshot.value
        if (!TripStateMachine.canMove(s.state, TripState.CANCELLED)) return
        stopTicker()
        voice.stopAll()
        _snapshot.value = s.copy(state = TripState.CANCELLED)
        if (s.startedAt != null) saveRecord(TripEndStatus.CANCELLED)
    }

    /** 같은 경로로 새 주행을 만든다. 진행률·발화 이력·대기 음성을 모두 초기화한다. */
    fun restart() {
        val s = _snapshot.value
        val plan = s.plan ?: return
        if (TripStateMachine.isActive(s.state)) cancel()
        prepare(plan, preparedZones, s.destinationName, s.speed)
        start()
    }

    fun clear() {
        stopTicker()
        voice.stopAll()
        engine = null
        _snapshot.value = TripSnapshot()
    }

    fun setSpeed(speed: Int) {
        _snapshot.update { it.copy(speed = speed) }
    }

    /** 앱이 화면에서 사라지면 일시정지한다. 복귀 후 사용자가 명시적으로 재개한다. */
    fun onAppBackground() {
        if (_snapshot.value.state == TripState.RUNNING) pause()
    }

    /** 시연 도구: 다음 안내 지점 바로 앞으로 이동. 지나간 안내를 만들지 않는다. */
    fun jumpToNextCue(): Boolean {
        val s = _snapshot.value
        val e = engine ?: return false
        if (!TripStateMachine.isActive(s.state)) return false
        val target = e.nextCuePoint(s.progressMeters) ?: return false
        voice.stopAll()
        _snapshot.value = s.copy(
            progressMeters = target,
            scenarioElapsedSeconds = SimulationMath.elapsedForProgress(target, s.totalScenarioSeconds, s.lengthMeters),
        )
        return true
    }

    /**
     * 시연 도구: 다음 주의 구간 150m 앞으로 위치를 크게 건너뛴다(위치 도약 확인용).
     * 건너뛴 1km·500m 안내는 엔진이 생략하고 지금 유효한 안내 하나만 낸다.
     */
    fun skipAheadPastCues(): Boolean {
        val s = _snapshot.value
        val e = engine ?: return false
        if (!TripStateMachine.isActive(s.state)) return false
        val target = e.skipAheadPoint(s.progressMeters) ?: return false
        voice.stopAll()
        _snapshot.value = s.copy(
            progressMeters = target,
            scenarioElapsedSeconds = SimulationMath.elapsedForProgress(target, s.totalScenarioSeconds, s.lengthMeters),
        )
        return true
    }

    /** 시연 도구: 연속 운전 2시간 직전으로 가정한다(가상 시간). 휴식 안내는 주행마다 한 번만 나온다. */
    fun simulateNearTwoHours(): Boolean {
        val s = _snapshot.value
        if (!TripStateMachine.isActive(s.state) || s.restNoticeShown) return false
        val target = RestReminder.CONTINUOUS_LIMIT_SECONDS - 10.0
        _snapshot.value = s.copy(continuousOffsetSeconds = (target - s.scenarioElapsedSeconds).coerceAtLeast(0.0))
        return true
    }

    private fun startTicker() {
        stopTicker()
        ticker = scope.launch {
            var last = System.nanoTime()
            while (isActive && _snapshot.value.state == TripState.RUNNING) {
                delay(TICK_MS)
                val now = System.nanoTime()
                val dtSec = (now - last) / 1_000_000_000.0
                last = now
                tick(dtSec)
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private fun tick(dtRealSeconds: Double) {
        val s = _snapshot.value
        if (s.state != TripState.RUNNING) return
        val e = engine ?: return
        // 한 틱이 너무 길면(기기 지연) 위치가 크게 도약하지 않도록 제한한다.
        val dt = dtRealSeconds.coerceIn(0.0, 0.5)
        val elapsed = (s.scenarioElapsedSeconds + dt * s.speed).coerceAtMost(s.totalScenarioSeconds)
        val progress = SimulationMath.progressMeters(elapsed, s.totalScenarioSeconds, s.lengthMeters)
        val cue = e.onProgress(progress)
        var next = s.copy(progressMeters = progress, scenarioElapsedSeconds = elapsed)
        if (RestReminder.shouldNotify(s.continuousDrivingSeconds, next.continuousDrivingSeconds, s.restNoticeShown)) {
            next = next.copy(restNoticeShown = true)
            val sessionId = s.sessionId
            voice.play(
                VoiceRequest(
                    key = "rest-$sessionId",
                    phraseId = PhraseId.REST_REMINDER,
                    choice = VoiceChoice.DEFAULT,
                    priority = AudioService.PRIORITY_GENERAL,
                    stillValid = { _snapshot.value.sessionId == sessionId && _snapshot.value.state == TripState.RUNNING },
                ),
            )
        }
        if (cue != null) {
            next = next.copy(
                lastCue = cue,
                lastCueZoneAlong = progress + cue.remainingMeters,
                cueHistory = next.cueHistory + cue,
            )
            val sessionId = s.sessionId
            voice.play(
                VoiceRequest(
                    key = cue.key,
                    phraseId = cue.phraseId,
                    choice = cue.voiceChoice,
                    priority = AudioService.PRIORITY_CAUTION,
                    stillValid = {
                        val cur = _snapshot.value
                        cur.sessionId == sessionId && cur.state == TripState.RUNNING
                    },
                ),
            )
        }
        if (progress >= s.lengthMeters - 0.01) {
            _snapshot.value = next.copy(state = TripState.ARRIVED, progressMeters = s.lengthMeters)
            voice.stopAll()
            voice.play(VoiceRequest("arrive-${s.sessionId}", PhraseId.ARRIVED, VoiceChoice.DEFAULT, AudioService.PRIORITY_CAUTION))
            saveRecord(TripEndStatus.ARRIVED)
        } else {
            _snapshot.value = next
        }
    }

    private fun saveRecord(status: TripEndStatus) {
        val s = _snapshot.value
        val plan = s.plan ?: return
        val sessionId = s.sessionId ?: return
        val started = s.startedAt ?: return
        val names = preparedZones.associate { it.id to it.name }
        val record = TripRecord(
            id = sessionId,
            routeKind = plan.kind,
            routeId = plan.candidate.id,
            destinationName = s.destinationName,
            distanceMeters = s.progressMeters,
            scenarioSeconds = s.scenarioElapsedSeconds.toLong(),
            startedAt = started,
            endedAt = clock.now(),
            status = status,
            origin = DataOrigin.SIMULATION,
            avoidedZoneNames = plan.avoidedZoneIds.mapNotNull { names[it] },
            passedZoneNames = plan.passedZoneIds.mapNotNull { names[it] },
            cueCount = s.cueHistory.size,
        )
        scope.launch {
            val saved = tripRepository.saveOnce(record, plan.candidate.points)
            if (saved) {
                _snapshot.update { if (it.sessionId == sessionId) it.copy(savedRecordId = sessionId) else it }
            }
        }
    }

    companion object {
        const val TICK_MS = 100L
    }
}
