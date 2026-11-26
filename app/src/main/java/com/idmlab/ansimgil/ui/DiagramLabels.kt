package com.idmlab.ansimgil.ui

import com.idmlab.ansimgil.domain.DiagramPoint
import com.idmlab.ansimgil.domain.Place
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** 화면 좌표의 사각형(px). 경로 그림 글자 배치에만 쓴다. */
internal data class LabelBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun overlapArea(o: LabelBox): Float {
        val w = min(right, o.right) - max(left, o.left)
        val h = min(bottom, o.bottom) - max(top, o.top)
        return if (w > 0f && h > 0f) w * h else 0f
    }

    companion object {
        fun around(cx: Float, cy: Float, half: Float) = LabelBox(cx - half, cy - half, cx + half, cy + half)

        fun segment(ax: Float, ay: Float, bx: Float, by: Float, half: Float) =
            LabelBox(min(ax, bx) - half, min(ay, by) - half, max(ax, bx) + half, max(ay, by) + half)
    }
}

internal enum class LabelKind { PLACE, ZONE, ROUTE }

/** index는 kind별 원래 목록(places·zones·routes)의 위치다. */
internal data class PlacedLabel(val kind: LabelKind, val index: Int, val text: String, val box: LabelBox)

/** 경로 그림의 크기 값(px). */
internal data class DiagramPx(
    /** 바탕 도로 두께의 절반. 경로선보다 굵다. */
    val roadHalf: Float,
    /** 장소 점 반지름. */
    val dot: Float,
    /** 장소 글자가 비켜야 하는 거리. 출발점의 차 표시까지 덮지 않게 점보다 넓게 잡는다. */
    val placeReach: Float,
    /** 주의 구간 원의 최소 반지름. */
    val zoneMin: Float,
    /** 글자와 표시 사이 간격. */
    val gap: Float,
)

/**
 * 글자를 도로·점·주의 구간·다른 글자와 겹치지 않는 후보 위치에 놓는다.
 * 모든 후보가 겹치면 겹치는 넓이가 가장 작은 곳을 고른다. 글자끼리 겹침은 더 무겁게 센다.
 */
internal class LabelPlacer(
    private val width: Float,
    private val height: Float,
    private val obstacles: List<LabelBox>,
) {
    private val placed = mutableListOf<LabelBox>()

    fun place(w: Float, h: Float, candidates: List<Pair<Float, Float>>): LabelBox {
        var best: LabelBox? = null
        var bestScore = Float.MAX_VALUE
        for ((x, y) in candidates) {
            val box = clamp(x, y, w, h)
            val score = obstacles.sumOf { it.overlapArea(box).toDouble() }.toFloat() +
                LABEL_WEIGHT * placed.sumOf { it.overlapArea(box).toDouble() }.toFloat()
            if (score < bestScore) {
                best = box
                bestScore = score
                if (score == 0f) break
            }
        }
        val chosen = best ?: clamp(0f, 0f, w, h)
        placed += chosen
        return chosen
    }

    private fun clamp(x: Float, y: Float, w: Float, h: Float): LabelBox {
        val left = x.coerceIn(0f, max(0f, width - w))
        val top = y.coerceIn(0f, max(0f, height - h))
        return LabelBox(left, top, left + w, top + h)
    }

    private companion object {
        const val LABEL_WEIGHT = 4f
    }
}

/** 점 주변 후보 위치(글자 왼쪽 위). reach는 점 중심에서 비켜야 하는 거리. 가까운 자리가 막히면 한 줄 더 떨어진 자리를 쓴다. */
internal fun candidatesAround(
    cx: Float,
    cy: Float,
    reach: Float,
    gap: Float,
    w: Float,
    h: Float,
    preferBelow: Boolean,
    includeFar: Boolean = true,
): List<Pair<Float, Float>> {
    val aboveY = cy - reach - gap - h
    val belowY = cy + reach + gap
    val centerX = cx - w / 2
    val startX = cx - reach
    val endX = cx + reach - w
    val above = listOf(centerX to aboveY, endX to aboveY, startX to aboveY)
    val below = listOf(startX to belowY, centerX to belowY, endX to belowY)
    val side = listOf((cx + reach + gap) to (cy - h / 2), (cx - reach - gap - w) to (cy - h / 2))
    val near = (if (preferBelow) below + above else above + below) + side
    if (!includeFar) return near
    val step = h + gap
    val far = listOf(centerX, startX, endX).flatMap { x ->
        if (preferBelow) listOf(x to belowY + step, x to aboveY - step) else listOf(x to aboveY - step, x to belowY + step)
    }
    return near + far
}

/**
 * 경로 이름은 다른 경로와 함께 쓰지 않는 구간 중 가장 긴 구간의 가운데에 붙인다.
 * 같이 쓰는 구간에 붙이면 어느 선의 이름인지 알 수 없다. 모두 함께 쓰면 전체에서 고른다.
 */
