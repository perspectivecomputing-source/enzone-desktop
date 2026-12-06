package com.lagradost.cloudstream3.desktop.repo

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.kotlinModule
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.ui.settings.extensions.RepositoryData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

object DesktopRepositoryManager {
    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .build()

    private val redirectClient = OkHttpClient.Builder()
        .followRedirects(true)
        .build()

    private val mapper = ObjectMapper().registerModule(kotlinModule())
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

    private val repoCache = mutableMapOf<String, Repository>()
    private val pluginsCache = mutableMapOf<String, List<SitePlugin>>()

    private val _savedRepositories = MutableStateFlow<List<RepositoryData>>(emptyList())
    val savedRepositories: StateFlow<List<RepositoryData>> = _savedRepositories.asStateFlow()

    val remotePluginIcons = MutableStateFlow<Map<String, String>>(emptyMap())
    val syncGeneration = MutableStateFlow(0)

    data class SyncReport(
        val reposRefreshed: Int,
        val catalogPlugins: Int,
        val pluginsUpdated: Int,
        val iconsCached: Int,
        val newPluginsLoaded: Int
    ) {
        val summary: String
            get() = "Sync done: $reposRefreshed repos, $catalogPlugins plugins listed, $pluginsUpdated updated, $iconsCached icons, $newPluginsLoaded newly loaded."
    }

    init {
        refreshSavedRepositoriesFromDisk()
    }

    fun getSavedRepositories(): List<RepositoryData> = _savedRepositories.value

    private fun refreshSavedRepositoriesFromDisk() {
        _savedRepositories.value = readRepositoriesFromDisk()
    }

    /** Re-reads the repo list for whichever profile is now active. Called on every profile switch. */
    fun reloadForActiveProfile() = refreshSavedRepositoriesFromDisk()

    /** The active profile's repo list. Stored in that profile's datastore, not in a shared file. */
    private fun readRepositoriesFromDisk(): List<RepositoryData> =
        try {
            DesktopDataStore.getKey<List<RepositoryData>>(ProfileExtensions.REPOS_KEY)
                ?.map { normalizeRepositoryData(it) }
                ?: emptyList()
        } catch (e: Exception) {
            println("Failed to read saved repositories: ${e.message}")
            emptyList()
        }

    private fun writeRepositoriesToDisk(repos: List<RepositoryData>) {
        DesktopDataStore.setKey(ProfileExtensions.REPOS_KEY, repos)
        _savedRepositories.value = repos
    }

    private fun normalizeRepositoryData(data: RepositoryData): RepositoryData {
        val icon = data.iconUrl?.trim()?.takeIf { it.isNotEmpty() }
        val name = data.name.trim().ifEmpty { data.url }
        return data.copy(iconUrl = icon, name = name)
    }

    fun saveRepository(repository: RepositoryData) {
        val incoming = normalizeRepositoryData(repository)
        val current = readRepositoriesFromDisk().toMutableList()
        val index = current.indexOfFirst { it.url == incoming.url }
        if (index >= 0) {
            val existing = current[index]
            current[index] = existing.copy(
                name = if (incoming.name.isNotBlank() && incoming.name != incoming.url) incoming.name else existing.name,
                iconUrl = incoming.iconUrl ?: existing.iconUrl
            )
        } else {
            current.add(incoming)
        }
        writeRepositoriesToDisk(current.distinctBy { it.url })
    }

    fun removeRepository(url: String) {
        val current = readRepositoriesFromDisk().filter { it.url != url }
        writeRepositoriesToDisk(current)
    }

    /**
     * Fetches repo.json from [inputUrl], normalizes the URL, and persists name + icon.
     * Returns null when the manifest cannot be loaded.
     */
    suspend fun addRepositoryFromInput(inputUrl: String): Repository? = withContext(Dispatchers.IO) {
        val trimmed = inputUrl.trim()
        if (trimmed.isEmpty()) return@withContext null
        val isShortcode = trimmed.matches(Regex("^[a-zA-Z0-9!_-]+$"))
        val resolvedUrl = parseRepoUrl(trimmed)
            ?: if (isShortcode) return@withContext null else trimmed.takeIf { it.startsWith("http") }
            ?: return@withContext null
        val manifest = fetchRepository(resolvedUrl) ?: return@withContext null
        saveRepository(
            RepositoryData(
                iconUrl = manifest.iconUrl,
                name = manifest.name,
                url = resolvedUrl
            )
        )
        manifest
    }

