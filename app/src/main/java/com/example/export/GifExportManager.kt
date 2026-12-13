package com.example.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.engine.StrokeRenderer
import com.example.model.CanvasBackground
import com.example.model.DrawingStroke
import com.example.model.ExportAction
import com.example.model.PlaybackSpeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class GifExportResult(
    val shareUri: Uri,
    val savedToGallery: Boolean
)

object GifExportManager {

    suspend fun exportAnimatedGif(
        context: Context,
        background: CanvasBackground,
        strokes: List<DrawingStroke>,
        canvasAspectRatio: Float,
        playbackSpeed: PlaybackSpeed,
        exportAction: ExportAction,
        onProgress: (Float) -> Unit
    ): GifExportResult = withContext(Dispatchers.Default) {
        val safeAspect = canvasAspectRatio.coerceIn(0.65f, 1.8f)
        val outWidth = 400
        val rawHeight = (outWidth / safeAspect).roundToInt().coerceIn(260, 520)
        val outHeight = if (rawHeight % 2 == 0) rawHeight else rawHeight + 1

        val totalPoints = strokes.sumOf { max(1, it.points.size) }
        val drawFrames = (totalPoints / 3).coerceIn(18, 40)
        val holdFrames = 6 // ~0.9s animated shimmer hold on completed message before looping
        val totalFrames = drawFrames + holdFrames

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Clean stale cached GIFs older than the latest 5
        exportDir.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(4)
            ?.forEach { it.delete() }

        val fileName = "LiveMessage_${System.currentTimeMillis()}.gif"
        val gifFile = File(exportDir, fileName)

        val frameBitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val frameCanvas = Canvas(frameBitmap)
        val pixelBuffer = IntArray(outWidth * outHeight)

        try {
            FileOutputStream(gifFile).use { fos ->
                val encoder = AnimatedGifEncoder(outWidth, outHeight, fos)
                encoder.start(loopForever = true)

                val frameDelayMs = playbackSpeed.gifFrameDelayMs
                val holdDelayMs = 150

                for (frameIdx in 0 until totalFrames) {
                    val isHold = frameIdx >= drawFrames
                    val reveal = if (isHold) {
                        1f
                    } else {
                        ((frameIdx + 1).toFloat() / drawFrames.toFloat()).coerceIn(0.02f, 1f)
                    }
                    val animPhase = frameIdx * (frameDelayMs / 1000f) * playbackSpeed.speedMultiplier * 1.4f

                    StrokeRenderer.renderFrame(
                        canvas = frameCanvas,
                        width = outWidth.toFloat(),
                        height = outHeight.toFloat(),
                        background = background,
                        strokes = strokes,
                        revealFraction = reveal,
                        animPhase = animPhase
                    )

                    frameBitmap.getPixels(pixelBuffer, 0, outWidth, 0, 0, outWidth, outHeight)
                    encoder.addFrame(
                        argbPixels = pixelBuffer,
                        delayMs = if (isHold) holdDelayMs else frameDelayMs
                    )

                    onProgress((frameIdx + 1).toFloat() / totalFrames.toFloat() * 0.92f)
                }

                encoder.finish()
            }
        } finally {
            frameBitmap.recycle()
        }

        val shouldSave = exportAction == ExportAction.SHARE_AND_SAVE || exportAction == ExportAction.SAVE_ONLY
        val saved = if (shouldSave) {
            saveGifToGallery(context, gifFile, fileName)
        } else {
            false
        }
        onProgress(1f)

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            gifFile
        )

        GifExportResult(
            shareUri = shareUri,
            savedToGallery = saved
        )
    }

    private fun saveGifToGallery(context: Context, gifFile: File, displayName: String): Boolean {
        return try {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/LiveMessage"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            val itemUri = resolver.insert(collection, contentValues) ?: return false
            resolver.openOutputStream(itemUri)?.use { out ->
                gifFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publishValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, publishValues, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
