// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ethical post-v1.0 community support & 15-day discreet reminder policy.
// Strictly inactive on <= 1.0.0; 100% of DSP, firmware, MIDI, and Sound Lab remain unlocked at all times,
// with zero nag modals during playing or MIDI performance.
package com.quixotic7.remotefm1.ui

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.BuildConfig
import com.quixotic7.remotefm1.ui.sheet.Glyph
import com.quixotic7.remotefm1.ui.sheet.SheetButton
import com.quixotic7.remotefm1.ui.sheet.SheetList
import com.quixotic7.remotefm1.ui.sheet.SheetNote
import com.quixotic7.remotefm1.ui.sheet.SheetSectionTitle
import com.quixotic7.remotefm1.ui.sheet.divider
import com.quixotic7.remotefm1.ui.sheet.ui
import com.quixotic7.remotefm1.ui.theme.Palette

/** Verified funding channel metadata gated by readiness flags so dead links never surface in the UI. */
data class FundingChannel(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val tag: String,
    val active: Boolean,
)

/** Transparent open-source sustainability mode displayed in the Support & Community sheet. */
data class FundingMode(
    val number: Int,
    val title: String,
    val summary: String,
    val statusLabel: String,
    val url: String? = null,
    val tag: String? = null,
)

/**
 * Policy constants, channel readiness gating, and 4-mode sustainability definitions
 * for the ethical post-v1.0 community support notice.
 * Inactive whenever [BuildConfig.VERSION_NAME] (or passed `versionName`) is `<= 1.0.0`.
 */
object SupportNoticePolicy {
    const val FIFTEEN_DAYS_MS: Long = 15L * 24L * 60L * 60L * 1000L

    // Channel readiness flags: only verified active channels appear as clickable buttons.
    const val GITHUB_SPONSORS_ACTIVE = true
    const val KOFI_ACTIVE = false
    const val POLAR_ACTIVE = false

    const val URL_GITHUB_SPONSORS = "https://github.com/sponsors/cibernakaq"
    const val URL_KOFI = "https://ko-fi.com/cibernakaq"
    const val URL_POLAR = "https://polar.sh/cibernakaq"
    const val URL_BOUNTIES_DISCUSSIONS = "https://github.com/cibernakaq/Felucca-Unleashed/discussions"
    const val URL_EXPANSION_PACKS = "https://github.com/cibernakaq/Felucca-Unleashed/releases"

    const val CORE_LICENSE_NOTE =
        "100% open-source GPL-3.0-only core. Every synth engine, MIDI profile, Sound Lab tool, and Native MC backend stays completely unlocked with zero nag modals."

    val allFundingChannels: List<FundingChannel> = listOf(
        FundingChannel(
            id = "github_sponsors",
            title = "GitHub Sponsors",
            subtitle = "Direct patronage (@cibernakaq)",
            url = URL_GITHUB_SPONSORS,
            tag = "support-link-github",
            active = GITHUB_SPONSORS_ACTIVE,
        ),
        FundingChannel(
            id = "kofi",
            title = "Ko-fi",
            subtitle = "Tip jar",
            url = URL_KOFI,
            tag = "support-link-kofi",
            active = KOFI_ACTIVE,
        ),
        FundingChannel(
            id = "polar",
            title = "Polar.sh Feature Goals",
            subtitle = "Community bounties",
            url = URL_POLAR,
            tag = "support-link-polar",
            active = POLAR_ACTIVE,
        ),
        FundingChannel(
            id = "bounties",
            title = "Community Feature Bounties",
            subtitle = "Roadmap goals in Discussions",
            url = URL_BOUNTIES_DISCUSSIONS,
            tag = "support-link-bounties",
            active = true,
        ),
        FundingChannel(
            id = "expansion_packs",
            title = "Optional Studio Sound Packs",
            subtitle = "Curated banks & packs",
            url = URL_EXPANSION_PACKS,
            tag = "support-link-packs",
            active = true,
        ),
    )

    /** Only verified, live funding channels; prevents 404/403 dead links in Settings. */
    val activeFundingChannels: List<FundingChannel>
        get() = allFundingChannels.filter { it.active }

