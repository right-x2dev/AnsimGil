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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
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
private class DiagramTransform(width: Float, height: Float, padding: Float) {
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
    val labelStyle = TextStyle(fontSize = 13.sp, color = AnsimColors.Text, fontWeight = FontWeight.SemiBold)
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
        drawRect(AnsimColors.SurfaceAlt)

        // 바탕 도로
        DemoScenario.roadPolylines.forEach { line ->
            drawPolyline(t, line, AnsimColors.Road, 14.dp.toPx(), dashed = false)
        }
        // 경로
        routes.forEach { r ->
            val w = if (r.emphasized) 7.dp.toPx() else 4.dp.toPx()
            drawPolyline(t, r.points, r.color.copy(alpha = if (r.emphasized) 1f else 0.5f), w, r.dashed)
        }
        // 주의 구간
        zones.forEach { z ->
            val c = t.toScreen(z.center)
            val r = max(t.meters(z.radiusMeters), 10.dp.toPx())
            val color = if (z.active) AnsimColors.Caution else AnsimColors.Outline
            drawCircle(color.copy(alpha = 0.18f), radius = r, center = c)
            drawCircle(color, radius = r, center = c, style = Stroke(width = 3.dp.toPx()))
            safeText(measurer, "! " + z.name, topLeft = Offset(c.x - r, c.y + r + 2.dp.toPx()), style = labelStyle.copy(color = color))
        }
        // 장소
        DemoScenario.places.forEach { p ->
            val c = t.toScreen(p.point)
            drawCircle(AnsimColors.Text, radius = 7.dp.toPx(), center = c)
            drawCircle(AnsimColors.Surface, radius = 4.dp.toPx(), center = c)
            safeText(measurer, p.name, topLeft = Offset(c.x - 20.dp.toPx(), c.y - 26.dp.toPx()), style = labelStyle)
        }
        // 경로 이름
        routes.forEach { r ->
            val label = r.label ?: return@forEach
            val mid = r.points.getOrNull(r.points.size / 2) ?: return@forEach
            val o = t.toScreen(mid)
            safeText(measurer, label, topLeft = Offset(o.x + 6.dp.toPx(), o.y - 22.dp.toPx()), style = labelStyle.copy(color = r.color))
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

/** 글자가 그림 밖으로 나가면 drawText가 실패할 수 있어 위치를 그림 안으로 맞춘다. */
private fun DrawScope.safeText(measurer: TextMeasurer, text: String, topLeft: Offset, style: TextStyle) {
    val maxX = (size.width - 80.dp.toPx()).coerceAtLeast(0f)
    val maxY = (size.height - 20.dp.toPx()).coerceAtLeast(0f)
    val p = Offset(topLeft.x.coerceIn(0f, maxX), topLeft.y.coerceIn(0f, maxY))
    drawText(measurer, text, topLeft = p, style = style)
}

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
