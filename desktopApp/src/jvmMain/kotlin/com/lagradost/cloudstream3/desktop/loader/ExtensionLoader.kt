package com.lagradost.cloudstream3.desktop.loader

import com.lagradost.cloudstream3.desktop.DesktopContextProvider
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.Plugin
import java.io.File
import java.net.URLClassLoader
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.kotlinModule
import java.util.zip.ZipFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import com.googlecode.dex2jar.tools.Dex2jarCmd

object ExtensionLoader {

    private val mapper = ObjectMapper().registerModule(kotlinModule())
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

    // Keep track of loaded plugins by absolute path
    private val plugins: MutableMap<String, BasePlugin> = mutableMapOf()

    fun loadJar(jarFile: File, fallbackPluginClassName: String? = null): BasePlugin {
        if (!jarFile.exists()) {
            throw IllegalArgumentException("Jar file does not exist: ${jarFile.absolutePath}")
        }

        var pluginClassName = fallbackPluginClassName
        var jarToLoad = jarFile

        ZipFile(jarFile).use { zip ->
            // Try to extract manifest to get actual class name
            val manifestEntry = zip.getEntry("manifest.json")
            if (manifestEntry != null) {
                zip.getInputStream(manifestEntry).use { input ->
                    val manifestData = mapper.readValue(input, Map::class.java)
                    val className = manifestData["pluginClassName"] as? String
                    if (className != null) {
                        pluginClassName = className
                    }
                }
            }

            // Check if it's Dalvik bytecode
            val dexEntry = zip.getEntry("classes.dex")
            if (dexEntry != null) {
                println("Transpiling Dalvik classes.dex to JVM classes.jar...")
                val dexFile = File(jarFile.parentFile, jarFile.nameWithoutExtension + ".dex")
                zip.getInputStream(dexEntry).use { input ->
                    Files.copy(input, dexFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }

                val convertedJar = File(jarFile.parentFile, jarFile.nameWithoutExtension + "-jvm.jar")
                if (!convertedJar.exists()) {
                    // Try to avoid System.exit by calling doMain or just calling main
                    try {
                        Dex2jarCmd().doMain("-f", dexFile.absolutePath, "-o", convertedJar.absolutePath)
                    } catch (e: Exception) {
                        // fallback to main if doMain is not public
                        Dex2jarCmd.main("-f", dexFile.absolutePath, "-o", convertedJar.absolutePath)
                    }
                    
                    // Binary patch the JAR to fix dex2jar renaming Kotlin inline class methods
                    JarPatcher.patch(convertedJar)
                }
                
                jarToLoad = convertedJar
                dexFile.delete() // Cleanup
            }
        }

        if (pluginClassName == null) {
            throw IllegalArgumentException("Could not determine pluginClassName from manifest.json and no fallback provided.")
        }

        println("Loading plugin class: $pluginClassName from ${jarToLoad.absolutePath}")
        val classLoader = URLClassLoader(arrayOf(jarToLoad.toURI().toURL()), this::class.java.classLoader)
        val pluginClass = classLoader.loadClass(pluginClassName)
        val pluginInstance = pluginClass.getDeclaredConstructor().newInstance() as BasePlugin
        pluginInstance.filename = jarFile.absolutePath
        // store plugin instance for later unloading
        plugins[jarFile.absolutePath] = pluginInstance

        return pluginInstance
    }

    fun loadAndInit(jarFile: File, fallbackPluginClassName: String? = null): BasePlugin {
        val pluginInstance = loadJar(jarFile, fallbackPluginClassName)
        initializePlugin(pluginInstance)
        return pluginInstance
    }

    fun initializePlugin(pluginInstance: BasePlugin) {
        if (pluginInstance is Plugin) {
            pluginInstance.load(DesktopContextProvider.context)
        } else {
            pluginInstance.load()
        }
    }

    fun unloadPlugin(absolutePath: String) {
        val plugin = plugins[absolutePath]
        if (plugin == null) return

        try {
            plugin.beforeUnload()
        } catch (t: Throwable) {
            println("Failed to run beforeUnload for $absolutePath: ${t.message}")
        }

        // Remove providers and mappings registered by this plugin
        try {
            // APIHolder and extractorApis live in the library module
            com.lagradost.cloudstream3.APIHolder.apis.filter { it.sourcePlugin == plugin.filename }.forEach {
                com.lagradost.cloudstream3.APIHolder.removePluginMapping(it)
            }
            synchronized(com.lagradost.cloudstream3.APIHolder.allProviders) {
                com.lagradost.cloudstream3.APIHolder.allProviders.removeIf { it.sourcePlugin == plugin.filename }
            }
        } catch (t: Throwable) {
            println("Failed to remove plugin mappings for $absolutePath: ${t.message}")
        }

        try {
            // extractorApis
            synchronized(com.lagradost.cloudstream3.utils.extractorApis) {
                com.lagradost.cloudstream3.utils.extractorApis.removeIf { it.sourcePlugin == plugin.filename }
            }
        } catch (t: Throwable) {
            // ignore
        }

        try {
            // VideoClickActionHolder
            com.lagradost.cloudstream3.actions.VideoClickActionHolder.allVideoClickActions.removeIf { it.sourcePlugin == plugin.filename }
        } catch (t: Throwable) {
            // ignore
        }

        // Remove from tracked plugins
        plugins.remove(absolutePath)
    }

    fun isPluginLoaded(absolutePath: String): Boolean = plugins.containsKey(absolutePath)
    
    fun getPlugin(absolutePath: String): BasePlugin? = plugins[absolutePath]

    /**
     * Loads any extension jars on disk that are not already in memory (e.g. after sync/install).
     */
    fun rescanAndLoadNewPlugins(): Int {
        val extensionsDir = com.lagradost.cloudstream3.desktop.repo.DesktopRepositoryManager.getExtensionsDir()
        if (!extensionsDir.exists()) return 0

        var loaded = 0
        extensionsDir.walkTopDown()
            .filter { it.isFile && (it.extension == "jar" || it.extension == "cs3") }
            .filter { !it.name.endsWith("-jvm.jar") }
            .forEach { jar ->
                if (!isPluginLoaded(jar.absolutePath)) {
                    try {
                        loadAndInit(jar)
                        loaded++
                        println("Rescan: loaded ${jar.name}")
                    } catch (e: Throwable) {
                        println("Rescan: failed ${jar.name}: ${e.message}")
                    }
                }
            }
        return loaded
    }
}


