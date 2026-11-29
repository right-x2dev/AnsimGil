package com.idmlab.ansimgil.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.idmlab.ansimgil.domain.DemoScenario
import com.idmlab.ansimgil.domain.DiagramPoint
import kotlin.math.max
import kotlin.math.min

data class DiagramRoute(
    val points: List<DiagramPoint>,
    val color: Color,
    /** 점선이면 기존 경로, 실선이면 선택·우회 경로. 색만으로 구분하지 않는다. */
    val dashed: Boolean,
    val label: String?,
    val emphasized: Boolean = true,
)

data class DiagramZone(
    val center: DiagramPoint,
    val radiusMeters: Double,
    val name: String,
    val active: Boolean,
)

/** 도식 좌표 ↔ 화면 좌표 변환. y축은 위가 북쪽이다. */
internal class DiagramTransform(width: Float, height: Float, padding: Float) {
    private val minX = -300.0
    private val maxX = 8500.0
    private val minY = -1800.0
    private val maxY = 1100.0
    private val scale: Double
    private val offX: Double
    private val offY: Double

    init {
        val sx = (width - 2 * padding) / (maxX - minX)
        val sy = (height - 2 * padding) / (maxY - minY)
        scale = max(1e-6, min(sx, sy))
        offX = padding + ((width - 2 * padding) - (maxX - minX) * scale) / 2
        offY = padding + ((height - 2 * padding) - (maxY - minY) * scale) / 2
    }

    fun toScreen(p: DiagramPoint): Offset =
        Offset((offX + (p.x - minX) * scale).toFloat(), (offY + (maxY - p.y) * scale).toFloat())

    fun toDiagram(o: Offset): DiagramPoint =
        DiagramPoint(minX + (o.x - offX) / scale, maxY - (o.y - offY) / scale)

    fun meters(m: Double): Float = (m * scale).toFloat()
}

@Composable
fun RoadDiagram(
    routes: List<DiagramRoute>,
    zones: List<DiagramZone>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    carPosition: DiagramPoint? = null,
    selectedPoint: DiagramPoint? = null,
    height: Dp = 220.dp,
    onTap: ((DiagramPoint) -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer()
    // 그림 속 글자는 시스템 글자 크기를 따르되, 너무 커지면 그림을 덮으므로 상한을 둔다.
    val fontScale = LocalDensity.current.fontScale
    val labelSize = if (fontScale > MAX_LABEL_FONT_SCALE) (LABEL_SP * MAX_LABEL_FONT_SCALE / fontScale).sp else LABEL_SP.sp
    val labelStyle = TextStyle(fontSize = labelSize, color = AnsimColors.Text, fontWeight = FontWeight.SemiBold)
    val tapModifier = if (onTap != null) {
        Modifier.pointerInput(onTap) {
            detectTapGestures { offset ->
                val t = DiagramTransform(size.width.toFloat(), size.height.toFloat(), 24.dp.toPx())
                onTap(t.toDiagram(offset))
            }
        }
    } else {
        Modifier
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { this.contentDescription = contentDescription }
            .then(tapModifier),
    ) {
        val t = DiagramTransform(size.width, size.height, 24.dp.toPx())
        drawRect(AnsimColors.MapBackground)

        // 바탕 도로
        DemoScenario.roadPolylines.forEach { line ->
            drawPolyline(t, line, AnsimColors.Road, ROAD_WIDTH.toPx(), dashed = false)
        }
        // 경로
        routes.forEach { r ->
            val w = if (r.emphasized) 7.dp.toPx() else 4.dp.toPx()
            drawPolyline(t, r.points, r.color.copy(alpha = if (r.emphasized) 1f else 0.5f), w, r.dashed)
        }
        val px = DiagramPx(
            roadHalf = ROAD_WIDTH.toPx() / 2,
            dot = 7.dp.toPx(),
            placeReach = 12.dp.toPx(),
            zoneMin = ZONE_MIN_RADIUS.toPx(),
            gap = 3.dp.toPx(),
        )
        // 주의 구간
        zones.forEach { z ->
            val c = t.toScreen(z.center)
            val r = max(t.meters(z.radiusMeters), px.zoneMin)
            val color = zoneColor(z)
            drawCircle(color.copy(alpha = 0.18f), radius = r, center = c)
            drawCircle(color, radius = r, center = c, style = Stroke(width = 3.dp.toPx()))
        }
        // 장소
        DemoScenario.places.forEach { p ->
            val c = t.toScreen(p.point)
            drawCircle(AnsimColors.Text, radius = px.dot, center = c)
            drawCircle(AnsimColors.Surface, radius = 4.dp.toPx(), center = c)
        }
        // 글자: 도로·점·다른 글자와 겹치지 않는 자리에 놓는다.
        val layouts = mutableMapOf<String, TextLayoutResult>()
        fun layoutOf(text: String) = layouts.getOrPut(text) { measurer.measure(text, labelStyle) }
        val labels = layoutDiagramLabels(
            width = size.width,
            height = size.height,
            toScreen = { p -> t.toScreen(p).let { it.x to it.y } },
            meters = t::meters,
            px = px,
            roads = DemoScenario.roadPolylines,
            routes = routes,
            zones = zones,
            places = DemoScenario.places,
            measure = { text -> layoutOf(text).size.let { it.width.toFloat() to it.height.toFloat() } },
        )
        labels.forEach { l ->
            val color = when (l.kind) {
                LabelKind.PLACE -> AnsimColors.Text
                LabelKind.ZONE -> zoneColor(zones[l.index])
                LabelKind.ROUTE -> routes[l.index].color
            }
            drawText(layoutOf(l.text), color = color, topLeft = Offset(l.box.left, l.box.top))
        }
        selectedPoint?.let { sp ->
            val c = t.toScreen(sp)
            drawCircle(AnsimColors.Caution, radius = 11.dp.toPx(), center = c, style = Stroke(width = 4.dp.toPx()))
            drawLine(AnsimColors.Caution, Offset(c.x - 16.dp.toPx(), c.y), Offset(c.x + 16.dp.toPx(), c.y), 3.dp.toPx())
            drawLine(AnsimColors.Caution, Offset(c.x, c.y - 16.dp.toPx()), Offset(c.x, c.y + 16.dp.toPx()), 3.dp.toPx())
        }
        carPosition?.let { cp ->
            val c = t.toScreen(cp)
            drawCircle(AnsimColors.Surface, radius = 12.dp.toPx(), center = c)
            drawCircle(AnsimColors.Car, radius = 9.dp.toPx(), center = c)
        }
    }
}

private fun zoneColor(z: DiagramZone): Color = if (z.active) AnsimColors.Caution else AnsimColors.Outline

private val ROAD_WIDTH = 14.dp
private val ZONE_MIN_RADIUS = 10.dp
private const val LABEL_SP = 13f
private const val MAX_LABEL_FONT_SCALE = 1.5f

private fun DrawScope.drawPolyline(
    t: DiagramTransform,
    points: List<DiagramPoint>,
    color: Color,
    width: Float,
    dashed: Boolean,
) {
    if (points.size < 2) return
    val path = Path()
    points.forEachIndexed { i, p ->
        val o = t.toScreen(p)
        if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
    }
    drawPath(
        path,
        color,
        style = Stroke(
            width = width,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(width * 2.5f, width * 1.8f)) else null,
        ),
    )
}
