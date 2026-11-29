package com.idmlab.ansimgil.domain

/** 안내 문구. 같은 위치·같은 문장으로 기본 음성과 가족 녹음을 재생한다. */
enum class PhraseId(val text: String, val recordable: Boolean) {
    CAUTION_NOTICE_1KM("앞에 등록한 주의 구간이 있어요.", false),
    CAUTION_NEAR_INTERSECTION("곧 교차로예요. 미리 주변을 살펴 주세요.", false),
    CAUTION_NEAR_GENERAL("곧 주의 구간이에요. 미리 주변을 살펴 주세요.", false),
    CLOSE_NARROW_VIEW("앞에 시야가 좁은 교차로예요. 속도를 줄여 주세요.", true),
    CLOSE_LANE_CHANGE("앞에 차선 변경이 어려운 구간이에요. 미리 차선을 맞춰 주세요.", true),
    CLOSE_LEFT_TURN("앞에 좌회전이 부담되는 교차로예요. 천천히 살펴 주세요.", true),
    CLOSE_PARKING("앞에 주차가 어려운 곳이에요. 천천히 살펴 주세요.", true),
    CLOSE_CUSTOM("앞에 등록한 주의 구간이에요. 속도를 줄여 주세요.", true),
    TRIP_START("안내를 시작할게요.", false),
    ARRIVED("목적지에 도착했어요.", false),
    REST_REMINDER("두 시간 동안 운전했어요. 안전한 곳에 멈춘 뒤 쉬어 가세요.", false),
}

enum class GuidanceStage(val thresholdMeters: Double, val label: String) {
    NOTICE_1KM(1000.0, "1km 전"),
    NEAR_500M(500.0, "500m 전"),
    CLOSE_200M(200.0, "200m 전"),
}

/** 안내 거리·반복 설정. 조정 가능한 설정 자료로 분리한다. */
data class GuidanceConfig(
    val stages: List<GuidanceStage> = GuidanceStage.entries.toList(),
    /** 오래된 안내를 늦게 말하지 않도록 대기 안내의 유효 시간(실제 시간, ms). */
    val pendingTtlMillis: Long = 6_000,
)

data class GuidanceTarget(
    val zoneId: String,
    val zoneName: String,
    val reason: ZoneReason,
    /** 경로를 따라 잰 구간 위치(m). */
    val alongMeters: Double,
    val voiceChoice: VoiceChoice,
)

data class GuidanceCue(
    val sessionId: String,
    val zoneId: String,
    val zoneName: String,
    val stage: GuidanceStage,
    val phraseId: PhraseId,
    val voiceChoice: VoiceChoice,
    val remainingMeters: Double,
) {
    val key: String get() = cueKey(sessionId, zoneId, stage)
    val text: String get() = phraseId.text
}

fun cueKey(sessionId: String, zoneId: String, stage: GuidanceStage): String = "$sessionId|$zoneId|${stage.name}"

object GuidancePhrases {
    fun phraseFor(stage: GuidanceStage, reason: ZoneReason): PhraseId = when (stage) {
        GuidanceStage.NOTICE_1KM -> PhraseId.CAUTION_NOTICE_1KM
        GuidanceStage.NEAR_500M -> when (reason) {
            ZoneReason.NARROW_VIEW, ZoneReason.LEFT_TURN -> PhraseId.CAUTION_NEAR_INTERSECTION
            else -> PhraseId.CAUTION_NEAR_GENERAL
        }
        GuidanceStage.CLOSE_200M -> closePhrase(reason)
    }

    fun closePhrase(reason: ZoneReason): PhraseId = when (reason) {
        ZoneReason.NARROW_VIEW -> PhraseId.CLOSE_NARROW_VIEW
        ZoneReason.LANE_CHANGE -> PhraseId.CLOSE_LANE_CHANGE
        ZoneReason.LEFT_TURN -> PhraseId.CLOSE_LEFT_TURN
        ZoneReason.PARKING -> PhraseId.CLOSE_PARKING
        ZoneReason.CUSTOM -> PhraseId.CLOSE_CUSTOM
    }

    /** 1km·500m는 기본 음성, 200m는 운전자가 고른 음성. */
    fun voiceFor(stage: GuidanceStage, zoneChoice: VoiceChoice): VoiceChoice =
        if (stage == GuidanceStage.CLOSE_200M) zoneChoice else VoiceChoice.DEFAULT
}

