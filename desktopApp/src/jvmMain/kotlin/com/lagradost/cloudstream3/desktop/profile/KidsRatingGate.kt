package com.lagradost.cloudstream3.desktop.profile

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.TvType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

/**
 * Decides which titles a kids profile may see on Home, Search and Continue Watching.
 *
 * Search and Home items carry no rating, so the rating is only known after the title is
 * loaded. In a kids profile a title is hidden until its details load and pass the rules.
 * Loads are cached per provider and URL and run a few at a time. Failed loads stay hidden
 * and are retried after [RETRY_AFTER_MS].
 *
 * Ratings describe the title, not the profile, so the cache is shared between profiles.
 * Visibility is re-checked against the active profile on every read.
 */
object KidsRatingGate {
    private sealed class Verdict {
        data class Known(val rating: String?, val type: TvType?) : Verdict()
        data class Failed(val at: Long) : Verdict()
    }

    private const val RETRY_AFTER_MS = 60_000L
    private const val LOAD_TIMEOUT_MS = 20_000L
    private const val PARALLEL_LOADS = 4

    private val verdicts = ConcurrentHashMap<String, Verdict>()
    private val inFlight: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val permits = Semaphore(PARALLEL_LOADS)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _version = MutableStateFlow(0)

    /** Bumps whenever a rating arrives, so screens re-filter their lists. */
    val version: StateFlow<Int> = _version.asStateFlow()

    private fun key(provider: MainAPI, url: String) = "${provider.name}|$url"

    /** Fail-closed: unknown, failed and still-loading titles are hidden. */
    fun isVisible(provider: MainAPI, url: String, type: TvType?): Boolean {
        if (!ContentPolicy.isKidsActive()) return true
        if (!ContentPolicy.allowsType(type)) return false
        val known = verdicts[key(provider, url)] as? Verdict.Known ?: return false
        return ContentPolicy.allowsType(known.type) && ContentPolicy.allowsRating(known.rating)
    }

    /** Starts background loads for titles whose rating isn't known yet. No-op outside kids profiles. */
    fun prefetch(provider: MainAPI, urls: Collection<String>) {
        if (!ContentPolicy.isKidsActive()) return
        urls.forEach { url ->
            val k = key(provider, url)
            when (val v = verdicts[k]) {
                is Verdict.Known -> return@forEach
                is Verdict.Failed -> if (System.currentTimeMillis() - v.at < RETRY_AFTER_MS) return@forEach
                null -> Unit
            }
            if (!inFlight.add(k)) return@forEach
            scope.launch {
                val verdict = try {
                    permits.withPermit {
                        withTimeout(LOAD_TIMEOUT_MS) { provider.load(url) }
                            ?.let { Verdict.Known(it.contentRating, it.type) }
                            ?: Verdict.Failed(System.currentTimeMillis())
                    }
                } catch (e: Throwable) {
                    Verdict.Failed(System.currentTimeMillis())
                }
                verdicts[k] = verdict
                inFlight.remove(k)
                _version.update { it + 1 }
            }
        }
    }
}
