package com.lagradost.cloudstream3.desktop.profile

import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import com.lagradost.cloudstream3.desktop.storage.JsonKeyStore
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Small key/value vault for PIN verifiers (never raw PINs). */
interface SecretStore {
    fun get(account: String): String?
    fun set(account: String, secret: String)
    fun delete(account: String)

    companion object {
        fun platformDefault(): SecretStore =
            if (PlatformPaths.currentOS == PlatformPaths.OS.MACOS) MacKeychainSecretStore()
            else FileSecretStore(File(PlatformPaths.dataDir, "profile-secrets.json"))
    }
}

/**
 * Generic-password items in the login Keychain, written through `/usr/bin/security`.
 * Items created by that Apple-signed tool stay readable by it, so ad-hoc re-signed app
 * updates don't trigger Keychain access prompts the way a Security.framework binding would.
 */
class MacKeychainSecretStore(
    private val service: String = "com.arish.enzone.desktop.profiles",
) : SecretStore {

    override fun get(account: String): String? {
        val result = run("find-generic-password", "-s", service, "-a", account, "-w")
        return if (result.exitCode == 0) result.stdout.trimEnd('\n').ifEmpty { null } else null
    }

    override fun set(account: String, secret: String) {
        val result = run("add-generic-password", "-U", "-s", service, "-a", account, "-l", "Enzone profile PIN", "-w", secret)
        check(result.exitCode == 0) { "Keychain write failed (${result.exitCode}): ${result.stderr.trim()}" }
    }

    override fun delete(account: String) {
        val result = run("delete-generic-password", "-s", service, "-a", account)
        check(result.exitCode == 0 || result.exitCode == ITEM_NOT_FOUND) {
            "Keychain delete failed (${result.exitCode}): ${result.stderr.trim()}"
        }
    }

    private data class Result(val exitCode: Int, val stdout: String, val stderr: String)

    private fun run(vararg args: String): Result {
        val process = ProcessBuilder(listOf(SECURITY) + args).start()
        val out = process.inputStream.bufferedReader().readText()
        val err = process.errorStream.bufferedReader().readText()
        if (!process.waitFor(15, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return Result(-1, "", "timed out")
        }
        return Result(process.exitValue(), out, err)
    }

    private companion object {
        const val SECURITY = "/usr/bin/security"
        const val ITEM_NOT_FOUND = 44
    }
}

/** Windows/Linux fallback: owner-only JSON file holding the same salted verifiers. */
class FileSecretStore(private val file: File) : SecretStore {
    private val values = ConcurrentHashMap<String, String>()

    init {
        if (file.exists()) {
            runCatching { values.putAll(JsonKeyStore.mapper.readValue<Map<String, String>>(file)) }
        }
    }

    override fun get(account: String): String? = values[account]

    override fun set(account: String, secret: String) {
        values[account] = secret
        save()
    }

    override fun delete(account: String) {
        if (values.remove(account) != null) save()
    }

    @Synchronized
    private fun save() {
        file.parentFile?.mkdirs()
        JsonKeyStore.mapper.writeValue(file, values.toSortedMap())
        runCatching {
            Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------"))
        }
    }
}

class InMemorySecretStore : SecretStore {
    private val values = ConcurrentHashMap<String, String>()
    override fun get(account: String): String? = values[account]
    override fun set(account: String, secret: String) { values[account] = secret }
    override fun delete(account: String) { values.remove(account) }
}
