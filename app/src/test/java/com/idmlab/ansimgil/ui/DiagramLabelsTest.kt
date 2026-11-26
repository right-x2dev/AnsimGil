package com.idmlab.ansimgil.ui

import androidx.compose.ui.graphics.Color
import com.idmlab.ansimgil.domain.DemoScenario
import com.idmlab.ansimgil.domain.DiagramPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 경로 그림 글자가 서로, 그리고 도로·점·주의 구간과 겹치지 않는지 확인한다. */
class DiagramLabelsTest {

    /** 화면 하나: 폭(dp), 그림 높이(dp), 화면 밀도, 그림 글자 배율(상한 1.5 적용 후). */
    private data class Screen(val widthDp: Float, val heightDp: Float, val density: Float, val fontScale: Float)

    private val screens = listOf(
        Screen(widthDp = 371f, heightDp = 230f, density = 2.625f, fontScale = 1.0f), // Galaxy S10 계열
        Screen(widthDp = 371f, heightDp = 230f, density = 2.625f, fontScale = 1.5f),
        Screen(widthDp = 320f, heightDp = 230f, density = 2.0f, fontScale = 1.0f), // 작은 폰
        Screen(widthDp = 320f, heightDp = 230f, density = 2.0f, fontScale = 1.5f),
    )

    /** 한글 한 글자 ≈ 1em, 빈칸·기호 ≈ 0.35em, 줄 높이 ≈ 1.35em으로 넉넉히 잡는다. */
    private fun measure(s: Screen): (String) -> Pair<Float, Float> = { text ->
        val em = 13f * s.fontScale * s.density
        val w = text.sumOf { c -> if (c == ' ' || c == '!') 0.35 else 1.0 }.toFloat() * em
        w to 1.35f * em
    }

    private fun layout(
        s: Screen,
        routes: List<DiagramRoute>,
        zones: List<DiagramZone>,
    ): Pair<List<PlacedLabel>, List<LabelBox>> {
        val w = s.widthDp * s.density
        val h = s.heightDp * s.density
        val t = DiagramTransform(w, h, 24f * s.density)
        val toScreen = { p: DiagramPoint -> t.toScreen(p).let { it.x to it.y } }
        val px = DiagramPx(
            roadHalf = 7f * s.density,
            dot = 7f * s.density,
            placeReach = 12f * s.density,
            zoneMin = 10f * s.density,
            gap = 3f * s.density,
        )
        val labels = layoutDiagramLabels(
            w, h, toScreen, t::meters, px, DemoScenario.roadPolylines, routes, zones, DemoScenario.places, measure(s),
        )
        val obstacles = diagramObstacles(
            toScreen, t::meters, px, DemoScenario.roadPolylines + routes.map { it.points }, zones, DemoScenario.places,
        )
        return labels to obstacles
    }

    private fun assertClear(labels: List<PlacedLabel>, obstacles: List<LabelBox>, where: String) {
        labels.forEachIndexed { i, a ->
            labels.drop(i + 1).forEach { b ->
                assertEquals("$where: '${a.text}'와 '${b.text}' 겹침", 0f, a.box.overlapArea(b.box))
            }
            obstacles.forEach { o ->
                assertEquals("$where: '${a.text}'가 그림 요소 $o 와 겹침", 0f, a.box.overlapArea(o))
            }
        }
    }

    private val compareRoutes = listOf(
        DiagramRoute(DemoScenario.R01.points, Color.Gray, dashed = true, label = "기존"),
        DiagramRoute(DemoScenario.R02.points, Color.Gray, dashed = false, label = "우회"),
    )
    private val j01 = DiagramZone(DemoScenario.J01_POINT, 100.0, DemoScenario.J01_NAME, active = true)

    @Test
    fun compareScreenLabelsDoNotOverlap() {
        screens.forEach { s ->
            val (labels, obstacles) = layout(s, compareRoutes, listOf(j01))
            assertEquals(3 + 1 + 2, labels.size)
            assertClear(labels, obstacles, "경로 비교 $s")
        }
    }

    @Test
    fun driveScreenLabelsDoNotOverlap() {
        screens.forEach { s ->
            val drive = s.copy(heightDp = 150f)
            val routes = listOf(DiagramRoute(DemoScenario.R02.points, Color.Gray, dashed = false, label = null))
            val (labels, obstacles) = layout(drive, routes, emptyList())
            assertEquals(3, labels.size)
            assertClear(labels, obstacles, "길안내 $drive")
        }
    }

    @Test
    fun zoneEditLabelsDoNotOverlap() {
        screens.forEach { s ->
            val edit = s.copy(heightDp = 240f)
            val routes = listOf(DiagramRoute(DemoScenario.R01.points, Color.Gray, dashed = true, label = null, emphasized = false))
            val (labels, obstacles) = layout(edit, routes, listOf(j01))
            assertClear(labels, obstacles, "구간 등록 $edit")
        }
    }

    @Test
    fun labelsStayInsideDiagram() {
        screens.forEach { s ->
            val (labels, _) = layout(s, compareRoutes, listOf(j01))
            val w = s.widthDp * s.density
            val h = s.heightDp * s.density
            labels.forEach { l ->
                assertTrue("$s ${l.text} ${l.box}", l.box.left >= 0f && l.box.top >= 0f && l.box.right <= w && l.box.bottom <= h)
            }
        }
    }

    @Test
    fun placerFallsBackToLeastOverlap() {
        val placer = LabelPlacer(100f, 100f, obstacles = listOf(LabelBox(0f, 0f, 100f, 60f)))
        val box = placer.place(20f, 20f, listOf(0f to 0f, 0f to 50f, 0f to 70f))
        assertEquals(LabelBox(0f, 70f, 20f, 90f), box)
    }

    @Test
    fun longestSegmentMidOfDetourIsTopRoad() {
        assertEquals(DiagramPoint(5200.0, 650.0), longestSegmentMid(DemoScenario.R02.points))
    }

    @Test
    fun routeLabelSkipsSegmentsSharedWithOtherRoute() {
        // 집~3km는 기존·우회가 함께 쓰므로 기존 경로 이름은 3~6km 구간에 붙는다.
        assertEquals(DiagramPoint(4500.0, 0.0), longestSegmentMid(DemoScenario.R01.points, listOf(DemoScenario.R02.points)))
        assertEquals(DiagramPoint(5200.0, 650.0), longestSegmentMid(DemoScenario.R02.points, listOf(DemoScenario.R01.points)))
    }
}
