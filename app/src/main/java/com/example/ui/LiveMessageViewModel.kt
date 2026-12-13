package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.export.GifExportManager
import com.example.model.ActivePopover
import com.example.model.BackgroundPresets
import com.example.model.BrushColorPresets
import com.example.model.BrushStyle
import com.example.model.CanvasBackground
import com.example.model.DrawingStroke
import com.example.model.ExportAction
import com.example.model.PlaybackSpeed
import com.example.model.StrokePoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random

sealed class ExportState {
    data object Idle : ExportState()
    data class Exporting(val progress: Float) : ExportState()
    data class Success(
        val shareUri: Uri,
        val savedToGallery: Boolean,
        val shouldOpenShareSheet: Boolean
    ) : ExportState()

    data class Error(val message: String) : ExportState()
}

data class LiveMessageUiState(
    val strokes: List<DrawingStroke> = emptyList(),
    val activeStroke: DrawingStroke? = null,
    val selectedBrush: BrushStyle = BrushStyle.GLOW,
    val selectedColorArgb: Int = BrushColorPresets.DefaultColorArgb,
    val isRainbowColor: Boolean = false,
    val brushWidthFraction: Float = 0.028f,
    val background: CanvasBackground = BackgroundPresets.ObsidianBlack,
    val activePopover: ActivePopover = ActivePopover.NONE,
    val playbackSpeed: PlaybackSpeed = PlaybackSpeed.NORMAL,
    val exportAction: ExportAction = ExportAction.SHARE_AND_SAVE,
    val isPlayingPreview: Boolean = false,
    val exportState: ExportState = ExportState.Idle,
    val capacityLimitReached: Boolean = false
) {
    val allStrokes: List<DrawingStroke>
        get() = if (activeStroke != null) strokes + activeStroke else strokes

    val hasStrokes: Boolean
        get() = strokes.isNotEmpty() || activeStroke != null

    val totalPointCount: Int
        get() = strokes.sumOf { it.points.size } + (activeStroke?.points?.size ?: 0)

    val capacityFraction: Float
        get() = (totalPointCount.toFloat() / MAX_RECORDED_POINTS.toFloat()).coerceIn(0f, 1f)

    val hasAnimatedEffects: Boolean
        get() = allStrokes.any {
            it.brushStyle != BrushStyle.INK || it.isRainbowColor
        }

    companion object {
        const val MAX_RECORDED_POINTS = 1400
    }
}

class LiveMessageViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(LiveMessageUiState())
    val uiState: StateFlow<LiveMessageUiState> = _uiState.asStateFlow()

    private var strokeIdCounter = 1L
    private var activeStrokeStartMs = 0L

    fun togglePopover(popover: ActivePopover) {
        _uiState.update { state ->
            val next = if (state.activePopover == popover) ActivePopover.NONE else popover
            state.copy(
                activePopover = next,
                isPlayingPreview = false
            )
        }
    }

    fun dismissPopover() {
        _uiState.update { state ->
            if (state.activePopover == ActivePopover.NONE) state
            else state.copy(activePopover = ActivePopover.NONE)
        }
    }

    fun selectBrush(brush: BrushStyle) {
        _uiState.update {
            it.copy(
                selectedBrush = brush,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun updateBrushWidth(widthFraction: Float) {
        _uiState.update {
            it.copy(brushWidthFraction = widthFraction.coerceIn(0.012f, 0.065f))
        }
    }

    fun selectColor(colorArgb: Int) {
        _uiState.update {
            it.copy(
                selectedColorArgb = colorArgb,
                isRainbowColor = false,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun selectRainbowColor() {
        _uiState.update {
            it.copy(
                isRainbowColor = true,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun selectBackground(background: CanvasBackground) {
        _uiState.update {
            it.copy(
                background = background,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun selectPlaybackSpeed(speed: PlaybackSpeed) {
        _uiState.update { it.copy(playbackSpeed = speed) }
    }

    fun selectExportAction(action: ExportAction) {
        _uiState.update { it.copy(exportAction = action) }
    }

    fun loadPhotoBackground(context: Context, uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                decodeSoftwareBitmap(context, uri, maxSidePx = 1080)
            }
            if (bitmap != null) {
                _uiState.update {
                    it.copy(
                        background = CanvasBackground.Photo(
                            uriString = uri.toString(),
                            bitmap = bitmap,
                            isLightBackground = false
                        ),
                        activePopover = ActivePopover.NONE
                    )
                }
            }
        }
    }

    fun onStrokeStart(normX: Float, normY: Float) {
        val current = _uiState.value
        if (current.exportState is ExportState.Exporting) return

        val remainingBudget = LiveMessageUiState.MAX_RECORDED_POINTS - current.totalPointCount
        if (remainingBudget <= 0) {
            _uiState.update {
                it.copy(
                    activePopover = ActivePopover.NONE,
                    isPlayingPreview = false,
                    capacityLimitReached = true
                )
            }
            return
        }

        activeStrokeStartMs = System.currentTimeMillis()
        val firstPoint = StrokePoint(
            x = normX.coerceIn(0f, 1f),
            y = normY.coerceIn(0f, 1f),
            timeOffsetMs = 0L
        )
        val newStroke = DrawingStroke(
            id = strokeIdCounter++,
            points = listOf(firstPoint),
            brushStyle = current.selectedBrush,
            colorArgb = current.selectedColorArgb,
            isRainbowColor = current.isRainbowColor,
            widthFraction = current.brushWidthFraction,
            seed = Random.nextInt(1, 999999)
        )
        _uiState.update {
            it.copy(
                activeStroke = newStroke,
                activePopover = ActivePopover.NONE,
                isPlayingPreview = false,
                capacityLimitReached = false
            )
        }
    }

    fun onStrokeMove(normX: Float, normY: Float) {
        val current = _uiState.value
        val active = current.activeStroke ?: return
        if (current.totalPointCount >= LiveMessageUiState.MAX_RECORDED_POINTS) {
            _uiState.update { it.copy(capacityLimitReached = true) }
            return
        }

        val cx = normX.coerceIn(0f, 1f)
        val cy = normY.coerceIn(0f, 1f)
        val last = active.points.lastOrNull()
        if (last != null) {
            val dist = hypot(cx - last.x, cy - last.y)
            if (dist < 0.0045f) return
        }

        val nextPoint = StrokePoint(
            x = cx,
            y = cy,
            timeOffsetMs = max(0L, System.currentTimeMillis() - activeStrokeStartMs)
        )
        _uiState.update { state ->
            val currentActive = state.activeStroke ?: return@update state
            state.copy(
                activeStroke = currentActive.copy(points = currentActive.points + nextPoint)
            )
        }
    }

    fun onStrokeEnd() {
        _uiState.update { state ->
            val active = state.activeStroke ?: return@update state
            state.copy(
                strokes = state.strokes + active,
                activeStroke = null
            )
        }
    }

    fun undoLastStroke() {
        _uiState.update { state ->
            if (state.strokes.isEmpty()) return@update state
            state.copy(
                strokes = state.strokes.dropLast(1),
                activeStroke = null,
                isPlayingPreview = false,
                capacityLimitReached = false,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun clearCanvas() {
        _uiState.update { state ->
            state.copy(
                strokes = emptyList(),
                activeStroke = null,
                isPlayingPreview = false,
                capacityLimitReached = false,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun togglePlaybackPreview() {
        _uiState.update { state ->
            if (!state.hasStrokes) return@update state
            state.copy(
                isPlayingPreview = !state.isPlayingPreview,
                activePopover = ActivePopover.NONE
            )
        }
    }

    fun stopPlaybackPreview() {
        _uiState.update { state ->
            if (!state.isPlayingPreview) state else state.copy(isPlayingPreview = false)
        }
    }

    fun exportGif(context: Context, canvasAspectRatio: Float) {
        val state = _uiState.value
        val recorded = state.allStrokes
        if (recorded.isEmpty() || state.exportState is ExportState.Exporting) return

        _uiState.update {
            it.copy(
                isPlayingPreview = false,
                activePopover = ActivePopover.NONE,
                exportState = ExportState.Exporting(0.05f)
            )
        }

        viewModelScope.launch {
            try {
                val result = GifExportManager.exportAnimatedGif(
                    context = context.applicationContext,
                    background = state.background,
                    strokes = recorded,
                    canvasAspectRatio = canvasAspectRatio,
                    playbackSpeed = state.playbackSpeed,
                    exportAction = state.exportAction,
                    onProgress = { progress ->
                        _uiState.update { current ->
                            if (current.exportState is ExportState.Exporting) {
                                current.copy(exportState = ExportState.Exporting(progress))
                            } else {
                                current
                            }
                        }
                    }
                )
                val shouldShare = state.exportAction == ExportAction.SHARE_AND_SAVE ||
                    state.exportAction == ExportAction.SHARE_ONLY

                _uiState.update {
                    it.copy(
                        exportState = ExportState.Success(
                            shareUri = result.shareUri,
                            savedToGallery = result.savedToGallery,
                            shouldOpenShareSheet = shouldShare
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        exportState = ExportState.Error(
                            e.localizedMessage ?: "Export failed"
                        )
                    )
                }
            }
        }
    }

    fun consumeExportState() {
        _uiState.update { it.copy(exportState = ExportState.Idle) }
    }

    private fun decodeSoftwareBitmap(context: Context, uri: Uri, maxSidePx: Int): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    // Software allocator ensures compatibility with both Compose Canvas and GIF Bitmap rendering
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > maxSidePx) {
                        val scale = maxSidePx.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            max(1, (w * scale).toInt()),
                            max(1, (h * scale).toInt())
                        )
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sampleSize = 1
                val longest = max(bounds.outWidth, bounds.outHeight)
                while (longest / sampleSize > maxSidePx) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