    /** Explicit 4-mode open-source sustainability architecture. */
    val fundingModes: List<FundingMode> = listOf(
        FundingMode(
            number = 1,
            title = "1. Direct Patronage (GitHub Sponsors)",
            summary = "Monthly or one-time backing for core C/C++ DSP, firmware & Android Studio.",
            statusLabel = if (GITHUB_SPONSORS_ACTIVE) "Live now" else "Pending",
            url = if (GITHUB_SPONSORS_ACTIVE) URL_GITHUB_SPONSORS else null,
            tag = "funding-mode-1",
        ),
        FundingMode(
            number = 2,
            title = "2. Community Feature Bounties",
            summary = "Public roadmap priorities and feature goals discussed with contributors.",
            statusLabel = "GitHub Discussions",
            url = URL_BOUNTIES_DISCUSSIONS,
            tag = "funding-mode-2",
        ),
        FundingMode(
            number = 3,
            title = "3. Optional Studio Sound Packs",
            summary = "Modest-cost artist presets & banks while keeping 100% of code GPL-3.0-only.",
            statusLabel = "Releases",
            url = URL_EXPANSION_PACKS,
            tag = "funding-mode-3",
        ),
        FundingMode(
            number = 4,
            title = "4. Corporate / Hardware Sponsorship",
            summary = "Bronze, Silver & Gold tiers for audio hardware and open-source studio partners.",
            statusLabel = if (GITHUB_SPONSORS_ACTIVE) "GitHub Sponsors" else "Contact",
            url = if (GITHUB_SPONSORS_ACTIVE) URL_GITHUB_SPONSORS else null,
            tag = "funding-mode-4",
        ),
    )

    /**
     * Returns `true` only when [versionName] is strictly greater than `"1.0.0"` (e.g. `"1.0.1"`, `"1.1.0"`, `"2.0.0"`).
     * Rejects `"1.0.0"`, pre-1.0 versions, `"1.0.0-*"`, and invalid strings safely as `false`.
     */
    fun isPostV1(versionName: String?): Boolean {
        val cleaned = versionName?.trim()?.removePrefix("v")?.removePrefix("V") ?: return false
        if (cleaned.isEmpty()) return false
        val base = cleaned.substringBefore('-').substringBefore('+')
        val parts = base.split('.')
        if (parts.size !in 2..3) return false
        val nums = parts.map { p ->
            if (p.isEmpty() || !p.all(Char::isDigit)) return false
            p.toIntOrNull() ?: return false
        }
        val major = nums[0]
        val minor = nums[1]
        val patch = nums.getOrElse(2) { 0 }
        return major > 1 || (major == 1 && (minor > 0 || patch > 0))
    }
}

/**
 * Pure, unit-testable reminder state for the 15-day discreet sheet support notice.
 * Never triggers on Day 0 (starts the 15-day clock from [firstSeenEpochMs] or [lastShownEpochMs]).
 */
data class SupportReminderState(
    val firstSeenEpochMs: Long = 0L,
    val lastShownEpochMs: Long = 0L,
    val permanentlyDismissed: Boolean = false,
    val supportedClicked: Boolean = false,
) {
    fun shouldShowBanner(
        nowEpochMs: Long,
        versionName: String = BuildConfig.VERSION_NAME,
    ): Boolean {
        if (!SupportNoticePolicy.isPostV1(versionName)) return false
        if (permanentlyDismissed || supportedClicked) return false
        if (firstSeenEpochMs <= 0L || nowEpochMs <= 0L) return false
        val anchorEpochMs = maxOf(firstSeenEpochMs, lastShownEpochMs)
        return (nowEpochMs - anchorEpochMs) >= SupportNoticePolicy.FIFTEEN_DAYS_MS
    }

    fun ensureFirstSeen(nowEpochMs: Long): SupportReminderState =
        if (firstSeenEpochMs > 0L || nowEpochMs <= 0L) this else copy(firstSeenEpochMs = nowEpochMs)

    fun remindIn15Days(nowEpochMs: Long): SupportReminderState =
        ensureFirstSeen(nowEpochMs).copy(lastShownEpochMs = nowEpochMs)

    fun dismissPermanently(nowEpochMs: Long): SupportReminderState =
        ensureFirstSeen(nowEpochMs).copy(permanentlyDismissed = true)

    fun markSupported(nowEpochMs: Long): SupportReminderState =
        ensureFirstSeen(nowEpochMs).copy(supportedClicked = true)
}

