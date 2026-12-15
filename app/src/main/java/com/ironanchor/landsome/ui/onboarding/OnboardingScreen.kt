package com.ironanchor.landsome.ui.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ironanchor.landsome.R
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private data class OnboardingPage(
    @param:DrawableRes val mascotRes: Int,
    val eyebrow: String,
    val title: String,
    val description: String,
)

private val ONBOARDING_PAGES = listOf(
    OnboardingPage(
        mascotRes = R.drawable.ic_mascot_welcome,
        eyebrow = "WELCOME TO LANDSOME",
        title = "Find your ground in Baybay.",
        description = "Discover verified land for sale and rent across Baybay City in one calm, trustworthy local place.",
    ),
    OnboardingPage(
        mascotRes = R.drawable.ic_mascot_search,
        eyebrow = "92 BARANGAYS · LIVE MAP",
        title = "Explore every barangay live.",
        description = "Switch between street and satellite maps, filter by barangay or price, and save parcels to compare side by side.",
    ),
    OnboardingPage(
        mascotRes = R.drawable.ic_mascot_verified,
        eyebrow = "DIRECT & PRIVACY-FIRST",
        title = "Real photos. Direct owners.",
        description = "Upload or capture real land photos, pin parcels on the map, and connect directly by phone or Messenger once signed in.",
    ),
)

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGES.size })
    val scope = rememberCoroutineScope()
    val isLastPage = pagerState.currentPage == ONBOARDING_PAGES.lastIndex

    // Organic looping animations for the Tarsier mascot
    val infiniteTransition = rememberInfiniteTransition(label = "mascot-loop")
    val floatOffsetDp by infiniteTransition.animateFloat(
        initialValue = -6.5f,
        targetValue = 6.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mascot-float",
    )
    val tiltDegrees by infiniteTransition.animateFloat(
        initialValue = -2.2f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mascot-tilt",
    )
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mascot-halo",
    )

    // Shadow shrinks and softens gently as the mascot floats higher
    val shadowFactor = ((floatOffsetDp + 6.5f) / 13f).coerceIn(0f, 1f)
    val shadowScaleX = 0.84f + (shadowFactor * 0.18f)
    val shadowAlpha = 0.08f + (shadowFactor * 0.08f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .testTag("onboarding-screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top brand + Skip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_brand_landsome),
                    contentDescription = "Landsome logo",
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = "Landsome",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            TextButton(
                onClick = onFinished,
                modifier = Modifier.testTag("onboarding-skip-button"),
            ) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { index ->
            val page = ONBOARDING_PAGES[index]
            val pageOffset = ((pagerState.currentPage - index) + pagerState.currentPageOffsetFraction)
            val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1f)
            val mascotScale = 1f - (absOffset * 0.14f)
            val mascotAlpha = 1f - (absOffset * 0.45f)
            val swipeTilt = pageOffset * -9f

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // Animated Mascot Stage with warm neutral layered rings + breathing shadow
                Box(
                    modifier = Modifier.size(252.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Outer breathing neutral aura
                    Box(
                        modifier = Modifier
                            .size(238.dp)
                            .graphicsLayer {
                                scaleX = haloScale * mascotScale
                                scaleY = haloScale * mascotScale
                                alpha = mascotAlpha
                            }
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                    )

                    // Inner crisp elevated card medallion
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(40.dp),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .size(204.dp)
                            .graphicsLayer {
                                scaleX = mascotScale
                                scaleY = mascotScale
                                alpha = mascotAlpha
                            },
                    ) {}

                    // Synchronized soft elliptical ground shadow
                    val shadowColor = MaterialTheme.colorScheme.onBackground
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 32.dp)
                            .width(112.dp)
                            .height(16.dp)
                            .graphicsLayer {
                                scaleX = shadowScaleX * mascotScale
                                alpha = mascotAlpha
                            },
                    ) {
                        drawOval(color = shadowColor.copy(alpha = shadowAlpha))
                    }

                    // Floating, gently tilting Tarsier mascot with swipe parallax
                    Image(
                        painter = painterResource(id = page.mascotRes),
                        contentDescription = page.title,
                        modifier = Modifier
                            .size(176.dp)
                            .graphicsLayer {
                                translationY = floatOffsetDp.dp.toPx()
                                translationX = pageOffset * 42f
                                rotationZ = tiltDegrees + swipeTilt
                                scaleX = mascotScale
                                scaleY = mascotScale
                                alpha = mascotAlpha
                            },
                    )
                }

                Spacer(Modifier.height(26.dp))

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.graphicsLayer {
                        translationX = pageOffset * 18f
                        alpha = 1f - (absOffset * 0.55f)
                    },
                ) {
                    Text(
                        text = page.eyebrow,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = page.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        translationX = pageOffset * 28f
                        alpha = 1f - (absOffset * 0.55f)
                    },
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = page.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .graphicsLayer {
                            translationX = pageOffset * 36f
                            alpha = 1f - (absOffset * 0.65f)
                        },
                )
            }
        }

        // Animated morphing pill page indicators
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 22.dp),
        ) {
            repeat(ONBOARDING_PAGES.size) { index ->
                val active = pagerState.currentPage == index
                val indicatorWidth by animateDpAsState(
                    targetValue = if (active) 28.dp else 8.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "dot-width-$index",
                )
                val indicatorColor by animateColorAsState(
                    targetValue = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                    animationSpec = tween(220),
                    label = "dot-color-$index",
                )
                Box(
                    modifier = Modifier
                        .height(8.dp)
                        .width(indicatorWidth)
                        .clip(CircleShape)
                        .background(indicatorColor),
                )
            }
        }

        Button(
            onClick = {
                if (isLastPage) {
                    onFinished()
                } else {
                    scope.launch {
                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("onboarding-next-button"),
        ) {
            AnimatedContent(
                targetState = if (isLastPage) "Get Started" else "Continue",
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically { it / 3 })
                        .togetherWith(fadeOut(tween(140)) + slideOutVertically { -it / 3 })
                },
                label = "onboarding-cta-label",
            ) { ctaText ->
                Text(
                    text = ctaText,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
