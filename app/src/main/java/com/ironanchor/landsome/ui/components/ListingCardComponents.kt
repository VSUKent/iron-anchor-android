package com.ironanchor.landsome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import coil.compose.AsyncImage
import com.ironanchor.landsome.R
import com.ironanchor.landsome.data.Listing
import com.ironanchor.landsome.ui.theme.LandsomeBrand
import com.ironanchor.landsome.ui.theme.LandsomeHeart
import java.io.File

fun Listing.priceLabel(): String {
    val formattedPrice = price ?: "Price not provided"
    val period = pricePeriod?.takeUnless { it == "once" }?.let { " / $it" }.orEmpty()
    return "₱$formattedPrice$period"
}

fun Listing.areaLabel(): String {
    val area = areaValue ?: return "Area not provided"
    val unit = areaUnit?.replace('_', ' ') ?: "unit not provided"
    return "$area $unit"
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
    val fg = when {
        isVerified -> MaterialTheme.colorScheme.primary
        isPending -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when {
        isVerified -> "Verified"
        isPending -> "Pending review"
        else -> "Unverified"
    }

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isVerified) {
                Image(
                    painter = painterResource(id = R.drawable.ic_verified_badge),
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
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
    modifier: Modifier = Modifier,
) {
    val photoModels: List<Any> = localPhotoPaths.mapNotNull { path ->
        when {
            path.startsWith("https://", ignoreCase = true) ||
                path.startsWith("http://", ignoreCase = true) -> path
            else -> File(path).takeIf(File::exists)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(RoundedCornerShape(14.dp))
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
                    modifier = Modifier.fillMaxSize(),
                )
            }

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
                                .size(if (active) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) Color.White else Color.White.copy(alpha = 0.55f),
                                ),
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_photo),
                    contentDescription = null,
                    tint = LandsomeBrand.copy(alpha = 0.65f),
                    modifier = Modifier.size(36.dp),
                )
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
                color = LandsomeBrand,
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = transactionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            val displayCount = photoModels.size.takeIf { it > 0 } ?: photoCount
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(999.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_photo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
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

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(18.dp),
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
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = avatarInitial,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = poster,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append(barangayName ?: "Baybay City")
                                if (landTypeName != null) {
                                    append(" · ")
                                    append(landTypeName)
                                }
                                if (listing.isLocalListing) {
                                    append(" · Local post")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                VerificationBadge(status = listing.verificationStatus)
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = listing.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = listing.priceLabel(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "· ${listing.areaLabel()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(12.dp))

            LandPhotoFrame(
                title = listing.title,
                barangayName = barangayName,
                transactionLabel = listing.transactionLabel(),
                photoCount = listing.photoCount,
                localPhotoPaths = listing.localPhotoPaths,
            )

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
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
                        )
                    }
                    Text(
                        text = if (isSaved) "Saved" else "Save",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSaved) LandsomeHeart else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                TextButton(onClick = onClick) {
                    Text("View details")
                }
            }
        }
    }
}

@Composable
fun LoadingContent(message: String, testTag: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
fun ErrorContent(message: String, onRetry: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
            .testTag("request-error-state"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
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
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("retry-button"),
            ) {
                Text("Retry")
            }
        }
    }
}
