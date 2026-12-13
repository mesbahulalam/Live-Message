package com.example.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.engine.StrokeRenderer
import com.example.model.ActivePopover
import com.example.model.CanvasBackground
import com.example.ui.components.BackgroundSwatchStrip
import com.example.ui.components.BrushColorButton
import com.example.ui.components.BrushColorPopover
import com.example.ui.components.BrushPickerPopover
import com.example.ui.components.BrushSizeButton
import com.example.ui.components.BrushSizePopover
import com.example.ui.components.BrushStyleGlyph
import com.example.ui.components.SettingsPopover
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnDarkSecondary
import com.example.ui.theme.PopoverSurface
import com.example.ui.theme.SheetBackdropScrim
import kotlin.math.max

@Composable
fun LiveMessageScreen(
    viewModel: LiveMessageViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var animPhase by remember { mutableFloatStateOf(0f) }
    var previewReveal by remember { mutableFloatStateOf(1f) }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.loadPhotoBackground(context, uri)
        }
    }

    // Intercept Back press to close popovers or stop preview before closing app
    BackHandler(enabled = uiState.activePopover != ActivePopover.NONE || uiState.isPlayingPreview) {
        when {
            uiState.activePopover != ActivePopover.NONE -> viewModel.dismissPopover()
            uiState.isPlayingPreview -> viewModel.stopPlaybackPreview()
        }
    }

    // Continuous 60fps animation clock when effect brushes or preview playback are active
    val shouldAnimate = uiState.isPlayingPreview || uiState.hasAnimatedEffects
    LaunchedEffect(shouldAnimate, uiState.isPlayingPreview, uiState.playbackSpeed, uiState.totalPointCount) {
        if (!shouldAnimate) {
            previewReveal = 1f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        var playbackElapsedSec = 0f
        val drawDurationSec = ((uiState.totalPointCount / 95f).coerceIn(1.1f, 3.8f)) /
            uiState.playbackSpeed.speedMultiplier
        val holdDurationSec = 0.85f
        val cycleDurationSec = drawDurationSec + holdDurationSec

        if (uiState.isPlayingPreview) {
            previewReveal = 0.02f
        } else {
            previewReveal = 1f
        }

        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    animPhase += dt
                    if (uiState.isPlayingPreview) {
                        playbackElapsedSec = (playbackElapsedSec + dt) % cycleDurationSec
                        previewReveal = (playbackElapsedSec / drawDurationSec).coerceIn(0.01f, 1f)
                    } else {
                        previewReveal = 1f
                    }
                }
                lastNanos = frameNanos
            }
        }
    }

    // Handle export completion (Gallery confirmation + Native Share Sheet)
    val savedMsg = stringResource(R.string.export_saved_to_gallery)
    val shareTitle = stringResource(R.string.export_share_chooser_title)
    val errorFallback = stringResource(R.string.export_error_generic)

    LaunchedEffect(uiState.exportState) {
        when (val exp = uiState.exportState) {
            is ExportState.Success -> {
                if (exp.shouldOpenShareSheet) {
                    launchGifShareSheet(context, exp.shareUri, shareTitle)
                }
                if (exp.savedToGallery) {
                    snackbarHostState.showSnackbar(savedMsg)
                }
                viewModel.consumeExportState()
            }

            is ExportState.Error -> {
                snackbarHostState.showSnackbar(exp.message.ifBlank { errorFallback })
                viewModel.consumeExportState()
            }

            else -> Unit
        }
    }

    // Show subtle message if stroke length limit is reached
    val limitMsg = stringResource(R.string.status_recording_limit)
    LaunchedEffect(uiState.capacityLimitReached) {
        if (uiState.capacityLimitReached) {
            snackbarHostState.showSnackbar(limitMsg)
        }
    }

    // Root container: dimmed upper backdrop + compact half-screen drawing pad anchored to bottom
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(SheetBackdropScrim)
    ) {
        val isWideScreen = maxWidth >= 600.dp
        val padHeight = (maxHeight * 0.62f).coerceIn(390.dp, 620.dp)
        val sheetShape = if (isWideScreen) {
            RoundedCornerShape(24.dp)
        } else {
            RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        }

        // Upper translucent area: tapping dismisses any open popover cleanly
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    viewModel.dismissPopover()
                }
        )

        // Snackbar positioned neatly near the top safe area above the half-screen sheet
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )

        // Half-screen Live Message Drawing Pad anchored to the bottom
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(
                    if (isWideScreen) {
                        Modifier
                            .widthIn(max = 560.dp)
                            .padding(horizontal = 24.dp, vertical = 16.dp)
                            .navigationBarsPadding()
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )
                .height(padHeight)
                .testTag("live_message_sheet"),
            shape = sheetShape,
            color = Color(0xFF0C0C12),
            shadowElevation = 18.dp
        ) {
            val isLightBg = uiState.background.isLightBackground
            val headerScrimColor = if (isLightBg) Color(0xCC1B1E2E) else Color(0x38080A14)
            val footerScrimColor = if (isLightBg) Color(0xD91B1E2E) else Color(0x4A080A14)

            Box(modifier = Modifier.fillMaxSize()) {
                // Full-bleed live drawing canvas spanning the entire pad behind translucent header/footer
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("drawing_canvas")
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val w = max(1, size.width).toFloat()
                                val h = max(1, size.height).toFloat()
                                viewModel.onStrokeStart(down.position.x / w, down.position.y / h)
                                down.consume()

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val activeChange = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                    if (activeChange == null || !activeChange.pressed) {
                                        viewModel.onStrokeEnd()
                                        break
                                    }
                                    viewModel.onStrokeMove(
                                        activeChange.position.x / w,
                                        activeChange.position.y / h
                                    )
                                    activeChange.consume()
                                }
                            }
                        }
                ) {
                    val reveal = if (uiState.isPlayingPreview) previewReveal else 1f
                    StrokeRenderer.renderFrame(
                        canvas = drawContext.canvas.nativeCanvas,
                        width = size.width,
                        height = size.height,
                        background = uiState.background,
                        strokes = uiState.allStrokes,
                        revealFraction = reveal,
                        animPhase = animPhase
                    )
                }

                // Centered empty-state hint matching Samsung Live Message ("Draw or write message here")
                AnimatedVisibility(
                    visible = !uiState.hasStrokes && uiState.activePopover == ActivePopover.NONE,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp)
                ) {
                    Text(
                        text = stringResource(R.string.canvas_placeholder_prompt),
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (isLightBg) Color(0x66181A26) else Color(0x78FFFFFF),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("canvas_placeholder_text")
                    )
                }

                // Live column layout for Top Bar + Popovers + Bottom Swatch Tray + Bottom Action Bar
                Column(modifier = Modifier.fillMaxSize()) {
                    // Top Quick Controls Bar
                    TopToolBar(
                        uiState = uiState,
                        scrimColor = headerScrimColor,
                        onBrushClick = { viewModel.togglePopover(ActivePopover.BRUSH) },
                        onSizeClick = { viewModel.togglePopover(ActivePopover.SIZE) },
                        onColorClick = { viewModel.togglePopover(ActivePopover.COLOR) },
                        onSettingsClick = { viewModel.togglePopover(ActivePopover.SETTINGS) },
                        onDoneClick = {
                            val ratio = if (canvasSize.height > 0) {
                                canvasSize.width.toFloat() / canvasSize.height.toFloat()
                            } else {
                                0.9f
                            }
                            viewModel.exportGif(context, ratio)
                        }
                    )

                    // Slim capacity or playback progress line directly under top bar
                    val barProgress = if (uiState.isPlayingPreview) previewReveal else uiState.capacityFraction
                    if (barProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(Color.White.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(barProgress.coerceIn(0f, 1f))
                                    .height(2.5.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(AccentCyan, AccentViolet)
                                        )
                                    )
                            )
                        }
                    }

                    // Middle area: floating top popovers + playback badge
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        // Top floating caret popovers (Brush, Size, Color, Settings)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.activePopover == ActivePopover.BRUSH,
                            enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                            modifier = Modifier.align(Alignment.TopStart)
                        ) {
                            BrushPickerPopover(
                                selectedBrush = uiState.selectedBrush,
                                onSelectBrush = { viewModel.selectBrush(it) }
                            )
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.activePopover == ActivePopover.SIZE,
                            enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                            modifier = Modifier.align(Alignment.TopStart)
                        ) {
                            BrushSizePopover(
                                widthFraction = uiState.brushWidthFraction,
                                colorArgb = uiState.selectedColorArgb,
                                isRainbow = uiState.isRainbowColor,
                                onWidthChange = { viewModel.updateBrushWidth(it) }
                            )
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.activePopover == ActivePopover.COLOR,
                            enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                            modifier = Modifier.align(Alignment.TopStart)
                        ) {
                            BrushColorPopover(
                                selectedColorArgb = uiState.selectedColorArgb,
                                isRainbow = uiState.isRainbowColor,
                                onSelectRainbow = { viewModel.selectRainbowColor() },
                                onSelectColor = { viewModel.selectColor(it) }
                            )
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.activePopover == ActivePopover.SETTINGS,
                            enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            SettingsPopover(
                                playbackSpeed = uiState.playbackSpeed,
                                exportAction = uiState.exportAction,
                                onSelectSpeed = { viewModel.selectPlaybackSpeed(it) },
                                onSelectExportAction = { viewModel.selectExportAction(it) }
                            )
                        }

                        // Subtle live preview pill badge
                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.isPlayingPreview,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(PopoverSurface)
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.status_previewing),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnDarkPrimary
                                )
                            }
                        }

                        // Background swatch & Photo picker strip docked cleanly above bottom bar
                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.activePopover == ActivePopover.BACKGROUND,
                            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            BackgroundSwatchStrip(
                                currentBackground = uiState.background,
                                onPickPhoto = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onSelectBackground = { viewModel.selectBackground(it) }
                            )
                        }
                    }

                    // Minimal Bottom Action Bar: Background (Color/Photo), Undo, Clear, Play/Stop
                    BottomActionBar(
                        uiState = uiState,
                        scrimColor = footerScrimColor,
                        applyNavInsets = !isWideScreen,
                        onBackgroundClick = { viewModel.togglePopover(ActivePopover.BACKGROUND) },
                        onUndoClick = { viewModel.undoLastStroke() },
                        onClearClick = { viewModel.clearCanvas() },
                        onPlayToggleClick = { viewModel.togglePlaybackPreview() }
                    )
                }

                // Exporting GIF progress overlay
                val exportState = uiState.exportState
                if (exportState is ExportState.Exporting) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xA60B0C14))
                            .testTag("exporting_overlay"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(PopoverSurface)
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                progress = { exportState.progress.coerceIn(0.05f, 1f) },
                                color = AccentCyan,
                                trackColor = Color.White.copy(alpha = 0.2f),
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = stringResource(R.string.export_rendering_gif),
                                style = MaterialTheme.typography.titleMedium,
                                color = OnDarkPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopToolBar(
    uiState: LiveMessageUiState,
    scrimColor: Color,
    onBrushClick: () -> Unit,
    onSizeClick: () -> Unit,
    onColorClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onDoneClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(scrimColor)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Brush Style Button
        val brushDesc = stringResource(R.string.action_brush_style)
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("brush_style_button")
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onBrushClick)
                .semantics { contentDescription = brushDesc },
            contentAlignment = Alignment.Center
        ) {
            BrushStyleGlyph(
                style = uiState.selectedBrush,
                selected = uiState.activePopover == ActivePopover.BRUSH,
                size = 36.dp
            )
        }

        // 2. Brush Thickness Button
        BrushSizeButton(
            colorArgb = uiState.selectedColorArgb,
            isRainbow = uiState.isRainbowColor,
            widthFraction = uiState.brushWidthFraction,
            isActive = uiState.activePopover == ActivePopover.SIZE,
            contentDesc = stringResource(R.string.action_brush_size),
            onClick = onSizeClick
        )

        // 3. Brush Color Button
        BrushColorButton(
            colorArgb = uiState.selectedColorArgb,
            isRainbow = uiState.isRainbowColor,
            isActive = uiState.activePopover == ActivePopover.COLOR,
            contentDesc = stringResource(R.string.action_brush_color),
            onClick = onColorClick
        )

        Spacer(modifier = Modifier.weight(1f))

        // 4. Settings Button
        val settingsDesc = stringResource(R.string.action_settings)
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("settings_button")
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onSettingsClick)
                .semantics { contentDescription = settingsDesc },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = null,
                tint = if (uiState.activePopover == ActivePopover.SETTINGS) AccentCyan else OnDarkPrimary,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        // 5. One-Tap Done & Export Pill Button
        val canExport = uiState.hasStrokes && uiState.exportState !is ExportState.Exporting
        val doneLabel = stringResource(R.string.action_done)
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("done_export_button")
                .clip(RoundedCornerShape(20.dp))
                .background(
                    if (canExport) {
                        Brush.horizontalGradient(listOf(AccentCyan, AccentViolet))
                    } else {
                        Brush.horizontalGradient(
                            listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.16f))
                        )
                    }
                )
                .clickable(enabled = canExport, role = Role.Button, onClick = onDoneClick)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .semantics { contentDescription = doneLabel },
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (canExport) Color.White else OnDarkSecondary.copy(alpha = 0.45f),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = doneLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (canExport) Color.White else OnDarkSecondary.copy(alpha = 0.45f)
                )
            }
        }
    }
}

