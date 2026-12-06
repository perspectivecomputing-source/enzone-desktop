package com.lagradost.cloudstream3.desktop.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

object DesktopUi {
    val Accent = Color.White
    val AccentSoft = Color.White.copy(alpha = 0.12f)
    val SurfaceCard = Color(0xFF141414)
    val SurfaceElevated = Color(0xFF1A1A1A)
    val TextPrimary = Color.White
    val TextMuted = Color(0xFFB3B3B3)
    val Divider = Color(0xFF2A2A2A)
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = DesktopUi.TextPrimary
        )
        trailing?.invoke()
    }
}

@Composable
fun HorizontalScrollRow(
    modifier: Modifier = Modifier,
    itemCount: Int,
    scrollStep: Int = 3,
    content: LazyListScope.() -> Unit
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val canScrollBack by remember { derivedStateOf { listState.canScrollBackward } }
    val canScrollForward by remember { derivedStateOf { listState.canScrollForward } }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ScrollChevron(
            enabled = canScrollBack,
            onClick = {
                scope.launch {
                    val target = (listState.firstVisibleItemIndex - scrollStep).coerceAtLeast(0)
                    listState.animateScrollToItem(target)
                }
            },
            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft
        )

        LazyRow(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
                // Opaque so macOS vibrancy never shows through LazyRow holes.
                .background(Color.Black)
                .clipToBounds(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )

        ScrollChevron(
            enabled = canScrollForward,
            onClick = {
                scope.launch {
                    val last = (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) + scrollStep
                    listState.animateScrollToItem(last.coerceAtMost((itemCount - 1).coerceAtLeast(0)))
                }
            },
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScrollChevron(
    enabled: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    val alpha = if (enabled) 1f else 0.35f
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .size(40.dp),
        shape = CircleShape,
        color = DesktopUi.SurfaceElevated.copy(alpha = alpha),
        shadowElevation = if (enabled) 4.dp else 0.dp
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) DesktopUi.Accent else DesktopUi.TextMuted,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun PosterTitleLabel(
    title: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp))
            .background(DesktopUi.SurfaceElevated),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 8.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = DesktopUi.TextPrimary,
            lineHeight = 16.sp
        )
    }
}

/**
 * Segmented pill tabs — no underline / indicator bar.
 */
@Composable
fun PillTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false
) {
    val rowModifier = if (scrollable) {
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    } else {
        modifier.fillMaxWidth()
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, title ->
            PillTab(
                label = title,
                selected = index == selectedIndex,
                onClick = { onSelected(index) }
            )
        }
    }
}

@Composable
fun PillTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) Color.White else DesktopUi.SurfaceElevated
    val fg = if (selected) Color.Black else DesktopUi.TextMuted

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = bg,
        contentColor = fg
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun Modifier.posterHoverEffect(): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scale by animateFloatAsState(
        targetValue = if (hovered) 1.05f else 1f,
        animationSpec = tween(180),
        label = "posterScale"
    )
    val elevation by animateFloatAsState(
        targetValue = if (hovered) 12f else 4f,
        animationSpec = tween(180),
        label = "posterElevation"
    )
    return this
        .scale(scale)
        .hoverable(interaction)
        .shadow(elevation.dp, RoundedCornerShape(12.dp))
}
