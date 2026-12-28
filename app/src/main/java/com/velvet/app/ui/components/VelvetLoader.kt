package com.velvet.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/** Velvet brand colours, taken from the app icon (pink -> magenta -> purple on deep plum). */
private val VelvetPink = Color(0xFFEC3D86)
private val VelvetMagenta = Color(0xFFC52A91)
private val VelvetPurple = Color(0xFFA43BC0)
private val VelvetPurpleLight = Color(0xFFC273E8)
private val VelvetSoftPink = Color(0xFFE56BAA)
private val VelvetLavender = Color(0xFFB9A5C4)
private val VelvetSplashTop = Color(0xFF1C0D25)
private val VelvetSplashBottom = Color(0xFF13091A)
private val VelvetSplashDeep = Color(0xFF0B0410)

/** How long the loading screen runs before it fades out. */
const val SPLASH_MS = 2400L
private const val SPLASH_FADE_MS = 550

/** Same curve as the web progress bar: scaleX = (1 - cos(pi * t)) / 2. */
private val SplashProgressEasing = Easing { t -> ((1.0 - cos(Math.PI * t)) / 2.0).toFloat() }

/** One bar of the Velvet waveform mark, in a 108-unit viewport (same geometry as the icon). */
private data class VelvetBar(val x: Float, val centerY: Float, val halfLength: Float)

private val VelvetBars = listOf(
    VelvetBar(26.7f, 40.7f, 5.6f),
    VelvetBar(35.8f, 48.8f, 7.85f),
    VelvetBar(44.9f, 57.65f, 8.1f),
    VelvetBar(54f, 65.6f, 8.1f),
    VelvetBar(63.1f, 57.65f, 8.1f),
    VelvetBar(72.2f, 48.8f, 7.85f),
    VelvetBar(81.3f, 40.7f, 5.6f),
)

/**
 * The Velvet mark: a rounded deep-plum square with a soft glow and the seven-bar
 * pink-to-purple waveform - the same design as the launcher icon.
 * When [animated] is true the bars breathe like a live equalizer (splash, welcome).
 */
