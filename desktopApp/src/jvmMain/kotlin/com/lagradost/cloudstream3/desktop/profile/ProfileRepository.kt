package com.lagradost.cloudstream3.desktop.profile

import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.cloudstream3.desktop.storage.JsonKeyStore
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class ProfilesDocument(
    val version: Int = CURRENT_VERSION,
    val profiles: List<UserProfile> = emptyList(),
    val lastActiveId: String? = null,
) {
    companion object {
        /** 1: image avatars (presetIndex, customImagePath). 2: avatarPresetId only. */
        const val CURRENT_VERSION = 2
    }
}

/** Persists profile metadata to `profiles.json`. Contains no PIN material. */
class ProfileRepository(private val file: File) {

    fun load(): ProfilesDocument {
        if (!file.exists()) return ProfilesDocument()
        return try {
            JsonKeyStore.mapper.readValue(file)
        } catch (e: Exception) {
            e.printStackTrace()
            ProfilesDocument()
        }
    }

    @Synchronized
    fun save(document: ProfilesDocument) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        JsonKeyStore.mapper.writerWithDefaultPrettyPrinter().writeValue(tmp, document)
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
