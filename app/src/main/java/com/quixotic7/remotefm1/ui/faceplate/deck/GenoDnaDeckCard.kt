// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// v5.30 GENO-DNA Floating Drawer: Interactive radial genetic preset evolution
// (Seed + 8 Branches B0..B7, GEN-LOCK OSC/FLT/ENV/FX, BLX-alpha breed, UNDO/COMMIT,
// continuous radial morph drag, PAR A/B state, and end-to-end SAF MATCH WAV optimizer).
// Thin-host compliant: ZERO GA or DSP logic in Kotlin; delegates strictly to core via PanelFeed.
package com.quixotic7.remotefm1.ui.faceplate.deck

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.ai.HexagonAiCompanion
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.theme.RfmFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Parsed telemetry snapshot from `fl_geno_status` (12 ints). */
data class GenoStatusSnapshot(
    val initialized: Boolean,
    val generation: Int,
    val lockMask: Int,
    val activeBranch: Int,
    val undoCount: Int,
    val starsMask: Int,
    val hasParents: Boolean,
    val branchFitnessPct: FloatArray,
) {
    fun isStarred(branch: Int): Boolean = ((starsMask ushr (branch and 7)) and 1) != 0
    fun isLocked(bit: Int): Boolean = (lockMask and bit) != 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GenoStatusSnapshot) return false
        return initialized == other.initialized &&
            generation == other.generation &&
            lockMask == other.lockMask &&
            activeBranch == other.activeBranch &&
            undoCount == other.undoCount &&
            starsMask == other.starsMask &&
            hasParents == other.hasParents &&
            branchFitnessPct.contentEquals(other.branchFitnessPct)
    }

    override fun hashCode(): Int {
        var r = initialized.hashCode()
        r = 31 * r + generation
        r = 31 * r + lockMask
        r = 31 * r + activeBranch
        r = 31 * r + undoCount
        r = 31 * r + starsMask
        r = 31 * r + hasParents.hashCode()
        r = 31 * r + branchFitnessPct.contentHashCode()
        return r
    }

    companion object {
        const val CMD_SEED = 0
        const val CMD_SET_PARENT = 1
        const val CMD_BREED = 2
        const val CMD_AUDITION = 3
        const val CMD_STAR = 4
        const val CMD_LOCKS = 5
        const val CMD_UNDO = 6
        const val CMD_COMMIT = 7

        const val LOCK_OSC = 1 shl 0
        const val LOCK_FLT = 1 shl 1
        const val LOCK_ENV = 1 shl 2
        const val LOCK_FX = 1 shl 3

        fun parse(raw12: IntArray, rc: Int): GenoStatusSnapshot {
            val fits = FloatArray(8) { i ->
                val q = raw12.getOrElse(4 + i) { 0 }.coerceIn(0, 1000)
                q / 10f
            }
            val packed = raw12.getOrElse(3) { 0 }
            return GenoStatusSnapshot(
                initialized = rc > 0,
                generation = raw12.getOrElse(0) { 0 },
                lockMask = raw12.getOrElse(1) { 0 } and 0x0F,
                activeBranch = raw12.getOrElse(2) { 0 }.coerceIn(0, 7),
                undoCount = packed and 0xFF,
                starsMask = (packed ushr 8) and 0xFF,
                hasParents = ((packed ushr 16) and 1) != 0,
                branchFitnessPct = fits,
            )
        }
    }
}

/** Lightweight mono WAV decoder (16-bit, 24-bit PCM, and 32-bit float) capped at 8192 samples. */
internal fun decodeWavMonoFloat(bytes: ByteArray, maxSamples: Int = 8192): Pair<FloatArray, Int>? {
    if (bytes.size < 44) return null
    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" || String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") return null
    var pos = 12
    var fmt = 1
    var channels = 1
    var sr = 44100
    var bits = 16
    var dataOff = -1
    var dataLen = 0
    while (pos + 8 <= bytes.size) {
        val id = String(bytes, pos, 4, Charsets.US_ASCII)
        val sz = bb.getInt(pos + 4)
        if (sz < 0 || pos + 8 + sz > bytes.size) break
        if (id == "fmt " && sz >= 16) {
            fmt = bb.getShort(pos + 8).toInt() and 0xFFFF
            channels = (bb.getShort(pos + 10).toInt() and 0xFFFF).coerceAtLeast(1)
            sr = bb.getInt(pos + 12).coerceIn(8000, 192000)
            bits = bb.getShort(pos + 22).toInt() and 0xFFFF
        } else if (id == "data") {
            dataOff = pos + 8
            dataLen = sz
            break
        }
        pos += 8 + sz + (sz and 1)
    }
    if (dataOff < 0 || dataLen <= 0) return null
    val bps = (bits / 8).coerceAtLeast(2)
    val frameBytes = bps * channels
    val nFrames = (dataLen / frameBytes).coerceAtMost(maxSamples)
    if (nFrames < 128) return null
    val out = FloatArray(nFrames)
    for (i in 0 until nFrames) {
        val base = dataOff + i * frameBytes
        var sum = 0f
        for (ch in 0 until channels) {
            val o = base + ch * bps
            sum += when {
                fmt == 3 && bits == 32 && o + 4 <= bytes.size -> bb.getFloat(o)
                bits == 24 && o + 3 <= bytes.size -> {
                    val v = (bytes[o].toInt() and 0xFF) or
                        ((bytes[o + 1].toInt() and 0xFF) shl 8) or
                        (bytes[o + 2].toInt() shl 16)
                    v / 8388608f
                }
                bits == 16 && o + 2 <= bytes.size -> bb.getShort(o).toFloat() / 32768f
                else -> 0f
            }
        }
        out[i] = (sum / channels).coerceIn(-1f, 1f)
    }
    return out to sr
}

