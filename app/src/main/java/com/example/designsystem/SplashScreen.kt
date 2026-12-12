package com.example.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavyDark
import com.example.ui.theme.IbmPlexArabicFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class GoldParticleSpec(
    val xFraction: Float,
    val baseYFraction: Float,
    val radiusDp: Float,
    val driftSpeed: Float,
    val phase: Float,
)

/**
 * 7-Second Cinematic Splash Screen (Reference Image 3):
 * - 0.0–1.2s: Deep navy background + golden dust particles & diagonal corner ribbons fade in
 * - 1.0–3.1s: Progressive glowing light draws the Open Book + Lightbulb emblem
 * - 2.5–3.9s: Smooth reveal of "مُعلِّم PRO"
 * - 3.5–4.5s: "MOALLEM AI" with expanding golden horizontal lines
 * - 4.2–5.2s: Gold-bordered capsule "كل أدوات المعلم في مكان واحد"
 * - 5.0–6.0s: Calm bottom reveal of "تصميم: أحمد نوار المامو"
 * - 6.0–7.0s: ~1 second calm full hold, then transitions seamlessly (NO skip button).
 */
@Composable
fun CinematicSplashScreen(
    onFinished: () -> Unit,
) {
    val progress = remember { Animatable(0f) }

    val particles = remember {
        List(28) { idx ->
            GoldParticleSpec(
                xFraction = ((idx * 37 + 13) % 96 + 2) / 100f,
                baseYFraction = ((idx * 53 + 19) % 94 + 3) / 100f,
                radiusDp = 1.2f + (idx % 4) * 0.65f,
                driftSpeed = 0.04f + (idx % 5) * 0.014f,
                phase = idx * 0.45f,
            )
        }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 7000, easing = LinearEasing),
        )
        onFinished()
    }

    val t = progress.value

    fun segment(start: Float, end: Float): Float =
        ((t - start) / (end - start)).coerceIn(0f, 1f)

    fun smooth(v: Float): Float = v * v * (3f - 2f * v)

    val ribbonAlpha = smooth(segment(0.02f, 0.22f))
    val particleAlpha = smooth(segment(0.05f, 0.26f))
    val bookDrawProgress = smooth(segment(0.12f, 0.40f))
    val bookFillAlpha = smooth(segment(0.28f, 0.45f))
    val bulbProgress = smooth(segment(0.22f, 0.46f))
    val raysProgress = smooth(segment(0.32f, 0.48f))
    val titleAlpha = smooth(segment(0.36f, 0.54f))
    val subtitleAlpha = smooth(segment(0.49f, 0.63f))
    val sloganAlpha = smooth(segment(0.59f, 0.73f))
    val creditAlpha = smooth(segment(0.71f, 0.85f))

    // Enforce RTL inside Arabic splash typography lockup so "مُعلِّم PRO" renders identically to the reference artwork
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF102B52), DeepNavy, DeepNavyDark),
                        radius = 1600f,
                    )
                )
                .testTag("cinematic_splash_screen"),
        ) {
            // Diagonal Golden Ribbons + Glowing Particles
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Top-left sweeping curved golden ribbon
                if (ribbonAlpha > 0f) {
                    val topRibbonBg = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(w * 0.48f, 0f)
                        quadraticTo(w * 0.22f, h * 0.14f, 0f, h * 0.17f)
                        close()
                    }
                    drawPath(
                        path = topRibbonBg,
                        color = Color(0xFF153866).copy(alpha = 0.55f * ribbonAlpha),
                    )
                    val topGoldCurve = Path().apply {
                        moveTo(w * 0.46f, -4f)
                        quadraticTo(w * 0.22f, h * 0.135f, -4f, h * 0.165f)
                    }
                    drawPath(
                        path = topGoldCurve,
                        brush = Brush.linearGradient(
                            colors = listOf(ChampagneGoldBright.copy(alpha = 0.9f * ribbonAlpha), ChampagneGold.copy(alpha = 0.25f * ribbonAlpha)),
                            start = Offset(w * 0.46f, 0f),
                            end = Offset(0f, h * 0.17f),
                        ),
                        style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
                    )

                    // Bottom-right sweeping curved golden ribbon
                    val bottomRibbonBg = Path().apply {
                        moveTo(w, h)
                        lineTo(w * 0.46f, h)
                        quadraticTo(w * 0.78f, h * 0.86f, w, h * 0.80f)
                        close()
                    }
                    drawPath(
                        path = bottomRibbonBg,
                        color = Color(0xFF153866).copy(alpha = 0.6f * ribbonAlpha),
                    )
                    val bottomGoldCurve = Path().apply {
                        moveTo(w * 0.46f, h + 4f)
                        quadraticTo(w * 0.78f, h * 0.865f, w + 4f, h * 0.80f)
                    }
                    drawPath(
                        path = bottomGoldCurve,
                        brush = Brush.linearGradient(
                            colors = listOf(ChampagneGold.copy(alpha = 0.3f * ribbonAlpha), ChampagneGoldBright.copy(alpha = 0.95f * ribbonAlpha)),
                            start = Offset(w * 0.46f, h),
                            end = Offset(w, h * 0.80f),
                        ),
                        style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                // Golden floating light particles
                if (particleAlpha > 0f) {
                    particles.forEach { p ->
                        val py = ((p.baseYFraction - t * p.driftSpeed + 1f) % 1f) * h
                        val px = p.xFraction * w + sin(t * 2f * PI.toFloat() + p.phase) * 8.dp.toPx()
                        val twinkle = (0.45f + 0.55f * (0.5f + 0.5f * sin(t * 14f + p.phase))) * particleAlpha
                        drawCircle(
                            color = ChampagneGoldBright.copy(alpha = twinkle * 0.28f),
                            radius = p.radiusDp.dp.toPx() * 2.6f,
                            center = Offset(px, py),
                        )
                        drawCircle(
                            color = Color(0xFFFFF3CC).copy(alpha = twinkle * 0.85f),
                            radius = p.radiusDp.dp.toPx(),
                            center = Offset(px, py),
                        )
                    }
                }
            }

            // Center Content Stack
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 28.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Spacer(Modifier.weight(1f))

                // Progressive Light-Drawn Open Book + Glowing Lightbulb Emblem
                Canvas(
                    modifier = Modifier
                        .size(164.dp)
                        .padding(bottom = 6.dp),
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f

                    // Soft radial gold aura behind emblem
                    if (bookDrawProgress > 0f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ChampagneGoldBright.copy(alpha = 0.26f * bookDrawProgress),
                                    Color.Transparent,
                                ),
                                center = Offset(cx, cy + 8.dp.toPx()),
                                radius = size.width * 0.55f,
                            ),
                            center = Offset(cx, cy + 8.dp.toPx()),
                            radius = size.width * 0.55f,
                        )
                    }

                    // Open Book Pages (Cream/Ivory inner fill fading in after outline stroke)
                    val leftPage = Path().apply {
                        moveTo(cx - 3.dp.toPx(), cy + 56.dp.toPx())
                        lineTo(cx - 56.dp.toPx(), cy + 40.dp.toPx())
                        lineTo(cx - 56.dp.toPx(), cy - 6.dp.toPx())
                        quadraticTo(cx - 24.dp.toPx(), cy - 4.dp.toPx(), cx - 3.dp.toPx(), cy + 8.dp.toPx())
                        close()
                    }
                    val rightPage = Path().apply {
                        moveTo(cx + 3.dp.toPx(), cy + 56.dp.toPx())
                        lineTo(cx + 56.dp.toPx(), cy + 40.dp.toPx())
                        lineTo(cx + 56.dp.toPx(), cy - 6.dp.toPx())
                        quadraticTo(cx + 24.dp.toPx(), cy - 4.dp.toPx(), cx + 3.dp.toPx(), cy + 8.dp.toPx())
                        close()
                    }
                    if (bookFillAlpha > 0f) {
                        drawPath(leftPage, color = Color(0xFFFAF4E6).copy(alpha = bookFillAlpha))
                        drawPath(rightPage, color = Color(0xFFFAF4E6).copy(alpha = bookFillAlpha))
                    }

                    // Outer Gold Book Cradle Outline (Drawn progressively by light)
                    val bookOutlinePath = Path().apply {
                        moveTo(cx - 64.dp.toPx(), cy + 4.dp.toPx())
                        lineTo(cx - 64.dp.toPx(), cy + 48.dp.toPx())
                        lineTo(cx, cy + 65.dp.toPx())
                        lineTo(cx + 64.dp.toPx(), cy + 48.dp.toPx())
                        lineTo(cx + 64.dp.toPx(), cy + 4.dp.toPx())
                    }
                    val measure = PathMeasure()
                    measure.setPath(bookOutlinePath, false)
                    val drawnBook = Path()
                    measure.getSegment(0f, measure.length * bookDrawProgress, drawnBook, true)
                    drawPath(
                        path = drawnBook,
                        brush = Brush.horizontalGradient(listOf(ChampagneGold, ChampagneGoldBright, ChampagneGold)),
                        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )

                    if (bookDrawProgress > 0.2f) {
                        val pageStroke = ((bookDrawProgress - 0.2f) / 0.8f).coerceIn(0f, 1f)
                        drawPath(
                            path = leftPage,
                            color = ChampagneGoldBright.copy(alpha = 0.85f * pageStroke),
                            style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round),
                        )
                        drawPath(
                            path = rightPage,
                            color = ChampagneGoldBright.copy(alpha = 0.85f * pageStroke),
                            style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round),
                        )
                    }

                    // Glowing Lightbulb above the open book
                    if (bulbProgress > 0f) {
                        val bulbCx = cx
                        val bulbCy = cy - 30.dp.toPx()
                        val bulbRadius = 21.dp.toPx()

                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFFFF4C2).copy(alpha = 0.45f * bulbProgress),
                                    Color.Transparent,
                                ),
                                center = Offset(bulbCx, bulbCy),
                                radius = bulbRadius * 2.1f,
                            ),
                            center = Offset(bulbCx, bulbCy),
                            radius = bulbRadius * 2.1f,
                        )
                        drawCircle(
                            color = Color(0xFFFAF4E6).copy(alpha = bulbProgress),
                            radius = bulbRadius * 0.92f,
                            center = Offset(bulbCx, bulbCy),
                        )
                        drawCircle(
                            color = ChampagneGoldBright.copy(alpha = bulbProgress),
                            radius = bulbRadius,
                            center = Offset(bulbCx, bulbCy),
                            style = Stroke(width = 3.5.dp.toPx()),
                        )
                        // Bulb neck
                        drawRoundRect(
                            color = ChampagneGold.copy(alpha = bulbProgress),
                            topLeft = Offset(bulbCx - 8.dp.toPx(), bulbCy + bulbRadius - 2.dp.toPx()),
                            size = Size(16.dp.toPx(), 10.dp.toPx()),
                            cornerRadius = CornerRadius(3.dp.toPx()),
                        )
                        // Inner teacher/spark filament Y shape
                        val filament = Path().apply {
                            moveTo(bulbCx, bulbCy + 10.dp.toPx())
                            lineTo(bulbCx, bulbCy - 1.dp.toPx())
                            moveTo(bulbCx, bulbCy - 1.dp.toPx())
                            lineTo(bulbCx - 7.dp.toPx(), bulbCy - 8.dp.toPx())
                            moveTo(bulbCx, bulbCy - 1.dp.toPx())
                            lineTo(bulbCx + 7.dp.toPx(), bulbCy - 8.dp.toPx())
                        }
                        drawPath(
                            path = filament,
                            color = DeepNavy.copy(alpha = bulbProgress),
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawCircle(
                            color = DeepNavy.copy(alpha = bulbProgress),
                            radius = 2.8.dp.toPx(),
                            center = Offset(bulbCx, bulbCy - 9.dp.toPx()),
                        )

                        // Light rays fanning around bulb
                        if (raysProgress > 0f) {
                            val rayAnglesDeg = listOf(-145f, -115f, -90f, -65f, -35f)
                            rayAnglesDeg.forEach { deg ->
                                val rad = deg * (PI / 180.0)
                                val rStart = bulbRadius + 7.dp.toPx()
                                val rEnd = bulbRadius + (7f + 10f * raysProgress).dp.toPx()
                                drawLine(
                                    color = ChampagneGoldBright.copy(alpha = raysProgress),
                                    start = Offset(bulbCx + (cos(rad) * rStart).toFloat(), bulbCy + (sin(rad) * rStart).toFloat()),
                                    end = Offset(bulbCx + (cos(rad) * rEnd).toFloat(), bulbCy + (sin(rad) * rEnd).toFloat()),
                                    strokeWidth = 3.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                    }
                }

                // Smooth Reveal: مُعلِّم PRO
                Row(
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = titleAlpha
                            translationY = (1f - titleAlpha) * 22f
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "مُعلِّم",
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 52.sp,
                        color = Color(0xFFFAF4E6),
                    )
                    Text(
                        text = "PRO",
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 40.sp,
                        color = ChampagneGoldBright,
                    )
                }

                Spacer(Modifier.height(6.dp))

                // MOALLEM AI flanked by golden lines
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .alpha(subtitleAlpha),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(ChampagneGold.copy(alpha = 0.65f)),
                    )
                    Text(
                        text = "MOALLEM AI",
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 18.sp,
                        letterSpacing = 4.sp,
                        color = Color(0xFFEBD9A8),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(ChampagneGold.copy(alpha = 0.65f)),
                    )
                }

                Spacer(Modifier.height(22.dp))

                // Gold-bordered Slogan Capsule: كل أدوات المعلم في مكان واحد
                Surface(
                    modifier = Modifier.graphicsLayer {
                        alpha = sloganAlpha
                        scaleX = 0.94f + 0.06f * sloganAlpha
                        scaleY = 0.94f + 0.06f * sloganAlpha
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF0A1D38).copy(alpha = 0.72f),
                    border = BorderStroke(1.2.dp, ChampagneGoldBright.copy(alpha = 0.85f)),
                ) {
                    Text(
                        text = "كل أدوات المعلم في مكان واحد",
                        fontFamily = IbmPlexArabicFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 18.sp,
                        color = Color(0xFFFAF4E6),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 10.dp),
                    )
                }

                Spacer(Modifier.weight(1.2f))

                // Calm bottom designer credit: تصميم: أحمد نوار المامو
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .alpha(creditAlpha),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(Color(0xFF566E92).copy(alpha = 0.65f)),
                    )
                    Text(
                        text = "تصميم: أحمد نوار المامو",
                        fontFamily = IbmPlexArabicFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 15.sp,
                        color = Color(0xFFD5DFED),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(Color(0xFF566E92).copy(alpha = 0.65f)),
                    )
                }

                Spacer(Modifier.height(14.dp))
            }
        }
    }
}
