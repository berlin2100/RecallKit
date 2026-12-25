package com.berlin2100.recallkit.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.theme.RecallTheme

/**
 * Friendly glyphs used across RecallKit alongside Material icons. Keeping them
 * in one place keeps visual language consistent and makes decorative usage easy
 * to hide from accessibility services.
 */
object RecallGlyphs {
    const val BRAND = "✦"
    const val SPARKLE = "✨"
    const val DUE = "⏰"
    const val CARDS = "🃏"
    const val DECKS = "🗂️"
    const val UPCOMING = "🗓️"
    const val TARGET = "🎯"
    const val PARTY = "🎉"
    const val CHECK = "✅"
    const val ROCKET = "🚀"
    const val LIST = "📋"
    const val HISTORY = "🕘"
    const val BOOKS = "📚"
    const val DECK = "📘"
    const val QUESTION = "❓"
    const val ANSWER = "💡"
    const val HINT = "💭"
    const val ERROR = "⚠️"
    const val NOTE = "📝"
    const val HOME = "🏠"
    const val AGAIN = "😵"
    const val HARD = "😕"
    const val GOOD = "🙂"
    const val EASY = "😎"
    const val UNKNOWN = "❔"
    const val PLUS = "➕"
    const val SAVE = "💾"
    const val EYE = "👀"
    const val HIDE = "🙈"
    const val DOCUMENT = "📄"
    const val QUIZ = "🧠"
    const val STATISTICS = "📊"
    const val LANGUAGE = "🌐"
    const val THEME = "🎨"
    const val RESTORE = "♻️"
    const val INFO = "ℹ️"
    const val SEARCH = "🔍"
}

/** Vertical light/dark-aware gradient used behind every screen. */
@Composable
fun Modifier.recallScreenBackground(): Modifier {
    val colors = RecallTheme.colors
    return this.background(
        Brush.verticalGradient(
            listOf(colors.screenGradientTop, colors.screenGradientBottom),
        ),
    )
}

/** Small gradient brand mark shown next to the app name on the dashboard. */
@Composable
fun BrandMark(modifier: Modifier = Modifier) {
    val colors = RecallTheme.colors
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(listOf(colors.gradientStart, colors.gradientEnd)),
            )
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = RecallGlyphs.BRAND,
            style = MaterialTheme.typography.titleSmall,
            color = colors.onGradient,
        )
    }
}

/**
 * Shared top app bar with a transparent background so the screen gradient shows
 * through, direction-aware back icon, and consistent title styling.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecallTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
    showBrandMark: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showBrandMark) {
                    BrandMark()
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        navigationIcon = {
            if (onBackClick != null) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.back_cd),
                    )
                }
            }
        },
        actions = actions,
    )
}

/** Gradient-filled primary action with a 52dp minimum touch target. */
@Composable
fun GradientActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingGlyph: String? = null,
    loading: Boolean = false,
) {
    val colors = RecallTheme.colors
    val shape = MaterialTheme.shapes.large
    val background: Brush = if (enabled) {
        Brush.horizontalGradient(listOf(colors.gradientStart, colors.gradientEnd))
    } else {
        SolidColor(MaterialTheme.colorScheme.surfaceVariant)
    }
    val contentColor = if (enabled) {
        colors.onGradient
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    }
    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(background)
            .clickable(
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = contentColor,
                    strokeWidth = 2.dp,
                )
            } else if (leadingGlyph != null) {
                Text(
                    text = leadingGlyph,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Outlined secondary action matching the rounded brand button shape. */
@Composable
fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingGlyph: String? = null,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.primary,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
    ) {
        if (leadingGlyph != null) {
            Text(
                text = leadingGlyph,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.clearAndSetSemantics {},
            )
            Spacer(modifier = Modifier.size(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** Soft tonal action for in-flow navigation such as next/finish. */
@Composable
fun TonalActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingGlyph: String? = null,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
    ) {
        if (leadingGlyph != null) {
            Text(
                text = leadingGlyph,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.clearAndSetSemantics {},
            )
            Spacer(modifier = Modifier.size(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** Gradient extended FAB used for the main create action on list screens. */
@Composable
fun GradientFab(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int = R.drawable.ic_add,
) {
    val colors = RecallTheme.colors
    val shape = MaterialTheme.shapes.large
    Box(
        modifier = modifier
            .shadow(elevation = 6.dp, shape = shape, clip = false)
            .clip(shape)
            .background(
                Brush.horizontalGradient(listOf(colors.gradientStart, colors.gradientEnd)),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.onGradient,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = colors.onGradient,
            )
        }
    }
}

/** Rounded gradient progress bar that fills from the start edge in LTR and RTL. */
@Composable
fun GradientProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
) {
    val target = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "gradientProgress",
    )
    val colors = RecallTheme.colors
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val barBrush = Brush.horizontalGradient(
        listOf(colors.progressStart, colors.progressMiddle, colors.progressEnd),
    )
    val layoutDirection = LocalLayoutDirection.current

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(animatedProgress, 0f..1f)
            },
    ) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = radius)
        val filledWidth = size.width * animatedProgress
        if (filledWidth > 0f) {
            val left = if (layoutDirection == LayoutDirection.Ltr) {
                0f
            } else {
                size.width - filledWidth
            }
            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(left, 0f),
                size = Size(filledWidth, size.height),
                cornerRadius = radius,
            )
        }
    }
}

/** Decorative emoji tile with a tinted container; hidden from screen readers. */
@Composable
fun GradientIconBadge(
    glyph: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    val glyphSize = when {
        size >= 40.dp -> 22.sp
        size >= 32.dp -> 16.sp
        else -> 13.sp
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(containerColor)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = glyphSize,
                lineHeight = glyphSize * 1.1f,
            ),
            color = contentColor,
            textAlign = TextAlign.Center,
        )
    }
}

/** Compact rounded label for counts and status chips. */
@Composable
fun InfoPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    glyph: String? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (glyph != null) {
            Text(
                text = glyph,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Section heading with optional supporting line and trailing content. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/** Shared rounded surface card with consistent color, shape, and subtle elevation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecallCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.large,
    colors: CardColors = CardDefaults.cardColors(
        containerColor = RecallTheme.colors.cardSurface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ),
    elevation: CardElevation = CardDefaults.cardElevation(
        defaultElevation = 1.dp,
        pressedElevation = 0.dp,
        focusedElevation = 1.dp,
        hoveredElevation = 2.dp,
        draggedElevation = 4.dp,
        disabledElevation = 0.dp,
    ),
    content: @Composable ColumnScope.() -> Unit,
) {
    val border = BorderStroke(
        width = 1.dp,
        color = RecallTheme.colors.cardBorder.copy(alpha = 0.65f),
    )
    if (onClick == null) {
        Card(
            modifier = modifier,
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
            content = content,
        )
    } else {
        Card(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
            content = content,
        )
    }
}

/** Attractive statistic card used on the dashboard. */
@Composable
fun MetricCard(
    glyph: String,
    value: Int,
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    RecallCard(
        modifier = modifier
            .heightIn(min = 132.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GradientIconBadge(
                glyph = glyph,
                containerColor = containerColor,
                contentColor = contentColor,
                size = 38.dp,
            )
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Large tap-friendly quick action tile for the dashboard. */
@Composable
fun QuickActionCard(
    title: String,
    glyph: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RecallCard(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 104.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GradientIconBadge(
                glyph = glyph,
                containerColor = containerColor,
                contentColor = contentColor,
                size = 38.dp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
