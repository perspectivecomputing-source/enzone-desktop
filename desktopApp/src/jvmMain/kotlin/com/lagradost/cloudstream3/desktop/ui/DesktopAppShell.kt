package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import com.lagradost.cloudstream3.desktop.profile.Profiles
import com.lagradost.cloudstream3.desktop.ui.profile.ProfileAvatarImage

private val ContentBackground = Color(0xFF000000)
private val DockGlass = Color(0xE61C1C1E)
private val DockAccent = Color.White
private val DockAccentSoft = Color.White.copy(alpha = 0.16f)
private val DockIdle = Color(0xFF8E8E93)

@Composable
fun WindowScope.DesktopAppShell(
    navController: NavController,
    showBack: Boolean = false,
    /** Home-style full-bleed content (hero edge-to-edge). Other screens keep inset padding. */
    edgeToEdge: Boolean = false,
    content: @Composable () -> Unit
) {
    val current = navController.currentScreen

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(ContentBackground)
    ) {
        // Nav capsule only — window chrome is the native macOS traffic lights.
        WindowDraggableArea(
            modifier = Modifier
                .width(WindowChrome.dockClearance)
                .fillMaxHeight()
                .background(ContentBackground)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = WindowChrome.dockOuterPadding),
                contentAlignment = Alignment.Center
            ) {
                LeftDock(
                    current = current,
                    onNavigate = { navController.navigate(it) }
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            if (!edgeToEdge) {
                TopDragBar(
                    showBack = showBack,
                    onBack = { navController.goBack() }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (edgeToEdge) Modifier else Modifier.padding(20.dp))
            ) {
                content()
            }
        }
    }
}

@Composable
private fun LeftDock(
    current: Screen,
    onNavigate: (Screen) -> Unit,
) {
    val logoPainter = remember {
        runCatching {
            BitmapPainter(useResource("branding/enzone-logo.png") { loadImageBitmap(it) })
        }.getOrNull()
    }

    Column(
        modifier = Modifier
            .width(WindowChrome.dockWidth)
            .clip(RoundedCornerShape(28.dp))
            .background(DockGlass)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        DockNavButton(
            selected = current is Screen.Home,
            onClick = { onNavigate(Screen.Home) }
        ) {
            if (logoPainter != null) {
                Image(
                    painter = logoPainter,
                    contentDescription = "Home",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(24.dp),
                    alpha = if (current is Screen.Home) 1f else 0.5f
                )
            } else {
                Icon(
                    Icons.Default.Home,
                    contentDescription = "Home",
                    tint = if (current is Screen.Home) DockAccent else DockIdle,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        DockNavButton(
            selected = current is Screen.Search,
            onClick = { onNavigate(Screen.Search()) }
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = "Search",
                tint = if (current is Screen.Search) DockAccent else DockIdle,
                modifier = Modifier.size(22.dp)
            )
        }
        DockNavButton(
            selected = current is Screen.Library,
            onClick = { onNavigate(Screen.Library) }
        ) {
            Icon(
                Icons.Default.FavoriteBorder,
                contentDescription = "Library",
                tint = if (current is Screen.Library) DockAccent else DockIdle,
                modifier = Modifier.size(22.dp)
            )
        }
        DockNavButton(
            selected = current is Screen.Downloads,
            onClick = { onNavigate(Screen.Downloads) }
        ) {
            Icon(
                Icons.Default.Download,
                contentDescription = "Downloads",
                tint = if (current is Screen.Downloads) DockAccent else DockIdle,
                modifier = Modifier.size(22.dp)
            )
        }
        DockNavButton(
            selected = current is Screen.Settings || current is Screen.Extensions,
            onClick = { onNavigate(Screen.Settings) }
        ) {
            Icon(
                Icons.Default.Settings,
                contentDescription = "Settings",
                tint = if (current is Screen.Settings || current is Screen.Extensions) DockAccent else DockIdle,
                modifier = Modifier.size(22.dp)
            )
        }
        DockNavButton(
            selected = current is Screen.Profile,
            onClick = { onNavigate(Screen.Profile) }
        ) {
            val profile = Profiles.manager.active.collectAsState().value
            if (profile != null) {
                ProfileAvatarImage(
                    profile.avatar, profile.name, 26.dp,
                    selected = current is Screen.Profile,
                )
            } else {
                Icon(
                    Icons.Default.Person,
                    contentDescription = "Profile",
                    tint = if (current is Screen.Profile) DockAccent else DockIdle,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun DockNavButton(
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) DockAccentSoft else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun WindowScope.TopDragBar(
    showBack: Boolean,
    onBack: () -> Unit
) {
    WindowDraggableArea(modifier = Modifier.fillMaxWidth().background(ContentBackground)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (showBack) 52.dp else 28.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
            }
        }
    }
}
