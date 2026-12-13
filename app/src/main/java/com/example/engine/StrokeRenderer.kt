package com.example.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.example.model.BrushStyle
import com.example.model.CanvasBackground
import com.example.model.DrawingStroke
import com.example.model.StrokePoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Unified Android Canvas renderer for Live Message.
 * Renders identical output both to the live Compose drawing surface and to
 * offscreen Bitmaps during animated GIF export.
 */
object StrokeRenderer {

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val particleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /**
     * Renders background + all strokes up to [revealFraction] (0f..1f) of total drawing progress.
     * [animPhase] is a continuous animation clock in seconds used for pulsing glow, twinkling
     * sparkles, drifting hearts, and shimmering snow/prism effects.
     */
    fun renderFrame(
        canvas: Canvas,
        width: Float,
        height: Float,
        background: CanvasBackground,
        strokes: List<DrawingStroke>,
        revealFraction: Float = 1f,
        animPhase: Float = 0f
    ) {
        drawBackground(canvas, width, height, background)

        if (strokes.isEmpty() || revealFraction <= 0f) return

        val totalSegments = strokes.sumOf { max(1, it.points.size) }
        val targetPoints = if (revealFraction >= 1f) {
            Int.MAX_VALUE
        } else {
            max(1, (totalSegments * revealFraction).toInt())
        }

        var remaining = targetPoints
        for (stroke in strokes) {
            if (remaining <= 0) break
            val count = min(stroke.points.size, remaining)
            if (count > 0) {
                drawStroke(
                    canvas = canvas,
                    width = width,
                    height = height,
                    stroke = stroke,
                    pointLimit = count,
                    animPhase = animPhase
                )
            }
            remaining -= max(1, stroke.points.size)
        }
    }

    fun drawBackground(
        canvas: Canvas,
        width: Float,
        height: Float,
        background: CanvasBackground
    ) {
        backgroundPaint.shader = null
        when (background) {
            is CanvasBackground.SolidColor -> {
                backgroundPaint.color = background.colorArgb
                canvas.drawRect(0f, 0f, width, height, backgroundPaint)
            }

            is CanvasBackground.Gradient -> {
                backgroundPaint.shader = LinearGradient(
                    0f,
                    0f,
                    width * 0.85f,
                    height,
                    background.startArgb,
                    background.endArgb,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, backgroundPaint)
                backgroundPaint.shader = null
            }

            is CanvasBackground.Photo -> {
                val bmp = background.bitmap
                if (!bmp.isRecycled && bmp.width > 0 && bmp.height > 0) {
                    val srcRect = centerCropRect(bmp.width, bmp.height, width, height)
                    val dstRect = RectF(0f, 0f, width, height)
                    canvas.drawBitmap(bmp, srcRect, dstRect, backgroundPaint)
                    // Subtle scrim for brush legibility over bright photos
                    backgroundPaint.color = Color.argb(38, 10, 10, 16)
                    canvas.drawRect(0f, 0f, width, height, backgroundPaint)
                } else {
                    backgroundPaint.color = 0xFF0C0C12.toInt()
                    canvas.drawRect(0f, 0f, width, height, backgroundPaint)
                }
            }
        }
    }

    private fun centerCropRect(bmpW: Int, bmpH: Int, dstW: Float, dstH: Float): Rect {
        val dstRatio = dstW / max(1f, dstH)
        val srcRatio = bmpW.toFloat() / max(1, bmpH).toFloat()
        return if (srcRatio > dstRatio) {
            val newW = (bmpH * dstRatio).toInt().coerceIn(1, bmpW)
            val left = (bmpW - newW) / 2
            Rect(left, 0, left + newW, bmpH)
        } else {
            val newH = (bmpW / dstRatio).toInt().coerceIn(1, bmpH)
            val top = (bmpH - newH) / 2
            Rect(0, top, bmpW, top + newH)
        }
    }

    private fun drawStroke(
        canvas: Canvas,
        width: Float,
        height: Float,
        stroke: DrawingStroke,
        pointLimit: Int,
        animPhase: Float
    ) {
        val pts = stroke.points
        if (pts.isEmpty() || pointLimit <= 0) return

        val baseSize = min(width, height)
        val strokeWidthPx = (stroke.widthFraction * baseSize).coerceAtLeast(3f)
        val count = min(pts.size, pointLimit)
        val path = buildSmoothPath(pts, count, width, height)

        when (stroke.brushStyle) {
            BrushStyle.INK -> drawInkBrush(canvas, path, pts, count, width, height, stroke, strokeWidthPx, animPhase)
            BrushStyle.GLOW -> drawGlowBrush(canvas, path, pts, count, width, height, stroke, strokeWidthPx, animPhase)
            BrushStyle.SPARKLE -> drawSparkleBrush(canvas, path, pts, count, width, height, stroke, strokeWidthPx, animPhase)
            BrushStyle.HEARTS -> drawHeartsBrush(canvas, path, pts, count, width, height, stroke, strokeWidthPx, animPhase)
            BrushStyle.SNOW -> drawSnowBrush(canvas, path, pts, count, width, height, stroke, strokeWidthPx, animPhase)
            BrushStyle.PRISM -> drawPrismBrush(canvas, pts, count, width, height, stroke, strokeWidthPx, animPhase)
        }
    }

