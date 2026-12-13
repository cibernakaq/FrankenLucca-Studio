// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Dedicated 3-Tier 32-Voice Core C DSP Stress Benchmark Screen (Quick / Detailed / Maximum).
package com.quixotic7.remotefm1.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quixotic7.remotefm1.AppModel
import com.quixotic7.remotefm1.Mode
import com.quixotic7.remotefm1.RfmEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private object BenchColors {
    val bg = Color(0xFF0A0D14)
    val card = Color(0xFF121824)
    val cardAlt = Color(0xFF182132)
    val border = Color(0xFF273248)
    val text = Color(0xFFF2F5FA)
    val muted = Color(0xFF93A1B8)
    val cyan = Color(0xFF2EE6D6)
    val emerald = Color(0xFF2BD97B)
    val amber = Color(0xFFFFB020)
    val red = Color(0xFFFF5A5F)
    val blue = Color(0xFF4C8DFF)
}

data class CoreBenchStage(
    val label: String,
    val engine: String,
    val voices: Int,
    val avgBlockUs: Double,
    val p95BlockUs: Double,
    val p99BlockUs: Double,
    val maxBlockUs: Double,
    val budgetUs: Double,
    val cpuPct: Double,
    val virtualXruns: Int,
    val peak: Double,
    val rms: Double,
) {
    val p99DeadlinePct: Double
        get() = if (budgetUs > 0.0) (p99BlockUs / budgetUs) * 100.0 else 0.0
}

data class CoreBenchReport(
    val tier: Int,
    val tierName: String,
    val sampleRate: Int,
    val blockFrames: Int,
    val mcWorkers: Int,
    val totalWallMs: Double,
    val nanDetected: Boolean,
    val maxSafePolyphony: Int,
    val verdict: String,
    val summaryNotes: String,
    val stages: List<CoreBenchStage>,
    val error: String? = null,
    val unsupported: Boolean = false,
) {
    val totalVirtualXruns: Int get() = stages.sumOf { it.virtualXruns }
    val peakCpuPct: Double get() = stages.maxOfOrNull { it.cpuPct } ?: 0.0
    val worstP99Us: Double get() = stages.maxOfOrNull { it.p99BlockUs } ?: 0.0
    val budgetUs: Double get() = stages.firstOrNull()?.budgetUs ?: ((blockFrames * 1_000_000.0) / max(1, sampleRate))
}

internal fun parseCoreBenchReport(rawJson: String): CoreBenchReport {
    return runCatching {
        val obj = JSONObject(rawJson)
        val err = obj.optString("error", "").takeIf { it.isNotEmpty() }
        val unsupported = obj.optBoolean("unsupported", false)
        if (err != null) {
            return@runCatching CoreBenchReport(
                tier = obj.optInt("tier", 0),
                tierName = obj.optString("tierName", "Benchmark"),
                sampleRate = obj.optInt("sampleRate", 44100),
                blockFrames = obj.optInt("blockFrames", 256),
                mcWorkers = obj.optInt("mcWorkers", 0),
                totalWallMs = 0.0,
                nanDetected = false,
                maxSafePolyphony = 0,
                verdict = "UNAVAILABLE",
                summaryNotes = err,
                stages = emptyList(),
                error = err,
                unsupported = unsupported,
            )
        }
        val arr = obj.optJSONArray("stages")
        val stages = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    add(
                        CoreBenchStage(
                            label = s.optString("label", "Stage ${i + 1}"),
                            engine = s.optString("engine", "DSP"),
                            voices = s.optInt("voices", 0),
                            avgBlockUs = s.optDouble("avgBlockUs", 0.0),
                            p95BlockUs = s.optDouble("p95BlockUs", 0.0),
                            p99BlockUs = s.optDouble("p99BlockUs", 0.0),
                            maxBlockUs = s.optDouble("maxBlockUs", 0.0),
                            budgetUs = s.optDouble("budgetUs", 5804.99),
                            cpuPct = s.optDouble("cpuPct", 0.0),
                            virtualXruns = s.optInt("virtualXruns", 0),
                            peak = s.optDouble("peak", 0.0),
                            rms = s.optDouble("rms", 0.0),
                        )
                    )
                }
            }
        }
        CoreBenchReport(
            tier = obj.optInt("tier", 0),
            tierName = obj.optString("tierName", "Quick"),
            sampleRate = obj.optInt("sampleRate", 44100),
            blockFrames = obj.optInt("blockFrames", 256),
            mcWorkers = obj.optInt("mcWorkers", 0),
            totalWallMs = obj.optDouble("totalWallMs", 0.0),
            nanDetected = obj.optBoolean("nanDetected", false),
            maxSafePolyphony = obj.optInt("maxSafePolyphony", 0),
            verdict = obj.optString("verdict", "PASS"),
            summaryNotes = obj.optString("summaryNotes", ""),
            stages = stages,
        )
    }.getOrElse { ex ->
        CoreBenchReport(
            tier = 0,
            tierName = "Error",
            sampleRate = 44100,
            blockFrames = 256,
            mcWorkers = 0,
            totalWallMs = 0.0,
            nanDetected = false,
            maxSafePolyphony = 0,
            verdict = "ERROR",
            summaryNotes = ex.message ?: "Failed to parse benchmark JSON",
            stages = emptyList(),
            error = ex.message ?: "Failed to parse benchmark JSON",
        )
    }
}

