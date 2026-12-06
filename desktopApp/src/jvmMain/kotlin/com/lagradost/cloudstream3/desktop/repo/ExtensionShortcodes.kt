package com.lagradost.cloudstream3.desktop.repo

/** Where the shortcode list comes from (CloudStream wiki). */
const val SHORTCODES_SOURCE_URL = "https://cloudstream.miraheze.org/wiki/List_of_extensions"

data class RepositoryShortcode(
    val code: String,
    val name: String,
    /** Flagged on the wiki as having anti-features (closed-source, ads…) */
    val antiFeatures: Boolean = false,
    /** Direct repo.json fallback when cutt.ly lookup fails */
    val directUrl: String? = null,
)

data class RepositoryShortcodeGroup(
    val title: String,
    val items: List<RepositoryShortcode>,
)

/**
 * Primary shortcodes from [SHORTCODES_SOURCE_URL].
 * Paste into Add repository, or tap Add in the Shortcodes dialog.
 */
val repositoryShortcodeGroups: List<RepositoryShortcodeGroup> = listOf(
    RepositoryShortcodeGroup(
        title = "Official",
        items = listOf(
            RepositoryShortcode(
                "cspr",
                "CloudStream providers repository",
                directUrl = "https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json"
            ),
        )
    ),
    RepositoryShortcodeGroup(
        title = "Repository loader",
        items = listOf(
            RepositoryShortcode(
                "megarepo",
                "Mega repository",
                directUrl = "https://raw.githubusercontent.com/self-similarity/MegaRepo/builds/repo.json"
            ),
        )
    ),
    RepositoryShortcodeGroup(
        title = "Global",
        items = listOf(
            RepositoryShortcode("csx", "Megix Repo (Hindi & English)"),
            RepositoryShortcode("raghav766", "raghav repo"),
            RepositoryShortcode("eclp1", "Eclipsia"),
            RepositoryShortcode("indflix", "Indflix Repo"),
            RepositoryShortcode("cloudx", "CloudX Repository"),
            RepositoryShortcode("gior", "doGior's Had Enough"),
            RepositoryShortcode("cskarma", "cs-karma"),
            RepositoryShortcode("strr", "Storm-ext Fork"),
            RepositoryShortcode("reflex1337", "Reflex Repo"),
            RepositoryShortcode("flummox", "FLUMMOX Repo"),
            RepositoryShortcode("luna712", "Luna712's extensions"),
        )
    ),
    RepositoryShortcodeGroup(
        title = "Regional",
        items = listOf(
            RepositoryShortcode("redowan", "Redowan's BDIX (Bengali, English, Hindi)"),
            RepositoryShortcode("arb", "3rabi — عربي"),
            RepositoryShortcode("iq3", "CS-AR — عربي"),
            RepositoryShortcode("mehdigm", "Mehdi GM — الوجهة العربية"),
            RepositoryShortcode("gpr", "German providers"),
            RepositoryShortcode("diegon7", "DieGon / ItaliaInStreaming"),
            RepositoryShortcode("cakes", "CakesTwix — Ukrainian"),
        )
    ),
    RepositoryShortcodeGroup(
        title = "Utility",
        items = listOf(
            RepositoryShortcode("anicompat", "Aniyomi Compat"),
        )
    ),
    RepositoryShortcodeGroup(
        title = "Anti-features",
        items = listOf(
            RepositoryShortcode(
                "phisherrepo",
                "Phisher Repo",
                antiFeatures = true,
                directUrl = "https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/refs/heads/builds/repo.json"
            ),
            RepositoryShortcode("cncv", "CNC Verse", antiFeatures = true),
            RepositoryShortcode("saim", "Saimuel Repo (Portuguese)", antiFeatures = true),
            RepositoryShortcode("viet", "CloudStream Vietnamese", antiFeatures = true),
            RepositoryShortcode("CSGAMES", "CloudStream Games", antiFeatures = true),
        )
    ),
)

fun knownShortcodeDirectUrl(code: String): String? =
    repositoryShortcodeGroups
        .asSequence()
        .flatMap { it.items.asSequence() }
        .firstOrNull { it.code.equals(code, ignoreCase = true) }
        ?.directUrl