    private fun buildSmoothPath(
        points: List<StrokePoint>,
        count: Int,
        width: Float,
        height: Float
    ): Path {
        val path = Path()
        val first = points[0]
        path.moveTo(first.x * width, first.y * height)
        if (count == 1) {
            path.lineTo(first.x * width + 0.5f, first.y * height + 0.5f)
            return path
        }
        var prevX = first.x * width
        var prevY = first.y * height
        for (i in 1 until count) {
            val curX = points[i].x * width
            val curY = points[i].y * height
            val midX = (prevX + curX) * 0.5f
            val midY = (prevY + curY) * 0.5f
            path.quadTo(prevX, prevY, midX, midY)
            prevX = curX
            prevY = curY
        }
        path.lineTo(prevX, prevY)
        return path
    }

    private fun resolveStrokeColor(stroke: DrawingStroke, t: Float, animPhase: Float): Int {
        if (!stroke.isRainbowColor) return stroke.colorArgb
        val hue = ((t * 300f + animPhase * 85f + (stroke.seed % 360)) % 360f + 360f) % 360f
        return Color.HSVToColor(floatArrayOf(hue, 0.92f, 1.0f))
    }

    private fun drawInkBrush(
        canvas: Canvas,
        path: Path,
        pts: List<StrokePoint>,
        count: Int,
        width: Float,
        height: Float,
        stroke: DrawingStroke,
        strokeWidthPx: Float,
        animPhase: Float
    ) {
        if (stroke.isRainbowColor && count > 1) {
            drawRainbowPathSegments(canvas, pts, count, width, height, stroke, strokeWidthPx, animPhase, 255)
            return
        }
        // Subtle soft shadow for depth
        strokePaint.color = Color.argb(55, 0, 0, 0)
        strokePaint.strokeWidth = strokeWidthPx * 1.15f
        canvas.save()
        canvas.translate(0f, strokeWidthPx * 0.08f)
        canvas.drawPath(path, strokePaint)
        canvas.restore()

        // Crisp main ink stroke
        strokePaint.color = stroke.colorArgb
        strokePaint.strokeWidth = strokeWidthPx
        canvas.drawPath(path, strokePaint)

        // Gloss highlight line
        strokePaint.color = Color.argb(65, 255, 255, 255)
        strokePaint.strokeWidth = strokeWidthPx * 0.25f
        canvas.drawPath(path, strokePaint)
    }

    private fun drawGlowBrush(
        canvas: Canvas,
        path: Path,
        pts: List<StrokePoint>,
        count: Int,
        width: Float,
        height: Float,
        stroke: DrawingStroke,
        strokeWidthPx: Float,
        animPhase: Float
    ) {
        val pulse = 1.0f + 0.14f * sin(animPhase * 4.5f + stroke.seed * 0.37f)
        val glowColor = if (stroke.isRainbowColor) {
            resolveStrokeColor(stroke, 0.5f, animPhase)
        } else {
            stroke.colorArgb
        }

        // Layered outer neon bloom rings (works identically on HW and SW canvas)
        val layers = listOf(
            Pair(3.1f * pulse, 28),
            Pair(2.3f * pulse, 52),
            Pair(1.65f * pulse, 96),
            Pair(1.18f, 175)
        )
        for ((mult, alpha) in layers) {
            if (stroke.isRainbowColor && count > 1) {
                drawRainbowPathSegments(canvas, pts, count, width, height, stroke, strokeWidthPx * mult, animPhase, alpha)
            } else {
                strokePaint.color = withAlpha(glowColor, alpha)
                strokePaint.strokeWidth = strokeWidthPx * mult
                canvas.drawPath(path, strokePaint)
            }
        }

        // Hot luminous white-tinted neon core
        strokePaint.color = blendWithWhite(glowColor, 0.78f)
        strokePaint.strokeWidth = strokeWidthPx * 0.52f
        canvas.drawPath(path, strokePaint)
    }

