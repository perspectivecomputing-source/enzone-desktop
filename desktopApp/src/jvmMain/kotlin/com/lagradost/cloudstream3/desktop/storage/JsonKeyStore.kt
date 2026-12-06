package com.lagradost.cloudstream3.desktop.storage

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

/**
 * String-keyed JSON map persisted to [file]. A null [file] gives an in-memory store that is
 * never written, used while no profile is signed in.
 */
class JsonKeyStore(val file: File?) {
    val values = ConcurrentHashMap<String, String>()

    init {
        if (file != null && file.exists()) {
            try {
                val map: Map<String, String> = mapper.readValue(file)
                values.putAll(map)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun get(key: String): String? = values[key]

    fun put(key: String, json: String) {
        values[key] = json
        save()
    }

    fun remove(key: String): Boolean {
        val removed = values.remove(key) != null
        if (removed) save()
        return removed
    }

    fun replaceAll(map: Map<String, String>) {
        values.clear()
        values.putAll(map)
        save()
    }

    @Synchronized
    fun save() {
        val target = file ?: return
        try {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            mapper.writeValue(tmp, values.toSortedMap())
            Files.move(
                tmp.toPath(), target.toPath(),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    companion object {
        val mapper: ObjectMapper = jacksonObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
    }
}