/** SharedPreferences-backed state holder for [SupportReminderState] under `"rfm1"`. */
object SupportPrefsStore {
    const val KEY_FIRST_SEEN = "rfm1.support.firstSeenEpochMs"
    const val KEY_LAST_SHOWN = "rfm1.support.lastShownEpochMs"
    const val KEY_DISMISSED = "rfm1.support.permanentlyDismissed"
    const val KEY_SUPPORTED = "rfm1.support.supportedClicked"

    var state by mutableStateOf(SupportReminderState())
        private set
    private var loaded = false

    fun read(prefs: SharedPreferences?): SupportReminderState {
        if (prefs == null) return SupportReminderState()
        val firstSeen = runCatching { prefs.getLong(KEY_FIRST_SEEN, 0L) }.getOrDefault(0L)
        val lastShown = runCatching { prefs.getLong(KEY_LAST_SHOWN, 0L) }.getOrDefault(0L)
        val dismissed = runCatching { prefs.getBoolean(KEY_DISMISSED, false) }.getOrDefault(false)
        val supported = runCatching { prefs.getBoolean(KEY_SUPPORTED, false) }.getOrDefault(false)
        return SupportReminderState(
            firstSeenEpochMs = firstSeen,
            lastShownEpochMs = lastShown,
            permanentlyDismissed = dismissed,
            supportedClicked = supported,
        )
    }

    fun write(prefs: SharedPreferences?, next: SupportReminderState) {
        prefs?.edit()
            ?.putLong(KEY_FIRST_SEEN, next.firstSeenEpochMs)
            ?.putLong(KEY_LAST_SHOWN, next.lastShownEpochMs)
            ?.putBoolean(KEY_DISMISSED, next.permanentlyDismissed)
            ?.putBoolean(KEY_SUPPORTED, next.supportedClicked)
            ?.apply()
    }

    fun ensureLoaded(prefs: SharedPreferences?, nowEpochMs: Long = System.currentTimeMillis()): SupportReminderState {
        if (prefs == null) return state
        if (!loaded) {
            val raw = read(prefs)
            val initialized = raw.ensureFirstSeen(nowEpochMs)
            if (initialized != raw) write(prefs, initialized)
            state = initialized
            loaded = true
        }
        return state
    }

    fun remindIn15Days(prefs: SharedPreferences?, nowEpochMs: Long = System.currentTimeMillis()) {
        val next = ensureLoaded(prefs, nowEpochMs).remindIn15Days(nowEpochMs)
        state = next
        write(prefs, next)
    }

    fun dismissPermanently(prefs: SharedPreferences?, nowEpochMs: Long = System.currentTimeMillis()) {
        val next = ensureLoaded(prefs, nowEpochMs).dismissPermanently(nowEpochMs)
        state = next
        write(prefs, next)
    }

    fun markSupported(prefs: SharedPreferences?, nowEpochMs: Long = System.currentTimeMillis()) {
        val next = ensureLoaded(prefs, nowEpochMs).markSupported(nowEpochMs)
        state = next
        write(prefs, next)
    }

    internal fun resetForTest() {
        state = SupportReminderState()
        loaded = false
    }
}

/** Discreet post-v1.0 support card rendered only inside the pull-down sheet (never over the playing faceplate). */
@Composable
fun SupportReminderCard(
    state: SupportReminderState,
    versionName: String = BuildConfig.VERSION_NAME,
    nowEpochMs: Long = System.currentTimeMillis(),
    onSupport: () -> Unit,
    onRemindLater: () -> Unit,
    onDismissForever: () -> Unit,
) {
    if (!state.shouldShowBanner(nowEpochMs, versionName)) return
    Column(
        Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Palette.sheetSurface)
            .border(1.dp, Palette.sheetBorder, RoundedCornerShape(20.dp))
            .padding(14.dp)
            .testTag("support-reminder-card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Support FrankenLucca", style = ui(15, 700))
        Text(
            "FrankenLucca Studio is 100% free and open source (GPL-3.0-only) with all engines, MIDI, and Sound Lab unlocked. If it helps your music, consider backing ongoing DSP work.",
            style = ui(12, 400, Palette.sheetMuted),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SheetButton("Support / Donate", accent = true, tag = "support-btn-donate", action = onSupport)
            SheetButton("Remind in 15 days", tag = "support-btn-remind", action = onRemindLater)
        }
        Text(
            "Don't show again",
            Modifier
                .clickable(onClick = onDismissForever)
                .padding(vertical = 4.dp)
                .testTag("support-btn-dismiss"),
            style = ui(12, 600, Palette.sheetMuted2),
        )
    }
}

