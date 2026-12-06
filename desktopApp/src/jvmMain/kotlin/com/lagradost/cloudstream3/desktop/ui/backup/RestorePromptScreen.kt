package com.lagradost.cloudstream3.desktop.ui.backup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.desktop.backup.BackupInfo
import com.lagradost.cloudstream3.desktop.backup.Backups
import com.lagradost.cloudstream3.desktop.backup.RestoreResult
import com.lagradost.cloudstream3.desktop.ui.components.DesktopUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private sealed class Stage {
    object Asking : Stage()
    object Restoring : Stage()
    data class Failed(val message: String) : Stage()
    data class Done(val info: BackupInfo) : Stage()
}

/**
 * Shown on the first launch of an install that has no data but finds a backup in ~/enzone/backup.
 * Restoring is never automatic: the user chooses Restore or Start fresh. [onFinished] runs when
 * they're through (after Continue, or straight away on Start fresh) and the app can finish starting.
 */
@Composable
fun RestorePromptScreen(offer: BackupInfo, onFinished: () -> Unit) {
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf<Stage>(Stage.Asking) }

    fun restore() {
        stage = Stage.Restoring
        scope.launch {
            val result = withContext(Dispatchers.IO) { Backups.service.restore(offer) }
            stage = when (result) {
                is RestoreResult.Restored -> {
                    Backups.applyRestoredGlobalData()
                    Stage.Done(result.info)
                }
                is RestoreResult.Refused -> Stage.Failed(result.reason)
                is RestoreResult.Unsupported -> Stage.Failed(result.reason)
                is RestoreResult.Corrupt -> Stage.Failed("This backup is damaged (${result.reason}).")
                is RestoreResult.Failed -> Stage.Failed(result.message)
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .background(DesktopUi.SurfaceCard, RoundedCornerShape(20.dp))
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val current = stage) {
                Stage.Asking, is Stage.Failed -> {
                    Text("Welcome back", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text(
                        "Found a backup from ${describeTime(offer)} in ${Backups.folder.absolutePath}. " +
                            "Restore it to carry on where you left off, or start fresh.",
                        color = DesktopUi.TextMuted,
                    )
                    Text(summary(offer), color = Color.White)
                    if (current is Stage.Failed) {
                        Text(current.message, color = Color(0xFFFF6B6B))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = ::restore,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        ) { Text(if (current is Stage.Failed) "Try again" else "Restore") }
                        OutlinedButton(onClick = onFinished) { Text("Start fresh", color = Color.White) }
                    }
                    Text(
                        "Starting fresh leaves the backup where it is.",
                        color = DesktopUi.TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Stage.Restoring -> {
                    Text("Restoring…", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text("Bringing back your profiles and library.", color = DesktopUi.TextMuted)
                }

                is Stage.Done -> {
                    val manifest = current.info.manifest
                    Text("Restored", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text(summary(current.info), color = Color.White)
                    if (manifest.pinProtectedProfiles > 0 || manifest.kidsProfiles > 0) {
                        Text(
                            "PINs aren't included in backups. You'll be asked to set a new PIN when you open a " +
                                "PIN-protected profile, and a parent PIN for kids profiles.",
                            color = DesktopUi.TextMuted,
                        )
                    }
                    Text(
                        "Your plugins are downloaded again in the background.",
                        color = DesktopUi.TextMuted,
                    )
                    Button(
                        onClick = onFinished,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    ) { Text("Continue") }
                }
            }
        }
    }
}

private fun describeTime(info: BackupInfo): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(info.createdAt))

private fun summary(info: BackupInfo): String {
    val count = info.manifest.profileCount
    return "$count ${if (count == 1) "profile" else "profiles"} · saved by Enzone ${info.manifest.appVersion}"
}
