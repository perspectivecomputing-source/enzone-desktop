package com.lagradost.cloudstream3.desktop.ui.screens

import com.lagradost.cloudstream3.desktop.ui.NavController
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import com.lagradost.cloudstream3.desktop.loader.ExtensionLoader
import com.lagradost.cloudstream3.desktop.repo.DesktopRepositoryManager
import com.lagradost.cloudstream3.desktop.repo.RepositoryShortcode
import com.lagradost.cloudstream3.desktop.repo.SitePlugin
import com.lagradost.cloudstream3.desktop.repo.repositoryShortcodeGroups
import com.lagradost.cloudstream3.desktop.storage.DesktopPluginFavourites
import com.lagradost.cloudstream3.desktop.ui.components.PillTabs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.net.URI
import java.io.File

private fun repositoryUrlForName(repoName: String): String? =
    DesktopRepositoryManager.getSavedRepositories().firstOrNull { it.name == repoName }?.url

@Composable
fun ComposeExtensionScreen(navController: NavController) {
    // CloudStream model: Repositories (extensions) → open → Plugins (site .cs3 providers)
    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Repositories", "Installed")
    val syncGen by DesktopRepositoryManager.syncGeneration.collectAsState()
    var showShortcodesDialog by remember { mutableStateOf(false) }
    var openRepository by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            DesktopRepositoryManager.syncAll()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(
                    onClick = {
                        if (openRepository != null) {
                            openRepository = null
                            selectedTab = 0
                        } else {
                            navController.goBack()
                        }
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                PillTabs(
                    tabs = tabs,
                    selectedIndex = if (openRepository != null) 0 else selectedTab,
                    onSelected = {
                        selectedTab = it
                        openRepository = null
                    },
                    modifier = Modifier.weight(1f)
                )
                ShortcodesPill(onClick = { showShortcodesDialog = true })
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    openRepository != null -> PluginsTab(
                        syncGeneration = syncGen,
                        repositoryName = openRepository!!,
                        favouritesOnly = openRepository == DesktopPluginFavourites.FAV_REPOSITORY_ID
                    )
                    selectedTab == 0 -> RepositoriesTab(
                        onOpenRepository = { openRepository = it }
                    )
                    else -> InstalledTab(syncGeneration = syncGen)
                }
            }
        }
    }

    if (showShortcodesDialog) {
        ShortcodesDialog(
            onDismiss = { showShortcodesDialog = false },
            onAdded = {
                showShortcodesDialog = false
                openRepository = null
                selectedTab = 0
            }
        )
    }
}

