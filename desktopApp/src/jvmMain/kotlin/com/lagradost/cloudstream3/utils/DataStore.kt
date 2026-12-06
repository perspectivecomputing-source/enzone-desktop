package com.lagradost.cloudstream3.utils

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import java.io.File

object DataStore {
    const val PREFERENCES_NAME = "rebuild_preference"
    @PublishedApi internal val mapper = jacksonObjectMapper()
    private val prefsFile = File(PlatformPaths.sharedPrefsDir, "shared_prefs.json")
    @PublishedApi internal val cache = mutableMapOf<String, Any?>()

    init {
        if (prefsFile.exists()) {
            try {
                val map: Map<String, Any?> = mapper.readValue(prefsFile)
                cache.putAll(map)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun save() {
        try {
            mapper.writeValue(prefsFile, cache)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun <T> setKey(path: String, key: String, value: T) {
        cache["$path/$key"] = value
        save()
    }

    // Java-friendly compatibility method expected by some plugins
    fun getSharedPrefs(context: android.content.Context): android.content.SharedPreferences {
        return context.getSharedPreferences(PREFERENCES_NAME, android.content.Context.MODE_PRIVATE)
    }

    fun <T> setKey(key: String, value: T) {
        cache[key] = value
        save()
    }

    inline fun <reified T> getKey(path: String, key: String): T? {
        val v = cache["$path/$key"]
        if (v != null) {
            try {
                // If it's a map or list, we might need to convert it back to the type T using jackson
                val json = mapper.writeValueAsString(v)
                return mapper.readValue(json)
            } catch (e: Exception) {
                return v as? T
            }
        }
        return null
    }

    inline fun <reified T> getKey(path: String, key: String, default: T): T {
        return getKey<T>(path, key) ?: default
    }

    inline fun <reified T> getKey(key: String): T? {
        val v = cache[key]
        if (v != null) {
            try {
                val json = mapper.writeValueAsString(v)
                return mapper.readValue(json)
            } catch (e: Exception) {
                return v as? T
            }
        }
        return null
    }

    inline fun <reified T> getKey(key: String, default: T): T {
        return getKey<T>(key) ?: default
    }

    fun removeKey(path: String, key: String) {
        cache.remove("$path/$key")
        save()
    }

    fun removeKey(key: String) {
        cache.remove(key)
        save()
    }
}
