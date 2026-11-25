package com.idmlab.ansimgil.domain

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** 경로 위 한 점의 투영 결과. */
data class Projection(val alongMeters: Double, val distanceMeters: Double)

enum class TurnDirection(val label: String) {
    LEFT("왼쪽으로 가세요"),
    RIGHT("오른쪽으로 가세요"),
    STRAIGHT("직진하세요"),
    ARRIVE("목적지에 도착해요"),
}

data class Maneuver(val alongMeters: Double, val direction: TurnDirection)

object Geometry {
    fun distance(a: DiagramPoint, b: DiagramPoint): Double = hypot(b.x - a.x, b.y - a.y)

    /** 각 꼭짓점까지 누적 거리. */
    fun cumulative(points: List<DiagramPoint>): DoubleArray {
        val out = DoubleArray(points.size)
        for (i in 1 until points.size) out[i] = out[i - 1] + distance(points[i - 1], points[i])
        return out
    }

    /** 선분 길이의 합. */
    fun length(points: List<DiagramPoint>): Double =
        if (points.size < 2) 0.0 else cumulative(points).last()

    /** 경로 시작부터 [along] m 지점의 좌표. */
    fun pointAt(points: List<DiagramPoint>, along: Double): DiagramPoint {
        require(points.isNotEmpty())
        if (points.size == 1 || along <= 0.0) return points.first()
        val cum = cumulative(points)
        if (along >= cum.last()) return points.last()
        for (i in 1 until points.size) {
            if (along <= cum[i]) {
                val segLen = cum[i] - cum[i - 1]
                val t = if (segLen == 0.0) 0.0 else (along - cum[i - 1]) / segLen
                val a = points[i - 1]
                val b = points[i]
                return DiagramPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            }
        }
        return points.last()
    }

    /** 점 [p]에 가장 가까운 경로 위 지점(경로를 따른 거리)과 그 직선거리. */
    fun project(points: List<DiagramPoint>, p: DiagramPoint): Projection {
        require(points.isNotEmpty())
        if (points.size == 1) return Projection(0.0, distance(points[0], p))
        val cum = cumulative(points)
        var best = Projection(0.0, Double.MAX_VALUE)
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else max(0.0, min(1.0, ((p.x - a.x) * dx + (p.y - a.y) * dy) / len2))
            val qx = a.x + dx * t
            val qy = a.y + dy * t
            val d = hypot(p.x - qx, p.y - qy)
            if (d < best.distanceMeters) best = Projection(cum[i - 1] + (cum[i] - cum[i - 1]) * t, d)
        }
        return best
    }

    /** 경로의 어느 선분이라도 구간 반경 안을 지나면 true. */
    fun passesZone(points: List<DiagramPoint>, center: DiagramPoint, radiusMeters: Double): Boolean =
        project(points, center).distanceMeters <= radiusMeters

    /** 꺾이는 꼭짓점마다 회전 방향. 도식 좌표는 y가 북쪽(위)이다. */
    fun maneuvers(points: List<DiagramPoint>): List<Maneuver> {
        if (points.size < 2) return emptyList()
        val cum = cumulative(points)
        val out = mutableListOf<Maneuver>()
        for (i in 1 until points.size - 1) {
            val ax = points[i].x - points[i - 1].x
            val ay = points[i].y - points[i - 1].y
            val bx = points[i + 1].x - points[i].x
            val by = points[i + 1].y - points[i].y
            val cross = ax * by - ay * bx
            val dir = when {
                cross > 1e-6 -> TurnDirection.LEFT
                cross < -1e-6 -> TurnDirection.RIGHT
                else -> null
            }
            if (dir != null) out += Maneuver(cum[i], dir)
        }
        out += Maneuver(cum.last(), TurnDirection.ARRIVE)
        return out
    }

    /** 현재 진행 거리 이후의 첫 행동. */
    fun nextManeuver(maneuvers: List<Maneuver>, progressMeters: Double): Maneuver? =
        maneuvers.firstOrNull { it.alongMeters > progressMeters + 0.5 } ?: maneuvers.lastOrNull()
}
