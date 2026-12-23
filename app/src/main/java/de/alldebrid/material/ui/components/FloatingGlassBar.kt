package de.alldebrid.material.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.roundToInt

/** Extra bottom clearance so scrollable lists clear the floating pill navigation bar cleanly. */
val LocalBottomBarSpace = staticCompositionLocalOf { 0.dp }

/** Whether MEGA-Untis-style glass cards and blurred floating surfaces are enabled. */
val LocalGlassDesign = staticCompositionLocalOf { true }

object FloatingBarDefaults {
    val BarHeight = 68.dp
    val BarBottomMargin = 10.dp
    val ActionHeight = 56.dp
    val BarInset = 6.dp
    val SlotMaxWidth = 112.dp
    val LabelPadding = 4.dp
    val EdgeWidth = 1.dp

    val BottomBarClearance: Dp = BarHeight + BarBottomMargin + 22.dp

    @Composable
    fun isDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

    @Composable
    fun containerColor(glass: Boolean, selected: Boolean = false): Color {
        val dark = isDark()
        return if (glass) {
            if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (dark) 0.62f else 0.78f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (dark) 0.42f else 0.68f)
            }
        } else {
            if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
        }
    }

    @Composable
    fun contentColor(selected: Boolean = false): Color =
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant

    @Composable
    fun borderBrush(glass: Boolean, selected: Boolean = false): Brush {
        val dark = isDark()
        if (glass) {
            val top = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.68f else 0.55f)
            } else {
                Color.White.copy(alpha = if (dark) 0.26f else 0.70f)
            }
            val bottom = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.22f else 0.20f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = if (dark) 0.28f else 0.35f)
            }
            return Brush.verticalGradient(listOf(top, bottom))
        }
        val solid = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.45f else 0.35f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (dark) 0.55f else 0.7f)
        }
        return Brush.verticalGradient(listOf(solid, solid))
    }
}

/**
 * MEGA-Untis-inspired glass card block:
 * renders as frosted translucent glass with a subtle top highlight sheen and crisp 1dp rim border
 * when glass design is enabled, or as a standard Material 3 elevated card otherwise.
 */
@Composable
fun GlassBlockCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val glass = LocalGlassDesign.current
    if (!glass) {
        Card(
            modifier = modifier.animateContentSize(),
            shape = shape,
            colors = CardDefaults.cardColors(
                containerColor = if (highlighted) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                }
            ),
            content = content
        )
        return
    }

    val dark = FloatingBarDefaults.isDark()
    val base = if (highlighted) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val fill = base.copy(alpha = if (dark) 0.36f else 0.56f)
    val sheen = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.09f else 0.42f),
            Color.Transparent
        )
    )
    val borderBrush = FloatingBarDefaults.borderBrush(glass = true, selected = highlighted)

    Column(
        modifier = modifier
            .animateContentSize()
            .clip(shape)
            .background(fill, shape)
            .background(sheen, shape)
            .border(BorderStroke(FloatingBarDefaults.EdgeWidth, borderBrush), shape),
        content = content
    )
}

/** Subtle ambient color glow behind glass blocks (like MEGA Untis Glass theme). */
@Composable
fun Modifier.glassAmbientBackground(enabled: Boolean): Modifier {
    if (!enabled) return this.background(MaterialTheme.colorScheme.background)
    val dark = FloatingBarDefaults.isDark()
    val bg = MaterialTheme.colorScheme.background
    val glowTop = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (dark) 0.22f else 0.35f)
    val glowBottom = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = if (dark) 0.18f else 0.28f)
    return this.background(
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to glowTop.compositeOver(bg),
                0.35f to bg,
                0.75f to bg,
                1.0f to glowBottom.compositeOver(bg)
            )
        )
    )
}

@Composable
private fun Modifier.floatingGlassFill(
    glass: Boolean,
    color: Color,
    shape: Shape,
    hazeState: HazeState?
): Modifier {
    val screen = MaterialTheme.colorScheme.background
    val solid = color.compositeOver(screen)
    if (!glass || hazeState == null) {
        return this
            .shadow(elevation = 10.dp, shape = shape, clip = false)
            .background(solid, shape)
            .clip(shape)
    }
    return this
        .clip(shape)
        .hazeEffect(hazeState) {
            backgroundColor = screen
            tints = listOf(HazeTint(solid.copy(alpha = 0.62f)))
            fallbackTint = HazeTint(solid)
            blurRadius = 26.dp
            noiseFactor = 0f
            inputScale = HazeInputScale.Auto
        }
}

@Composable
private fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.94f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Immutable
data class FloatingPillItem(
    val icon: ImageVector,
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit
)

