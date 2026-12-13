package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.BrushStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val RainbowWheelColors = listOf(
    Color(0xFFFF3B7F),
    Color(0xFFFFA826),
    Color(0xFFFFE119),
    Color(0xFF19D472),
    Color(0xFF28B5FF),
    Color(0xFF8B5CFF),
    Color(0xFFFF3B7F)
)

@Composable
fun BrushStyleGlyph(
    style: BrushStyle,
    selected: Boolean,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) Color.White else Color(0x3815182B)
    val fgColor = if (selected) Color(0xFF273054) else Color.White
    val borderColor = if (selected) Color.White else Color.White.copy(alpha = 0.85f)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.5.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.78f)) {
            when (style) {
                BrushStyle.INK -> drawInkIcon(fgColor)
                BrushStyle.GLOW -> drawGlowIcon(fgColor)
                BrushStyle.SPARKLE -> drawSparkleIcon(fgColor)
                BrushStyle.HEARTS -> drawHeartsIcon(fgColor)
                BrushStyle.SNOW -> drawSnowIcon(fgColor)
                BrushStyle.PRISM -> drawPrismIcon(fgColor, selected)
            }
        }
    }
}

@Composable
fun BrushSizeButton(
    colorArgb: Int,
    isRainbow: Boolean,
    widthFraction: Float,
    isActive: Boolean,
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Normalize widthFraction (0.012f..0.065f) to inner dot scale (0.24f..0.68f)
    val norm = ((widthFraction - 0.012f) / (0.065f - 0.012f)).coerceIn(0f, 1f)
    val dotRatio = 0.26f + norm * 0.42f

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("brush_size_button")
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(
                    width = if (isActive) 2.5.dp else 1.5.dp,
                    color = if (isActive) Color(0xFF32D2FF) else Color.White,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(30.dp)) {
                val radius = (this.size.minDimension * 0.5f) * dotRatio
                if (isRainbow) {
                    drawCircle(
                        brush = Brush.sweepGradient(RainbowWheelColors),
                        radius = radius
                    )
                } else {
                    drawCircle(
                        color = Color(colorArgb),
                        radius = radius
                    )
                }
            }
        }
    }
}

@Composable
fun BrushColorButton(
    colorArgb: Int,
    isRainbow: Boolean,
    isActive: Boolean,
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("brush_color_button")
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .border(
                    width = if (isActive) 2.5.dp else 2.dp,
                    color = if (isActive) Color(0xFF32D2FF) else Color.White,
                    shape = CircleShape
                )
        ) {
            if (isRainbow) {
                drawCircle(brush = Brush.sweepGradient(RainbowWheelColors))
            } else {
                drawCircle(color = Color(colorArgb))
            }
        }
    }
}

private fun DrawScope.drawPenTipBase(color: Color) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.36f, h * 0.96f)
        lineTo(w * 0.38f, h * 0.72f)
        lineTo(w * 0.50f, h * 0.48f)
        lineTo(w * 0.62f, h * 0.72f)
        lineTo(w * 0.64f, h * 0.96f)
        close()
    }
    drawPath(path, color = color)
    drawLine(
        color = color.copy(alpha = 0.5f),
        start = Offset(w * 0.38f, h * 0.76f),
        end = Offset(w * 0.62f, h * 0.76f),
        strokeWidth = w * 0.06f
    )
}

private fun DrawScope.drawInkIcon(color: Color) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.50f, h * 0.14f)
        cubicTo(w * 0.72f, h * 0.38f, w * 0.68f, h * 0.60f, w * 0.56f, h * 0.68f)
        lineTo(w * 0.58f, h * 0.92f)
        lineTo(w * 0.42f, h * 0.92f)
        lineTo(w * 0.44f, h * 0.68f)
        cubicTo(w * 0.32f, h * 0.60f, w * 0.28f, h * 0.38f, w * 0.50f, h * 0.14f)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawGlowIcon(color: Color) {
    val w = size.width
    val h = size.height
    drawCircle(
        color = color.copy(alpha = 0.28f),
        radius = w * 0.34f,
        center = Offset(w * 0.50f, h * 0.44f)
    )
    drawCircle(
        color = color.copy(alpha = 0.75f),
        radius = w * 0.24f,
        center = Offset(w * 0.50f, h * 0.44f),
        style = Stroke(width = w * 0.08f)
    )
    drawPenTipBase(color)
}

private fun DrawScope.drawSparkleIcon(color: Color) {
    val w = size.width
    val h = size.height
    drawPenTipBase(color)
    drawMiniStar(Offset(w * 0.32f, h * 0.32f), w * 0.16f, color)
    drawMiniStar(Offset(w * 0.68f, h * 0.26f), w * 0.12f, color)
    drawCircle(color = color, radius = w * 0.05f, center = Offset(w * 0.52f, h * 0.18f))
    drawCircle(color = color, radius = w * 0.045f, center = Offset(w * 0.76f, h * 0.46f))
}

private fun DrawScope.drawHeartsIcon(color: Color) {
    val w = size.width
    val h = size.height
    drawPenTipBase(color)
    drawMiniHeart(Offset(w * 0.34f, h * 0.34f), w * 0.17f, color)
    drawMiniHeart(Offset(w * 0.64f, h * 0.28f), w * 0.19f, color)
    drawMiniHeart(Offset(w * 0.50f, h * 0.18f), w * 0.11f, color.copy(alpha = 0.75f))
}

private fun DrawScope.drawSnowIcon(color: Color) {
    val w = size.width
    val h = size.height
    drawPenTipBase(color)
    drawMiniSnowflake(Offset(w * 0.34f, h * 0.32f), w * 0.16f, color)
    drawMiniSnowflake(Offset(w * 0.68f, h * 0.30f), w * 0.14f, color)
}

private fun DrawScope.drawPrismIcon(color: Color, selected: Boolean) {
    val w = size.width
    val h = size.height
    // Curved prism arc behind pen nib
    drawArc(
        brush = Brush.horizontalGradient(
            listOf(Color(0xFFFF4D8D), Color(0xFFFFD83B), Color(0xFF28D5FF), Color(0xFF9F63FF))
        ),
        startAngle = 195f,
        sweepAngle = 150f,
        useCenter = false,
        style = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPenTipBase(if (selected) Color(0xFF273054) else color)
}

private fun DrawScope.drawMiniStar(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawMiniHeart(center: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + size * 0.55f)
        cubicTo(
            center.x - size * 1.0f, center.y - size * 0.10f,
            center.x - size * 0.85f, center.y - size * 0.95f,
            center.x, center.y - size * 0.30f
        )
        cubicTo(
            center.x + size * 0.85f, center.y - size * 0.95f,
            center.x + size * 1.0f, center.y - size * 0.10f,
            center.x, center.y + size * 0.55f
        )
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawMiniSnowflake(center: Offset, radius: Float, color: Color) {
    for (i in 0 until 6) {
        val rad = (i * 60.0) * PI / 180.0
        val ex = center.x + (cos(rad) * radius).toFloat()
        val ey = center.y + (sin(rad) * radius).toFloat()
        drawLine(
            color = color,
            start = center,
            end = Offset(ex, ey),
            strokeWidth = radius * 0.22f,
            cap = StrokeCap.Round
        )
    }
}
