package com.lagradost.cloudstream3.ui.settings.extensions

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.CloudStreamApp.Companion.openBrowser
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.focusOutline
import com.lagradost.cloudstream4.setPlainText
import com.mihon.material.padding
import com.mihon.presentation.secondaryItemAlpha
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** Where the shortcode list below comes from. */
const val SHORTCODES_SOURCE_URL = "https://cloudstream.miraheze.org/wiki/List_of_extensions"

data class RepositoryShortcode(
    val code: String,
    val name: String,
    /** Flagged on the wiki as having anti-features (closed-source, ads...) */
    val antiFeatures: Boolean = false,
)

data class RepositoryShortcodeGroup(
    @param:StringRes val title: Int,
    val items: List<RepositoryShortcode>,
)

/**
 * Primary shortcodes from [SHORTCODES_SOURCE_URL].
 * A shortcode can be pasted into the Add repository dialog instead of a repository URL.
 */
val repositoryShortcodeGroups: List<RepositoryShortcodeGroup> = listOf(
    RepositoryShortcodeGroup(
        title = R.string.extensions_shortcodes_group_official,
        items = listOf(
            RepositoryShortcode("cspr", "CloudStream providers repository"),
        )
    ),
    RepositoryShortcodeGroup(
        title = R.string.extensions_shortcodes_group_loader,
        items = listOf(
            RepositoryShortcode("megarepo", "Mega repository"),
        )
    ),
    RepositoryShortcodeGroup(
        title = R.string.extensions_shortcodes_group_global,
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
        title = R.string.extensions_shortcodes_group_regional,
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
        title = R.string.extensions_shortcodes_group_utility,
        items = listOf(
            RepositoryShortcode("anicompat", "Aniyomi Compat"),
        )
    ),
    RepositoryShortcodeGroup(
        title = R.string.extensions_shortcodes_group_anti_features,
        items = listOf(
            RepositoryShortcode("phisherrepo", "Phisher Repo", antiFeatures = true),
            RepositoryShortcode("cncv", "CNC Verse", antiFeatures = true),
            RepositoryShortcode("saim", "Saimuel Repo (Portuguese)", antiFeatures = true),
            RepositoryShortcode("viet", "CloudStream Vietnamese", antiFeatures = true),
            RepositoryShortcode("CSGAMES", "CloudStream Games", antiFeatures = true),
        )
    ),
)

private val PillShape = RoundedCornerShape(999.dp)

/** Small pill for the Extensions app bar, opens [ShortcodesDialog] */
@Composable
fun ShortcodesPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = PillShape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = modifier
            .focusOutline(shape = PillShape)
            .defaultMinSize(minHeight = 32.dp),
    ) {
        Text(
            text = stringResource(R.string.extensions_shortcodes),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

/** List of known repository shortcodes, each with a copy button */
@Composable
fun ShortcodesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.background,
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = {
            BlackButton(text = stringResource(R.string.dismiss), onClick = onDismiss)
        },
        title = {
            Text(text = stringResource(R.string.extensions_shortcodes))
        },
        text = {
            Column {
                val note = stringResource(R.string.extensions_shortcodes_note)
                val source = stringResource(R.string.extensions_shortcodes_source)
                val linkColor = MaterialTheme.colorScheme.primary
                Text(
                    text = buildAnnotatedString {
                        append(note)
                        append(" ")
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "source",
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline
                                    )
                                ),
                                linkInteractionListener = {
                                    openBrowser(SHORTCODES_SOURCE_URL)
                                }
                            )
                        ) {
                            append(source)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .secondaryItemAlpha()
                        .padding(bottom = MaterialTheme.padding.small),
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    for (group in repositoryShortcodeGroups) {
                        Text(
                            text = stringResource(group.title).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .secondaryItemAlpha()
                                .padding(
                                    top = MaterialTheme.padding.small,
                                    bottom = MaterialTheme.padding.extraSmall
                                ),
                        )
                        for (shortcode in group.items) {
                            ShortcodeRow(shortcode = shortcode)
                        }
                    }
                }
            }
        })
}

@Composable
private fun ShortcodeRow(shortcode: RepositoryShortcode) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val copyLabel = stringResource(R.string.extensions_shortcodes_copy_label)

    /** Flips the button to "Copied" for a moment as feedback */
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1200.milliseconds)
            copied = false
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = MaterialTheme.padding.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (shortcode.antiFeatures) {
                    "${shortcode.code} \uD83D\uDED1"
                } else {
                    shortcode.code
                },
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
            )
            Text(
                text = shortcode.name,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.secondaryItemAlpha(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(
            onClick = {
                scope.launch {
                    clipboard.setPlainText(label = copyLabel, text = shortcode.code)
                    copied = true
                }
            },
            colors = ButtonDefaults.textButtonColors(
                containerColor = if (copied) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                contentColor = if (copied) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onBackground
                },
            ),
            shape = PillShape,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier
                .focusOutline(shape = PillShape)
                .defaultMinSize(minWidth = 68.dp, minHeight = 32.dp),
        ) {
            Text(
                text = if (copied) {
                    stringResource(R.string.extensions_shortcodes_copied)
                } else {
                    stringResource(R.string.sort_copy)
                },
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}