/** Discreet banner wrapper for the Controls sheet main page. */
@Composable
fun MainSheetSupportBanner(
    prefs: SharedPreferences?,
    versionName: String = BuildConfig.VERSION_NAME,
    nowEpochMs: Long = System.currentTimeMillis(),
    onOpenSupportUrl: (() -> Unit)? = null,
) {
    val uri = LocalUriHandler.current
    val st = SupportPrefsStore.state
    SupportReminderCard(
        state = st,
        versionName = versionName,
        nowEpochMs = nowEpochMs,
        onSupport = {
            SupportPrefsStore.markSupported(prefs, nowEpochMs)
            if (onOpenSupportUrl != null) {
                onOpenSupportUrl()
            } else {
                runCatching { uri.openUri(SupportNoticePolicy.URL_GITHUB_SPONSORS) }
            }
        },
        onRemindLater = { SupportPrefsStore.remindIn15Days(prefs, nowEpochMs) },
        onDismissForever = { SupportPrefsStore.dismissPermanently(prefs, nowEpochMs) },
    )
}

/** Settings > Support & Community section with transparent open-source links and optional post-v1.0 reminder. */
@Composable
fun SupportAndCommunitySection(
    prefs: SharedPreferences?,
    versionName: String = BuildConfig.VERSION_NAME,
    nowEpochMs: Long = System.currentTimeMillis(),
) {
    val uri = LocalUriHandler.current
    val st = SupportPrefsStore.state
    SheetSectionTitle("Support & Community")
    if (st.shouldShowBanner(nowEpochMs, versionName)) {
        SupportReminderCard(
            state = st,
            versionName = versionName,
            nowEpochMs = nowEpochMs,
            onSupport = {
                SupportPrefsStore.markSupported(prefs, nowEpochMs)
                runCatching { uri.openUri(SupportNoticePolicy.URL_GITHUB_SPONSORS) }
            },
            onRemindLater = { SupportPrefsStore.remindIn15Days(prefs, nowEpochMs) },
            onDismissForever = { SupportPrefsStore.dismissPermanently(prefs, nowEpochMs) },
        )
        Box(Modifier.height(10.dp))
    }
    val channels = SupportNoticePolicy.activeFundingChannels
    SheetList {
        channels.forEachIndexed { idx, channel ->
            SupportLinkRow(
                title = channel.title,
                value = channel.subtitle,
                divider = idx < channels.lastIndex,
                tag = channel.tag,
                onClick = { runCatching { uri.openUri(channel.url) } },
            )
        }
    }
    Box(Modifier.height(10.dp))
    SheetList {
        SupportNoticePolicy.fundingModes.forEachIndexed { idx, mode ->
            FundingModeRow(
                mode = mode,
                divider = idx < SupportNoticePolicy.fundingModes.lastIndex,
                onClick = mode.url?.let { url -> { runCatching { uri.openUri(url) } } },
            )
        }
    }
    SheetNote(SupportNoticePolicy.CORE_LICENSE_NOTE)
}

@Composable
private fun FundingModeRow(
    mode: FundingMode,
    divider: Boolean,
    onClick: (() -> Unit)?,
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .divider(divider)
        .let { base -> if (onClick != null) base.clickable(onClick = onClick) else base }
        .let { base -> if (mode.tag != null) base.testTag(mode.tag) else base }
        .padding(horizontal = 16.dp, vertical = 10.dp)
    Column(rowModifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(mode.title, Modifier.weight(1f), style = ui(14, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(mode.statusLabel, style = ui(12, 500, Palette.sheetMuted2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(mode.summary, style = ui(12, 400, Palette.sheetMuted))
    }
}

@Composable
private fun SupportLinkRow(
    title: String,
    value: String,
    divider: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .divider(divider)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, Modifier.weight(1f), style = ui(15, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = ui(13, 500, Palette.sheetMuted2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Glyph("up-right", Palette.sheetMuted2, 13)
    }
}