private fun readWavFromUri(context: Context, uri: Uri): Pair<FloatArray, Int>? = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    decodeWavMonoFloat(bytes)
}.getOrNull()

@Composable
internal fun GenoDnaDeckCard(
    ui: FaceplateUi,
    feed: PanelFeed,
    accent: Color,
) {
    val trk = ui.activePart.coerceIn(0, 7)
    val pal = LocalDeckTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val caps = remember { HexagonAiCompanion.detectCapabilities() }
    var status by remember(trk) { mutableStateOf(GenoStatusSnapshot.parse(IntArray(12), 0)) }
    var mutationPct by remember(trk) { mutableFloatStateOf(42f) }
    var morphPct by remember(trk) { mutableFloatStateOf(100f) }
    var seedTick by remember(trk) { mutableIntStateOf(1) }
    var parACaptured by remember(trk) { mutableStateOf(false) }
    var parBCaptured by remember(trk) { mutableStateOf(false) }
    var matchState by remember(trk) { mutableStateOf("") }
    var matching by remember(trk) { mutableStateOf(false) }

    fun refresh() {
        val buf = IntArray(12)
        val rc = feed.genoStatus(trk, buf)
        status = GenoStatusSnapshot.parse(buf, rc)
    }

    val wavPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        matching = true
        matchState = "Decoding WAV..."
        scope.launch {
            val decoded = withContext(Dispatchers.IO) { readWavFromUri(context, uri) }
            if (decoded == null) {
                matchState = "Invalid WAV (need 16/24/32f PCM)"
                matching = false
                return@launch
            }
            val (pcm, sr) = decoded
            val loaded = withContext(Dispatchers.Default) { feed.genoMatchWavLoad(trk, pcm, sr) }
            if (loaded == 0) {
                matchState = "Match engine unavailable"
                matching = false
                return@launch
            }
            var bestQ = 0
            withContext(Dispatchers.Default) {
                for (gen in 0 until 15) {
                    val mut = (0.65f - gen * 0.035f).coerceAtLeast(0.15f)
                    val q = feed.genoMatchWavStep(trk, mut)
                    if (q > bestQ) bestQ = q
                    matchState = "GEN ${gen + 1}/15 · ${"%.1f".format(bestQ / 10f)}%"
                }
            }
            refresh()
            matchState = "DONE · ${"%.1f".format(bestQ / 10f)}% MATCH"
            matching = false
        }
    }

    fun applyRadialTouch(pos: Offset, width: Float, height: Float, allowMorph: Boolean) {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val rOuter = minOf(width, height) * 0.36f
        val dx = pos.x - cx
        val dy = pos.y - cy
        val dist = hypot(dx, dy)
        var bestB = -1
        var bestD = Float.MAX_VALUE
        for (b in 0 until 8) {
            val ang = (b * 45.0 - 90.0) * PI / 180.0
            val bx = cx + (rOuter * cos(ang)).toFloat()
            val by = cy + (rOuter * sin(ang)).toFloat()
            val d = hypot(pos.x - bx, pos.y - by)
            if (d < bestD) { bestD = d; bestB = b }
        }
        if (allowMorph && bestB >= 0 && dist > rOuter * 0.12f) {
            val newMorph = (dist / rOuter * 100f).coerceIn(0f, 100f)
            morphPct = newMorph
            feed.genoCmd(trk, GenoStatusSnapshot.CMD_AUDITION, bestB, (newMorph * 10f).roundToInt())
            refresh()
        } else if (bestB >= 0 && bestD <= rOuter * 0.55f) {
            feed.genoCmd(trk, GenoStatusSnapshot.CMD_AUDITION, bestB, (morphPct * 10f).roundToInt())
            refresh()
        } else if (dist <= rOuter * 0.4f) {
            morphPct = 0f
            feed.genoCmd(trk, GenoStatusSnapshot.CMD_AUDITION, status.activeBranch, 0)
            refresh()
        }
    }

    LaunchedEffect(trk) {
        if (!status.initialized) {
            feed.genoCmd(trk, GenoStatusSnapshot.CMD_SEED)
        }
        refresh()
    }

    DeckCard(modifier = Modifier.fillMaxWidth().testTag("geno-dna-card")) {
        // Header + NPU Tier Badge
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                BasicText(
                    "GENO-DNA · GEN ${status.generation}",
                    style = TextStyle(color = pal.textPrimary, fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = 14.sp),
                )
                BasicText(
                    "ACTIVE: B${status.activeBranch} · UNDO: ${status.undoCount}${if (matchState.isNotEmpty()) " · $matchState" else ""}",
                    style = TextStyle(color = pal.textMuted, fontFamily = RfmFonts.mono, fontSize = 11.sp),
                )
            }
            val badgeBg = if (caps.genoNpuSeedEnabled) accent.copy(alpha = 0.22f) else pal.border.copy(alpha = 0.45f)
            val badgeFg = if (caps.genoNpuSeedEnabled) accent else pal.textMuted
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeBg)
                    .border(1.dp, badgeFg.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("geno-npu-badge"),
            ) {
                BasicText(
                    if (caps.genoNpuSeedEnabled) "NPU SEED · ${caps.npuTier.badge}" else "CPU ES · NPU OFF",
                    style = TextStyle(color = badgeFg, fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Interactive Radial Colony Canvas (tap OR continuous drag to morph Seed <-> B0..B7)
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.55f)
                .clip(RoundedCornerShape(10.dp))
                .background(pal.bay)
                .border(1.dp, pal.border, RoundedCornerShape(10.dp))
                .testTag("geno-radial-canvas"),
        ) {
            Canvas(
                Modifier
                    .matchParentSize()
                    .pointerInput(trk, morphPct, status) {
                        detectTapGestures { pos ->
                            applyRadialTouch(pos, size.width.toFloat(), size.height.toFloat(), allowMorph = false)
                        }
                    }
                    .pointerInput(trk) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            applyRadialTouch(change.position, size.width.toFloat(), size.height.toFloat(), allowMorph = true)
                        }
                    },
            ) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val rOuter = minOf(size.width, size.height) * 0.36f
                val nodeR = (minOf(size.width, size.height) * 0.095f).coerceAtLeast(16f)

                for (b in 0 until 8) {
                    val ang = (b * 45.0 - 90.0) * PI / 180.0
                    val bx = cx + (rOuter * cos(ang)).toFloat()
                    val by = cy + (rOuter * sin(ang)).toFloat()
                    val isActive = b == status.activeBranch
                    val starred = status.isStarred(b)
                    val lineColor = when {
                        isActive -> accent
                        starred -> Color(0xFFFFC107)
                        else -> pal.border
                    }
                    drawLine(
                        color = lineColor,
                        start = Offset(cx, cy),
                        end = Offset(bx, by),
                        strokeWidth = if (isActive) 5f else 2.5f,
                        cap = StrokeCap.Round,
                    )
                    if (isActive) {
                        val mx = cx + (bx - cx) * (morphPct / 100f)
                        val my = cy + (by - cy) * (morphPct / 100f)
                        drawCircle(color = accent, radius = nodeR * 0.45f, center = Offset(mx, my))
                    }
                    drawCircle(
                        color = if (isActive) accent.copy(alpha = 0.30f) else if (starred) Color(0x44FFC107) else pal.oled,
                        radius = nodeR,
                        center = Offset(bx, by),
                    )
                    drawCircle(
                        color = lineColor,
                        radius = nodeR,
                        center = Offset(bx, by),
                        style = Stroke(width = if (isActive) 4f else 2f),
                    )
                }
                drawCircle(color = accent.copy(alpha = 0.25f), radius = nodeR * 1.15f, center = Offset(cx, cy))
                drawCircle(
                    color = accent,
                    radius = nodeR * 1.15f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.5f),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Branch chips with % Match and star indicator
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (b in 0 until 8) {
                val active = b == status.activeBranch
                val starred = status.isStarred(b)
                val pct = status.branchFitnessPct[b].roundToInt()
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) accent.copy(alpha = 0.22f) else pal.bay)
                        .border(1.dp, if (starred) Color(0xFFFFC107) else if (active) accent else pal.border, RoundedCornerShape(6.dp))
                        .clickable {
                            feed.genoCmd(trk, GenoStatusSnapshot.CMD_AUDITION, b, (morphPct * 10f).roundToInt())
                            refresh()
                        }
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BasicText(
                        if (starred) "B$b★" else "B$b",
                        style = TextStyle(color = if (active) accent else pal.textPrimary, fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = 11.sp),
                    )
                    BasicText(
                        "$pct%",
                        style = TextStyle(color = pal.textMuted, fontFamily = RfmFonts.mono, fontSize = 10.sp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // GEN-LOCK chips
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("LOCK:", style = TextStyle(color = pal.textMuted, fontFamily = RfmFonts.mono, fontSize = 11.sp, fontWeight = FontWeight.Bold))
            val locks = listOf(
                GenoStatusSnapshot.LOCK_OSC to "OSC",
                GenoStatusSnapshot.LOCK_FLT to "FLT",
                GenoStatusSnapshot.LOCK_ENV to "ENV",
                GenoStatusSnapshot.LOCK_FX to "FX",
            )
            for ((bit, label) in locks) {
                val on = status.isLocked(bit)
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (on) accent.copy(alpha = 0.24f) else pal.bay)
                        .border(1.dp, if (on) accent else pal.border, RoundedCornerShape(6.dp))
                        .clickable {
                            feed.genoCmd(trk, GenoStatusSnapshot.CMD_LOCKS, status.lockMask xor bit)
                            refresh()
                        }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(label, style = TextStyle(color = if (on) accent else pal.textPrimary, fontFamily = RfmFonts.mono, fontWeight = FontWeight.Bold, fontSize = 11.sp))
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // MUTATION & MORPH sliders
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText("MUT ${mutationPct.roundToInt()}%", Modifier.width(76.dp), style = TextStyle(color = pal.textPrimary, fontFamily = RfmFonts.mono, fontSize = 11.sp))
            Slider(
                value = mutationPct,
                onValueChange = { mutationPct = it },
                valueRange = 0f..100f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText("MRPH ${morphPct.roundToInt()}%", Modifier.width(76.dp), style = TextStyle(color = pal.textPrimary, fontFamily = RfmFonts.mono, fontSize = 11.sp))
            Slider(
                value = morphPct,
                onValueChange = {
                    morphPct = it
                    feed.genoCmd(trk, GenoStatusSnapshot.CMD_AUDITION, status.activeBranch, (it * 10f).roundToInt())
                },
                valueRange = 0f..100f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            )
        }

        Spacer(Modifier.height(8.dp))

        // Action Buttons Row 1: PAR A, PAR B, STAR, BREED GEN+1
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeckMiniBtn("PAR A", "geno-par-a", active = parACaptured || status.hasParents, accent = accent, modifier = Modifier.weight(1f)) {
                feed.genoCmd(trk, GenoStatusSnapshot.CMD_SET_PARENT, 0)
                parACaptured = true
                refresh()
            }
            DeckMiniBtn("PAR B", "geno-par-b", active = parBCaptured || status.hasParents, accent = accent, modifier = Modifier.weight(1f)) {
                feed.genoCmd(trk, GenoStatusSnapshot.CMD_SET_PARENT, 1)
                parBCaptured = true
                refresh()
            }
            DeckMiniBtn("★ B${status.activeBranch}", "geno-star", active = status.isStarred(status.activeBranch), accent = Color(0xFFFFC107), modifier = Modifier.weight(1f)) {
                feed.genoCmd(trk, GenoStatusSnapshot.CMD_STAR, status.activeBranch)
                refresh()
            }
            DeckMiniBtn("BREED+", "geno-breed", active = true, accent = accent, modifier = Modifier.weight(1.25f)) {
                seedTick += 37
                feed.genoCmd(trk, GenoStatusSnapshot.CMD_BREED, mutationPct.roundToInt(), seedTick)
                refresh()
            }
        }

        Spacer(Modifier.height(6.dp))

        // Action Buttons Row 2: RE-SEED, MATCH WAV, UNDO, COMMIT
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeckMiniBtn("RE-SEED", "geno-seed", active = false, accent = accent, modifier = Modifier.weight(1f)) {
                feed.genoCmd(trk, GenoStatusSnapshot.CMD_SEED)
                parACaptured = false; parBCaptured = false; matchState = ""
                refresh()
            }
            DeckMiniBtn(if (matching) "MATCH..." else "MATCH WAV", "geno-match-wav", active = matching, accent = Color(0xFF2DD4BF), modifier = Modifier.weight(1.25f)) {
                if (!matching) wavPicker.launch(arrayOf("audio/wav", "audio/x-wav", "*/*"))
            }
            DeckMiniBtn("UNDO", "geno-undo", active = false, accent = accent, modifier = Modifier.weight(0.9f)) {
                feed.genoCmd(trk, GenoStatusSnapshot.CMD_UNDO)
                refresh()
            }
            DeckMiniBtn("COMMIT", "geno-commit", active = false, accent = accent, modifier = Modifier.weight(0.95f)) {
                feed.genoCmd(trk, GenoStatusSnapshot.CMD_COMMIT)
                refresh()
            }
        }
    }
}
