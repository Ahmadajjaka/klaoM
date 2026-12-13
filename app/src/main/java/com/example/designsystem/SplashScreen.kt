package com.example.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavyDark
import com.example.ui.theme.IbmPlexArabicFontFamily

/**
 * International Photographic Splash Screen:
 * Full-bleed architectural university library backdrop with twilight navy vignette,
 * real brushed-gold academic crest medallion, crisp typography lockup, and designer credit.
 */
@Composable
fun CinematicSplashScreen(
    onFinished: () -> Unit,
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 4200, easing = LinearEasing),
        )
        onFinished()
    }

    val t = progress.value

    fun segment(start: Float, end: Float): Float =
        ((t - start) / (end - start)).coerceIn(0f, 1f)

    fun smooth(v: Float): Float = v * v * (3f - 2f * v)

    val backdropAlpha = smooth(segment(0.0f, 0.25f))
    val crestAlpha = smooth(segment(0.10f, 0.40f))
    val titleAlpha = smooth(segment(0.28f, 0.55f))
    val subtitleAlpha = smooth(segment(0.42f, 0.65f))
    val sloganAlpha = smooth(segment(0.56f, 0.76f))
    val creditAlpha = smooth(segment(0.68f, 0.88f))

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DeepNavyDark)
                .testTag("cinematic_splash_screen"),
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_splash_backdrop),
                contentDescription = tr("خلفية أكاديمية دولية", "International Academic Library"),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.45f * backdropAlpha),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                DeepNavyDark.copy(alpha = 0.72f),
                                DeepNavy.copy(alpha = 0.84f),
                                DeepNavyDark.copy(alpha = 0.94f),
                            )
                        )
                    ),
            )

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

                Surface(
                    modifier = Modifier
                        .size(134.dp)
                        .graphicsLayer {
                            alpha = crestAlpha
                            val scale = 0.90f + 0.10f * crestAlpha
                            scaleX = scale
                            scaleY = scale
                        },
                    shape = CircleShape,
                    color = DeepNavy,
                    border = BorderStroke(2.dp, ChampagneGoldBright.copy(alpha = 0.9f)),
                    shadowElevation = 14.dp,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_brand_crest),
                        contentDescription = tr("شعار مُعلِّم PRO", "MOALLEM PRO Emblem"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                }

                Spacer(Modifier.height(22.dp))

                Row(
                    modifier = Modifier.graphicsLayer {
                        alpha = titleAlpha
                        translationY = (1f - titleAlpha) * 20f
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "مُعلِّم",
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 48.sp,
                        color = Color(0xFFFAF4E6),
                    )
                    Text(
                        text = "PRO",
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 38.sp,
                        color = ChampagneGoldBright,
                    )
                }

                Spacer(Modifier.height(6.dp))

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
                        fontSize = 17.sp,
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

                Surface(
                    modifier = Modifier.graphicsLayer {
                        alpha = sloganAlpha
                        scaleX = 0.94f + 0.06f * sloganAlpha
                        scaleY = 0.94f + 0.06f * sloganAlpha
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF0A1D38).copy(alpha = 0.80f),
                    border = BorderStroke(1.2.dp, ChampagneGoldBright.copy(alpha = 0.85f)),
                ) {
                    Text(
                        text = "كل أدوات المعلم في مكان واحد",
                        fontFamily = IbmPlexArabicFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 17.sp,
                        color = Color(0xFFFAF4E6),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                    )
                }

                Spacer(Modifier.weight(1.2f))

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
