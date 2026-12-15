package com.ironanchor.landsome.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ironanchor.landsome.R
import com.ironanchor.landsome.data.Listing
import com.ironanchor.landsome.ui.theme.LandsomeAmber
import com.ironanchor.landsome.ui.theme.LandsomeBrandWash
import com.ironanchor.landsome.ui.theme.LandsomeDarkBrandWash
import com.ironanchor.landsome.ui.theme.LandsomeHeart
import com.ironanchor.landsome.ui.theme.LandsomeInk
import java.io.File
import java.text.NumberFormat
import java.util.Locale

private fun formatCleanNumber(raw: String): String {
    val parsed = raw.trim().replace(",", "").toDoubleOrNull() ?: return raw
    val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
        maximumFractionDigits = if (parsed % 1.0 == 0.0) 0 else 2
        minimumFractionDigits = 0
    }
    return formatter.format(parsed)
}

fun Listing.priceLabel(): String {
    val rawPrice = price?.takeIf(String::isNotBlank) ?: return "Price not provided"
    val formattedPrice = formatCleanNumber(rawPrice)
    val period = when (pricePeriod?.lowercase()) {
        null, "", "once" -> ""
        "month", "monthly" -> " / mo"
        "year", "yearly", "annual" -> " / yr"
        else -> " / $pricePeriod"
    }
    return "₱$formattedPrice$period"
}

fun Listing.areaLabel(): String {
    val rawArea = areaValue?.takeIf(String::isNotBlank) ?: return "Area not provided"
    val formattedArea = formatCleanNumber(rawArea)
    val unit = when (areaUnit?.lowercase()?.replace('_', ' ')?.trim()) {
        null, "" -> "unit not provided"
        "square meter", "square meters", "sqm" -> "sq m"
        "hectare", "hectares", "ha" -> "ha"
        else -> areaUnit.replace('_', ' ')
    }
    return "$formattedArea $unit"
}

fun Listing.transactionLabel(): String = when (transactionType.lowercase()) {
    "sale" -> "For Sale"
    "rent" -> "For Rent"
    else -> transactionType.replaceFirstChar(Char::uppercase)
}

fun Listing.posterName(): String {
    sellerDisplayName?.takeIf(String::isNotBlank)?.let { return it }
    return if (verificationStatus.equals("verified", ignoreCase = true)) {
        "Verified Baybay Landowner"
    } else {
        "Baybay Landowner"
    }
}

@Composable
fun VerificationBadge(
    status: String?,
    modifier: Modifier = Modifier,
) {
    val normalized = status?.lowercase() ?: "unverified"
    val isVerified = normalized == "verified"
    val isPending = normalized == "pending"
    val isRejected = normalized == "rejected"
    val isDarkSurface = MaterialTheme.colorScheme.background.red < 0.2f

    val fg = when {
        isVerified -> MaterialTheme.colorScheme.primary
        isPending -> MaterialTheme.colorScheme.secondary
        isRejected -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val containerBg = when {
        isVerified -> if (isDarkSurface) LandsomeDarkBrandWash else LandsomeBrandWash
        isPending -> MaterialTheme.colorScheme.secondaryContainer
        isRejected -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val borderColor = when {
        isVerified -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
        isPending -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.32f)
        isRejected -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.outline
    }
    val label = when {
        isVerified -> "Verified"
        isPending -> "Pending review"
        isRejected -> "Rejected"
        else -> "Unverified"
    }

    Surface(
        color = containerBg,
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isVerified) {
                Image(
                    painter = painterResource(id = R.drawable.ic_verified_badge),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(fg),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
            )
        }
    }
}

