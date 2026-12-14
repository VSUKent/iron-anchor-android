package com.ironanchor.landsome.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ironanchor.landsome.R
import com.ironanchor.landsome.ui.app.BuyerTab
import com.ironanchor.landsome.ui.app.SellerTab

@Composable
fun LandsomeHeaderBar(
    modeBadge: String,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    showUpdatesBell: Boolean,
    unreadUpdatesCount: Int,
    onOpenUpdates: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_brand_landsome),
                        contentDescription = "Landsome logo",
                        modifier = Modifier.size(30.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Landsome",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = modeBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }

                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("header-theme-toggle"),
                    ) {
                        Icon(
                            painter = painterResource(
                                id = if (isDarkTheme) R.drawable.ic_light_mode else R.drawable.ic_dark_mode,
                            ),
                            contentDescription = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp),
                        )
                    }

                    if (showUpdatesBell) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            IconButton(
                                onClick = onOpenUpdates,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("buyer-updates-bell"),
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_nav_notifications),
                                    contentDescription = if (unreadUpdatesCount > 0) {
                                        "Updates, $unreadUpdatesCount unread"
                                    } else {
                                        "Updates"
                                    },
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            if (unreadUpdatesCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 4.dp, end = 4.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (unreadUpdatesCount > 9) "9+" else unreadUpdatesCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
fun BuyerBottomBar(
    selectedTab: BuyerTab,
    savedCount: Int,
    onSelectTab: (BuyerTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            BottomNavEntry(
                iconRes = R.drawable.ic_nav_home,
                label = "Home",
                selected = selectedTab == BuyerTab.HOME,
                badgeCount = 0,
                tag = "buyer-tab-home",
                onClick = { onSelectTab(BuyerTab.HOME) },
            )
            BottomNavEntry(
                iconRes = if (selectedTab == BuyerTab.SAVED) {
                    R.drawable.ic_nav_heart_filled
                } else {
                    R.drawable.ic_nav_heart_outline
                },
                label = "Saved",
                selected = selectedTab == BuyerTab.SAVED,
                badgeCount = savedCount,
                tag = "buyer-tab-saved",
                onClick = { onSelectTab(BuyerTab.SAVED) },
            )
            BottomNavEntry(
                iconRes = R.drawable.ic_nav_search,
                label = "Search",
                selected = selectedTab == BuyerTab.SEARCH,
                badgeCount = 0,
                tag = "buyer-tab-search",
                onClick = { onSelectTab(BuyerTab.SEARCH) },
            )
            BottomNavEntry(
                iconRes = R.drawable.ic_nav_profile,
                label = "Profile",
                selected = selectedTab == BuyerTab.PROFILE,
                badgeCount = 0,
                tag = "buyer-tab-profile",
                onClick = { onSelectTab(BuyerTab.PROFILE) },
            )
        }
    }
}

@Composable
fun SellerBottomBar(
    selectedTab: SellerTab,
    unreadUpdateCount: Int,
    onSelectTab: (SellerTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            BottomNavEntry(
                iconRes = R.drawable.ic_nav_home,
                label = "My Posts",
                selected = selectedTab == SellerTab.MY_POSTS,
                badgeCount = 0,
                tag = "seller-tab-posts",
                onClick = { onSelectTab(SellerTab.MY_POSTS) },
            )
            BottomNavEntry(
                iconRes = R.drawable.ic_nav_notifications,
                label = "Updates",
                selected = selectedTab == SellerTab.NOTIFICATIONS,
                badgeCount = unreadUpdateCount,
                tag = "seller-tab-notif",
                onClick = { onSelectTab(SellerTab.NOTIFICATIONS) },
            )
            BottomNavEntry(
                iconRes = R.drawable.ic_nav_profile,
                label = "Profile",
                selected = selectedTab == SellerTab.PROFILE,
                badgeCount = 0,
                tag = "seller-tab-profile",
                onClick = { onSelectTab(SellerTab.PROFILE) },
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BottomNavEntry(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    badgeCount: Int,
    tag: String,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(23.dp),
                )
                if (badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(15.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier
            .testTag(tag)
            .semantics {
                contentDescription = if (badgeCount > 0) "$label, $badgeCount" else label
            },
    )
}
