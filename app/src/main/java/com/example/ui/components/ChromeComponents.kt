package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurface
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.theme.SuccessGreen

// Component 1: App Top Bar
@Composable
fun AppTopBar(
    title: String = stringResource(R.string.brand_wordmark),
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onMenuClick: () -> Unit = {},
    onOwnerClick: () -> Unit = {},
    showOwnerBadge: Boolean = false,
    transparentOverlay: Boolean = false,
) {
    Surface(
        color = if (transparentOverlay) Color.Transparent else NoirBackground,
        modifier = Modifier.fillMaxWidth(),
    ) {
        val textShadow = if (transparentOverlay) {
            Shadow(color = Color(0xCC000000), offset = Offset(0f, 1.5f), blurRadius = 8f)
        } else null
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBack) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("top_bar_back"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (transparentOverlay) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    tint = Color(0x99000000),
                                    modifier = Modifier.padding(top = 1.5.dp).size(26.dp),
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = NoirTextPrimary,
                            )
                        }
                    }
                    IndiaTikTokLogo(
                        size = IndiaTikTokLogoSize.MINI,
                        showBorder = false,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .then(
                                if (transparentOverlay) {
                                    Modifier.shadow(elevation = 6.dp, shape = RoundedCornerShape(6.dp), ambientColor = Color.Black, spotColor = Color.Black)
                                } else Modifier
                            ),
                        testTag = "top_bar_logo_mini",
                    )
                } else {
                    IndiaTikTokLogo(
                        size = IndiaTikTokLogoSize.SMALL,
                        showBorder = true,
                        modifier = Modifier
                            .padding(start = 6.dp, end = 10.dp)
                            .then(
                                if (transparentOverlay) {
                                    Modifier.shadow(elevation = 6.dp, shape = RoundedCornerShape(8.dp), ambientColor = Color.Black, spotColor = Color.Black)
                                } else Modifier
                            ),
                        testTag = "top_bar_logo",
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        shadow = textShadow,
                    ),
                    color = NoirTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (!transparentOverlay) {
                    IconButton(
                        onClick = onOwnerClick,
                        modifier = Modifier.testTag("top_bar_owner_btn"),
                    ) {
                        Icon(
                            imageVector = if (showOwnerBadge) Icons.Filled.AdminPanelSettings else Icons.Filled.Lock,
                            contentDescription = if (showOwnerBadge) stringResource(R.string.owner_console_title) else stringResource(R.string.owner_login_title),
                            tint = if (showOwnerBadge) CrimsonPrimary else NoirTextSecondary,
                        )
                    }
                }

                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.testTag("top_bar_search_btn"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (transparentOverlay) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = Color(0x99000000),
                                modifier = Modifier.padding(top = 1.5.dp).size(26.dp),
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            tint = NoirTextPrimary,
                        )
                    }
                }

                if (!transparentOverlay) {
                    IconButton(
                        onClick = onMenuClick,
                        modifier = Modifier.testTag("top_bar_menu_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Menu,
                            contentDescription = "Open all pages directory",
                            tint = NoirTextPrimary,
                        )
                    }
                }
            }
            if (!transparentOverlay) {
                HorizontalDivider(color = NoirBorder, thickness = 0.8.dp)
            }
        }
    }
}

