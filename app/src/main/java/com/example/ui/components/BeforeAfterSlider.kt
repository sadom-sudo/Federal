package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import kotlin.math.roundToInt

/**
 * High-precision Before/After comparison slider that preserves the photo's exact original
 * width/height aspect ratio with zero cropping or distortion, aligns both layers pixel-for-pixel,
 * and consumes pointer down/drag gestures directly so finger scrubbing never triggers parent scroll.
 */
@Composable
fun BeforeAfterSlider(
    beforeBitmap: Bitmap,
    afterBitmap: Bitmap,
    modifier: Modifier = Modifier,
    preserveOriginalAspectRatio: Boolean = true,
    initialSplit: Float = 0.5f,
    forceOriginalOnly: Boolean = false,
    beforeLabel: String = stringResource(R.string.compare_before),
    afterLabel: String = stringResource(R.string.compare_after),
    prototypeBadgeText: String? = null,
    bottomHint: String? = null
) {
    val beforeImage = remember(beforeBitmap) { beforeBitmap.asImageBitmap() }
    val afterImage = remember(afterBitmap) { afterBitmap.asImageBitmap() }
    val imageAspectRatio = remember(beforeBitmap) {
        (beforeBitmap.width.toFloat() / beforeBitmap.height.toFloat().coerceAtLeast(1f))
            .coerceIn(0.2f, 5f)
    }

    var splitFraction by remember(beforeBitmap, afterBitmap) { mutableFloatStateOf(initialSplit) }
    var imageFrameSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val sliderDesc = stringResource(R.string.cd_before_after_slider)
    val effectiveSplit = if (forceOriginalOnly) 1f else splitFraction

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF0A0D12))
    ) {
        val frameModifier = if (preserveOriginalAspectRatio && maxWidth > 0.dp && maxHeight > 0.dp) {
            val containerRatio = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
            val fittedW = if (imageAspectRatio > containerRatio) maxWidth else maxHeight * imageAspectRatio
            val fittedH = if (imageAspectRatio > containerRatio) maxWidth / imageAspectRatio else maxHeight
            Modifier.size(width = fittedW, height = fittedH)
        } else {
            Modifier.fillMaxSize()
        }

        val scaleMode = if (preserveOriginalAspectRatio) ContentScale.FillBounds else ContentScale.Crop

        Box(
            modifier = frameModifier
                .clip(RoundedCornerShape(if (preserveOriginalAspectRatio) 14.dp else 22.dp))
                .onSizeChanged { imageFrameSize = it }
                .semantics { contentDescription = sliderDesc }
                .testTag("before_after_slider")
                .pointerInput(forceOriginalOnly, beforeBitmap, afterBitmap) {
                    if (!forceOriginalOnly) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            splitFraction = (down.position.x / width).coerceIn(0.02f, 0.98f)
                            drag(down.id) { change ->
                                change.consume()
                                splitFraction = (change.position.x / width).coerceIn(0.02f, 0.98f)
                            }
                        }
                    }
                }
        ) {
            // Bottom Layer: Enhanced ("Sonrası") image — exact same dimensions & ratio
            Image(
                bitmap = afterImage,
                contentDescription = afterLabel,
                contentScale = scaleMode,
                modifier = Modifier.fillMaxSize()
            )

            // Top Layer: Original ("Öncesi") image clipped cleanly at split line
            Image(
                bitmap = beforeImage,
                contentDescription = beforeLabel,
                contentScale = scaleMode,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val splitX = size.width * effectiveSplit
                        clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                            this@drawWithContent.drawContent()
                        }
                    }
            )

            // Vertical divider line & circular finger handle
            if (!forceOriginalOnly && imageFrameSize.width > 0) {
                val dividerX = imageFrameSize.width * effectiveSplit

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val x = size.width * effectiveSplit
                    drawLine(
                        color = Color.Black.copy(alpha = 0.45f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 5.dp.toPx()
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                val handleSizePx = with(density) { 44.dp.toPx() }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (dividerX - handleSizePx / 2f).roundToInt(),
                                y = (imageFrameSize.height / 2f - handleSizePx / 2f).roundToInt()
                            )
                        }
                        .size(44.dp)
                        .shadow(8.dp, CircleShape)
                        .border(2.dp, Color.White, CircleShape)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CompareArrows,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Before / After corner pills inside the image bounds
            if (!forceOriginalOnly) {
                ComparisonPill(
                    text = beforeLabel,
                    containerColor = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                )
                ComparisonPill(
                    text = afterLabel,
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                )
            } else {
                ComparisonPill(
                    text = stringResource(R.string.compare_showing_original),
                    containerColor = Color.Black.copy(alpha = 0.72f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(10.dp)
                )
            }
        }

        // Subtle "Prototip Önizleme" badge at top center of container
        if (!prototypeBadgeText.isNullOrBlank() && !forceOriginalOnly) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = prototypeBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }

        // Optional bottom hint pill (Home hero showcase)
        if (!bottomHint.isNullOrBlank() && !forceOriginalOnly) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.60f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = bottomHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun ComparisonPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}
