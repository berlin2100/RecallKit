package com.berlin2100.recallkit.core.ui.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.theme.RecallTheme

/**
 * One-time startup overlay host. Call it once at the root of the app, above
 * the navigation graph.
 *
 * `hasPlayedOnLaunch` is saved across activity recreation and is set as soon
 * as the overlay is shown. A configuration change mid-animation therefore
 * lands on the already-composed dashboard without restarting the animation,
 * and ordinary navigation inside the NavHost never remounts this host.
 */
@Composable
internal fun StartupAnimationHost(modifier: Modifier = Modifier) {
    var hasPlayedOnLaunch by rememberSaveable { mutableStateOf(false) }
    val state = remember { StartupAnimationState(hasAlreadyPlayed = hasPlayedOnLaunch) }
    var overlayVisible by remember { mutableStateOf(state.overlayVisible) }

    LaunchedEffect(state) {
        if (state.overlayVisible) {
            hasPlayedOnLaunch = true
            state.markPlayedOnLaunch()
        }
    }

    if (overlayVisible) {
        StartupAnimationOverlay(
            onFinished = {
                state.onAnimationFinished()
                overlayVisible = false
            },
            modifier = modifier,
        )
    }
}

@Composable
private fun StartupAnimationOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeline = remember { Animatable(0f) }
    val latestOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(timeline) {
        timeline.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = StartupAnimationSpec.TOTAL_DURATION_MS.toInt(),
                easing = LinearEasing,
            ),
        )
        latestOnFinished()
    }

    val elapsedMs = (timeline.value * StartupAnimationSpec.TOTAL_DURATION_MS).toLong()
    val logoAlpha = StartupAnimationSpec.logoAlpha(elapsedMs)
    val logoScale = StartupAnimationSpec.logoScale(elapsedMs)
    val titleAlpha = StartupAnimationSpec.titleAlpha(elapsedMs)
    val titleOffsetDp = StartupAnimationSpec.titleOffsetDp(elapsedMs)
    val overlayAlpha = StartupAnimationSpec.overlayAlpha(elapsedMs)
    val colors = RecallTheme.colors
    val iconShape = RoundedCornerShape(28.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(colors.screenGradientTop, colors.screenGradientBottom),
                ),
            )
            .pointerInput(Unit) {
                // The dashboard is already composed beneath the overlay, so
                // consume touches until the short reveal finishes.
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { change ->
                            change.consume()
                        }
                    }
                }
            }
            .graphicsLayer { alpha = overlayAlpha },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.size(168.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .size(168.dp)
                        .graphicsLayer {
                            alpha = logoAlpha
                            scaleX = logoScale
                            scaleY = logoScale
                        },
                ) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.gradientStart.copy(alpha = 0.20f),
                                colors.gradientEnd.copy(alpha = 0.08f),
                                Color.Transparent,
                            ),
                            radius = size.minDimension * 0.5f,
                        ),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .graphicsLayer {
                            alpha = logoAlpha
                            scaleX = logoScale
                            scaleY = logoScale
                        }
                        .shadow(elevation = 18.dp, shape = iconShape, clip = false)
                        .clip(iconShape)
                        .background(colorResource(R.color.ic_launcher_background)),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.5f
                                scaleY = 1.5f
                            },
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha
                    translationY = titleOffsetDp.dp.toPx()
                },
            )
        }
    }
}
