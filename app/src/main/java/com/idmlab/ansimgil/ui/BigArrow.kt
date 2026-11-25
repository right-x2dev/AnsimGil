package com.idmlab.ansimgil.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.idmlab.ansimgil.domain.TurnDirection

/** 큰 방향 화살표. 화살표 옆에는 항상 글자 안내를 함께 둔다. */
@Composable
fun BigArrow(
    direction: TurnDirection,
    modifier: Modifier = Modifier,
    size: Dp = 140.dp,
    color: Color = AnsimColors.Primary,
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = direction.label },
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (direction) {
            TurnDirection.STRAIGHT -> {
                drawLine(color, Offset(w / 2, h * 0.9f), Offset(w / 2, h * 0.2f), stroke.width, StrokeCap.Round)
                head(color, Offset(w / 2, h * 0.08f), 0f, w)
            }
            TurnDirection.LEFT, TurnDirection.RIGHT -> {
                val sign = if (direction == TurnDirection.LEFT) -1f else 1f
                val path = Path().apply {
                    moveTo(w / 2, h * 0.92f)
                    lineTo(w / 2, h * 0.45f)
                    lineTo(w / 2 + sign * w * 0.28f, h * 0.45f)
                }
                drawPath(path, color, style = stroke)
                head(color, Offset(w / 2 + sign * w * 0.40f, h * 0.45f), sign * 90f, w)
            }
            TurnDirection.ARRIVE -> {
                drawCircle(color, radius = w * 0.32f, center = Offset(w / 2, h / 2), style = stroke)
                drawCircle(color, radius = w * 0.1f, center = Offset(w / 2, h / 2))
            }
        }
    }
}

/** tip을 꼭짓점으로 하는 삼각형 화살촉. angle 0 = 위쪽, 90 = 오른쪽, -90 = 왼쪽. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.head(color: Color, tip: Offset, angle: Float, w: Float) {
    val len = w * 0.26f
    val half = w * 0.2f
    val p = Path()
    when {
        angle == 0f -> {
            p.moveTo(tip.x, tip.y)
            p.lineTo(tip.x - half, tip.y + len)
            p.lineTo(tip.x + half, tip.y + len)
        }
        angle > 0f -> {
            p.moveTo(tip.x, tip.y)
            p.lineTo(tip.x - len, tip.y - half)
            p.lineTo(tip.x - len, tip.y + half)
        }
        else -> {
            p.moveTo(tip.x, tip.y)
            p.lineTo(tip.x + len, tip.y - half)
            p.lineTo(tip.x + len, tip.y + half)
        }
    }
    p.close()
    drawPath(p, color)
}