    suspend fun getCachedRepository(url: String): Repository? {
        if (repoCache.containsKey(url)) return repoCache[url]
        val repo = fetchRepository(url)
        if (repo != null) repoCache[url] = repo
        return repo
    }

    suspend fun getCachedPlugins(listUrl: String): List<SitePlugin> {
        if (pluginsCache.containsKey(listUrl)) return pluginsCache[listUrl]!!
        val plugins = fetchPlugins(listUrl).filter { it.status != 0 }
        pluginsCache[listUrl] = plugins

        val newIcons = remotePluginIcons.value.toMutableMap()
        plugins.forEach { remotePlugin ->
            val remoteIcon = remotePlugin.iconUrl
            if (!remoteIcon.isNullOrEmpty()) {
                newIcons[remotePlugin.internalName] = remoteIcon
                newIcons[remotePlugin.name] = remoteIcon
            }
        }
        remotePluginIcons.value = newIcons

        return plugins
    }

    fun readPluginManifest(jarFile: File): Map<String, Any>? {
        try {
            java.util.zip.ZipFile(jarFile).use { zip ->
                val manifestEntry = zip.getEntry("manifest.json") ?: return null
                zip.getInputStream(manifestEntry).use { input ->
                    return mapper.readValue(input, object : TypeReference<Map<String, Any>>() {})
                }
            }
        } catch (e: Exception) {
            return null
        }
    }

    suspend fun parseRepoUrl(url: String): String? = withContext(Dispatchers.IO) {
        val fixedUrl = url.trim()
        if (fixedUrl.matches(Regex("^[a-zA-Z0-9!_-]+$"))) {
            val shortener = if (fixedUrl.startsWith("!")) {
                "https://py.md/${fixedUrl.removePrefix("!")}"
            } else {
                "https://cutt.ly/$fixedUrl"
            }
            try {
                val request = Request.Builder()
                    .url(shortener)
                    .header("User-Agent", "Enzone-Desktop/1.0")
                    .header("Accept", "*/*")
                    .build()
                client.newCall(request).execute().use { response ->
                    val loc = response.header("Location")
                        ?: response.networkResponse?.header("Location")
                    if (loc != null &&
                        !loc.startsWith("https://cutt.ly/404") &&
                        !loc.startsWith("https://py.md/404") &&
                        loc.removeSuffix("/") != "https://cutt.ly" &&
                        loc.removeSuffix("/") != "https://py.md"
                    ) {
                        return@withContext loc
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return@withContext null
        }
        if (fixedUrl.contains(Regex("^(cloudstreamrepo://)|(https://cs\\.repo/\\??)"))) {
            return@withContext fixedUrl.replace(Regex("^(cloudstreamrepo://)|(https://cs\\.repo/\\??)"), "")
                .let { if (!it.startsWith("http")) "https://$it" else it }
        }
        if (!fixedUrl.matches(Regex("^https?://.*"))) {
            return@withContext null
        }
        return@withContext fixedUrl
    }

    suspend fun fetchRepository(url: String): Repository? = withContext(Dispatchers.IO) {
        val finalUrl = parseRepoUrl(url) ?: url.trim().takeIf { it.startsWith("http") } ?: return@withContext null
        val request = Request.Builder().url(convertRawGitUrl(finalUrl)).build()
        redirectClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext null
            val body = response.body.string()
            return@withContext mapper.readValue(body, Repository::class.java)
        }
    }

    suspend fun fetchPlugins(pluginListUrl: String): List<SitePlugin> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(convertRawGitUrl(pluginListUrl)).build()
        redirectClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyList()
            val body = response.body.string()
            return@withContext mapper.readValue(body, object : TypeReference<List<SitePlugin>>() {})
                .filter { it.status != 0 }
        }
    }

    private fun convertRawGitUrl(url: String): String = url

