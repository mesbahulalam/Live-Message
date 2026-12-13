package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BackgroundPresets
import com.example.model.BrushColorPresets
import com.example.model.BrushStyle
import com.example.model.CanvasBackground
import com.example.model.ExportAction
import com.example.model.PlaybackSpeed
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnDarkSecondary
import com.example.ui.theme.PopoverBorder
import com.example.ui.theme.PopoverSurface

@Composable
fun CaretPopoverContainer(
    caretOffsetFromStart: Dp? = null,
    caretOffsetFromEnd: Dp? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier) {
        // Upward pointer triangle aligned to active top-bar icon
        Box(modifier = Modifier.fillMaxWidth()) {
            val caretModifier = when {
                caretOffsetFromStart != null -> Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = caretOffsetFromStart)
                caretOffsetFromEnd != null -> Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = -caretOffsetFromEnd)
                else -> Modifier.align(Alignment.BottomCenter)
            }
            Canvas(
                modifier = caretModifier.size(width = 16.dp, height = 8.dp)
            ) {
                val path = Path().apply {
                    moveTo(size.width / 2f, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, color = PopoverSurface)
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(PopoverSurface)
                .border(1.dp, PopoverBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            content()
        }
    }
}

@Composable
fun BrushPickerPopover(
    selectedBrush: BrushStyle,
    onSelectBrush: (BrushStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    CaretPopoverContainer(
        caretOffsetFromStart = 20.dp,
        modifier = modifier
            .padding(horizontal = 12.dp)
            .testTag("brush_picker_popover")
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrushStyle.entries.forEach { brush ->
                val label = stringResource(brush.labelRes)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("brush_option_${brush.name.lowercase()}")
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { onSelectBrush(brush) }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .semantics { contentDescription = label }
                ) {
                    BrushStyleGlyph(
                        style = brush,
                        selected = brush == selectedBrush,
                        size = 38.dp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (brush == selectedBrush) OnDarkPrimary else OnDarkSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun BrushSizePopover(
    widthFraction: Float,
    colorArgb: Int,
    isRainbow: Boolean,
    onWidthChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    CaretPopoverContainer(
        caretOffsetFromStart = 72.dp,
        modifier = modifier
            .padding(horizontal = 12.dp)
            .testTag("brush_size_popover")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.width(248.dp)
        ) {
            // Live dot preview showing current thickness
            val norm = ((widthFraction - 0.012f) / (0.065f - 0.012f)).coerceIn(0f, 1f)
            Box(
                modifier = Modifier.size(30.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(28.dp)) {
                    val radius = (this.size.minDimension * 0.5f) * (0.22f + norm * 0.72f)
                    if (isRainbow) {
                        drawCircle(brush = Brush.sweepGradient(RainbowWheelColors), radius = radius)
                    } else {
                        drawCircle(color = Color(colorArgb), radius = radius)
                    }
                }
            }

            Slider(
                value = widthFraction,
                onValueChange = onWidthChange,
                valueRange = 0.012f..0.065f,
                modifier = Modifier
                    .weight(1f)
                    .testTag("brush_size_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White.copy(alpha = 0.9f),
                    inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                )
            )
        }
    }
}

@Composable
fun BrushColorPopover(
    selectedColorArgb: Int,
    isRainbow: Boolean,
    onSelectRainbow: () -> Unit,
    onSelectColor: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    CaretPopoverContainer(
        caretOffsetFromStart = 122.dp,
        modifier = modifier
            .padding(horizontal = 12.dp)
            .testTag("brush_color_popover")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Rainbow multicolor swatch
            ColorSwatchCircle(
                colorArgb = null,
                isRainbow = true,
                selected = isRainbow,
                contentDesc = "Rainbow color",
                testTagName = "color_swatch_rainbow",
                onClick = onSelectRainbow
            )

            BrushColorPresets.Swatches.forEachIndexed { idx, argb ->
                ColorSwatchCircle(
                    colorArgb = argb,
                    isRainbow = false,
                    selected = !isRainbow && selectedColorArgb == argb,
                    contentDesc = "Color swatch ${idx + 1}",
                    testTagName = "color_swatch_$idx",
                    onClick = { onSelectColor(argb) }
                )
            }
        }
    }
}

@Composable
private fun ColorSwatchCircle(
    colorArgb: Int?,
    isRainbow: Boolean,
    selected: Boolean,
    contentDesc: String,
    testTagName: String,
    onClick: () -> Unit
) {
    val isVeryLight = colorArgb == 0xFFFFFFFF.toInt() || colorArgb == 0xFFFFE119.toInt()
    val checkTint = if (isVeryLight && !isRainbow) Color(0xFF1A1B26) else Color.White

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .border(
                    width = if (selected) 2.5.dp else 1.5.dp,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.7f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(34.dp)) {
                if (isRainbow) {
                    drawCircle(brush = Brush.sweepGradient(RainbowWheelColors))
                } else if (colorArgb != null) {
                    drawCircle(color = Color(colorArgb))
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = checkTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun SettingsPopover(
    playbackSpeed: PlaybackSpeed,
    exportAction: ExportAction,
    onSelectSpeed: (PlaybackSpeed) -> Unit,
    onSelectExportAction: (ExportAction) -> Unit,
    modifier: Modifier = Modifier
) {
    CaretPopoverContainer(
        caretOffsetFromEnd = 92.dp,
        modifier = modifier
            .padding(horizontal = 12.dp)
            .testTag("settings_popover")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.width(268.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_speed_label),
                style = MaterialTheme.typography.labelMedium,
                color = OnDarkSecondary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PlaybackSpeed.entries.forEach { speed ->
                    val selected = speed == playbackSpeed
                    OptionChip(
                        label = stringResource(speed.labelRes),
                        selected = selected,
                        onClick = { onSelectSpeed(speed) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("speed_option_${speed.name.lowercase()}")
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_export_action_label),
                style = MaterialTheme.typography.labelMedium,
                color = OnDarkSecondary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ExportAction.entries.forEach { action ->
                    val selected = action == exportAction
                    OptionChip(
                        label = stringResource(action.labelRes),
                        selected = selected,
                        onClick = { onSelectExportAction(action) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_option_${action.name.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) AccentCyan.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
            .border(
                width = 1.dp,
                color = if (selected) AccentCyan else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) OnDarkPrimary else OnDarkSecondary,
            maxLines = 1
        )
    }
}

@Composable
fun BackgroundSwatchStrip(
    currentBackground: CanvasBackground,
    onPickPhoto: () -> Unit,
    onSelectBackground: (CanvasBackground) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0x660B0C14))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("background_swatch_strip"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Photo Picker tile first for instant photo background switching
        val isPhotoActive = currentBackground is CanvasBackground.Photo
        Box(
            modifier = Modifier
                .size(44.dp)
                .testTag("bg_photo_picker_tile")
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF282B42))
                .border(
                    width = if (isPhotoActive) 2.5.dp else 1.dp,
                    color = if (isPhotoActive) AccentCyan else Color.White.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp)
                )
                .clickable(role = Role.Button, onClick = onPickPhoto)
                .semantics { contentDescription = "Choose photo background" },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }

        // Solid & gradient presets (defaulting to Obsidian Black first)
        BackgroundPresets.All.forEach { preset ->
            val selected = currentBackground.id == preset.id
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .testTag("bg_swatch_${preset.id}")
                    .clip(RoundedCornerShape(10.dp))
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable(role = Role.Button) { onSelectBackground(preset) }
                    .semantics { contentDescription = "Background ${preset.id}" },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(44.dp)) {
                    when (preset) {
                        is CanvasBackground.SolidColor -> {
                            drawRect(color = Color(preset.colorArgb))
                        }

                        is CanvasBackground.Gradient -> {
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(Color(preset.startArgb), Color(preset.endArgb))
                                )
                            )
                        }

                        is CanvasBackground.Photo -> Unit
                    }
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (preset.isLightBackground) Color(0xFF181924) else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