private data class TierOption(
    val id: Int,
    val title: String,
    val eta: String,
    val detail: String,
)

private val TIER_OPTIONS = listOf(
    TierOption(0, "Quick", "~2–5 s", "SURGE v2 (8 / 16 / 32v) + INS1"),
    TierOption(1, "Detailed", "~10–15 s", "6 flagship engines × 8/16/24/32v + INS1–3"),
    TierOption(2, "Maximum", "~20–30 s", "4-track 32v + INS1–3 + HALL + SMAT 40"),
)

@Composable
fun StressBenchmarkScreen(
    model: AppModel,
    onDone: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTier by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var report by remember { mutableStateOf<CoreBenchReport?>(null) }

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        val t0 = System.currentTimeMillis()
        while (running) {
            elapsedMs = System.currentTimeMillis() - t0
            delay(100L)
        }
    }

    fun launchBenchmark() {
        if (running) return
        running = true
        elapsedMs = 0L
        val tierToRun = selectedTier
        val nativeDir = ctx.applicationInfo.nativeLibraryDir
        scope.launch {
            val res = withContext(Dispatchers.Default) {
                var raw = if (model.mode == Mode.CORE && model.coreRunning) {
                    model.engine.runStressBenchmark(tierToRun)
                } else {
                    ""
                }
                var parsed = if (raw.isNotBlank()) parseCoreBenchReport(raw) else null
                if (parsed == null || parsed.unsupported) {
                    // Fallback: run isolated headless Native FrankenLucca instance if present in nativeLibraryDir
                    raw = runCatching {
                        RfmEngine().use { probe ->
                            RfmEngine.scan(nativeDir)
                            val err = probe.load("frankenlucca")
                            if (err == null && probe.boot()) {
                                probe.runStressBenchmark(tierToRun)
                            } else {
                                ""
                            }
                        }
                    }.getOrDefault("")
                    if (raw.isNotBlank()) {
                        parsed = parseCoreBenchReport(raw)
                    }
                }
                parsed ?: CoreBenchReport(
                    tier = tierToRun,
                    tierName = TIER_OPTIONS[tierToRun].title,
                    sampleRate = 44100,
                    blockFrames = 256,
                    mcWorkers = 0,
                    totalWallMs = 0.0,
                    nanDetected = false,
                    maxSafePolyphony = 0,
                    verdict = "UNAVAILABLE",
                    summaryNotes = "Core C stress benchmark requires Native FrankenLucca core (libfm1core_frankenlucca.so). Current core may be a legacy or .rfm1 Wasm module.",
                    stages = emptyList(),
                    error = "Native FrankenLucca benchmark symbol unavailable on active core.",
                    unsupported = true,
                )
            }
            report = res
            running = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(BenchColors.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "32-Voice DSP Stress Benchmark",
                    color = BenchColors.text,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Core C isolated real-time headroom, p99 latency & multi-core audit",
                    color = BenchColors.muted,
                    fontSize = 12.sp,
                )
            }
            OutlinedButton(
                onClick = onDone,
                modifier = Modifier.testTag("stress-bench-done"),
            ) {
                Text("Done")
            }
        }

        // Tier Selector + Run Card
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(BenchColors.card)
                .border(1.dp, BenchColors.border, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "BENCHMARK TIER",
                color = BenchColors.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (opt in TIER_OPTIONS) {
                    val active = selectedTier == opt.id
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) BenchColors.cyan.copy(alpha = 0.14f) else BenchColors.cardAlt)
                            .border(
                                1.dp,
                                if (active) BenchColors.cyan else BenchColors.border,
                                RoundedCornerShape(10.dp),
                            )
                            .clickable(enabled = !running) { selectedTier = opt.id }
                            .padding(10.dp)
                            .testTag("tier-${opt.id}"),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                opt.title,
                                color = if (active) BenchColors.cyan else BenchColors.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                opt.eta,
                                color = BenchColors.muted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        Text(
                            opt.detail,
                            color = BenchColors.muted,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = { launchBenchmark() },
                    enabled = !running,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BenchColors.cyan,
                        contentColor = Color.Black,
                    ),
                    modifier = Modifier.testTag("btn-start-core-bench"),
                ) {
                    Text(
                        if (running) "Running Tier ${selectedTier + 1}…" else "Run ${TIER_OPTIONS[selectedTier].title} Benchmark",
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (running) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = BenchColors.cyan,
                            trackColor = BenchColors.cardAlt,
                        )
                        Text(
                            "Rendering DSP blocks & measuring p99 latency… ${"%.1f".format(elapsedMs / 1000.0)}s",
                            color = BenchColors.muted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                } else {
                    Text(
                        "Non-destructive: snapshots & restores live tracks and FX state.",
                        color = BenchColors.muted,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        val rep = report
        if (rep != null) {
            VerdictSummaryCard(rep)
            if (rep.stages.isNotEmpty()) {
                StageChartsCard(rep)
            }
            ConclusionsCard(rep)
        }
    }
}

@Composable
private fun VerdictSummaryCard(rep: CoreBenchReport) {
    val verdictColor = when (rep.verdict) {
        "PASS" -> BenchColors.emerald
        "HEADROOM_TIGHT" -> BenchColors.amber
        else -> BenchColors.red
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BenchColors.card)
            .border(1.dp, verdictColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("bench-verdict-card"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(verdictColor.copy(alpha = 0.18f))
                    .border(1.dp, verdictColor, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    rep.verdict,
                    color = verdictColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(BenchColors.cyan.copy(alpha = 0.14f))
                    .border(1.dp, BenchColors.cyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("bench-safe-polyphony"),
            ) {
                Text(
                    "Safe Max Polyphony: ${rep.maxSafePolyphony}v",
                    color = BenchColors.cyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.weight(1f))
            val xrunColor = if (rep.totalVirtualXruns == 0) BenchColors.emerald else BenchColors.red
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(xrunColor.copy(alpha = 0.15f))
                    .border(1.dp, xrunColor.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("bench-xruns-badge"),
            ) {
                Text(
                    "${rep.totalVirtualXruns} virtual xruns",
                    color = xrunColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricPill("Peak CPU", "${"%.1f".format(rep.peakCpuPct)}%", Modifier.weight(1f))
            MetricPill("Worst p99", "${rep.worstP99Us.roundToInt()} µs", Modifier.weight(1f))
            MetricPill("Deadline", "${rep.budgetUs.roundToInt()} µs", Modifier.weight(1f))
            MetricPill("MC Workers", "${rep.mcWorkers} (+1)", Modifier.weight(1f))
            MetricPill("Wall Time", "${"%.0f".format(rep.totalWallMs)} ms", Modifier.weight(1f))
        }
    }
}

@Composable
private fun MetricPill(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(BenchColors.cardAlt)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, color = BenchColors.muted, fontSize = 10.sp)
        Text(value, color = BenchColors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun StageChartsCard(rep: CoreBenchReport) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BenchColors.card)
            .border(1.dp, BenchColors.border, RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("bench-stages-chart"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "PER-STAGE CPU% & p99 LATENCY VS REAL-TIME DEADLINE",
                color = BenchColors.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
            )
            Text(
                "Dashed line = 100% deadline (${rep.budgetUs.roundToInt()} µs @ ${rep.sampleRate} Hz)",
                color = BenchColors.muted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        for (st in rep.stages) {
            StageTelemetryRow(st)
        }
    }
}

@Composable
private fun StageTelemetryRow(st: CoreBenchStage) {
    val cpuFrac = (st.cpuPct / 120.0).toFloat().coerceIn(0f, 1f)
    val p99Frac = (st.p99DeadlinePct / 120.0).toFloat().coerceIn(0f, 1f)
    val deadlineX = (100.0 / 120.0).toFloat()
    val p99Color = when {
        st.virtualXruns > 0 || st.p99DeadlinePct > 100.0 -> BenchColors.red
        st.p99DeadlinePct > 75.0 -> BenchColors.amber
        else -> BenchColors.emerald
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(BenchColors.cardAlt)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                st.label,
                color = BenchColors.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${st.voices}v",
                color = BenchColors.cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                "CPU ${"%.1f".format(st.cpuPct)}% · p99 ${st.p99BlockUs.roundToInt()}µs · ${st.virtualXruns} xrun",
                color = p99Color,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        // Dual horizontal bar chart: top thin bar = Avg CPU%, bottom thicker bar = p99 vs 100% deadline
        Box(
            Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF0A0E16)),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                // Avg CPU bar (top half)
                drawRect(
                    color = BenchColors.blue,
                    topLeft = Offset(0f, 3f),
                    size = androidx.compose.ui.geometry.Size(w * cpuFrac, (h * 0.36f)),
                )
                // p99 Latency bar (bottom half)
                drawRect(
                    color = p99Color,
                    topLeft = Offset(0f, h * 0.48f),
                    size = androidx.compose.ui.geometry.Size(w * p99Frac, (h * 0.42f)),
                )
                // 100% Real-time Deadline vertical marker
                val dx = w * deadlineX
                drawLine(
                    color = Color.White.copy(alpha = 0.75f),
                    start = Offset(dx, 0f),
                    end = Offset(dx, h),
                    strokeWidth = 2f,
                )
            }
        }

        Text(
            "avg ${"%.0f".format(st.avgBlockUs)}µs · p95 ${"%.0f".format(st.p95BlockUs)}µs · max ${"%.0f".format(st.maxBlockUs)}µs · RMS ${"%.3f".format(st.rms)} · Peak ${"%.3f".format(st.peak)}",
            color = BenchColors.muted,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun ConclusionsCard(rep: CoreBenchReport) {
    val headroomPct = max(0.0, 100.0 - (rep.worstP99Us / max(1.0, rep.budgetUs)) * 100.0)
    val conclusion = buildString {
        if (rep.error != null) {
            append(rep.error)
        } else {
            append(rep.summaryNotes)
            append("\n")
            when (rep.verdict) {
                "PASS" -> append(
                    "Real-time safe up to ${rep.maxSafePolyphony} voices with ${"%.0f".format(headroomPct)}% p99 deadline headroom and zero virtual xruns."
                )
                "HEADROOM_TIGHT" -> append(
                    "Safe up to ${rep.maxSafePolyphony} voices; above that, p99 latency approaches or exceeds the ${rep.budgetUs.roundToInt()} µs buffer deadline."
                )
                else -> append(
                    "Device overloaded at high voice counts. Reduce polyphony <= ${max(8, rep.maxSafePolyphony)} voices or enable Multi-Core / raise audio buffer."
                )
            }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BenchColors.card)
            .border(1.dp, BenchColors.border, RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("bench-conclusions"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            "CONCLUSIONS",
            color = BenchColors.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
        )
        Text(
            conclusion,
            color = BenchColors.text,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
    }
}