@Composable
fun LandPhotoFrame(
    title: String,
    barangayName: String?,
    transactionLabel: String,
    photoCount: Int,
    localPhotoPaths: List<String> = emptyList(),
    onPhotoClick: ((Int) -> Unit)? = null,
    shape: Shape = RoundedCornerShape(16.dp),
    modifier: Modifier = Modifier,
) {
    val photoModels: List<Any> = resolvePhotoModels(localPhotoPaths)
    val isRent = transactionLabel.equals("For Rent", ignoreCase = true)
    val badgeBg = if (isRent) LandsomeAmber else LandsomeInk

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(206.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.primaryContainer,
                    ),
                ),
            ),
    ) {
        if (photoModels.isNotEmpty()) {
            val pagerState = rememberPagerState(pageCount = { photoModels.size })
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                AsyncImage(
                    model = photoModels[page],
                    contentDescription = "$title photo ${page + 1}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (onPhotoClick != null) {
                                Modifier
                                    .clickable { onPhotoClick(page) }
                                    .testTag("photo-frame-expand-$page")
                            } else {
                                Modifier
                            },
                        ),
                )
            }

            // Subtle top scrim for legible overlay badges over bright skies
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.34f), Color.Transparent),
                        ),
                    ),
            )

            if (photoModels.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    repeat(photoModels.size) { index ->
                        val active = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 16.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) Color.White else Color.White.copy(alpha = 0.55f),
                                ),
                        )
                    }
                }
            }

            if (onPhotoClick != null) {
                Surface(
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clickable { onPhotoClick(pagerState.currentPage) }
                        .testTag("photo-maximize-pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_fullscreen),
                            contentDescription = "Maximize photo",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Tap to zoom",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = CircleShape,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_photo),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = barangayName?.let { "$it, Baybay City" } ?: "Baybay City, Leyte",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = transactionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            val displayCount = photoModels.size.takeIf { it > 0 } ?: photoCount
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(999.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_photo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (displayCount > 0) "$displayCount photo(s)" else "Land photo",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

private fun resolvePhotoModels(paths: List<String>): List<Any> = paths.mapNotNull { path ->
    when {
        path.startsWith("https://", ignoreCase = true) ||
            path.startsWith("http://", ignoreCase = true) -> path
        else -> File(path).takeIf(File::exists)
    }
}

@Composable
fun FullscreenPhotoViewerDialog(
    title: String,
    photoPaths: List<String>,
    initialIndex: Int = 0,
    onDismiss: () -> Unit,
) {
    val photoModels = remember(photoPaths) { resolvePhotoModels(photoPaths) }
    if (photoModels.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val safeInitial = initialIndex.coerceIn(0, photoModels.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { photoModels.size })
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(pagerState.currentPage) {
        scale = 1f
        offset = Offset.Zero
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("fullscreen-photo-viewer"),
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = scale <= 1.02f,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(page) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                        offset = Offset.Zero
                                    }
                                },
                            )
                        }
                        .pointerInput(page) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pointerCount = event.changes.count { it.pressed }
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val shouldTransform = pointerCount >= 2 || scale > 1.02f
                                    if (shouldTransform) {
                                        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                        if (nextScale <= 1.02f) {
                                            scale = 1f
                                            offset = Offset.Zero
                                        } else {
                                            scale = nextScale
                                            val maxPan = (nextScale - 1f) * 600f
                                            offset = Offset(
                                                x = (offset.x + panChange.x).coerceIn(-maxPan, maxPan),
                                                y = (offset.y + panChange.y).coerceIn(-maxPan, maxPan),
                                            )
                                        }
                                        event.changes.forEach { change ->
                                            if (change.pressed) change.consume()
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = photoModels[page],
                        contentDescription = "$title full photo ${page + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y,
                            ),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                        ),
                    )
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = title.ifBlank { "Land Photo" },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${pagerState.currentPage + 1} / ${photoModels.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.testTag("photo-viewer-counter"),
                    )
                }

                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .testTag("photo-viewer-close"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_fullscreen_exit),
                            contentDescription = "Close fullscreen photo",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Close",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                }
            }

            Surface(
                color = Color.Black.copy(alpha = 0.58f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    text = if (photoModels.size > 1) {
                        "Pinch or double-tap to zoom · Swipe for more"
                    } else {
                        "Pinch or double-tap to zoom"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
fun SocialListingCard(
    listing: Listing,
    barangayName: String?,
    landTypeName: String?,
    isSaved: Boolean,
    onToggleSave: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val poster = listing.posterName()
    val avatarInitial = poster.firstOrNull()?.uppercaseChar()?.toString() ?: "L"
    val heartScale by animateFloatAsState(
        targetValue = if (isSaved) 1.18f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "heart-bounce-${listing.id}",
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("listing-card-${listing.id}")
            .semantics(mergeDescendants = false) {
                contentDescription = listOfNotNull(
                    "Open listing ${listing.title}",
                    poster,
                    "${listing.transactionLabel()} ${listing.priceLabel()}",
                    listing.areaLabel(),
                    barangayName,
                    landTypeName,
                    "Verification ${listing.verificationStatus ?: "unverified"}",
                ).joinToString(". ")
            },
    ) {
        Column {
            // Photo-first edge-to-edge header
            LandPhotoFrame(
                title = listing.title,
                barangayName = barangayName,
                transactionLabel = listing.transactionLabel(),
                photoCount = listing.photoCount,
                localPhotoPaths = listing.localPhotoPaths,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            )

            // Crisp content block (neutral charcoal price, restrained semantic accents)
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = listing.priceLabel(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "· ${listing.areaLabel()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    VerificationBadge(status = listing.verificationStatus)
                }

                Text(
                    text = listing.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_location),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = buildString {
                            append(barangayName?.let { "$it, Baybay City" } ?: "Baybay City")
                            if (landTypeName != null) {
                                append(" · ")
                                append(landTypeName)
                            }
                            if (listing.isLocalListing) {
                                append(" · Local draft")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.8f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = avatarInitial,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = poster,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleSave,
                            modifier = Modifier.testTag("save-listing-${listing.id}"),
                        ) {
                            Icon(
                                painter = painterResource(
                                    id = if (isSaved) {
                                        R.drawable.ic_nav_heart_filled
                                    } else {
                                        R.drawable.ic_nav_heart_outline
                                    },
                                ),
                                contentDescription = if (isSaved) "Remove from saved" else "Save listing",
                                tint = if (isSaved) LandsomeHeart else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        scaleX = heartScale
                                        scaleY = heartScale
                                    },
                            )
                        }

                        TextButton(onClick = onClick) {
                            Text(
                                text = "View details",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingContent(message: String, testTag: String) {
    val shimmerTransition = rememberInfiniteTransition(label = "shimmer-loading")
    val shimmerX by shimmerTransition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer-x",
    )
    val base = MaterialTheme.colorScheme.primaryContainer
    val highlight = MaterialTheme.colorScheme.surface
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(shimmerX, 0f),
        end = Offset(shimmerX + 260f, 180f),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )

        repeat(2) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .background(shimmerBrush),
                    )
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmerBrush),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.82f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmerBrush),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.58f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmerBrush),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ErrorContent(message: String, onRetry: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
            .testTag("request-error-state"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_mascot_offline),
                contentDescription = null,
                modifier = Modifier.size(96.dp),
            )
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("retry-button"),
            ) {
                Text("Retry")
            }
        }
    }
}
