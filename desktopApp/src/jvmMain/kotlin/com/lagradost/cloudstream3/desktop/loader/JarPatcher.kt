package com.lagradost.cloudstream3.desktop.loader

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object JarPatcher {
    /**
     * dex2jar sanitizes valid Dalvik method names containing dashes (like Kotlin inline class methods)
     * by replacing them with underscores (e.g. constructor-impl -> constructor_impl).
     * This breaks Kotlin runtime execution on the JVM.
     * We binary patch the .class files to restore the dashes.
     */
    fun patch(jarFile: File) {
        val tempFile = File(jarFile.absolutePath + ".tmp")
        ZipInputStream(FileInputStream(jarFile)).use { zis ->
            ZipOutputStream(FileOutputStream(tempFile)).use { zos ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val newEntry = ZipEntry(entry.name)
                    zos.putNextEntry(newEntry)
                    
                    val bytes = zis.readBytes()
                    if (entry.name.endsWith(".class")) {
                        var patched = replaceBytes(bytes, "constructor_impl".toByteArray(), "constructor-impl".toByteArray())
                        patched = replaceBytes(patched, "box_impl".toByteArray(), "box-impl".toByteArray())
                        patched = replaceBytes(patched, "unbox_impl".toByteArray(), "unbox-impl".toByteArray())
                        patched = replaceBytes(patched, "isSuccess_impl".toByteArray(), "isSuccess-impl".toByteArray())
                        patched = replaceBytes(patched, "isFailure_impl".toByteArray(), "isFailure-impl".toByteArray())
                        patched = replaceBytes(patched, "getOrNull_impl".toByteArray(), "getOrNull-impl".toByteArray())
                        patched = replaceBytes(patched, "exceptionOrNull_impl".toByteArray(), "exceptionOrNull-impl".toByteArray())
                        zos.write(patched)
                    } else {
                        zos.write(bytes)
                    }
                    
                    zos.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        jarFile.delete()
        tempFile.renameTo(jarFile)
    }

    private fun replaceBytes(source: ByteArray, target: ByteArray, replacement: ByteArray): ByteArray {
        if (source.isEmpty() || target.isEmpty() || target.size != replacement.size) return source
        
        val result = source.copyOf()
        for (i in 0..result.size - target.size) {
            var match = true
            for (j in target.indices) {
                if (result[i + j] != target[j]) {
                    match = false
                    break
                }
            }
            if (match) {
                for (j in replacement.indices) {
                    result[i + j] = replacement[j]
                }
            }
        }
        return result
    }
}