/**
 * 경로 진행에 따른 주의 구간 안내 계산. Compose·Android 오디오에 의존하지 않는다.
 *
 * 규칙
 * - 선택 경로를 따라 남은 거리로 판단한다. 경로에 없는 구간(우회한 구간)은 대상이 아니다.
 * - sessionId·구간·단계 조합마다 한 번만 낸다. 경계에서 위치가 흔들려도 반복하지 않는다.
 * - 여러 단계를 한 번에 넘으면 지난 단계는 생략하고 현재 가장 가까운 유효 단계만 낸다.
 * - 한 번에 하나만 낸다. 여러 구간이 동시에 해당하면 가장 가까운 구간을 우선한다.
 */
class GuidanceEngine(
    val sessionId: String,
    val targets: List<GuidanceTarget>,
    private val config: GuidanceConfig = GuidanceConfig(),
) {
    private val fired = mutableSetOf<String>()

    val firedKeys: Set<String> get() = fired

    fun onProgress(progressMeters: Double, offRoute: Boolean = false): GuidanceCue? {
        if (offRoute) return null
        var best: Pair<GuidanceTarget, GuidanceStage>? = null
        var bestRemaining = Double.MAX_VALUE
        for (t in targets) {
            val remaining = t.alongMeters - progressMeters
            if (remaining < 0) continue
            val stage = currentStage(remaining) ?: continue
            if (cueKey(sessionId, t.zoneId, stage) in fired) continue
            if (remaining < bestRemaining) {
                best = t to stage
                bestRemaining = remaining
            }
        }
        val (target, stage) = best ?: return null
        markFiredThrough(target.zoneId, stage)
        return GuidanceCue(
            sessionId = sessionId,
            zoneId = target.zoneId,
            zoneName = target.zoneName,
            stage = stage,
            phraseId = GuidancePhrases.phraseFor(stage, target.reason),
            voiceChoice = GuidancePhrases.voiceFor(stage, target.voiceChoice),
            remainingMeters = bestRemaining,
        )
    }

    /** 남은 거리에서 가장 가까운(문턱이 가장 작은) 유효 단계. */
    private fun currentStage(remaining: Double): GuidanceStage? =
        config.stages.filter { remaining <= it.thresholdMeters }.minByOrNull { it.thresholdMeters }

    /** 이 단계와 그보다 먼 단계는 모두 지난 것으로 처리한다. */
    private fun markFiredThrough(zoneId: String, stage: GuidanceStage) {
        config.stages.filter { it.thresholdMeters >= stage.thresholdMeters }
            .forEach { fired += cueKey(sessionId, zoneId, it) }
    }

    /** 시연 도구: 아직 나오지 않은 다음 안내 지점(문턱) 바로 앞의 진행 거리. */
    fun nextCuePoint(progressMeters: Double, leadMeters: Double = 40.0): Double? {
        var bestPoint: Double? = null
        for (t in targets) {
            for (s in config.stages) {
                if (cueKey(sessionId, t.zoneId, s) in fired) continue
                val point = t.alongMeters - s.thresholdMeters - leadMeters
                if (point > progressMeters && (bestPoint == null || point < bestPoint)) bestPoint = point
            }
        }
        return bestPoint
    }

    /**
     * 시연 도구(위치 도약 확인): 가장 가까운 단계 안내가 아직 남은 앞쪽 구간에서
     * 구간까지 [remainingMeters] 남은 진행 거리. 여러 안내 지점을 한 번에 넘기는 데 쓴다.
     */
    fun skipAheadPoint(progressMeters: Double, remainingMeters: Double = 150.0): Double? {
        val closest = config.stages.minByOrNull { it.thresholdMeters } ?: return null
        return targets
            .filter { cueKey(sessionId, it.zoneId, closest) !in fired }
            .map { it.alongMeters - remainingMeters }
            .filter { it > progressMeters }
            .minOrNull()
    }

    companion object {
        /** 선택 경로 위에 있고 안내가 켜진 구간만 대상으로 만든다. */
        fun targetsFor(route: List<DiagramPoint>, zones: List<CautionZone>): List<GuidanceTarget> =
            zones.mapNotNull { z ->
                if (!z.guidanceEnabled) return@mapNotNull null
                val c = z.diagramPoint ?: return@mapNotNull null
                val proj = Geometry.project(route, c)
                if (proj.distanceMeters > z.radiusMeters) return@mapNotNull null
                GuidanceTarget(z.id, z.name, z.reason, proj.alongMeters, z.voiceChoice)
            }
    }
}