    private fun drawSparkleBrush(
        canvas: Canvas,
        path: Path,
        pts: List<StrokePoint>,
        count: Int,
        width: Float,
        height: Float,
        stroke: DrawingStroke,
        strokeWidthPx: Float,
        animPhase: Float
    ) {
        // Luminous ribbon base
        val baseColor = resolveStrokeColor(stroke, 0.35f, animPhase)
        strokePaint.color = withAlpha(baseColor, 72)
        strokePaint.strokeWidth = strokeWidthPx * 1.9f
        canvas.drawPath(path, strokePaint)

        if (stroke.isRainbowColor && count > 1) {
            drawRainbowPathSegments(canvas, pts, count, width, height, stroke, strokeWidthPx * 0.85f, animPhase, 235)
        } else {
            strokePaint.color = stroke.colorArgb
            strokePaint.strokeWidth = strokeWidthPx * 0.85f
            canvas.drawPath(path, strokePaint)
        }

        strokePaint.color = Color.argb(190, 255, 255, 255)
        strokePaint.strokeWidth = strokeWidthPx * 0.28f
        canvas.drawPath(path, strokePaint)

        // Twinkling 4-point stars + glitter dots spaced along arc length
        val stepPx = max(strokeWidthPx * 1.45f, 16f)
        sampleAlongStroke(pts, count, width, height, stepPx) { idx, x, y, t ->
            val rng = Random(stroke.seed * 31 + idx * 97)
            val color = resolveStrokeColor(stroke, t, animPhase)
            val starCount = 2
            for (s in 0 until starCount) {
                val angle = rng.nextFloat() * (2f * PI.toFloat())
                val spread = (0.4f + rng.nextFloat() * 1.65f) * strokeWidthPx
                val phaseOffset = rng.nextFloat() * 6.28f
                val twinkle = 0.45f + 0.55f * ((sin(animPhase * 6.2f + phaseOffset) + 1f) * 0.5f)
                val px = x + cos(angle) * spread
                val py = y + sin(angle) * spread
                val starRadius = strokeWidthPx * (0.42f + rng.nextFloat() * 0.55f) * twinkle

                drawFourPointStar(
                    canvas = canvas,
                    cx = px,
                    cy = py,
                    radius = starRadius,
                    rotationDeg = (animPhase * 32f + rng.nextFloat() * 90f),
                    color = if (s == 0) Color.WHITE else blendWithWhite(color, 0.55f),
                    alpha = (twinkle * 255).toInt().coerceIn(80, 255)
                )
            }
            // Tiny micro-glitter dot
            val dotAngle = rng.nextFloat() * 6.28f
            val dotDist = rng.nextFloat() * strokeWidthPx * 2.0f
            fillPaint.color = Color.argb(210, 255, 255, 255)
            canvas.drawCircle(
                x + cos(dotAngle) * dotDist,
                y + sin(dotAngle) * dotDist,
                max(1.5f, strokeWidthPx * 0.14f),
                fillPaint
            )
        }
    }

    private fun drawHeartsBrush(
        canvas: Canvas,
        path: Path,
        pts: List<StrokePoint>,
        count: Int,
        width: Float,
        height: Float,
        stroke: DrawingStroke,
        strokeWidthPx: Float,
        animPhase: Float
    ) {
        // Soft romantic ribbon trail beneath floating hearts
        val baseColor = resolveStrokeColor(stroke, 0.5f, animPhase)
        strokePaint.color = withAlpha(baseColor, 70)
        strokePaint.strokeWidth = strokeWidthPx * 1.45f
        canvas.drawPath(path, strokePaint)

        if (stroke.isRainbowColor && count > 1) {
            drawRainbowPathSegments(canvas, pts, count, width, height, stroke, strokeWidthPx * 0.52f, animPhase, 210)
        } else {
            strokePaint.color = blendWithWhite(stroke.colorArgb, 0.25f)
            strokePaint.strokeWidth = strokeWidthPx * 0.52f
            canvas.drawPath(path, strokePaint)
        }

        // Animated bouncing & floating hearts along stroke
        val stepPx = max(strokeWidthPx * 1.9f, 22f)
        sampleAlongStroke(pts, count, width, height, stepPx) { idx, x, y, t ->
            val rng = Random(stroke.seed * 53 + idx * 131)
            val heartColor = resolveStrokeColor(stroke, t, animPhase)
            val offsetAngle = rng.nextFloat() * 6.28f
            val offsetDist = (0.3f + rng.nextFloat() * 1.25f) * strokeWidthPx
            val phase = rng.nextFloat() * 6.28f
            val floatUp = sin(animPhase * 3.4f + phase) * strokeWidthPx * 0.35f
            val pulseScale = 0.85f + 0.22f * sin(animPhase * 4.8f + phase)
            val tilt = (rng.nextFloat() - 0.5f) * 34f

            val hx = x + cos(offsetAngle) * offsetDist
            val hy = y + sin(offsetAngle) * offsetDist - floatUp
            val size = strokeWidthPx * (0.72f + rng.nextFloat() * 0.45f) * pulseScale

            // Outer soft glow behind heart
            drawHeart(canvas, hx, hy, size * 1.25f, tilt, withAlpha(heartColor, 70))
            // Main vibrant heart
            drawHeart(canvas, hx, hy, size, tilt, heartColor)
            // Inner specular highlight heart
            drawHeart(
                canvas,
                hx - size * 0.14f,
                hy - size * 0.16f,
                size * 0.32f,
                tilt,
                Color.argb(175, 255, 255, 255)
            )
        }
    }

