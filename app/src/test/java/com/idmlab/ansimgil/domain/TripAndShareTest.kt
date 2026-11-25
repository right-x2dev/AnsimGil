package com.idmlab.ansimgil.domain

import com.idmlab.ansimgil.service.report.PlanShareSelection
import com.idmlab.ansimgil.service.report.PlanShareSource
import com.idmlab.ansimgil.service.report.ShareComposer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripAndShareTest {

    @Test
    fun t09_state_transitions() {
        assertTrue(TripStateMachine.canMove(TripState.IDLE, TripState.READY))
        assertTrue(TripStateMachine.canMove(TripState.READY, TripState.RUNNING))
        assertTrue(TripStateMachine.canMove(TripState.RUNNING, TripState.PAUSED))
        assertTrue(TripStateMachine.canMove(TripState.PAUSED, TripState.RUNNING))
        assertTrue(TripStateMachine.canMove(TripState.RUNNING, TripState.ARRIVED))
        assertTrue(TripStateMachine.canMove(TripState.PAUSED, TripState.CANCELLED))
        // 끝난 주행은 재개하지 않는다
        assertFalse(TripStateMachine.canMove(TripState.ARRIVED, TripState.RUNNING))
        assertFalse(TripStateMachine.canMove(TripState.CANCELLED, TripState.RUNNING))
        assertFalse(TripStateMachine.canMove(TripState.PAUSED, TripState.ARRIVED))
        assertFalse(TripStateMachine.canMove(TripState.IDLE, TripState.RUNNING))
    }

    @Test
    fun progress_is_derived_from_scenario_time() {
        val total = 18 * 60.0
        assertEquals(0.0, SimulationMath.progressMeters(0.0, total, 8200.0), 1e-6)
        assertEquals(4100.0, SimulationMath.progressMeters(total / 2, total, 8200.0), 1e-6)
        assertEquals(8200.0, SimulationMath.progressMeters(total * 2, total, 8200.0), 1e-6)
        assertEquals(total / 2, SimulationMath.elapsedForProgress(4100.0, total, 8200.0), 1e-6)
        assertEquals(0.0, SimulationMath.progressMeters(10.0, 0.0, 8200.0), 1e-6)
    }

    private val source = PlanShareSource(
        routeKind = RouteKind.AVOIDANCE,
        destinationName = "예시 병원",
        avoidedZones = listOf("병원 앞 교차로" to "시야가 좁아요"),
    )

    @Test
    fun t17_nothing_selected_produces_no_output() {
        assertNull(ShareComposer.composePlan(PlanShareSelection(), source))
    }

    @Test
    fun t18_only_selected_fields_appear_in_output() {
        val onlyRoute = ShareComposer.composePlan(PlanShareSelection(routeChoice = true), source)
        assertNotNull(onlyRoute)
        val text = onlyRoute!!.text
        assertFalse(text.contains("예시 병원"))
        assertFalse(text.contains("병원 앞 교차로"))
        assertFalse(text.contains("시야"))

        val withNames = ShareComposer.composePlan(PlanShareSelection(routeChoice = true, zoneNames = true, destinationName = true), source)!!.text
        assertEquals("예시 병원 갈 때는 '병원 앞 교차로'을(를) 피해서 가기로 했어요.", withNames)
        assertFalse(withNames.contains("시야"))

        val onlyReason = ShareComposer.composePlan(PlanShareSelection(zoneReasons = true), source)!!.text
        assertTrue(onlyReason.contains("시야가 좁아요"))
        assertFalse(onlyReason.contains("병원"))
    }

    @Test
    fun baseline_plan_sentence() {
        val base = source.copy(routeKind = RouteKind.BASELINE)
        val t = ShareComposer.composePlan(PlanShareSelection(routeChoice = true), base)!!.text
        assertEquals("다음 외출 때는 기존 경로로 가면서 미리 안내를 받기로 했어요.", t)
    }
}