internal fun longestSegmentMid(
    points: List<DiagramPoint>,
    others: List<List<DiagramPoint>> = emptyList(),
): DiagramPoint? = labelAnchors(points, others).firstOrNull()

/** 경로 이름을 붙일 구간의 가운데, 그다음 30%·70% 지점. 가운데가 막혔을 때 같은 구간 안에서 비켜 간다. */
internal fun labelAnchors(
    points: List<DiagramPoint>,
    others: List<List<DiagramPoint>> = emptyList(),
): List<DiagramPoint> {
    if (points.size < 2) return points.take(1)
    val shared = others.flatMap { o -> o.zipWithNext().flatMap { (p, q) -> listOf(p to q, q to p) } }.toSet()
    val segments = points.zipWithNext()
    val own = segments.filterNot { it in shared }.ifEmpty { segments }
    val (a, b) = own.maxBy { (p, q) -> abs(p.x - q.x) + abs(p.y - q.y) }
    return listOf(0.5, 0.3, 0.7).map { f -> DiagramPoint(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f) }
}

/** 도로·경로·장소 점·주의 구간 원을 글자가 피해야 할 사각형으로 바꾼다. 모든 도로는 가로·세로 선이다. */
internal fun diagramObstacles(
    toScreen: (DiagramPoint) -> Pair<Float, Float>,
    meters: (Double) -> Float,
    px: DiagramPx,
    lines: List<List<DiagramPoint>>,
    zones: List<DiagramZone>,
    places: List<Place>,
): List<LabelBox> = buildList {
    lines.forEach { line ->
        line.zipWithNext().forEach { (a, b) ->
            val (ax, ay) = toScreen(a)
            val (bx, by) = toScreen(b)
            add(LabelBox.segment(ax, ay, bx, by, px.roadHalf))
        }
    }
    places.forEach { p ->
        val (x, y) = toScreen(p.point)
        add(LabelBox.around(x, y, px.dot))
    }
    zones.forEach { z ->
        val (x, y) = toScreen(z.center)
        add(LabelBox.around(x, y, max(meters(z.radiusMeters), px.zoneMin)))
    }
}

/**
 * 경로 그림의 모든 글자 위치를 정한다. 순서: 주의 구간 → 장소 → 경로 이름(먼저 놓은 글자가 좋은 자리를 가진다).
 * measure는 글자의 (너비, 높이)를 px로 돌려준다.
 */
internal fun layoutDiagramLabels(
    width: Float,
    height: Float,
    toScreen: (DiagramPoint) -> Pair<Float, Float>,
    meters: (Double) -> Float,
    px: DiagramPx,
    roads: List<List<DiagramPoint>>,
    routes: List<DiagramRoute>,
    zones: List<DiagramZone>,
    places: List<Place>,
    measure: (String) -> Pair<Float, Float>,
): List<PlacedLabel> {
    val obstacles = diagramObstacles(toScreen, meters, px, roads + routes.map { it.points }, zones, places)
    val placer = LabelPlacer(width, height, obstacles)
    val out = mutableListOf<PlacedLabel>()
    zones.forEachIndexed { i, z ->
        val text = "! " + z.name
        val (x, y) = toScreen(z.center)
        val (w, h) = measure(text)
        val r = max(meters(z.radiusMeters), px.zoneMin)
        out += PlacedLabel(LabelKind.ZONE, i, text, placer.place(w, h, candidatesAround(x, y, r, px.gap, w, h, preferBelow = true)))
    }
    places.forEachIndexed { i, p ->
        val (x, y) = toScreen(p.point)
        val (w, h) = measure(p.name)
        out += PlacedLabel(LabelKind.PLACE, i, p.name, placer.place(w, h, candidatesAround(x, y, px.placeReach, px.gap, w, h, preferBelow = false)))
    }
    routes.forEachIndexed { i, r ->
        val label = r.label ?: return@forEachIndexed
        val others = routes.filterIndexed { j, _ -> j != i }.map { it.points }
        val anchors = labelAnchors(r.points, others).map(toScreen)
        if (anchors.isEmpty()) return@forEachIndexed
        val (w, h) = measure(label)
        // 모든 지점의 가까운 자리를 먼저 본 뒤에야 한 줄 떨어진 자리를 쓴다.
        val candidates = anchors.flatMap { (x, y) -> candidatesAround(x, y, px.roadHalf, px.gap, w, h, preferBelow = false, includeFar = false) } +
            anchors.flatMap { (x, y) -> candidatesAround(x, y, px.roadHalf, px.gap, w, h, preferBelow = false) }
        out += PlacedLabel(LabelKind.ROUTE, i, label, placer.place(w, h, candidates))
    }
    return out
}