    fun getExtensionsDir(): File = PlatformPaths.extensionsDir

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { fis ->
            val buffer = ByteArray(8192)
            var read = fis.read(buffer)
            while (read != -1) {
                digest.update(buffer, 0, read)
                read = fis.read(buffer)
            }
        }
        return "sha256-" + digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun downloadPlugin(repoName: String, plugin: SitePlugin): File? = withContext(Dispatchers.IO) {
        val repoDir = File(getExtensionsDir(), ProfileExtensions.repoDirName(repoName))
        if (!repoDir.exists()) repoDir.mkdirs()

        val destFile = File(repoDir, "${plugin.internalName}.jar")
        val tempFile = File.createTempFile(destFile.name, ".tmp", getExtensionsDir())

        try {
            val request = Request.Builder().url(plugin.url).build()
            redirectClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw Exception("Failed to download plugin")
                val body = response.body
                FileOutputStream(tempFile).use { out ->
                    body.byteStream().copyTo(out)
                }
            }

            if (plugin.fileHash != null) {
                val downloadHash = sha256(tempFile)
                if (plugin.fileHash != downloadHash) {
                    throw IllegalStateException("Extension hash mismatch when validating '${destFile.name}'! Expected: '${plugin.fileHash}', got: '$downloadHash'.")
                }
            }

            try {
                Files.move(
                    tempFile.toPath(),
                    destFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tempFile.toPath(),
                    destFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
            return@withContext destFile
        } catch (e: Exception) {
            tempFile.delete()
            e.printStackTrace()
            return@withContext null
        }
    }

    fun clearCaches() {
        repoCache.clear()
        pluginsCache.clear()
    }

    private fun scanLocalPluginIcons(): Map<String, String> {
        val icons = mutableMapOf<String, String>()
        val extensionsDir = getExtensionsDir()
        if (!extensionsDir.exists()) return icons
        extensionsDir.walkTopDown()
            .filter { it.isFile && (it.extension == "jar" || it.extension == "cs3") }
            .filter { !it.name.endsWith("-jvm.jar") }
            .forEach { jar ->
                val manifest = readPluginManifest(jar) ?: return@forEach
                val iconUrl = manifest["iconUrl"] as? String ?: return@forEach
                val internalName = manifest["internalName"] as? String
                val name = manifest["name"] as? String
                if (internalName != null) icons[internalName] = iconUrl
                if (name != null) icons[name] = iconUrl
            }
        return icons
    }

    suspend fun refreshAllRepositoryMetadata(): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (saved in getSavedRepositories()) {
            val manifest = fetchRepository(saved.url) ?: continue
            saveRepository(
                RepositoryData(
                    iconUrl = manifest.iconUrl,
                    name = manifest.name,
                    url = saved.url
                )
            )
            count++
            println("Refreshed repo metadata: ${manifest.name}")
        }
        count
    }

    suspend fun rebuildRemotePluginCatalog(): Int = withContext(Dispatchers.IO) {
        val iconMap = java.util.concurrent.ConcurrentHashMap<String, String>()
        val total = java.util.concurrent.atomic.AtomicInteger(0)
        
        coroutineScope {
            getSavedRepositories().map { saved ->
                async {
                    val repo = fetchRepository(saved.url) ?: return@async
                    repoCache[saved.url] = repo
                    repo.pluginLists.map { listUrl ->
                        async {
                            val plugins = fetchPlugins(listUrl)
                            pluginsCache[listUrl] = plugins
                            println("Fetched ${plugins.size} plugins from $listUrl")
                            plugins.forEach { plugin ->
                                val icon = plugin.iconUrl
                                if (!icon.isNullOrEmpty()) {
                                    iconMap[plugin.internalName] = icon
                                    iconMap[plugin.name] = icon
                                }
                            }
                            total.addAndGet(plugins.size)
                        }
                    }.awaitAll()
                }
            }.awaitAll()
        }
        
        remotePluginIcons.value = iconMap + scanLocalPluginIcons()
        total.get()
    }

