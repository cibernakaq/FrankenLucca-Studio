// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.preset

/**
 * Rich 20-category preset taxonomy aligned 1:1 with FrankenLucca firmware `CAT2_*` IDs (`0..20`).
 * Preserves Surge XT Factory & 3rd-Party distinctions (e.g. `BRASS`, `CHORD`, `POLY`, `SEQ`, `WIND`,
 * `STRING`, `ORGAN`, `MPE`, `PERC`, `SPLIT`, `VOCAL`) without collapsing them into `PAD`.
 */
enum class Cat2(val id: Int, val label: String) {
    NONE(0, "-"),
    BASS(1, "BASS"),
    LEAD(2, "LEAD"),
    PAD(3, "PAD"),
    PLUCK(4, "PLUCK"),
    KEYS(5, "KEYS"),
    DRUM(6, "DRUM"),
    FX(7, "FX"),
    OTHER(8, "OTHER"),
    INIT(9, "INIT"),
    BRASS(10, "BRASS"),
    CHORD(11, "CHORD"),
    POLY(12, "POLY"),
    SEQ(13, "SEQ"),
    MPE(14, "MPE"),
    PERC(15, "PERC"),
    SPLIT(16, "SPLIT"),
    VOCAL(17, "VOCAL"),
    WIND(18, "WIND"),
    STRING(19, "STRING"),
    ORGAN(20, "ORGAN");

    /** Maps this rich `CAT2_*` category down to the 10-slot legacy firmware `CAT_*` index (`0..9`). */
    fun toLegacyCat(): Int = when (this) {
        NONE -> 0
        BASS -> 1
        LEAD -> 2
        PAD -> 3
        PLUCK -> 4
        KEYS -> 5
        DRUM -> 6
        FX -> 7
        OTHER -> 8
        INIT -> 9
        BRASS -> 3
        CHORD -> 3
        POLY -> 3
        SEQ -> 2
        MPE -> 8
        PERC -> 6
        SPLIT -> 8
        VOCAL -> 3
        WIND -> 2
        STRING -> 3
        ORGAN -> 5
    }

