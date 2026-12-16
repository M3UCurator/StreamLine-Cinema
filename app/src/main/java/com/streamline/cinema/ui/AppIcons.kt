package com.streamline.cinema.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * App-wide vector icons, drawn in code so the APK adds no icon library. The old
 * text glyphs stay accepted as a fallback on components when no icon is given.
 */
enum class AppIcon {
    PLAY, PAUSE, NEXT, REPLAY,
    SETTINGS, DOWNLOAD, REFRESH, EDIT,
    CHECK, CLOSE, PLUS, STAR, STAR_OUTLINE,
    SHIELD, SORT, EXTERNAL, ARROW_RIGHT, SEARCH,
    CIRCLE, CIRCLE_FILLED, LOCK
}

@Composable
fun AppIconGlyph(
    icon: AppIcon,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier.size(size)) { drawAppIcon(icon, tint) }
}

private fun DrawScope.drawAppIcon(icon: AppIcon, tint: Color) {
    val w = size.width
    val h = size.height
    val minDim = w.coerceAtMost(h)
    val sw = (minDim * 0.11f).coerceAtLeast(1.8f)
    val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun at(x: Float, y: Float) = Offset(w * x, h * y)

    when (icon) {
        AppIcon.PLAY -> {
            val path = Path().apply {
                moveTo(w * 0.28f, h * 0.16f)
                lineTo(w * 0.84f, h * 0.5f)
                lineTo(w * 0.28f, h * 0.84f)
                close()
            }
            drawPath(path, tint)
        }
        AppIcon.PAUSE -> {
            drawRoundRect(tint, at(0.27f, 0.18f), Size(w * 0.16f, h * 0.64f), CornerRadius(sw * 0.5f))
            drawRoundRect(tint, at(0.57f, 0.18f), Size(w * 0.16f, h * 0.64f), CornerRadius(sw * 0.5f))
        }
        AppIcon.NEXT -> {
            val path = Path().apply {
                moveTo(w * 0.18f, h * 0.18f)
                lineTo(w * 0.64f, h * 0.5f)
                lineTo(w * 0.18f, h * 0.82f)
                close()
            }
            drawPath(path, tint)
            drawLine(tint, at(0.82f, 0.18f), at(0.82f, 0.82f), sw, StrokeCap.Round)
        }
        AppIcon.REPLAY -> {
            drawArc(
                color = tint,
                startAngle = -55f,
                sweepAngle = 285f,
                useCenter = false,
                topLeft = at(0.18f, 0.18f),
                size = Size(w * 0.64f, h * 0.64f),
                style = stroke
            )
            val head = Path().apply {
                moveTo(w * 0.68f, h * 0.1f)
                lineTo(w * 0.86f, h * 0.3f)
                lineTo(w * 0.6f, h * 0.34f)
                close()
            }
            drawPath(head, tint)
        }
        AppIcon.SETTINGS -> {
            drawCircle(tint, minDim * 0.27f, at(0.5f, 0.5f), style = stroke)
            drawCircle(tint, minDim * 0.09f, at(0.5f, 0.5f))
            for (i in 0 until 8) {
                val angle = i * (Math.PI / 4.0)
                val dx = cos(angle).toFloat()
                val dy = sin(angle).toFloat()
                drawLine(
                    tint,
                    Offset(w * 0.5f + dx * w * 0.29f, h * 0.5f + dy * h * 0.29f),
                    Offset(w * 0.5f + dx * w * 0.4f, h * 0.5f + dy * h * 0.4f),
                    sw,
                    StrokeCap.Round
                )
            }
        }
        AppIcon.DOWNLOAD -> {
            drawLine(tint, at(0.5f, 0.12f), at(0.5f, 0.64f), sw, StrokeCap.Round)
            drawLine(tint, at(0.3f, 0.44f), at(0.5f, 0.66f), sw, StrokeCap.Round)
            drawLine(tint, at(0.7f, 0.44f), at(0.5f, 0.66f), sw, StrokeCap.Round)
            drawLine(tint, at(0.16f, 0.84f), at(0.84f, 0.84f), sw, StrokeCap.Round)
        }
        AppIcon.REFRESH -> {
            drawArc(
                color = tint,
                startAngle = -40f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = at(0.18f, 0.18f),
                size = Size(w * 0.64f, h * 0.64f),
                style = stroke
            )
            val head = Path().apply {
                moveTo(w * 0.66f, h * 0.12f)
                lineTo(w * 0.86f, h * 0.3f)
                lineTo(w * 0.6f, h * 0.36f)
                close()
            }
            drawPath(head, tint)
        }
        AppIcon.EDIT -> {
            drawLine(tint, at(0.22f, 0.78f), at(0.7f, 0.3f), sw * 1.15f, StrokeCap.Round)
            drawLine(tint, at(0.64f, 0.2f), at(0.8f, 0.36f), sw * 1.15f, StrokeCap.Round)
            drawLine(tint, at(0.22f, 0.84f), at(0.48f, 0.84f), sw, StrokeCap.Round)
        }
        AppIcon.CHECK -> {
            drawLine(tint, at(0.18f, 0.52f), at(0.4f, 0.74f), sw, StrokeCap.Round)
            drawLine(tint, at(0.4f, 0.74f), at(0.84f, 0.26f), sw, StrokeCap.Round)
        }
        AppIcon.CLOSE -> {
            drawLine(tint, at(0.24f, 0.24f), at(0.76f, 0.76f), sw, StrokeCap.Round)
            drawLine(tint, at(0.76f, 0.24f), at(0.24f, 0.76f), sw, StrokeCap.Round)
        }
        AppIcon.PLUS -> {
            drawLine(tint, at(0.5f, 0.2f), at(0.5f, 0.8f), sw, StrokeCap.Round)
            drawLine(tint, at(0.2f, 0.5f), at(0.8f, 0.5f), sw, StrokeCap.Round)
        }
        AppIcon.STAR, AppIcon.STAR_OUTLINE -> {
            val path = Path()
            val cx = w * 0.5f
            val cy = h * 0.52f
            val outer = minDim * 0.42f
            val inner = outer * 0.44f
            for (i in 0 until 10) {
                val angle = -Math.PI / 2.0 + i * Math.PI / 5.0
                val radius = if (i % 2 == 0) outer else inner
                val x = cx + cos(angle).toFloat() * radius
                val y = cy + sin(angle).toFloat() * radius
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            if (icon == AppIcon.STAR) drawPath(path, tint) else drawPath(path, tint, style = stroke)
        }
        AppIcon.SHIELD -> {
            val path = Path().apply {
                moveTo(w * 0.5f, h * 0.1f)
                lineTo(w * 0.82f, h * 0.24f)
                lineTo(w * 0.82f, h * 0.52f)
                cubicTo(w * 0.82f, h * 0.72f, w * 0.68f, h * 0.84f, w * 0.5f, h * 0.9f)
                cubicTo(w * 0.32f, h * 0.84f, w * 0.18f, h * 0.72f, w * 0.18f, h * 0.52f)
                lineTo(w * 0.18f, h * 0.24f)
                close()
            }
            drawPath(path, tint, style = stroke)
        }
        AppIcon.SORT -> {
            drawLine(tint, at(0.36f, 0.2f), at(0.36f, 0.8f), sw, StrokeCap.Round)
            drawLine(tint, at(0.22f, 0.34f), at(0.36f, 0.18f), sw, StrokeCap.Round)
            drawLine(tint, at(0.5f, 0.34f), at(0.36f, 0.18f), sw, StrokeCap.Round)
            drawLine(tint, at(0.64f, 0.2f), at(0.64f, 0.8f), sw, StrokeCap.Round)
            drawLine(tint, at(0.5f, 0.66f), at(0.64f, 0.82f), sw, StrokeCap.Round)
            drawLine(tint, at(0.78f, 0.66f), at(0.64f, 0.82f), sw, StrokeCap.Round)
        }
        AppIcon.EXTERNAL -> {
            drawLine(tint, at(0.3f, 0.7f), at(0.74f, 0.26f), sw, StrokeCap.Round)
            drawLine(tint, at(0.46f, 0.22f), at(0.78f, 0.22f), sw, StrokeCap.Round)
            drawLine(tint, at(0.78f, 0.22f), at(0.78f, 0.54f), sw, StrokeCap.Round)
            drawLine(tint, at(0.76f, 0.74f), at(0.76f, 0.82f), sw * 0.8f, StrokeCap.Round)
            drawLine(tint, at(0.76f, 0.82f), at(0.18f, 0.82f), sw * 0.8f, StrokeCap.Round)
            drawLine(tint, at(0.18f, 0.82f), at(0.18f, 0.24f), sw * 0.8f, StrokeCap.Round)
        }
        AppIcon.ARROW_RIGHT -> {
            drawLine(tint, at(0.16f, 0.5f), at(0.82f, 0.5f), sw, StrokeCap.Round)
            drawLine(tint, at(0.56f, 0.24f), at(0.84f, 0.5f), sw, StrokeCap.Round)
            drawLine(tint, at(0.56f, 0.76f), at(0.84f, 0.5f), sw, StrokeCap.Round)
        }
        AppIcon.SEARCH -> {
            drawCircle(tint, minDim * 0.28f, at(0.42f, 0.42f), style = stroke)
            drawLine(tint, at(0.62f, 0.62f), at(0.86f, 0.86f), sw, StrokeCap.Round)
        }
        AppIcon.CIRCLE -> drawCircle(tint, minDim * 0.36f, at(0.5f, 0.5f), style = stroke)
        AppIcon.CIRCLE_FILLED -> drawCircle(tint, minDim * 0.32f, at(0.5f, 0.5f))
        AppIcon.LOCK -> {
            drawArc(
                color = tint,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = at(0.28f, 0.12f),
                size = Size(w * 0.44f, h * 0.44f),
                style = stroke
            )
            drawRoundRect(
                tint,
                topLeft = at(0.22f, 0.44f),
                size = Size(w * 0.56f, h * 0.42f),
                cornerRadius = CornerRadius(sw * 0.8f)
            )
        }
    }
}