@Composable
private fun BottomActionBar(
    uiState: LiveMessageUiState,
    scrimColor: Color,
    applyNavInsets: Boolean,
    onBackgroundClick: () -> Unit,
    onUndoClick: () -> Unit,
    onClearClick: () -> Unit,
    onPlayToggleClick: () -> Unit
) {
    val barModifier = Modifier
        .fillMaxWidth()
        .background(scrimColor)
        .then(if (applyNavInsets) Modifier.navigationBarsPadding() else Modifier)
        .padding(horizontal = 12.dp, vertical = 6.dp)

    Row(
        modifier = barModifier.testTag("bottom_action_bar"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isPhotoBg = uiState.background is CanvasBackground.Photo
        BottomBarIconButton(
            icon = if (isPhotoBg) Icons.Outlined.PhotoLibrary else Icons.Outlined.Palette,
            label = stringResource(R.string.action_background),
            enabled = true,
            highlighted = uiState.activePopover == ActivePopover.BACKGROUND || isPhotoBg,
            testTagName = "background_toggle_button",
            onClick = onBackgroundClick
        )

        BottomBarIconButton(
            icon = Icons.AutoMirrored.Rounded.Undo,
            label = stringResource(R.string.action_undo),
            enabled = uiState.strokes.isNotEmpty(),
            highlighted = false,
            testTagName = "undo_button",
            onClick = onUndoClick
        )

        BottomBarIconButton(
            icon = Icons.Outlined.DeleteOutline,
            label = stringResource(R.string.action_clear),
            enabled = uiState.hasStrokes,
            highlighted = false,
            testTagName = "clear_button",
            onClick = onClearClick
        )

        BottomBarIconButton(
            icon = if (uiState.isPlayingPreview) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
            label = stringResource(
                if (uiState.isPlayingPreview) R.string.action_stop else R.string.action_play
            ),
            enabled = uiState.hasStrokes,
            highlighted = uiState.isPlayingPreview,
            testTagName = "play_preview_button",
            onClick = onPlayToggleClick
        )
    }
}

@Composable
private fun BottomBarIconButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    highlighted: Boolean,
    testTagName: String,
    onClick: () -> Unit
) {
    val tint = when {
        highlighted -> AccentCyan
        enabled -> OnDarkPrimary
        else -> OnDarkPrimary.copy(alpha = 0.32f)
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
            .clip(CircleShape)
            .background(
                if (highlighted) AccentCyan.copy(alpha = 0.16f) else Color.Transparent
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(26.dp)
        )
    }
}

private fun launchGifShareSheet(context: Context, gifUri: Uri, chooserTitle: String) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/gif"
        putExtra(Intent.EXTRA_STREAM, gifUri)
        clipData = ClipData.newRawUri("Live Message GIF", gifUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}