/**
 * Floating pill navigation bar modeled after MEGA Untis (MegaPillBar):
 * wider pill with soft bottom scrim fade (preventing harsh overlap at the bottom edge),
 * spring-animated sliding selection pill, optional Haze glass blur, and hideable labels.
 */
@Composable
fun FloatingPillBar(
    items: List<FloatingPillItem>,
    showLabels: Boolean,
    glassDesign: Boolean,
    hazeState: HazeState?,
    modifier: Modifier = Modifier
) {
    val bgColor = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.55f to bgColor.copy(alpha = 0.65f),
                        1.0f to bgColor.copy(alpha = 0.96f)
                    )
                )
            )
            .windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = FloatingBarDefaults.BarBottomMargin),
        contentAlignment = Alignment.Center
    ) {
        val shape = CircleShape
        Box(
            modifier = Modifier
                .widthIn(
                    max = FloatingBarDefaults.BarInset * 2 + FloatingBarDefaults.SlotMaxWidth * items.size
                )
                .fillMaxWidth()
                .height(FloatingBarDefaults.BarHeight)
                .floatingGlassFill(
                    glass = glassDesign,
                    color = FloatingBarDefaults.containerColor(glass = glassDesign, selected = false),
                    shape = shape,
                    hazeState = hazeState
                )
                .border(
                    width = FloatingBarDefaults.EdgeWidth,
                    brush = FloatingBarDefaults.borderBrush(glass = glassDesign, selected = false),
                    shape = shape
                )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = FloatingBarDefaults.BarInset)
            ) {
                val slots = remember { mutableStateMapOf<Int, IntRange>() }
                val weights = if (showLabels) {
                    pillLabelWeights(items.map { it.label }, maxWidth)
                } else {
                    items.map { 1f }
                }

                SelectionIndicator(
                    span = slots[items.indexOfFirst { it.selected }],
                    glassDesign = glassDesign,
                    modifier = Modifier.align(AbsoluteAlignment.CenterLeft)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        PillAction(
                            item = item,
                            weight = weights[index],
                            showLabel = showLabels,
                            modifier = Modifier.onPlaced { coordinates ->
                                val left = coordinates.positionInParent().x.roundToInt()
                                slots[index] = left until left + coordinates.size.width
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionIndicator(
    span: IntRange?,
    glassDesign: Boolean,
    modifier: Modifier = Modifier
) {
    span ?: return
    val animation = spring<Int>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    val left by animateIntAsState(span.first, animation, label = "pillIndicatorLeft")
    val width by animateIntAsState(span.last + 1 - span.first, animation, label = "pillIndicatorWidth")
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .absoluteOffset { IntOffset(left, 0) }
            .width(with(density) { width.toDp() })
            .height(FloatingBarDefaults.ActionHeight)
            .background(
                color = FloatingBarDefaults.containerColor(glass = glassDesign, selected = true),
                shape = CircleShape
            )
            .border(
                width = FloatingBarDefaults.EdgeWidth,
                brush = FloatingBarDefaults.borderBrush(glass = glassDesign, selected = true),
                shape = CircleShape
            )
    )
}

@Composable
private fun RowScope.PillAction(
    item: FloatingPillItem,
    weight: Float,
    showLabel: Boolean,
    modifier: Modifier = Modifier
) {
    val contentColor by animateColorAsState(
        targetValue = FloatingBarDefaults.contentColor(item.selected),
        label = "pillContentColor"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .weight(weight)
            .height(FloatingBarDefaults.ActionHeight)
            .pressScale(interactionSource)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Tab,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    item.onClick()
                }
            )
            .semantics { selected = item.selected },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = if (showLabel) null else item.label,
            tint = contentColor,
            modifier = Modifier.size(if (showLabel) 22.dp else 28.dp)
        )
        if (showLabel) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = FloatingBarDefaults.LabelPadding)
            )
        }
    }
}

@Composable
private fun pillLabelWeights(labels: List<String>, width: Dp): List<Float> {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall
    val density = LocalDensity.current
    val labelWidths = remember(labels, style, density) {
        labels.map { label ->
            with(density) { measurer.measure(label, style, maxLines = 1).size.width.toDp() }
        }
    }
    return remember(labelWidths, width) {
        if (labels.isEmpty()) return@remember emptyList()
        val needed = labelWidths.map { it + FloatingBarDefaults.LabelPadding * 2 + 4.dp }
        val total = needed.fold(0.dp) { sum, w -> sum + w }
        when {
            needed.all { it <= width / labels.size } -> labels.map { 1f }
            total <= width -> needed.map { (it + (width - total) / labels.size).value }
            else -> needed.map { it.value }
        }
    }
}
