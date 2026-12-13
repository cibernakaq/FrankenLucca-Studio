// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINES
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINE_FAMILIES
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.frankenLuccaEngineById
import com.quixotic7.remotefm1.ui.theme.MemPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SupportCommunityTest {

    private val dayMs = 24L * 60L * 60L * 1000L
    private val t0 = 1_780_000_000_000L

    @Before
    @After
    fun resetStore() {
        SupportPrefsStore.resetForTest()
    }

    @Test
    fun versionGateOnlyEnablesStrictlyPostV1() {
        // v1.0.0 and older must ALWAYS be disabled
        for (v in listOf("1.0.0", "v1.0.0", "1.0", "0.9.9", "0.90", "1.0.0-rc1", "", "invalid", null)) {
            assertFalse("Expected '$v' to be disabled", SupportNoticePolicy.isPostV1(v))
        }
        // Strictly > 1.0.0 enabled
        for (v in listOf("1.0.1", "1.1.0", "v1.1.0", "1.2.3", "1.10.0", "2.0.0")) {
            assertTrue("Expected '$v' to be enabled", SupportNoticePolicy.isPostV1(v))
        }
    }

    @Test
    fun reminderRespectsV100DisableDay0Grace15DayCooldownAndOptOut() {
        val fifteenDays = SupportNoticePolicy.FIFTEEN_DAYS_MS
        assertEquals(15L * dayMs, fifteenDays)

        // Day 0 uninitialized or freshly seen: never ambushes user
        val uninitialized = SupportReminderState()
        assertFalse(uninitialized.shouldShowBanner(t0, "1.1.0"))

        val day0 = uninitialized.ensureFirstSeen(t0)
        assertFalse(day0.shouldShowBanner(t0, "1.1.0"))
        assertFalse(day0.shouldShowBanner(t0 + 14L * dayMs + (dayMs - 1L), "1.1.0"))

        // At 15 days: disabled on 1.0.0, enabled on > 1.0.0
        val t15 = t0 + 15L * dayMs
        assertFalse(day0.shouldShowBanner(t15, "1.0.0"))
        assertFalse(day0.shouldShowBanner(t0 + 120L * dayMs, "1.0.0"))
        assertTrue(day0.shouldShowBanner(t15, "1.1.0"))
        assertTrue(day0.shouldShowBanner(t15, "1.0.1"))

        // "Remind in 15 days" starts a fresh 15-day cooldown
        val snoozed = day0.remindIn15Days(t15)
        assertFalse(snoozed.shouldShowBanner(t15, "1.1.0"))
        assertFalse(snoozed.shouldShowBanner(t15 + 14L * dayMs, "1.1.0"))
        assertTrue(snoozed.shouldShowBanner(t15 + 15L * dayMs, "1.1.0"))

        // "Don't show again" permanently opts out
        val dismissed = snoozed.dismissPermanently(t15 + 15L * dayMs)
        assertTrue(dismissed.permanentlyDismissed)
        assertFalse(dismissed.shouldShowBanner(t15 + 15L * dayMs, "1.1.0"))
        assertFalse(dismissed.shouldShowBanner(t15 + 365L * dayMs, "2.0.0"))

        // "Support / Donate" also stops future reminders
        val supported = day0.markSupported(t15)
        assertTrue(supported.supportedClicked)
        assertFalse(supported.shouldShowBanner(t15, "1.1.0"))
        assertFalse(supported.shouldShowBanner(t15 + 90L * dayMs, "1.1.0"))
    }

    @Test
    fun supportPrefsStorePersistsCooldownAndDismissalAcrossReloads() {
        val prefs = MemPrefs()

        // First load sets firstSeenEpochMs = t0, does not show on Day 0
        val initial = SupportPrefsStore.ensureLoaded(prefs, t0)
        assertEquals(t0, initial.firstSeenEpochMs)
        assertFalse(initial.shouldShowBanner(t0, "1.1.0"))

        // Reload after 15 days shows banner on 1.1.0 (still false on 1.0.0)
        SupportPrefsStore.resetForTest()
        val reloaded15 = SupportPrefsStore.ensureLoaded(prefs, t0 + 15L * dayMs)
        assertFalse(reloaded15.shouldShowBanner(t0 + 15L * dayMs, "1.0.0"))
        assertTrue(reloaded15.shouldShowBanner(t0 + 15L * dayMs, "1.1.0"))

        // Snooze 15 days persists
        SupportPrefsStore.remindIn15Days(prefs, t0 + 15L * dayMs)
        SupportPrefsStore.resetForTest()
        val afterSnooze = SupportPrefsStore.ensureLoaded(prefs, t0 + 20L * dayMs)
        assertFalse(afterSnooze.shouldShowBanner(t0 + 20L * dayMs, "1.1.0"))
        assertTrue(afterSnooze.shouldShowBanner(t0 + 30L * dayMs, "1.1.0"))

        // Permanent dismissal persists
        SupportPrefsStore.dismissPermanently(prefs, t0 + 30L * dayMs)
        SupportPrefsStore.resetForTest()
        val afterDismiss = SupportPrefsStore.ensureLoaded(prefs, t0 + 100L * dayMs)
        assertTrue(afterDismiss.permanentlyDismissed)
        assertFalse(afterDismiss.shouldShowBanner(t0 + 100L * dayMs, "1.1.0"))
    }

    @Test
    fun activeFundingChannelsGatesDisabledPlatformsAndExposesGithubSponsors() {
        assertTrue(SupportNoticePolicy.GITHUB_SPONSORS_ACTIVE)
        assertFalse(SupportNoticePolicy.KOFI_ACTIVE)
        assertFalse(SupportNoticePolicy.POLAR_ACTIVE)

        val active = SupportNoticePolicy.activeFundingChannels
        val activeIds = active.map { it.id }.toSet()
        val activeUrls = active.map { it.url }.toSet()

        assertTrue("GitHub Sponsors must be active", "github_sponsors" in activeIds)
        assertTrue(SupportNoticePolicy.URL_GITHUB_SPONSORS in activeUrls)
        assertFalse("Ko-fi must be gated off while KOFI_ACTIVE=false", "kofi" in activeIds)
        assertFalse("Polar must be gated off while POLAR_ACTIVE=false", "polar" in activeIds)
        assertFalse(SupportNoticePolicy.URL_KOFI in activeUrls)
        assertFalse(SupportNoticePolicy.URL_POLAR in activeUrls)
        assertTrue(active.all { it.active && it.url.startsWith("https://") })
    }

    @Test
    fun fundingModesDefinesAllFourOpenSourceSustainabilityModes() {
        val modes = SupportNoticePolicy.fundingModes
        assertEquals(4, modes.size)
        assertEquals(listOf(1, 2, 3, 4), modes.map { it.number })
        assertEquals(
            listOf(
                "1. Direct Patronage (GitHub Sponsors)",
                "2. Community Feature Bounties",
                "3. Optional Studio Sound Packs",
                "4. Corporate / Hardware Sponsorship",
            ),
            modes.map { it.title },
        )
        assertTrue(SupportNoticePolicy.CORE_LICENSE_NOTE.contains("GPL-3.0-only"))
    }

    @Test
    fun engineTableHas69ConsolidatedEnginesAcross8Families() {
        assertEquals(69, FRANKENLUCCA_ENGINES.size)
        assertEquals(8, FRANKENLUCCA_ENGINE_FAMILIES.size)

        val tzfmLpg = frankenLuccaEngineById(71)
        assertEquals("TZFM-LPG", tzfmLpg?.name)
        assertEquals("FM, Phase & Chaos", tzfmLpg?.family)

        val windBow = frankenLuccaEngineById(72)
        assertEquals("WIND-BOW", windBow?.name)
        assertEquals("Physical Modeling, Winds & Keys", windBow?.family)

        val textura = frankenLuccaEngineById(73)
        assertEquals("TEXTURA", textura?.name)
        assertEquals("Bio-Acoustic, Organic & Percussion", textura?.family)

        val noisePro = frankenLuccaEngineById(64)
        assertEquals("NOISE PRO", noisePro?.name)
        assertEquals("Bio-Acoustic, Organic & Percussion", noisePro?.family)

        val userDsp = frankenLuccaEngineById(63)
        assertEquals("USER DSP", userDsp?.name)
        assertEquals("Modular, AI & User WASM", userDsp?.family)

        val pulsar = frankenLuccaEngineById(65)
        assertEquals("PULSAR", pulsar?.name)
        assertEquals("Physical Modeling, Winds & Keys", pulsar?.family)

        val scanned = frankenLuccaEngineById(66)
        assertEquals("SCANNED", scanned?.name)
        assertEquals("Physical Modeling, Winds & Keys", scanned?.family)

        val neural = frankenLuccaEngineById(67)
        assertEquals("NEURAL", neural?.name)
        assertEquals("Modular, AI & User WASM", neural?.family)

        val raveAi = frankenLuccaEngineById(84)
        assertEquals("RAVE-AI", raveAi?.name)
        assertEquals("Modular, AI & User WASM", raveAi?.family)

        val wavelet = frankenLuccaEngineById(83)
        assertEquals("WAVELET", wavelet?.name)
        assertEquals("Spectral & Experimental", wavelet?.family)
    }

    @Test
    fun controlsSetSwitchHasWideNonWrappingWidthAcrossAllModes() {
        for (landscape in listOf(false, true)) {
            for (expanded in listOf(false, true)) {
                for (aspect43 in listOf(false, true)) {
                    val c = FaceplateLayout.controls(landscape = landscape, expanded = expanded, aspect43 = aspect43)
                    assertTrue(
                        "setSwitch width ${c.setSwitch.w} too narrow for MAIN | KN 1-4 | MACROS",
                        c.setSwitch.w >= 240f,
                    )
                    assertTrue(c.setSwitch.minX >= 0f && c.setSwitch.maxX <= c.ref.w)
                    assertTrue(c.setSwitch.minY >= c.knobRow.maxY)
                    assertTrue(c.setSwitch.maxY <= c.deckSwitch.minY)
                }
            }
        }
    }
}
