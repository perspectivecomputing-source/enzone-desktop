package com.lagradost.cloudstream3.desktop.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.ui.NavController
import com.lagradost.cloudstream3.desktop.ui.components.MaterialSymbols
import java.io.File

@Composable
fun ComposeDownloadsScreen(@Suppress("UNUSED_PARAMETER") navController: NavController) {
    val downloadsDir = File(PlatformPaths.appDataDir, "Downloads").also { it.mkdirs() }
    val files = downloadsDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        if (files.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    MaterialSymbols.ArrowDownwardAlt,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "No downloads yet",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(Modifier.height(20.dp))
                OutlinedButton(
                    onClick = { DesktopDataStore.revealInFinder(downloadsDir) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("Open downloads folder", color = Color.White)
                }
            }
        } else {
            LazyDownloadsList(files = files, downloadsDir = downloadsDir)
        }
    }
}

@Composable
private fun LazyDownloadsList(files: List<File>, downloadsDir: File) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${files.size} file${if (files.size == 1) "" else "s"}",
                color = Color(0xFFD1D5DB),
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = { DesktopDataStore.revealInFinder(downloadsDir) }) {
                Text("Reveal in Finder", color = Color.White)
            }
        }
        androidx.compose.foundation.lazy.LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(files.size) { index ->
                val file = files[index]
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF141414),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = Color.White)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(
                                formatSize(file.length()),
                                color = Color(0xFF9CA3AF),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}