    suspend fun autoUpdatePlugins(): Int = withContext(Dispatchers.IO) {
        var updated = 0
        // Jars are shared across profiles, so keep every profile's repos up to date.
        // Loading is decided later by PluginActivation, not here.
        val savedRepos = ProfileExtensions.repositoriesAcrossProfiles()
        val extensionsDir = getExtensionsDir()

        savedRepos.forEach { saved ->
            try {
                val repo = fetchRepository(saved.url) ?: return@forEach
                
                val remotePlugins = coroutineScope {
                    repo.pluginLists.map { listUrl ->
                        async {
                            pluginsCache[listUrl] ?: fetchPlugins(listUrl).also { pluginsCache[listUrl] = it }
                        }
                    }.awaitAll().flatten()
                }.distinctBy { it.internalName }

                val repoDirName = repo.name.replace(Regex("[^a-zA-Z0-9.-]"), "_")
                val repoDir = File(extensionsDir, repoDirName)
                if (!repoDir.exists()) repoDir.mkdirs()

                remotePlugins.forEach { remotePlugin ->
                    val localJar = File(repoDir, "${remotePlugin.internalName}.jar")
                    if (localJar.exists()) {
                        val manifest = readPluginManifest(localJar)
                        val localVersion = manifest?.get("version")?.toString()?.toIntOrNull() ?: 0

                        if (remotePlugin.version > localVersion) {
                            println("Auto-Updater: Updating ${remotePlugin.name} from v$localVersion to v${remotePlugin.version}")
                            updated++

                            com.lagradost.cloudstream3.desktop.loader.ExtensionLoader.unloadPlugin(localJar.absolutePath)

                            localJar.delete()
                            File(repoDir, "${remotePlugin.internalName}-jvm.jar").delete()

                            downloadPlugin(repo.name, remotePlugin)
                        }
                    }
                }
            } catch (e: Exception) {
                println("Auto-Updater: Error checking repository ${saved.url}")
                e.printStackTrace()
            }
        }
        updated
    }

    /**
     * Downloads plugins that a profile has enabled but whose file is gone. That is the state after
     * a restore from backup, which saves the lists but not the plugin files. Only fetches what is
     * missing, so on a normal launch it does no network work. Plugins that can't be found or
     * downloaded stay missing and are retried on the next launch.
     */
    suspend fun reinstallMissingPlugins(): Int = withContext(Dispatchers.IO) {
        val missing = ProfileExtensions.enabledAcrossProfiles()
            .filter { !ProfileExtensions.jarFor(it).exists() }
            .toMutableSet()
        if (missing.isEmpty()) return@withContext 0

        println("Reinstall: ${missing.size} enabled plugin(s) are missing from disk")
        var reinstalled = 0
        for (saved in ProfileExtensions.repositoriesAcrossProfiles()) {
            if (missing.isEmpty()) break
            try {
                val repo = fetchRepository(saved.url) ?: continue
                val plugins = repo.pluginLists.flatMap { fetchPlugins(it) }.distinctBy { it.internalName }
                // The plugin tab names jar folders after the saved repo name, the updater after the manifest's.
                val folderNames = listOf(saved.name, repo.name).distinct()
                for (plugin in plugins) {
                    val folder = folderNames.firstOrNull {
                        ProfileExtensions.relativePath(it, plugin.internalName) in missing
                    } ?: continue
                    if (downloadPlugin(folder, plugin) != null) {
                        missing.remove(ProfileExtensions.relativePath(folder, plugin.internalName))
                        reinstalled++
                    }
                }
            } catch (e: Exception) {
                println("Reinstall: could not read repository ${saved.url}: ${e.message}")
            }
        }
        if (reinstalled > 0) {
            com.lagradost.cloudstream3.desktop.loader.PluginActivation.apply()
            syncGeneration.value = syncGeneration.value + 1
        }
        println("Reinstall: restored $reinstalled plugin(s), ${missing.size} still missing")
        reinstalled
    }

    fun getAllPlugins(): List<Pair<String, SitePlugin>> {
        val list = mutableListOf<Pair<String, SitePlugin>>()
        for (saved in getSavedRepositories()) {
            val repo = repoCache[saved.url] ?: continue
            for (listUrl in repo.pluginLists) {
                pluginsCache[listUrl]?.forEach { list.add(Pair(saved.name, it)) }
            }
        }
        return list.distinctBy { it.second.internalName }
    }

    suspend fun syncAll(): SyncReport = withContext(Dispatchers.IO) {
        println("=== Desktop sync started ===")
        clearCaches()

        val reposRefreshed = refreshAllRepositoryMetadata()
        val catalogPlugins = rebuildRemotePluginCatalog()
        val pluginsUpdated = autoUpdatePlugins()
        val newPluginsLoaded = com.lagradost.cloudstream3.desktop.loader.PluginActivation.apply()
        val iconsCached = remotePluginIcons.value.size

        syncGeneration.value = syncGeneration.value + 1
        println("=== Desktop sync finished ===")

        SyncReport(
            reposRefreshed = reposRefreshed,
            catalogPlugins = catalogPlugins,
            pluginsUpdated = pluginsUpdated,
            iconsCached = iconsCached,
            newPluginsLoaded = newPluginsLoaded
        )
    }
}