    private fun drawSnowBrush(
        canvas: Canvas,
        path: Path,
        pts: List<StrokePoint>,
        count: Int,
        width: Float,
        height: Float,
        stroke: DrawingStroke,
        strokeWidthPx: Float,
        animPhase: Float
    ) {
        // Frosty luminous trail
        val baseColor = resolveStrokeColor(stroke, 0.5f, animPhase)
        strokePaint.color = withAlpha(blendWithWhite(baseColor, 0.5f), 85)
        strokePaint.strokeWidth = strokeWidthPx * 1.55f
        canvas.drawPath(path, strokePaint)

        strokePaint.color = Color.argb(215, 255, 255, 255)
        strokePaint.strokeWidth = strokeWidthPx * 0.38f
        canvas.drawPath(path, strokePaint)

        // Rotating 6-branch crystalline snowflakes
        val stepPx = max(strokeWidthPx * 2.1f, 24f)
        sampleAlongStroke(pts, count, width, height, stepPx) { idx, x, y, t ->
            val rng = Random(stroke.seed * 71 + idx * 149)
            val tintColor = resolveStrokeColor(stroke, t, animPhase)
            val angle = rng.nextFloat() * 6.28f
            val dist = (0.35f + rng.nextFloat() * 1.35f) * strokeWidthPx
            val driftX = sin(animPhase * 2.4f + idx) * strokeWidthPx * 0.25f
            val driftY = cos(animPhase * 2.0f + idx) * strokeWidthPx * 0.25f
            val cx = x + cos(angle) * dist + driftX
            val cy = y + sin(angle) * dist + driftY
            val radius = strokeWidthPx * (0.55f + rng.nextFloat() * 0.55f)
            val rot = animPhase * (if (idx % 2 == 0) 28f else -24f) + rng.nextFloat() * 60f

            drawSnowflake(
                canvas = canvas,
                cx = cx,
                cy = cy,
                radius = radius,
                rotationDeg = rot,
                color = blendWithWhite(tintColor, 0.65f)
            )
        }
    }

    private fun drawPrismBrush(
        canvas: Canvas,
        pts: List<StrokePoint>,
        count: Int,
        width: Float,
        height: Float,
        stroke: DrawingStroke,
        strokeWidthPx: Float,
        animPhase: Float
    ) {
        if (count == 1) {
            val p = pts[0]
            val c = resolveStrokeColor(stroke.copy(isRainbowColor = true), 0f, animPhase)
            fillPaint.color = withAlpha(c, 95)
            canvas.drawCircle(p.x * width, p.y * height, strokeWidthPx * 0.9f, fillPaint)
            fillPaint.color = c
            canvas.drawCircle(p.x * width, p.y * height, strokeWidthPx * 0.55f, fillPaint)
            return
        }

        // Dynamic calligraphic multi-hue ribbon with shimmering sheen
        val rainbowStroke = stroke.copy(isRainbowColor = true)
        drawRainbowPathSegments(canvas, pts, count, width, height, rainbowStroke, strokeWidthPx * 1.75f, animPhase, 58)
        drawRainbowPathSegments(canvas, pts, count, width, height, rainbowStroke, strokeWidthPx * 1.05f, animPhase, 245)

        // Bright white ribbon edge highlight
        val highlightPath = buildSmoothPath(pts, count, width, height)
        strokePaint.color = Color.argb(140, 255, 255, 255)
        strokePaint.strokeWidth = strokeWidthPx * 0.26f
        canvas.save()
        canvas.translate(-strokeWidthPx * 0.14f, -strokeWidthPx * 0.14f)
        canvas.drawPath(highlightPath, strokePaint)
        canvas.restore()
    }

