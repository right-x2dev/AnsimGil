package com.idmlab.ansimgil.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidanceEngineTest {
    private val j01 = zone("J01", 6000.0, 0.0, voice = VoiceChoice.FAMILY)

    private fun engine(route: RouteCandidate, zones: List<CautionZone>, session: String = "s1") =
        GuidanceEngine(session, GuidanceEngine.targetsFor(route.points, zones))

    /** 진행 거리를 step(m) 간격으로 움직이며 나온 안내를 모은다. */
    private fun drive(e: GuidanceEngine, length: Double, step: Double): List<GuidanceCue> {
        val out = mutableListOf<GuidanceCue>()
        var p = 0.0
        while (p <= length) {
            e.onProgress(p)?.let { out += it }
            p += step
        }
        return out
    }

    @Test
    fun t06_detour_route_never_emits_j01_guidance() {
        val e = engine(DemoScenario.R02, listOf(j01))
        assertTrue(e.targets.isEmpty())
        assertTrue(drive(e, 9500.0, 5.0).isEmpty())
    }

    @Test
    fun t07_baseline_emits_each_stage_once_in_order() {
        val e = engine(DemoScenario.R01, listOf(j01))
        val cues = drive(e, 8200.0, 5.0)
        assertEquals(listOf(GuidanceStage.NOTICE_1KM, GuidanceStage.NEAR_500M, GuidanceStage.CLOSE_200M), cues.map { it.stage })
        assertEquals(PhraseId.CAUTION_NOTICE_1KM, cues[0].phraseId)
        assertEquals(PhraseId.CAUTION_NEAR_INTERSECTION, cues[1].phraseId)
        assertEquals(PhraseId.CLOSE_NARROW_VIEW, cues[2].phraseId)
        // 1km·500m는 기본 음성, 200m는 운전자가 고른 가족 음성
        assertEquals(VoiceChoice.DEFAULT, cues[0].voiceChoice)
        assertEquals(VoiceChoice.DEFAULT, cues[1].voiceChoice)
        assertEquals(VoiceChoice.FAMILY, cues[2].voiceChoice)
    }

    @Test
    fun guidance_off_means_no_cues_even_on_baseline() {
        val e = engine(DemoScenario.R01, listOf(j01.copy(guidanceEnabled = false)))
        assertTrue(drive(e, 8200.0, 5.0).isEmpty())
    }

    @Test
    fun scene_b_avoid_off_guidance_on_emits_on_baseline() {
        val e = engine(DemoScenario.R01, listOf(j01.copy(avoidEnabled = false)))
        assertEquals(3, drive(e, 8200.0, 5.0).size)
    }

    @Test
    fun t07_jitter_around_threshold_does_not_repeat() {
        val e = engine(DemoScenario.R01, listOf(j01))
        // 구간 위치 6000, 200m 경계 = 5800
        assertNotNull(e.onProgress(5010.0)) // 1km
        assertNotNull(e.onProgress(5500.0)) // 500m
        assertNotNull(e.onProgress(5801.0)) // 200m
        assertNull(e.onProgress(5799.0)) // 뒤로 흔들림: 500m 다시 안 나옴
        assertNull(e.onProgress(5802.0))
        assertNull(e.onProgress(5799.5))
    }

    @Test
    fun t08_big_jump_emits_only_closest_valid_stage() {
        val e = engine(DemoScenario.R01, listOf(j01))
        assertNull(e.onProgress(1000.0))
        val cue = e.onProgress(5850.0) // 남은 150m: 1km·500m는 생략
        assertNotNull(cue)
        assertEquals(GuidanceStage.CLOSE_200M, cue!!.stage)
        assertNull(e.onProgress(5900.0))
        assertNull(e.onProgress(6100.0))
        assertEquals(3, e.firedKeys.size)
    }

    @Test
    fun jump_past_zone_emits_nothing() {
        val e = engine(DemoScenario.R01, listOf(j01))
        assertNull(e.onProgress(6500.0))
    }

    @Test
    fun new_session_resets_history() {
        val e1 = engine(DemoScenario.R01, listOf(j01), "s1")
        assertEquals(3, drive(e1, 8200.0, 5.0).size)
        val e2 = engine(DemoScenario.R01, listOf(j01), "s2")
        assertEquals(3, drive(e2, 8200.0, 5.0).size)
        assertFalse(e1.firedKeys.intersect(e2.firedKeys).isNotEmpty())
    }

    @Test
    fun two_zones_closest_first_one_at_a_time() {
        val a = zone("A", 5000.0, 0.0)
        val b = zone("B", 5300.0, 0.0)
        val e = engine(DemoScenario.R01, listOf(a, b))
        val first = e.onProgress(4850.0) // A 남은 150, B 남은 450
        assertEquals("A", first!!.zoneId)
        val second = e.onProgress(4851.0) // 다음 틱에 B의 현재 유효 단계
        assertEquals("B", second!!.zoneId)
        assertEquals(GuidanceStage.NEAR_500M, second.stage)
    }

    @Test
    fun off_route_suppresses_guidance() {
        val e = engine(DemoScenario.R01, listOf(j01))
        assertNull(e.onProgress(5850.0, offRoute = true))
        assertNotNull(e.onProgress(5850.0, offRoute = false))
    }

    @Test
    fun next_cue_point_is_just_before_threshold() {
        val e = engine(DemoScenario.R01, listOf(j01))
        assertEquals(4960.0, e.nextCuePoint(0.0)!!, 1e-6)
        assertNotNull(e.onProgress(5010.0))
        assertEquals(5460.0, e.nextCuePoint(5010.0)!!, 1e-6)
        val r02 = engine(DemoScenario.R02, listOf(j01))
        assertNull(r02.nextCuePoint(0.0))
    }

    @Test
    fun t08_skip_ahead_point_jumps_over_earlier_stages() {
        val e = engine(DemoScenario.R01, listOf(j01))
        val point = e.skipAheadPoint(0.0)!!
        assertEquals(5850.0, point, 1e-6)
        val cue = e.onProgress(point)!!
        assertEquals(GuidanceStage.CLOSE_200M, cue.stage) // 1km·500m는 밀려 나오지 않음
        assertNull(e.onProgress(point + 5.0))
        assertNull(e.skipAheadPoint(point))
        assertNull(engine(DemoScenario.R02, listOf(j01)).skipAheadPoint(0.0))
    }
}