    companion object {
        private val byId: Map<Int, Cat2> = entries.associateBy { it.id }

        fun fromId(id: Int): Cat2 = byId[id] ?: NONE

        /**
         * Maps a Surge XT `<meta category="..."/>` string and optional directory [folderHint]
         * to the most specific [Cat2] category without collapsing Brass/Chord/Poly/Seq/Wind/String/
         * Organ/MPE/Split/Vocoder into [PAD].
         */
        fun fromSurgeCategory(category: String, folderHint: String = ""): Cat2 {
            val fromMeta = classifyText(category)
            if (fromMeta != NONE && fromMeta != OTHER) return fromMeta
            val fromFolder = classifyText(folderHint)
            if (fromFolder != NONE && fromFolder != OTHER) return fromFolder
            return if (fromMeta == OTHER || fromFolder == OTHER) OTHER else NONE
        }

        private fun classifyText(raw: String): Cat2 {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return NONE

            val segments = trimmed.split('/', '\\', '|', '>')
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            // Check segments from leaf to root so "3rd Party/Author/Brass" resolves to BRASS.
            for (seg in segments.asReversed()) {
                val exact = matchSegmentExact(seg.lowercase())
                if (exact != null) return exact
            }
            for (seg in segments.asReversed()) {
                val kw = matchKeywords(seg.lowercase())
                if (kw != null) return kw
            }
            return matchKeywords(trimmed.lowercase()) ?: NONE
        }

        private fun matchSegmentExact(s: String): Cat2? {
            val clean = s.replace('_', ' ').replace('-', ' ').replace(Regex("\\s+"), " ").trim()
            return when (clean) {
                "init", "inits", "template", "templates" -> INIT
                "bass", "basses", "sub", "subs", "sub bass", "808" -> BASS
                "lead", "leads" -> LEAD
                "pad", "pads", "atmosphere", "atmospheres", "ambient", "soundscape", "soundscapes", "drone", "drones" -> PAD
                "pluck", "plucks", "plucked", "guitar", "guitars", "harp", "harps" -> PLUCK
                "key", "keys", "keyboard", "keyboards", "piano", "pianos", "ep", "e piano", "electric piano", "clav", "mallet", "mallets", "bell", "bells" -> KEYS
                "drum", "drums", "drumkit", "drumkits", "kit", "kits", "kick", "kicks", "snare", "snares", "hat", "hats" -> DRUM
                "fx", "sfx", "effect", "effects", "sound fx", "noise", "riser", "risers", "transition", "transitions" -> FX
                "brass", "brasses", "synth brass", "horn", "horns", "trumpet", "trumpets" -> BRASS
                "chord", "chords", "stab", "stabs", "chord stab" -> CHORD
                "poly", "polys", "polysynth", "polysynths", "poly synth", "poly synths", "synth", "synths" -> POLY
                "seq", "seqs", "sequence", "sequences", "sequencer", "arp", "arps", "arpeggio", "arpeggios", "rhythmic", "rhythm", "groove", "grooves" -> SEQ
                "mpe", "expressive" -> MPE
                "perc", "percussion", "percussions", "percussive" -> PERC
                "split", "splits", "layer", "layers", "dual" -> SPLIT
                "vocal", "vocals", "voice", "voices", "vocoder", "vocoders", "choir", "choirs", "vox", "formant" -> VOCAL
                "wind", "winds", "woodwind", "woodwinds", "flute", "flutes", "reed", "reeds", "sax", "saxophone" -> WIND
                "string", "strings", "bowed", "orchestral strings", "ensemble strings" -> STRING
                "organ", "organs", "pipe organ", "b3", "drawbar" -> ORGAN
                "other", "misc", "miscellaneous" -> OTHER
                else -> null
            }
        }

        private fun matchKeywords(s: String): Cat2? {
            val tokens = s.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return null
            val joined = tokens.joinToString(" ")

            // Skip generic container folder names without category meaning.
            if (joined == "3rd party" || joined == "third party" || joined == "factory" || joined == "user") {
                return null
            }

            return when {
                hasAny(tokens, "init", "template", "templates") -> INIT
                hasAny(tokens, "mpe") -> MPE
                hasAny(tokens, "vocoder", "vocoders", "vocal", "vocals", "voice", "voices", "choir", "choirs", "vox") -> VOCAL
                hasAny(tokens, "brass", "brasses", "horn", "horns", "trumpet", "trombone") -> BRASS
                hasAny(tokens, "chord", "chords", "stab", "stabs") -> CHORD
                hasAny(tokens, "polysynth", "polysynths", "poly", "polys") -> POLY
                hasAny(tokens, "sequence", "sequences", "seq", "seqs", "arp", "arps", "arpeggio", "arpeggios", "rhythmic", "stepseq") -> SEQ
                hasAny(tokens, "wind", "winds", "woodwind", "woodwinds", "flute", "flutes", "clarinet", "oboe", "sax", "saxophone") -> WIND
                hasAny(tokens, "string", "strings", "violin", "cello", "viola", "bowed") -> STRING
                hasAny(tokens, "organ", "organs", "hammond", "b3", "drawbar") -> ORGAN
                hasAny(tokens, "split", "splits") -> SPLIT
                hasAny(tokens, "percussion", "percussions", "perc", "percussive", "conga", "bongo", "tabla") -> PERC
                hasAny(tokens, "drum", "drums", "drumkit", "kick", "snare", "hihat", "cymbal") -> DRUM
                hasAny(tokens, "pluck", "plucks", "plucked", "guitar", "harp", "kalimba", "koto", "sitar") -> PLUCK
                hasAny(tokens, "bass", "basses", "subbass", "808", "reese", "acid") -> BASS
                hasAny(tokens, "lead", "leads") -> LEAD
                hasAny(tokens, "keys", "key", "keyboard", "keyboards", "piano", "pianos", "epiano", "rhodes", "wurlitzer", "clav", "bell", "bells", "mallet", "marimba", "vibraphone") -> KEYS
                hasAny(tokens, "fx", "sfx", "effect", "effects", "riser", "sweep", "swoosh", "noise") -> FX
                hasAny(tokens, "pad", "pads", "atmosphere", "ambient", "drone", "drones", "soundscape", "texture", "wash") -> PAD
                hasAny(tokens, "synth", "synths") -> POLY
                hasAny(tokens, "other", "misc", "miscellaneous") -> OTHER
                else -> null
            }
        }

        private fun hasAny(tokens: List<String>, vararg candidates: String): Boolean {
            for (t in tokens) {
                for (c in candidates) {
                    if (t == c) return true
                }
            }
            return false
        }
    }
}