@Composable
private fun ShortcodesPill(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, Color(0xFF333333)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color(0xFF141414),
            contentColor = Color.White
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text("Shortcodes", color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ShortcodesDialog(
    onDismiss: () -> Unit,
    onAdded: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var busyCode by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = { if (busyCode == null) onDismiss() },
        containerColor = Color(0xFF141414),
        title = { Text("Shortcodes", color = Color.White) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Tap Add to install a repository, or Copy to paste into + later. Source: CloudStream wiki.",
                    color = Color(0xFFD1D5DB),
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(
                    onClick = {
                        runCatching {
                            Desktop.getDesktop().browse(URI("https://cloudstream.miraheze.org/wiki/List_of_extensions"))
                        }
                    },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("List of extensions ↗", color = Color.White)
                }
                statusText?.let {
                    Text(
                        it,
                        color = if (it.startsWith("Failed") || it.startsWith("Error")) Color(0xFFB3B3B3) else Color.White,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repositoryShortcodeGroups.forEach { group ->
                        Text(
                            group.title.uppercase(),
                            color = Color(0xFF9CA3AF),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                        group.items.forEach { shortcode ->
                            ShortcodeRow(
                                shortcode = shortcode,
                                isBusy = busyCode == shortcode.code,
                                enabled = busyCode == null,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(shortcode.code))
                                    statusText = "Copied ${shortcode.code}"
                                },
                                onAdd = {
                                    busyCode = shortcode.code
                                    statusText = "Adding ${shortcode.code}…"
                                    scope.launch {
                                        try {
                                            val repo = withContext(Dispatchers.IO) {
                                                DesktopRepositoryManager.addRepositoryFromShortcode(shortcode.code)
                                            }
                                            if (repo != null) {
                                                withContext(Dispatchers.IO) { DesktopRepositoryManager.syncAll() }
                                                onAdded()
                                            } else {
                                                statusText = "Failed to add ${shortcode.code}. Try again or paste the URL."
                                                busyCode = null
                                            }
                                        } catch (e: Throwable) {
                                            statusText = "Error: ${e.message}"
                                            busyCode = null
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = busyCode == null) {
                Text("Close", color = Color(0xFFD1D5DB))
            }
        }
    )
}

@Composable
private fun ShortcodeRow(
    shortcode: RepositoryShortcode,
    isBusy: Boolean,
    enabled: Boolean,
    onCopy: () -> Unit,
    onAdd: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (shortcode.antiFeatures) "${shortcode.code} 🛑" else shortcode.code,
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = shortcode.name,
                color = Color(0xFF9CA3AF),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(
            onClick = onCopy,
            enabled = enabled,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.textButtonColors(
                containerColor = Color(0xFF1A1A1A),
                contentColor = Color.White
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text("Copy", color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
        Button(
            onClick = onAdd,
            enabled = enabled,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Text("Add", color = Color.Black, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun PluginsTab(
    syncGeneration: Int,
    repositoryName: String,
    favouritesOnly: Boolean = false
) {
    var plugins by remember { mutableStateOf<List<Pair<String, SitePlugin>>>(emptyList()) }
    var refreshKey by remember { mutableStateOf(0) }
    var showDownloadAllDialog by remember { mutableStateOf(false) }
    var showRemoveAllDialog by remember { mutableStateOf(false) }
    var bulkBusy by remember { mutableStateOf(false) }
    var bulkStatus by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val favouriteKeys by DesktopPluginFavourites.keys.collectAsState()

    fun pluginJar(repoName: String, plugin: SitePlugin): File {
        val ext = DesktopRepositoryManager.getExtensionsDir()
        val subDir = File(ext, repoName.replace(Regex("[^a-zA-Z0-9.-]"), "_"))
        return File(subDir, "${plugin.internalName}.jar")
    }

    fun isInstalled(repoName: String, plugin: SitePlugin): Boolean =
        pluginJar(repoName, plugin).exists()

    fun resolveRepoUrl(repoName: String): String? = repositoryUrlForName(repoName)

    LaunchedEffect(syncGeneration, repositoryName, favouritesOnly, favouriteKeys) {
        plugins = withContext(Dispatchers.IO) {
            if (syncGeneration == 0) {
                DesktopRepositoryManager.syncAll()
            }
            val all = DesktopRepositoryManager.getAllPlugins()
            if (favouritesOnly) {
                all.filter { (repoName, plugin) ->
                    val url = repositoryUrlForName(repoName) ?: return@filter false
                    DesktopPluginFavourites.isFavourite(url, plugin.internalName)
                }
            } else {
                all.filter { it.first == repositoryName }
            }
        }
    }

    val installedCount = remember(plugins, syncGeneration, refreshKey) {
        plugins.count { (repo, plugin) -> isInstalled(repo, plugin) }
    }
    val notDownloadedCount = plugins.size - installedCount
    val headerTitle = if (favouritesOnly) DesktopPluginFavourites.FAV_REPOSITORY_NAME else repositoryName

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                headerTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (notDownloadedCount > 0) {
                IconButton(
                    onClick = { showDownloadAllDialog = true },
                    enabled = !bulkBusy
                ) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = "Download all",
                        tint = Color.White
                    )
                }
            }

            if (installedCount > 0) {
                IconButton(
                    onClick = { showRemoveAllDialog = true },
                    enabled = !bulkBusy
                ) {
                    Icon(
                        Icons.Default.DeleteSweep,
                        contentDescription = "Remove all",
                        tint = Color.White
                    )
                }
            }
        }

        bulkStatus?.let { status ->
            Text(
                status,
                color = Color(0xFFD1D5DB),
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (plugins.isEmpty()) {
            if (favouritesOnly) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.StarBorder,
                        contentDescription = null,
                        tint = Color(0xFFF5C542),
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        "No favourites yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        "Star plugins in any repository. They’ll show up here so you can install all your favourites in one go.",
                        color = Color(0xFFD1D5DB),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            } else {
                Text(
                    "No plugins in $repositoryName yet.",
                    color = Color(0xFFD1D5DB),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(plugins, key = { "${it.first}-${it.second.internalName}" }) { (repoName, plugin) ->
                val repoUrl = resolveRepoUrl(repoName)
                val isFav = remember(plugin, favouriteKeys, repoUrl) {
                    repoUrl != null && DesktopPluginFavourites.isFavourite(repoUrl, plugin.internalName)
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(2.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF141414),
                        contentColor = Color.White
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val iconUrl = plugin.iconUrl
                            ?: DesktopRepositoryManager.remotePluginIcons.value[plugin.internalName]
                            ?: DesktopRepositoryManager.remotePluginIcons.value[plugin.name]

                        if (!iconUrl.isNullOrEmpty()) {
                            coil3.compose.AsyncImage(
                                model = iconUrl,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(Color(0xFF1A1A1A), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Extension,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(plugin.name, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(
                                if (favouritesOnly) {
                                    "v${plugin.version} · $repoName"
                                } else {
                                    "v${plugin.version} · site provider"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD1D5DB),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = {
                                if (repoUrl != null) {
                                    DesktopPluginFavourites.toggle(repoUrl, plugin.internalName)
                                }
                            },
                            enabled = repoUrl != null
                        ) {
                            Icon(
                                if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = if (isFav) "Remove from favourites" else "Add to favourites",
                                tint = if (isFav) Color(0xFFF5C542) else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        val isPluginInstalled = remember(plugin, syncGeneration, refreshKey) {
                            isInstalled(repoName, plugin)
                        }

                        var isInstalling by remember { mutableStateOf(false) }
                        var installStatus by remember(plugin, syncGeneration, refreshKey) {
                            mutableStateOf(if (isPluginInstalled) "Installed" else "")
                        }

                        if (installStatus.isNotEmpty() && installStatus != "Installed") {
                            Text(
                                installStatus,
                                color = Color.White,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }

                        if (installStatus == "Installed") {
                            Text(
                                "Installed",
                                color = Color(0xFF9CA3AF),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                            IconButton(
                                onClick = {
                                    coroutineScope.launch(Dispatchers.IO) {
                                        try {
                                            val jarFile = pluginJar(repoName, plugin)
                                            ExtensionLoader.unloadPlugin(jarFile.absolutePath)
                                            jarFile.delete()
                                            File(jarFile.parentFile, "${plugin.internalName}-jvm.jar").delete()
                                        } catch (e: Throwable) {
                                            e.printStackTrace()
                                        }
                                        withContext(Dispatchers.Main) {
                                            installStatus = ""
                                            refreshKey++
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Uninstall",
                                    tint = Color.White
                                )
                            }
                        } else {
                            Button(
                                onClick = {
                                    isInstalling = true
                                    installStatus = "Installing..."
                                    coroutineScope.launch {
                                        try {
                                            val jarFile = withContext(Dispatchers.IO) {
                                                DesktopRepositoryManager.downloadPlugin(repoName, plugin)
                                            }
                                            if (jarFile != null) {
                                                ExtensionLoader.unloadPlugin(jarFile.absolutePath)
                                                ExtensionLoader.loadAndInit(jarFile)
                                                installStatus = "Installed"
                                                refreshKey++
                                            } else {
                                                installStatus = "Failed"
                                            }
                                        } catch (e: Throwable) {
                                            installStatus = "Error"
                                            e.printStackTrace()
                                        } finally {
                                            isInstalling = false
                                        }
                                    }
                                },
                                enabled = !isInstalling && !bulkBusy,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                            ) {
                                if (isInstalling) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                                } else {
                                    Text("Install", color = Color.Black)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDownloadAllDialog) {
        AlertDialog(
            onDismissRequest = { if (!bulkBusy) showDownloadAllDialog = false },
            containerColor = Color(0xFF141414),
            icon = {
                Icon(Icons.Default.Download, contentDescription = null, tint = Color.White)
            },
            title = { Text("Download all", color = Color.White) },
            text = {
                Text(
                    "Download all $notDownloadedCount plugin${if (notDownloadedCount == 1) "" else "s"} from this repository?\n\nWarning: Enzone does not take any responsibility for using third-party extensions and does not provide any support for them!",
                    color = Color(0xFFD1D5DB)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDownloadAllDialog = false
                        bulkBusy = true
                        bulkStatus = "Downloading…"
                        coroutineScope.launch {
                            val pending = plugins.filter { (repo, plugin) -> !isInstalled(repo, plugin) }
                            var ok = 0
                            pending.forEachIndexed { index, (repo, plugin) ->
                                bulkStatus = "Downloading ${index + 1}/${pending.size}: ${plugin.name}"
                                try {
                                    val jarFile = withContext(Dispatchers.IO) {
                                        DesktopRepositoryManager.downloadPlugin(repo, plugin)
                                    }
                                    if (jarFile != null) {
                                        withContext(Dispatchers.IO) {
                                            ExtensionLoader.unloadPlugin(jarFile.absolutePath)
                                            ExtensionLoader.loadAndInit(jarFile)
                                        }
                                        ok++
                                    }
                                } catch (e: Throwable) {
                                    e.printStackTrace()
                                }
                            }
                            bulkStatus = if (pending.isEmpty()) {
                                "Nothing to download."
                            } else {
                                "Downloaded $ok of ${pending.size}."
                            }
                            refreshKey++
                            bulkBusy = false
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) {
                    Text("Download", color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadAllDialog = false }) {
                    Text("Cancel", color = Color(0xFFD1D5DB))
                }
            }
        )
    }

    if (showRemoveAllDialog) {
        AlertDialog(
            onDismissRequest = { if (!bulkBusy) showRemoveAllDialog = false },
            containerColor = Color(0xFF141414),
            icon = {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color.White)
            },
            title = { Text("Delete Files", color = Color.White) },
            text = {
                Text(
                    "This will delete all $installedCount installed plugin${if (installedCount == 1) "" else "s"} from this repository.",
                    color = Color(0xFFD1D5DB)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRemoveAllDialog = false
                        bulkBusy = true
                        bulkStatus = "Removing…"
                        coroutineScope.launch {
                            val installed = plugins.filter { (repo, plugin) -> isInstalled(repo, plugin) }
                            var removed = 0
                            withContext(Dispatchers.IO) {
                                installed.forEach { (repo, plugin) ->
                                    try {
                                        val jarFile = pluginJar(repo, plugin)
                                        ExtensionLoader.unloadPlugin(jarFile.absolutePath)
                                        jarFile.delete()
                                        File(jarFile.parentFile, "${plugin.internalName}-jvm.jar").delete()
                                        removed++
                                    } catch (e: Throwable) {
                                        e.printStackTrace()
                                    }
                                }
                            }
                            bulkStatus = "Removed $removed plugin${if (removed == 1) "" else "s"}."
                            refreshKey++
                            bulkBusy = false
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) {
                    Text("Delete", color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveAllDialog = false }) {
                    Text("Cancel", color = Color(0xFFD1D5DB))
                }
            }
        )
    }
}

@Composable
fun InstalledTab(syncGeneration: Int) {
    data class LocalPlugin(val file: File, val name: String, val internalName: String, val version: Int, val iconUrl: String?)

    var installedPlugins by remember { mutableStateOf<List<LocalPlugin>>(emptyList()) }
    var selectedPlugins by remember { mutableStateOf(setOf<LocalPlugin>()) }
    val coroutineScope = rememberCoroutineScope()
    val remoteIcons by DesktopRepositoryManager.remotePluginIcons.collectAsState()

    fun refreshInstalled() {
        val list = mutableListOf<LocalPlugin>()
        val extensionsDir = DesktopRepositoryManager.getExtensionsDir()
        if (extensionsDir.exists()) {
            extensionsDir.walkTopDown()
                .filter { it.isFile && (it.extension == "jar" || it.extension == "cs3") }
                .filter { !it.name.endsWith("-jvm.jar") }
                .forEach { jar ->
                    val manifest = DesktopRepositoryManager.readPluginManifest(jar)
                    val name = manifest?.get("name") as? String ?: jar.nameWithoutExtension
                    val internalName = manifest?.get("internalName") as? String ?: name
                    val version = manifest?.get("version")?.toString()?.toIntOrNull() ?: 0
                    val iconUrl = manifest?.get("iconUrl") as? String
                    list.add(LocalPlugin(jar, name, internalName, version, iconUrl))
                }
        }
        installedPlugins = list
        selectedPlugins = emptySet()
    }

    LaunchedEffect(Unit, syncGeneration) {
        withContext(Dispatchers.IO) { refreshInstalled() }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Installed plugins (${installedPlugins.size})", style = MaterialTheme.typography.titleMedium, color = Color.White)

            Button(
                onClick = {
                    val toDelete = selectedPlugins.toList()
                    if (toDelete.isNotEmpty()) {
                        coroutineScope.launch(Dispatchers.IO) {
                            for (plugin in toDelete) {
                                try {
                                    ExtensionLoader.unloadPlugin(plugin.file.absolutePath)
                                    plugin.file.delete()
                                    File(plugin.file.parentFile, plugin.file.nameWithoutExtension + "-jvm.jar").delete()
                                } catch (e: Throwable) {
                                    e.printStackTrace()
                                }
                            }
                            refreshInstalled()
                        }
                    }
                },
                enabled = selectedPlugins.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                Text("Uninstall Selected (${selectedPlugins.size})", color = Color.Black)
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(installedPlugins, key = { it.file.absolutePath }) { plugin ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    elevation = CardDefaults.cardElevation(2.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF141414),
                        contentColor = Color.White
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Checkbox(
                            checked = selectedPlugins.contains(plugin),
                            onCheckedChange = { isChecked ->
                                selectedPlugins = if (isChecked) {
                                    selectedPlugins + plugin
                                } else {
                                    selectedPlugins - plugin
                                }
                            }
                        )

                        val finalIcon = plugin.iconUrl
                            ?: remoteIcons[plugin.internalName]
                            ?: remoteIcons[plugin.name]
                        if (!finalIcon.isNullOrEmpty()) {
                            coil3.compose.AsyncImage(
                                model = finalIcon,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(Color(0xFF1A1A1A), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Extension,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(plugin.name, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(
                                "v${plugin.version} · site provider · ${plugin.file.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD1D5DB),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val instance = remember(plugin) {
                            ExtensionLoader.getPlugin(plugin.file.absolutePath) as? com.lagradost.cloudstream3.plugins.Plugin
                        }
                        if (instance?.openSettings != null) {
                            IconButton(onClick = {
                                try {
                                    instance.openSettings?.invoke(com.lagradost.cloudstream3.desktop.DesktopContextProvider.context)
                                } catch (e: Throwable) {
                                    e.printStackTrace()
                                }
                            }) {
                                Icon(
                                    Icons.Default.Settings,
                                    contentDescription = "Settings",
                                    tint = Color.White
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                coroutineScope.launch(Dispatchers.IO) {
                                    try {
                                        ExtensionLoader.unloadPlugin(plugin.file.absolutePath)
                                        plugin.file.delete()
                                        File(
                                            plugin.file.parentFile,
                                            plugin.file.nameWithoutExtension + "-jvm.jar"
                                        ).delete()
                                    } catch (e: Throwable) {
                                        e.printStackTrace()
                                    }
                                    refreshInstalled()
                                }
                            }
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Uninstall",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RepositoriesTab(
    onOpenRepository: (String) -> Unit = {}
) {
    var repoUrl by remember { mutableStateOf("") }
    val repos by DesktopRepositoryManager.savedRepositories.collectAsState()
    val favouriteKeys by DesktopPluginFavourites.keys.collectAsState()
    var statusText by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val allPlugins = remember(repos) { DesktopRepositoryManager.getAllPlugins() }
    val favPlugins = remember(allPlugins, favouriteKeys) {
        allPlugins.filter { (repoName, plugin) ->
            val url = repositoryUrlForName(repoName) ?: return@filter false
            DesktopPluginFavourites.isFavourite(url, plugin.internalName)
        }
    }
    val favInstalled = remember(favPlugins) {
        favPlugins.count { (repoName, plugin) ->
            val ext = DesktopRepositoryManager.getExtensionsDir()
            val subDir = File(ext, repoName.replace(Regex("[^a-zA-Z0-9.-]"), "_"))
            File(subDir, "${plugin.internalName}.jar").exists()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = repoUrl,
                onValueChange = { repoUrl = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Repository JSON URL or shortcode", color = Color(0xFF9CA3AF)) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = com.lagradost.cloudstream3.desktop.ui.enzoneTextFieldColors()
            )
            Button(
                onClick = {
                    if (repoUrl.isNotBlank()) {
                        coroutineScope.launch {
                            try {
                                val repo = withContext(Dispatchers.IO) {
                                    DesktopRepositoryManager.addRepositoryFromInput(repoUrl)
                                }
                                if (repo != null) {
                                    repoUrl = ""
                                    statusText = "Added ${repo.name}. Open it to install plugins."
                                    withContext(Dispatchers.IO) { DesktopRepositoryManager.syncAll() }
                                } else {
                                    statusText = "Failed to load repository. Check the URL and try again."
                                }
                            } catch (e: Throwable) {
                                statusText = "Error: ${e.message}"
                            }
                        }
                    }
                },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                Text("Add repository", color = Color.Black)
            }
        }

        if (statusText.isNotEmpty()) {
            Text(statusText, color = Color.White, style = MaterialTheme.typography.bodySmall)
        }

        if (repos.isEmpty()) {
            Text(
                "No repositories yet. Add a repo.json URL or use Shortcodes — same as CloudStream extensions.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFD1D5DB)
            )
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item(key = DesktopPluginFavourites.FAV_REPOSITORY_ID) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clickable { onOpenRepository(DesktopPluginFavourites.FAV_REPOSITORY_ID) },
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF141414),
                        contentColor = Color.White
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color(0xFF1A1A1A), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = Color(0xFFF5C542),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                DesktopPluginFavourites.FAV_REPOSITORY_NAME,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                if (favPlugins.isEmpty()) {
                                    "Empty — star plugins to fill"
                                } else {
                                    "Downloaded: $favInstalled/${favPlugins.size}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD1D5DB)
                            )
                            Text(
                                "Your favourited extensions. Open to review and install all favs in bulk.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9CA3AF),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            items(repos, key = { it.url }) { repo ->
                val pluginCount = allPlugins.count { it.first == repo.name }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clickable { onOpenRepository(repo.name) },
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF141414),
                        contentColor = Color.White
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!repo.iconUrl.isNullOrEmpty()) {
                                coil3.compose.AsyncImage(
                                    model = repo.iconUrl,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clickable { onOpenRepository(repo.name) }
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(Color(0xFF1A1A1A), RoundedCornerShape(10.dp))
                                        .clickable { onOpenRepository(repo.name) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.CollectionsBookmark,
                                        contentDescription = "Open repository",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.clickable { onOpenRepository(repo.name) }) {
                                Text(repo.name, fontWeight = FontWeight.Bold, color = Color.White)
                                Text(
                                    "$pluginCount plugin${if (pluginCount == 1) "" else "s"} · ${repo.url}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFD1D5DB),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(onClick = {
                            DesktopRepositoryManager.removeRepository(repo.url)
                        }) {
                            Text("Remove", color = Color(0xFFF87171))
                        }
                    }
                }
            }
        }
    }
}

