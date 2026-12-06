package com.lagradost.cloudstream3.desktop.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.desktop.AppInfo
import com.lagradost.cloudstream3.desktop.backup.BackupResult
import com.lagradost.cloudstream3.desktop.backup.Backups
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import com.lagradost.cloudstream3.desktop.profile.AuthRequirement
import com.lagradost.cloudstream3.desktop.profile.ContentPolicy
import com.lagradost.cloudstream3.desktop.profile.Profiles
import com.lagradost.cloudstream3.desktop.ui.profile.CreatePinDialog
import com.lagradost.cloudstream3.desktop.ui.profile.errorText
import com.lagradost.cloudstream3.desktop.ui.profile.rememberAuthPrompt
import com.lagradost.cloudstream3.desktop.repo.DesktopRepositoryManager
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings.isRealProvider
import com.lagradost.cloudstream3.desktop.ui.NavController
import com.lagradost.cloudstream3.desktop.ui.Screen
import com.lagradost.cloudstream3.desktop.ui.components.PillTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.awt.FileDialog
import java.awt.Frame

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComposeSettingsScreen(navController: NavController) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    var nsfwEnabled by remember { mutableStateOf(DesktopSettings.nsfwEnabled()) }
    var autoUpdate by remember { mutableStateOf(DesktopSettings.autoUpdatePlugins()) }
    var selectedLangs by remember { mutableStateOf(DesktopSettings.providerLanguages()) }
    var selectedMedia by remember { mutableStateOf(DesktopSettings.preferredMediaTypes()) }

    val availableLangs = remember {
        APIHolder.allProviders
            .filter { it.isRealProvider() }
            .map { it.lang }
            .distinct()
            .sorted()
    }

    val bookmarks = remember { DesktopDataStore.getBookmarks().size }
    val history = remember { DesktopDataStore.getAllWatchHistory().size }
    val searchCount = remember { DesktopSettings.searchHistory().size }

    fun flash(text: String) {
        message = text
    }

    val authPrompt = rememberAuthPrompt()
    var hasParentPin by remember { mutableStateOf(Profiles.manager.hasParentPin()) }
    var showParentPinDialog by remember { mutableStateOf(false) }
    var parentPinCredential by remember { mutableStateOf<String?>(null) }

    authPrompt.Render()
    if (showParentPinDialog) {
        CreatePinDialog(
            title = if (hasParentPin) "New parent PIN" else "Set parent PIN",
            message = "Needed to create or edit kids profiles, and to leave or unlock settings inside one.",
            save = { Profiles.manager.setParentPin(it, parentPinCredential).errorText() },
            onSaved = {
                showParentPinDialog = false
                parentPinCredential = null
                hasParentPin = true
                flash("Parent PIN saved.")
            },
            onDismiss = { showParentPinDialog = false; parentPinCredential = null },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Local-only on this Mac. No account, no cloud sync.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF9CA3AF)
        )

        SettingsCard(title = "Playback") {
            SettingsRow("Player", "In-app (LibVLC)")
            SettingsRow("Requirement", "Install VLC so streams can play inside Enzone")
            SettingsRow("Hint", "macOS: brew install --cask vlc   ·   or install from videolan.org")
            SettingsRow("Platform", PlatformPaths.currentOS.name)
        }

        if (ContentPolicy.isKidsActive()) {
            KidsManagedNotice()
        } else SettingsCard(title = "Providers") {
            SettingsToggle(
                title = "Enable NSFW providers",
                checked = nsfwEnabled,
                onCheckedChange = {
                    nsfwEnabled = it
                    DesktopSettings.setNsfwEnabled(it)
                }
            )

            Text("Languages", color = Color(0xFF9CA3AF), style = MaterialTheme.typography.labelMedium)
            Text(
                if (selectedLangs.isEmpty()) "All languages"
                else "${selectedLangs.size} selected",
                color = Color(0xFFE5E7EB),
                style = MaterialTheme.typography.bodySmall
            )
            FlowChips(
                options = availableLangs.ifEmpty { listOf("en") },
                selected = selectedLangs,
                label = { it },
                onToggle = { lang ->
                    selectedLangs = selectedLangs.toMutableSet().also { set ->
                        if (!set.add(lang)) set.remove(lang)
                    }
                    DesktopSettings.setProviderLanguages(selectedLangs)
                }
            )
            TextButton(onClick = {
                selectedLangs = emptySet()
                DesktopSettings.setProviderLanguages(emptySet())
            }) {
                Text("All languages", color = Color.White)
            }

            Text("Preferred media", color = Color(0xFF9CA3AF), style = MaterialTheme.typography.labelMedium)
            Text(
                if (selectedMedia.isEmpty()) "All types (NSFW still gated above)"
                else "${selectedMedia.size} selected",
                color = Color(0xFFE5E7EB),
                style = MaterialTheme.typography.bodySmall
            )
            FlowChips(
                options = DesktopSettings.mediaTypeOptions.map { it.name },
                selected = selectedMedia,
                label = { it },
                onToggle = { type ->
                    selectedMedia = selectedMedia.toMutableSet().also { set ->
                        if (!set.add(type)) set.remove(type)
                    }
                    DesktopSettings.setPreferredMediaTypes(selectedMedia)
                }
            )
            TextButton(onClick = {
                selectedMedia = emptySet()
                DesktopSettings.setPreferredMediaTypes(emptySet())
            }) {
                Text("All media types", color = Color.White)
            }
        }

        SettingsCard(title = "Library & history") {
            SettingsRow("Library titles", "$bookmarks saved")
            SettingsRow("Continue watching", "$history items")
            SettingsRow("Search history", "$searchCount queries")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            withContext(Dispatchers.IO) { DesktopDataStore.clearAllWatchHistory() }
                            flash("Watch history cleared.")
                            busy = false
                        }
                    },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) {
                    Text("Clear watch history", color = Color.Black)
                }
                OutlinedButton(
                    onClick = {
                        DesktopSettings.clearSearchHistory()
                        flash("Search history cleared.")
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("Clear search history", color = Color.White)
                }
            }
        }

        SettingsCard(title = "Parent PIN") {
            Text(
                "Needed to create or edit kids profiles, leave a kids profile, and open Settings or Extensions inside one.",
                color = Color(0xFF9CA3AF),
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(
                onClick = {
                    if (hasParentPin) {
                        authPrompt.request(AuthRequirement.PARENT_PIN, null, "Current parent PIN") { cred ->
                            parentPinCredential = cred
                            showParentPinDialog = true
                        }
                    } else {
                        showParentPinDialog = true
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(999.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3F3F46)),
            ) {
                Text(if (hasParentPin) "Change parent PIN" else "Set parent PIN", color = Color.White)
            }
        }

        SettingsCard(title = "Extensions") {
            Button(
                onClick = { navController.navigate(Screen.Extensions) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                Text("Manage extensions & repositories", color = Color.Black)
            }
            SettingsToggle(
                title = "Auto-sync repositories on launch",
                checked = autoUpdate,
                onCheckedChange = {
                    autoUpdate = it
                    DesktopSettings.setAutoUpdatePlugins(it)
                }
            )
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        flash("Updating plugins…")
                        withContext(Dispatchers.IO) { DesktopRepositoryManager.syncAll() }
                        flash("Repositories synced.")
                        busy = false
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                Text(if (busy) "Working…" else "Update all repositories now", color = Color.Black)
            }
        }

        SettingsCard(title = "Data") {
            SettingsRow("App data", PlatformPaths.appDataDir.absolutePath)
            SettingsRow("Extensions", PlatformPaths.extensionsDir.absolutePath)
            SettingsRow("Cache", PlatformPaths.cacheDir.absolutePath)
            SettingsRow("Logs", PlatformPaths.logsDir.absolutePath)

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { DesktopDataStore.revealInFinder(PlatformPaths.appDataDir) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) { Text("Reveal data", color = Color.White) }
                OutlinedButton(
                    onClick = { DesktopDataStore.revealInFinder(PlatformPaths.logsDir) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) { Text("Reveal logs", color = Color.White) }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            busy = true
                            val n = withContext(Dispatchers.IO) { DesktopDataStore.clearCacheDir() }
                            flash("Cleared $n cache files.")
                            busy = false
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) { Text("Clear cache", color = Color.White) }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
                                .withZone(ZoneId.systemDefault())
                                .format(Instant.now())
                            val defaultName = "enzone-backup-$stamp.json"
                            val chosen = withContext(Dispatchers.Main) {
                                pickSaveFile(defaultName)
                            }
                            if (chosen != null) {
                                val ok = withContext(Dispatchers.IO) { DesktopDataStore.exportBackup(chosen) }
                                flash(if (ok) "Backup saved to ${chosen.name}" else "Backup failed.")
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) { Text("Export backup", color = Color.Black) }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val chosen = withContext(Dispatchers.Main) { pickOpenFile() }
                            if (chosen != null) {
                                val ok = withContext(Dispatchers.IO) { DesktopDataStore.importBackup(chosen) }
                                flash(if (ok) "Backup restored. Restart recommended." else "Restore failed.")
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) { Text("Import backup", color = Color.White) }
            }
        }

        AutomaticBackupCard(onMessage = ::flash)

        SettingsCard(title = "About") {
            SettingsRow("App", "Enzone")
            SettingsRow("Version", AppInfo.VERSION)
            SettingsRow("Runtime", "Compose Desktop · JDK ${System.getProperty("java.version")}")
            SettingsRow("Providers loaded", APIHolder.allProviders.count { it.isRealProvider() }.toString())
        }

        message?.let {
            Text(it, color = Color.White)
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AutomaticBackupCard(onMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val status by Backups.status.collectAsState()
    val problem by Backups.problem.collectAsState()
    var enabled by remember { mutableStateOf(DesktopSettings.autoBackup()) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Backups.refreshStatus() } }

    val stampFormat = remember {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(ZoneId.systemDefault())
    }
    fun stamp(millis: Long) = stampFormat.format(Instant.ofEpochMilli(millis))

    SettingsCard(title = "Automatic backup") {
        Text(
            "Profiles, library, Plan to Watch, watch history and settings are saved to a folder outside the app. " +
                "If you reinstall Enzone, you're offered them back. PINs are not backed up.",
            color = Color(0xFF9CA3AF),
            style = MaterialTheme.typography.bodySmall,
        )
        SettingsToggle(
            title = "Back up automatically (every 12 hours)",
            checked = enabled,
            onCheckedChange = {
                enabled = it
                DesktopSettings.setAutoBackup(it)
            },
        )
        SettingsRow("Folder", Backups.folder.absolutePath)
        SettingsRow(
            "Last backup",
            status?.lastBackupAt?.let(::stamp) ?: "No backup yet",
        )
        status?.lastCheckedAt?.let { SettingsRow("Last checked", stamp(it)) }
        problem?.let { Text("Last backup failed: $it", color = Color(0xFFFF6B6B), style = MaterialTheme.typography.bodySmall) }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    scope.launch {
                        running = true
                        val result = Backups.backUpNow()
                        onMessage(
                            when (result) {
                                is BackupResult.Created -> "Backup saved."
                                is BackupResult.Unchanged -> "Already up to date. Nothing changed since the last backup."
                                is BackupResult.Failed -> "Backup failed: ${result.message}"
                                BackupResult.NothingToBackUp -> "Nothing to back up yet."
                                else -> "Backup checked."
                            }
                        )
                        running = false
                    }
                },
                enabled = !running,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text(if (running) "Backing up…" else "Back up now", color = Color.Black) }

            OutlinedButton(
                onClick = {
                    if (Backups.folder.exists()) DesktopDataStore.revealInFinder(Backups.folder)
                    else onMessage("No backups yet.")
                },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) { Text("Show in Finder", color = Color.White) }
        }
    }
}