    private fun drawRainbowPathSegments(
        canvas: Canvas,
        pts: List<StrokePoint>,
        count: Int,
        width: Float,
        height: Float,
        stroke: DrawingStroke,
        strokeWidthPx: Float,
        animPhase: Float,
        alpha: Int
    ) {
        strokePaint.strokeWidth = strokeWidthPx
        val denom = max(1, count - 1).toFloat()
        for (i in 1 until count) {
            val p0 = pts[i - 1]
            val p1 = pts[i]
            val t = i / denom
            val color = resolveStrokeColor(stroke.copy(isRainbowColor = true), t, animPhase)
            strokePaint.color = withAlpha(color, alpha)
            canvas.drawLine(
                p0.x * width,
                p0.y * height,
                p1.x * width,
                p1.y * height,
                strokePaint
            )
        }
    }

    private inline fun sampleAlongStroke(
        pts: List<StrokePoint>,
        count: Int,
        width: Float,
        height: Float,
        stepPx: Float,
        onSample: (index: Int, x: Float, y: Float, t: Float) -> Unit
    ) {
        if (count <= 0) return
        val firstX = pts[0].x * width
        val firstY = pts[0].y * height
        onSample(0, firstX, firstY, 0f)
        if (count == 1) return

        var accum = 0f
        var sampleIdx = 1
        var prevX = firstX
        var prevY = firstY
        val denom = max(1, count - 1).toFloat()

        for (i in 1 until count) {
            val curX = pts[i].x * width
            val curY = pts[i].y * height
            val segLen = hypot(curX - prevX, curY - prevY)
            if (segLen > 0.001f) {
                var dist = stepPx - accum
                while (dist <= segLen) {
                    val ratio = dist / segLen
                    val sx = prevX + (curX - prevX) * ratio
                    val sy = prevY + (curY - prevY) * ratio
                    onSample(sampleIdx++, sx, sy, (i - 1 + ratio) / denom)
                    dist += stepPx
                }
                accum = segLen - (dist - stepPx)
            }
            prevX = curX
            prevY = curY
        }
    }

    private fun drawFourPointStar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        rotationDeg: Float,
        color: Int,
        alpha: Int
    ) {
        if (radius < 1.5f) return
        val inner = radius * 0.24f
        val starPath = Path().apply {
            moveTo(0f, -radius)
            quadTo(inner * 0.4f, -inner * 0.4f, radius, 0f)
            quadTo(inner * 0.4f, inner * 0.4f, 0f, radius)
            quadTo(-inner * 0.4f, inner * 0.4f, -radius, 0f)
            quadTo(-inner * 0.4f, -inner * 0.4f, 0f, -radius)
            close()
        }
        fillPaint.color = withAlpha(color, alpha)
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(rotationDeg)
        canvas.drawPath(starPath, fillPaint)
        canvas.restore()
    }

    private fun drawHeart(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        rotationDeg: Float,
        color: Int
    ) {
        if (size < 2f) return
        val path = Path().apply {
            moveTo(0f, size * 0.35f)
            cubicTo(-size * 0.75f, -size * 0.15f, -size * 0.65f, -size * 0.85f, 0f, -size * 0.32f)
            cubicTo(size * 0.65f, -size * 0.85f, size * 0.75f, -size * 0.15f, 0f, size * 0.35f)
            close()
        }
        fillPaint.color = color
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(rotationDeg)
        canvas.drawPath(path, fillPaint)
        canvas.restore()
    }

    private fun drawSnowflake(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        rotationDeg: Float,
        color: Int
    ) {
        if (radius < 2f) return
        particleStrokePaint.color = color
        particleStrokePaint.strokeWidth = max(1.4f, radius * 0.16f)
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(rotationDeg)
        for (arm in 0 until 6) {
            canvas.drawLine(0f, 0f, 0f, -radius, particleStrokePaint)
            val branchY = -radius * 0.58f
            val branchLen = radius * 0.28f
            canvas.drawLine(0f, branchY, -branchLen * 0.7f, branchY - branchLen * 0.7f, particleStrokePaint)
            canvas.drawLine(0f, branchY, branchLen * 0.7f, branchY - branchLen * 0.7f, particleStrokePaint)
            canvas.rotate(60f)
        }
        canvas.restore()
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(
            alpha.coerceIn(0, 255),
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        )
    }

    private fun blendWithWhite(color: Int, ratio: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * ratio).toInt().coerceIn(0, 255)
        return Color.argb(255, r, g, b)
    }
}