@Composable
fun VelvetMark(modifier: Modifier = Modifier, size: Dp = 56.dp, animated: Boolean = false) {
    val transition = rememberInfiniteTransition(label = "velvetMarkWave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "markWavePhase",
    )
    val shape = RoundedCornerShape(size * 0.25f)
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = size * 0.2f,
                shape = shape,
                ambientColor = VelvetPink.copy(alpha = 0.6f),
                spotColor = VelvetPurple.copy(alpha = 0.55f),
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF2D1438), Color(0xFF13091A))))
            .drawBehind {
                // Soft purple glow behind the waveform, like the launcher icon.
                val markWidth = this.size.width
                val markHeight = this.size.height
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF4A1D63).copy(alpha = 0.9f),
                            Color(0xFF2D1438).copy(alpha = 0.5f),
                            Color.Transparent,
                        ),
                        center = Offset(markWidth / 2f, markHeight / 2f),
                        radius = markWidth * 0.72f,
                    )
                )
                val unit = markWidth / 108f
                val gradient = Brush.horizontalGradient(
                    colors = listOf(VelvetPink, VelvetMagenta, VelvetPurple),
                    startX = 24f * unit,
                    endX = 84f * unit,
                )
                VelvetBars.forEachIndexed { index, bar ->
                    // The 7 bars ripple outward from the middle when animated.
                    val distanceFromCenter = kotlin.math.abs(index - 3)
                    val amplitude = if (animated) {
                        0.66f + 0.34f * (0.5f + 0.5f * sin(phase - distanceFromCenter * 0.7f))
                    } else {
                        1f
                    }
                    val half = bar.halfLength * amplitude
                    drawLine(
                        brush = gradient,
                        start = Offset(bar.x * unit, (bar.centerY - half) * unit),
                        end = Offset(bar.x * unit, (bar.centerY + half) * unit),
                        strokeWidth = 5.8f * unit,
                        cap = StrokeCap.Round,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {}
}

/**
 * Premium brand loading screen: deep plum gradient with two slowly drifting aurora
 * glows, the Velvet mark with live waveform bars and a pulsing halo, a gradient
 * wordmark that rises in, a short tagline, and a smooth pink-to-purple progress bar
 * with a shimmer sweep. It holds until [visible] turns false, then fades out to
 * reveal the app underneath.
 */
@Composable
fun VelvetSplash(visible: Boolean, modifier: Modifier = Modifier) {
    var finished by remember { mutableStateOf(false) }
    val fade = remember { Animatable(1f) }
    val enter = remember { Animatable(0f) }
    val nameIn = remember { Animatable(0f) }
    val tagIn = remember { Animatable(0f) }
    val barIn = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }

    val ambient = rememberInfiniteTransition(label = "splashAmbient")
    val drift by ambient.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auroraDrift",
    )
    val pulse by ambient.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "haloPulse",
    )
    val shimmer by ambient.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "barShimmer",
    )

    LaunchedEffect(Unit) {
        withFrameNanos { }
        enter.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(220)
        nameIn.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(380)
        tagIn.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(480)
        barIn.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        progress.animateTo(1f, tween(SPLASH_MS.toInt(), easing = SplashProgressEasing))
    }
    LaunchedEffect(visible) {
        if (!visible) {
            fade.animateTo(0f, tween(SPLASH_FADE_MS, easing = FastOutSlowInEasing))
            finished = true
        }
    }
    if (finished) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = fade.value
                scaleX = 1f + (1f - fade.value) * 0.03f
                scaleY = 1f + (1f - fade.value) * 0.03f
            }
            .blockTouchesBehind()
            .drawBehind {
                // Base gradient with a deep bottom for contrast.
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to VelvetSplashTop,
                        0.55f to VelvetSplashBottom,
                        1f to VelvetSplashDeep,
                    )
                )
                // Aurora 1: neon pink glow, top-left, drifting slowly.
                val pinkX = size.width * (0.12f + 0.18f * drift)
                val pinkY = size.height * (0.20f + 0.04f * drift)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(VelvetPink.copy(alpha = 0.26f), Color.Transparent),
                        center = Offset(pinkX, pinkY),
                        radius = size.width * 0.78f,
                    ),
                    radius = size.width * 0.78f,
                    center = Offset(pinkX, pinkY),
                )
                // Aurora 2: vibrant purple glow, bottom-right, drifting the other way.
                val purpleX = size.width * (0.92f - 0.18f * drift)
                val purpleY = size.height * (0.80f - 0.05f * drift)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(VelvetPurple.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(purpleX, purpleY),
                        radius = size.width * 0.85f,
                    ),
                    radius = size.width * 0.85f,
                    center = Offset(purpleX, purpleY),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Mark with pulsing halo rings.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = enter.value
                    val scale = 0.82f + 0.18f * enter.value
                    scaleX = scale
                    scaleY = scale
                    translationY = (1f - enter.value) * 22.dp.toPx()
                },
            ) {
                Box(
                    modifier = Modifier.size(212.dp).drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    VelvetPink.copy(alpha = 0.34f),
                                    VelvetPurple.copy(alpha = 0.14f),
                                    Color.Transparent,
                                ),
                                radius = size.width * 0.5f,
                            ),
                            radius = size.width * 0.5f,
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.06f),
                            radius = size.width * 0.44f * pulse,
                            style = Stroke(width = 1.dp.toPx()),
                        )
                        drawCircle(
                            color = VelvetPink.copy(alpha = 0.14f),
                            radius = size.width * 0.38f * pulse,
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }
                )
                VelvetMark(size = 108.dp, animated = true)
            }
            Spacer(Modifier.height(36.dp))
            // Gradient wordmark.
            Text(
                text = "VELVET",
                style = TextStyle(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.em,
                    brush = Brush.horizontalGradient(
                        listOf(Color.White, VelvetSoftPink, VelvetPurpleLight)
                    ),
                ),
                modifier = Modifier
                    // Left padding balances the trailing letter spacing, so it stays centred.
                    .padding(start = 13.dp)
                    .graphicsLayer {
                        alpha = nameIn.value
                        translationY = (1f - nameIn.value) * 10.dp.toPx()
                    },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "YOUR MUSIC, YOUR WAY",
                color = VelvetLavender.copy(alpha = 0.9f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.24.em,
                modifier = Modifier
                    .padding(start = 5.dp)
                    .graphicsLayer {
                        alpha = tagIn.value
                        translationY = (1f - tagIn.value) * 8.dp.toPx()
                    },
            )
            Spacer(Modifier.height(34.dp))
            // Progress bar: soft track, gradient fill and a white shimmer sweep.
            Box(
                modifier = Modifier
                    .width(176.dp)
                    .height(4.dp)
                    .graphicsLayer {
                        alpha = barIn.value
                        translationY = (1f - barIn.value) * 8.dp.toPx()
                    }
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.10f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            scaleX = progress.value
                        }
                        .background(
                            Brush.horizontalGradient(
                                listOf(VelvetPink, VelvetMagenta, VelvetPurpleLight)
                            )
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            translationX = (shimmer - 0.35f) * 176.dp.toPx()
                            alpha = 0.55f * (1f - kotlin.math.abs(shimmer - 0.5f) * 2f).coerceIn(0f, 1f)
                        }
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.85f),
                                    Color.Transparent,
                                )
                            )
                        ),
                )
            }
        }
    }
}
