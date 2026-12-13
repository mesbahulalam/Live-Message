package com.example.model

import android.graphics.Bitmap
import androidx.annotation.StringRes
import com.example.R

enum class BrushStyle(@StringRes val labelRes: Int) {
    INK(R.string.brush_ink),
    GLOW(R.string.brush_glow),
    SPARKLE(R.string.brush_sparkle),
    HEARTS(R.string.brush_hearts),
    SNOW(R.string.brush_snow),
    PRISM(R.string.brush_prism)
}

enum class PlaybackSpeed(
    @StringRes val labelRes: Int,
    val speedMultiplier: Float,
    val gifFrameDelayMs: Int
) {
    SLOW(R.string.settings_speed_slow, 0.72f, 70),
    NORMAL(R.string.settings_speed_normal, 1.0f, 50),
    FAST(R.string.settings_speed_fast, 1.45f, 40)
}

enum class ExportAction(@StringRes val labelRes: Int) {
    SHARE_AND_SAVE(R.string.settings_export_share_and_save),
    SAVE_ONLY(R.string.settings_export_save_only),
    SHARE_ONLY(R.string.settings_export_share_only)
}

enum class ActivePopover {
    NONE,
    BRUSH,
    SIZE,
    COLOR,
    SETTINGS,
    BACKGROUND
}

/**
 * A single recorded point along a stroke, normalized to canvas bounds [0f..1f].
 */
data class StrokePoint(
    val x: Float,
    val y: Float,
    val timeOffsetMs: Long
)

data class DrawingStroke(
    val id: Long,
    val points: List<StrokePoint>,
    val brushStyle: BrushStyle,
    val colorArgb: Int,
    val isRainbowColor: Boolean,
    val widthFraction: Float,
    val seed: Int
)

sealed class CanvasBackground {
    abstract val id: String
    abstract val isLightBackground: Boolean

    data class SolidColor(
        override val id: String,
        val colorArgb: Int,
        override val isLightBackground: Boolean = false
    ) : CanvasBackground()

    data class Gradient(
        override val id: String,
        val startArgb: Int,
        val endArgb: Int,
        override val isLightBackground: Boolean = false
    ) : CanvasBackground()

    data class Photo(
        override val id: String = "photo",
        val uriString: String,
        val bitmap: Bitmap,
        override val isLightBackground: Boolean = false
    ) : CanvasBackground()
}

object BackgroundPresets {
    val ObsidianBlack = CanvasBackground.SolidColor(
        id = "obsidian_black",
        colorArgb = 0xFF0C0C12.toInt(),
        isLightBackground = false
    )

    val LiveBlueViolet = CanvasBackground.Gradient(
        id = "live_blue_violet",
        startArgb = 0xFF428BFF.toInt(),
        endArgb = 0xFFB83AF3.toInt(),
        isLightBackground = false
    )

    val AuroraTeal = CanvasBackground.Gradient(
        id = "aurora_teal",
        startArgb = 0xFF19B5B5.toInt(),
        endArgb = 0xFF3E6AE1.toInt(),
        isLightBackground = false
    )

    val NeonLime = CanvasBackground.Gradient(
        id = "neon_lime",
        startArgb = 0xFFB8E200.toInt(),
        endArgb = 0xFF83B80C.toInt(),
        isLightBackground = false
    )

    val CoralBlush = CanvasBackground.Gradient(
        id = "coral_blush",
        startArgb = 0xFFFF8F82.toInt(),
        endArgb = 0xFFEB577B.toInt(),
        isLightBackground = false
    )

    val SunsetAmber = CanvasBackground.Gradient(
        id = "sunset_amber",
        startArgb = 0xFFFFA844.toInt(),
        endArgb = 0xFFFF6174.toInt(),
        isLightBackground = false
    )

    val VelvetPlum = CanvasBackground.Gradient(
        id = "velvet_plum",
        startArgb = 0xFF7B5799.toInt(),
        endArgb = 0xFF473063.toInt(),
        isLightBackground = false
    )

    val MistSlate = CanvasBackground.Gradient(
        id = "mist_slate",
        startArgb = 0xFF8FA7C4.toInt(),
        endArgb = 0xFF5F7594.toInt(),
        isLightBackground = false
    )

    val MidnightInk = CanvasBackground.Gradient(
        id = "midnight_ink",
        startArgb = 0xFF272A3E.toInt(),
        endArgb = 0xFF11121B.toInt(),
        isLightBackground = false
    )

    val PurePaper = CanvasBackground.SolidColor(
        id = "pure_paper",
        colorArgb = 0xFFF7F8FC.toInt(),
        isLightBackground = true
    )

    val All: List<CanvasBackground> = listOf(
        ObsidianBlack,
        LiveBlueViolet,
        AuroraTeal,
        NeonLime,
        CoralBlush,
        SunsetAmber,
        VelvetPlum,
        MistSlate,
        MidnightInk,
        PurePaper
    )
}

object BrushColorPresets {
    val Swatches: List<Int> = listOf(
        0xFFFF3B7F.toInt(), // Neon Rose
        0xFFFFE119.toInt(), // Signature Yellow
        0xFF12C96B.toInt(), // Vivid Emerald
        0xFF2BA8FF.toInt(), // Electric Sky
        0xFF515CE6.toInt(), // Deep Cobalt
        0xFFFFFFFF.toInt(), // Pure White
        0xFFFF6E2E.toInt(), // Fiery Tangerine
        0xFFC36BFF.toInt(), // Orchid Glow
        0xFF15161E.toInt()  // Jet Black
    )

    val DefaultColorArgb: Int = 0xFFFFE119.toInt()
}