@Composable
private fun KidsManagedNotice() {
    SettingsCard(title = "Providers") {
        Text(
            "Managed in the kids profile editor",
            color = Color(0xFFB3B3B3),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141414)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Color.White)
            content()
        }
    }
}

@Composable
private fun SettingsRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = Color(0xFF9CA3AF), style = MaterialTheme.typography.labelMedium)
        Text(value, color = Color(0xFFE5E7EB), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Color.White, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = Color.White,
                uncheckedThumbColor = Color(0xFFD1D5DB),
                uncheckedTrackColor = Color(0xFF333333)
            )
        )
    }
}

@Composable
private fun FlowChips(
    options: List<String>,
    selected: Set<String>,
    label: (String) -> String,
    onToggle: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            PillTab(
                label = label(option),
                selected = option in selected,
                onClick = { onToggle(option) }
            )
        }
    }
}

// Uses the native AWT FileDialog (NSSavePanel / NSOpenPanel on macOS) instead of Swing's
// JFileChooser. The system panel only hands back the file the user picked, so Enzone never
// enumerates ~/Desktop, ~/Documents, ~/Downloads or ~/Pictures itself.
// Must run on the main/AWT thread; the call blocks until the panel closes.
private fun pickSaveFile(defaultName: String): File? {
    val dialog = FileDialog(null as Frame?, "Export Enzone backup", FileDialog.SAVE).apply {
        file = defaultName
        isVisible = true
    }
    val dir = dialog.directory ?: return null
    val name = dialog.file ?: return null
    val f = File(dir, name)
    return if (f.name.endsWith(".json")) f else File(f.parentFile, f.name + ".json")
}

private fun pickOpenFile(): File? {
    val dialog = FileDialog(null as Frame?, "Import Enzone backup", FileDialog.LOAD).apply {
        setFilenameFilter { _, name -> name.endsWith(".json", ignoreCase = true) }
        isVisible = true
    }
    val dir = dialog.directory ?: return null
    val name = dialog.file ?: return null
    return File(dir, name)
}
