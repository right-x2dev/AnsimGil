package com.idmlab.ansimgil.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

internal fun zone(
    id: String,
    x: Double,
    y: Double,
    radius: Double = 100.0,
    avoid: Boolean = true,
    guide: Boolean = true,
    voice: VoiceChoice = VoiceChoice.DEFAULT,
    reason: ZoneReason = ZoneReason.NARROW_VIEW,
) = CautionZone(
    id = id,
    name = "구간$id",
    location = ZoneLocation.Diagram(DiagramPoint(x, y)),
    radiusMeters = radius,
    reason = reason,
    customReason = null,
    memo = "",
    avoidEnabled = avoid,
    guidanceEnabled = guide,
    voiceChoice = voice,
    origin = DataOrigin.SELF_REPORTED,
    createdAt = Instant.EPOCH,
    updatedAt = Instant.EPOCH,
)

class RouteAndGeometryTest {
    private val j01 = zone("J01", 6000.0, 0.0)

    @Test
    fun t05_route_lengths_from_segments() {
        assertEquals(8200.0, Geometry.length(DemoScenario.R01.points), 1e-6)
        assertEquals(9500.0, Geometry.length(DemoScenario.R02.points), 1e-6)
    }

    @Test
    fun t04_r01_passes_j01_and_r02_stays_outside_radius() {
        assertTrue(Geometry.passesZone(DemoScenario.R01.points, j01.diagramPoint!!, 100.0))
        assertFalse(Geometry.passesZone(DemoScenario.R02.points, j01.diagramPoint!!, 100.0))
        // R02의 가장 가까운 선분까지 650m
        assertEquals(650.0, Geometry.project(DemoScenario.R02.points, DiagramPoint(6000.0, 0.0)).distanceMeters, 1e-6)
    }

    @Test
    fun t05_comparison_minutes_and_extra_time_are_derived() {
        val cmp = RouteComparator.compare(listOf(DemoScenario.R02, DemoScenario.R01), listOf(j01))
        assertNotNull(cmp)
        cmp!!
        assertEquals("R01", cmp.baseline.candidate.id)
        assertEquals(18, cmp.baseline.minutes)
        val found = cmp.avoidance as AvoidanceStatus.Found
        assertEquals("R02", found.plan.candidate.id)
        assertEquals(24, found.plan.minutes)
        assertEquals(6, found.extraMinutes)
        assertEquals(1300.0, found.extraMeters, 1e-6)
        assertEquals(listOf("J01"), cmp.baseline.passedZoneIds)
        assertEquals(listOf("J01"), found.plan.avoidedZoneIds)
        assertTrue(found.plan.passedZoneIds.isEmpty())
    }

    @Test
    fun avoidance_not_needed_when_avoid_switch_off() {
        val cmp = RouteComparator.compare(listOf(DemoScenario.R01, DemoScenario.R02), listOf(j01.copy(avoidEnabled = false)))!!
        assertEquals(AvoidanceStatus.NotNeeded, cmp.avoidance)
    }

    @Test
    fun not_found_when_zone_is_on_shared_segment() {
        // (1500,0)은 두 경로가 모두 지나는 구간
        val shared = zone("S", 1500.0, 0.0)
        val cmp = RouteComparator.compare(listOf(DemoScenario.R01, DemoScenario.R02), listOf(shared))!!
        assertEquals(AvoidanceStatus.NotFound, cmp.avoidance)
    }

    @Test
    fun all_active_zones_must_be_avoided_not_just_one() {
        val shared = zone("S", 1500.0, 0.0)
        val cmp = RouteComparator.compare(listOf(DemoScenario.R01, DemoScenario.R02), listOf(j01, shared))!!
        assertEquals(AvoidanceStatus.NotFound, cmp.avoidance)
        assertEquals(setOf("J01", "S"), cmp.zonesToAvoid.map { it.id }.toSet())
    }

    @Test
    fun t03_deleting_zone_recomputes_comparison() {
        val withZone = RouteComparator.compare(listOf(DemoScenario.R01, DemoScenario.R02), listOf(j01))!!
        val withoutZone = RouteComparator.compare(listOf(DemoScenario.R01, DemoScenario.R02), emptyList())!!
        assertTrue(withZone.avoidance is AvoidanceStatus.Found)
        assertEquals(AvoidanceStatus.NotNeeded, withoutZone.avoidance)
    }

    @Test
    fun zone_on_detour_only_is_reported_as_passed_by_detour() {
        val detourZone = zone("D", 5000.0, 650.0, avoid = false)
        val cmp = RouteComparator.compare(listOf(DemoScenario.R01, DemoScenario.R02), listOf(j01, detourZone))!!
        val found = cmp.avoidance as AvoidanceStatus.Found
        assertEquals(listOf("D"), found.plan.passedZoneIds)
    }

    @Test
    fun point_at_and_maneuvers() {
        val p = Geometry.pointAt(DemoScenario.R02.points, 3325.0)
        assertEquals(3000.0, p.x, 1e-6)
        assertEquals(325.0, p.y, 1e-6)
        val m = Geometry.maneuvers(DemoScenario.R02.points).map { it.direction }
        assertEquals(
            listOf(TurnDirection.LEFT, TurnDirection.RIGHT, TurnDirection.RIGHT, TurnDirection.LEFT, TurnDirection.ARRIVE),
            m,
        )
        // R01은 직선이라 도착만 있다
        assertEquals(listOf(TurnDirection.ARRIVE), Geometry.maneuvers(DemoScenario.R01.points).map { it.direction })
    }

    @Test
    fun empty_candidates_returns_null() {
        assertNull(RouteComparator.compare(emptyList(), listOf(j01)))
    }

    @Test
    fun zone_validation_reports_each_field() {
        val e = validateZoneDraft("", null, ZoneReason.CUSTOM, "", "x".repeat(151))
        assertEquals(setOf(ZoneField.NAME, ZoneField.LOCATION, ZoneField.CUSTOM_REASON, ZoneField.MEMO), e.keys)
        val ok = validateZoneDraft("병원 앞", ZoneLocation.Diagram(DiagramPoint(1.0, 2.0)), ZoneReason.NARROW_VIEW, "", "")
        assertTrue(ok.isEmpty())
        val tooLong = validateZoneDraft("가".repeat(31), ZoneLocation.Diagram(DiagramPoint(1.0, 2.0)), ZoneReason.NARROW_VIEW, "", "")
        assertEquals(setOf(ZoneField.NAME), tooLong.keys)
    }
}
