package com.lagradost.cloudstream3.desktop.ui.screens

import com.lagradost.cloudstream3.desktop.ui.NavController
import com.lagradost.cloudstream3.desktop.ui.WindowChrome
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.desktop.player.PlayerLinkHandler
import com.lagradost.cloudstream3.desktop.storage.WatchHistory
import com.lagradost.cloudstream3.desktop.ui.Screen
import com.lagradost.cloudstream3.desktop.ui.components.DesktopUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeLinksScreen(navController: NavController, provider: MainAPI, dataUrl: String, history: WatchHistory) {
    val links = remember { mutableStateListOf<ExtractorLink>() }
    val subtitles = remember { mutableStateListOf<SubtitleFile>() }
    var statusText by remember { mutableStateOf("Finding streams for you...") }
    var isScraping by remember { mutableStateOf(true) }

    var scrapeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    LaunchedEffect(dataUrl) {
        scrapeJob = launch(Dispatchers.IO) {
            try {
                provider.loadLinks(
                    data = dataUrl,
                    isCasting = false,
                    subtitleCallback = { sub: SubtitleFile -> subtitles.add(sub) },
                    callback = { link: ExtractorLink ->
                        links.add(link)
                        statusText = "Found ${links.size} stream${if (links.size == 1) "" else "s"}..."
                    }
                )
                isScraping = false
                statusText = when {
                    links.isEmpty() -> "No streams found for this title."
                    else -> "Ready — ${links.size} stream${if (links.size == 1) "" else "s"} available."
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                isScraping = false
                statusText = "Search stopped (${links.size} found)."
            } catch (e: Throwable) {
                e.printStackTrace()
                isScraping = false
                statusText = "Error: ${e.message}"
            }
        }
    }

    MaterialTheme(
        colorScheme = com.lagradost.cloudstream3.desktop.ui.enzoneColorScheme()
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF000000), contentColor = Color.White) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier.widthIn(max = 1000.dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0A0A0A))
                            .padding(
                                start = 16.dp,
                                end = 20.dp,
                                top = 14.dp,
                                bottom = 14.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = { navController.goBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Select stream",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = DesktopUi.TextPrimary
                            )
                            Text(
                                history.showName,
                                style = MaterialTheme.typography.bodySmall,
                                color = DesktopUi.TextMuted
                            )
                        }
                    }
                    StreamStatusCard(
                        statusText = statusText,
                        isLoading = isScraping,
                        isScraping = isScraping,
                        onStop = { scrapeJob?.cancel() }
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!isScraping && links.isEmpty()) {
                            item {
                                Text(
                                    "No playable links were returned. Try another episode or provider.",
                                    color = DesktopUi.TextMuted,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(vertical = 24.dp)
                                )
                            }
                        }
                        items(links, key = { "${it.name}-${it.url}" }) { link ->
                            StreamLinkCard(
                                link = link,
                                isBusy = false,
                                onPlay = {
                                    val validation = PlayerLinkHandler.validate(link)
                                    if (validation.isFailure) {
                                        statusText = validation.exceptionOrNull()?.message ?: "Invalid stream"
                                        return@StreamLinkCard
                                    }
                                    navController.navigate(
                                        Screen.Player(
                                            provider = provider,
                                            dataUrl = dataUrl,
                                            history = history,
                                        )
                                    )
                                },
                                onCopy = {
                                    if (link.url.isNotBlank()) {
                                        val selection = java.awt.datatransfer.StringSelection(link.url)
                                        java.awt.Toolkit.getDefaultToolkit().systemClipboard
                                            .setContents(selection, selection)
                                        statusText = "URL copied to clipboard."
                                    }
                                }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamStatusCard(
    statusText: String,
    isLoading: Boolean,
    isScraping: Boolean,
    onStop: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        shape = RoundedCornerShape(12.dp),
        color = DesktopUi.SurfaceCard
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = DesktopUi.Accent
                )
                Spacer(modifier = Modifier.width(14.dp))
            }
            Text(
                statusText,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = DesktopUi.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (isScraping) {
                FilledTonalButton(
                    onClick = onStop,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color(0xFF1A1A1A),
                        contentColor = Color(0xFFB3B3B3)
                    )
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Stop", color = Color(0xFFB3B3B3))
                }
            }
        }
    }
}

@Composable
private fun StreamLinkCard(
    link: ExtractorLink,
    isBusy: Boolean,
    onPlay: () -> Unit,
    onCopy: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scale by animateFloatAsState(if (hovered) 1.01f else 1f, tween(150), label = "linkScale")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .hoverable(interaction),
        shape = RoundedCornerShape(12.dp),
        color = if (hovered) DesktopUi.SurfaceElevated else DesktopUi.SurfaceCard,
        tonalElevation = if (hovered) 6.dp else 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    link.name,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium,
                    color = DesktopUi.TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    buildString {
                        append(link.quality.toString())
                        append(" · ")
                        append(if (link.isM3u8) "HLS" else if (link.isDash) "DASH" else "Direct")
                    },
                    color = DesktopUi.Accent,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            OutlinedButton(
                onClick = onCopy,
                enabled = !isBusy,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) {
                Text("Copy", color = Color.White)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onPlay,
                enabled = !isBusy,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                )
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.Black)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play", color = Color.Black)
            }
        }
    }
}