// Component 2: App Bottom Navigation
private data class BottomTab(
    val route: AppRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

@Composable
fun AppBottomNavigation(
    currentRoute: AppRoute,
    unreadCount: Int,
    onNavigate: (AppRoute) -> Unit,
) {
    val tabs = listOf(
        BottomTab(AppRoute.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
        BottomTab(AppRoute.EXPLORE, "Explore", Icons.Filled.Explore, Icons.Outlined.Explore, "nav_explore"),
        BottomTab(AppRoute.UPLOAD, "Create", Icons.Filled.AddCircle, Icons.Filled.AddCircle, "nav_upload"),
        BottomTab(AppRoute.NOTIFICATIONS, "Alerts", Icons.Filled.Notifications, Icons.Outlined.Notifications, "nav_alerts"),
        BottomTab(AppRoute.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile"),
    )

    Surface(
        color = NoirSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider(color = NoirBorder, thickness = 0.8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .height(62.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                tabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val isCreate = tab.route == AppRoute.UPLOAD
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onNavigate(tab.route) }
                            .testTag(tab.tag),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isCreate) {
                            Box(
                                modifier = Modifier
                                    .width(46.dp)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CrimsonPrimary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = tab.selectedIcon,
                                    contentDescription = tab.label,
                                    tint = NoirTextPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                        tint = if (selected) CrimsonPrimary else NoirTextSecondary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    if (tab.route == AppRoute.NOTIFICATIONS && unreadCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(CrimsonPrimary),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) NoirTextPrimary else NoirTextMuted,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Component 5: Owner Navigation
@Composable
fun OwnerNavigation(
    currentRoute: AppRoute,
    onNavigate: (AppRoute) -> Unit,
) {
    val ownerRoutes = listOf(
        AppRoute.OWNER to "Overview",
        AppRoute.OWNER_VIDEOS to "Videos",
        AppRoute.OWNER_ADS to "Ads",
        AppRoute.OWNER_FEATURES to "Flags",
        AppRoute.OWNER_LANGUAGES to "Languages",
        AppRoute.OWNER_MONETIZATION to "Monetize",
        AppRoute.OWNER_RELEASES to "Releases",
        AppRoute.OWNER_UPDATES to "Updates",
        AppRoute.OWNER_MAINTENANCE to "Maintenance",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ownerRoutes.forEach { (route, label) ->
            val selected = currentRoute == route
            Surface(
                onClick = { onNavigate(route) },
                color = if (selected) CrimsonPrimary else NoirSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
                modifier = Modifier.testTag("owner_nav_${route.name.lowercase()}"),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) NoirTextPrimary else NoirTextSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        }
    }
}

// Component 6: Documentation Page Header
@Composable
fun DocumentationPageHeader(
    badge: String,
    title: String,
    subtitle: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IndiaTikTokLogo(
                size = IndiaTikTokLogoSize.SMALL,
                showBorder = true,
                testTag = "doc_header_logo",
            )
            Surface(
                color = CrimsonSoft,
                shape = RoundedCornerShape(6.dp),
            ) {
                Text(
                    text = badge.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = CrimsonPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = NoirTextPrimary,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = NoirTextSecondary,
        )
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = NoirBorder)
    }
}

// Component 7: Documentation Page Footer
@Composable
fun DocumentationPageFooter(
    onOpenHelp: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HorizontalDivider(color = NoirBorder)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IndiaTikTokLogo(
                size = IndiaTikTokLogoSize.MINI,
                testTag = "doc_footer_logo",
            )
            Text(
                text = "KABRAZO · Trending Videos · Short Video Platform · Locale en-IN · Timezone Asia/Kolkata",
                style = MaterialTheme.typography.bodySmall,
                color = NoirTextMuted,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = "Help",
                style = MaterialTheme.typography.labelLarge,
                color = CrimsonPrimary,
                modifier = Modifier
                    .clickable(onClick = onOpenHelp)
                    .padding(vertical = 12.dp),
            )
            Text(
                text = "Privacy",
                style = MaterialTheme.typography.labelLarge,
                color = CrimsonPrimary,
                modifier = Modifier
                    .clickable(onClick = onOpenPrivacy)
                    .padding(vertical = 12.dp),
            )
            Text(
                text = "Terms",
                style = MaterialTheme.typography.labelLarge,
                color = CrimsonPrimary,
                modifier = Modifier
                    .clickable(onClick = onOpenTerms)
                    .padding(vertical = 12.dp),
            )
        }
    }
}

// Component 8: Master Control Card
@Composable
fun MasterControlCard(
    title: String,
    keyLabel: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        color = NoirSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (checked) CrimsonPrimary.copy(alpha = 0.45f) else NoirBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("control_card_$keyLabel"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = NoirTextPrimary,
                )
                Text(
                    text = keyLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (checked) SuccessGreen else NoirTextMuted,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextSecondary,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = NoirTextPrimary,
                    checkedTrackColor = CrimsonPrimary,
                    uncheckedThumbColor = NoirTextSecondary,
                    uncheckedTrackColor = NoirBackground,
                    uncheckedBorderColor = NoirBorder,
                ),
            )
        }
    }
}

// Component 12: QR Code (Deterministic crisp vector matrix rendered on Canvas)
@Composable
fun QrCodeView(
    payload: String,
    size: Dp = 156.dp,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.size(size),
    ) {
        Canvas(modifier = Modifier.padding(12.dp)) {
            val grid = 21
            val cell = this.size.width / grid
            val hashBytes = payload.toByteArray()

            fun drawFinder(col: Int, row: Int) {
                for (r in 0..6) {
                    for (c in 0..6) {
                        val border = r == 0 || r == 6 || c == 0 || c == 6
                        val center = r in 2..4 && c in 2..4
                        if (border || center) {
                            drawRect(
                                color = Color(0xFF09090A),
                                topLeft = Offset((col + c) * cell, (row + r) * cell),
                                size = Size(cell, cell),
                            )
                        }
                    }
                }
            }

            drawFinder(0, 0)
            drawFinder(grid - 7, 0)
            drawFinder(0, grid - 7)

            for (r in 0 until grid) {
                for (c in 0 until grid) {
                    val inTopLeft = r < 8 && c < 8
                    val inTopRight = r < 8 && c >= grid - 8
                    val inBottomLeft = r >= grid - 8 && c < 8
                    if (!inTopLeft && !inTopRight && !inBottomLeft) {
                        val idx = (r * 31 + c * 17)
                        val b = hashBytes[idx % hashBytes.size].toInt() and 0xFF
                        if (((b + r * 3 + c * 5) % 2) == 0) {
                            drawRect(
                                color = Color(0xFF09090A),
                                topLeft = Offset(c * cell, r * cell),
                                size = Size(cell, cell),
                            )
                        }
                    }
                }
            }
        }
    }
}
