// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.PRect
import com.quixotic7.remotefm1.ui.faceplate.PSize
import com.quixotic7.remotefm1.ui.faceplate.RibbonControllerState
import com.quixotic7.remotefm1.ui.faceplate.RibbonMode
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.Xyz3dControllerState
import com.quixotic7.remotefm1.ui.faceplate.Xyz3dPadGeometry
import com.quixotic7.remotefm1.ui.faceplate.Xyz3dPadSpec
import com.quixotic7.remotefm1.ui.faceplate.Xyz3dTarget
import com.quixotic7.remotefm1.ui.faceplate.XyzDrawerSpec
import com.quixotic7.remotefm1.ui.faceplate.XyzZSource
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.min

class Xyz3dSurfaceTest {

    private fun overlaps(a: PRect, b: PRect, eps: Float = 0.01f): Boolean {
        val ox = min(a.maxX, b.maxX) - maxOf(a.minX, b.minX)
        val oy = min(a.maxY, b.maxY) - maxOf(a.minY, b.minY)
        return ox > eps && oy > eps
    }

    @Test
    fun capacitiveZAxisCalibrationAutoFallbackAreaPressurePinchAndSmoothing() {
        // Dynamic pressure (< 0.99f && != 1.0f && > 0.001f) is used directly in AUTO
        assertTrue(Xyz3dPadSpec.isDynamicPressure(0.42f))
        assertTrue(Xyz3dPadSpec.isDynamicPressure(0.985f))
        assertFalse(Xyz3dPadSpec.isDynamicPressure(0.99f))
        assertFalse(Xyz3dPadSpec.isDynamicPressure(1.0f))
        assertFalse(Xyz3dPadSpec.isDynamicPressure(0.0f))
        assertFalse(Xyz3dPadSpec.isDynamicPressure(Float.NaN))

        val autoDynamic = Xyz3dPadSpec.resolveRawZ(
            source = XyzZSource.AUTO,
            pressure = 0.42f,
            size = 0.24f,
            touchMajorPx = 90f,
            density = 2f,
        )
        assertEquals(0.42f, autoDynamic, 0.001f)

        // Flat capacitive pressure = 1.0f or >= 0.99f falls back to contact area (size / touchMajor)
        val lightTouch = Xyz3dPadSpec.resolveRawZ(
            source = XyzZSource.AUTO,
            pressure = 1.0f,
            size = 0.04f,
            touchMajorPx = 28f,
            density = 2f,
        )
        val firmTouch = Xyz3dPadSpec.resolveRawZ(
            source = XyzZSource.AUTO,
            pressure = 1.0f,
            size = 0.20f,
            touchMajorPx = 84f,
            density = 2f,
        )
        assertTrue("Firm contact area ($firmTouch) > light ($lightTouch)", firmTouch > lightTouch + 0.35f)

        val highFlatFallback = Xyz3dPadSpec.resolveRawZ(
            source = XyzZSource.AUTO,
            pressure = 0.995f,
            size = 0.03f,
            touchMajorPx = 22f,
            density = 2f,
        )
        assertTrue("0.995f flat pressure falls back to small area ($highFlatFallback < 0.25)", highFlatFallback < 0.25f)

        // Manual AREA mode ignores pressure=0.80f and uses contact area
        val manualArea = Xyz3dPadSpec.resolveRawZ(
            source = XyzZSource.AREA,
            pressure = 0.80f,
            size = 0.03f,
            touchMajorPx = 24f,
            density = 2f,
        )
        assertTrue("Manual AREA ignores high pressure ($manualArea < 0.25)", manualArea < 0.25f)

        // Manual PRESSURE mode uses raw pressure even at 1.0f
        assertEquals(
            1.0f,
            Xyz3dPadSpec.resolveRawZ(XyzZSource.PRESSURE, pressure = 1.0f, size = 0.02f, touchMajorPx = 10f),
            0.001f,
        )

        // PINCH 2-finger spread calibration monotonically grows from tight pinch to wide spread
        val tightPinch = Xyz3dPadSpec.normalizePinchSpread(100f, 100f, 118f, 108f, padW = 800f, padH = 240f)
        val wideSpread = Xyz3dPadSpec.normalizePinchSpread(100f, 100f, 520f, 200f, padW = 800f, padH = 240f)
        assertTrue("Tight pinch ($tightPinch) near 0", tightPinch < 0.10f)
        assertTrue("Wide spread ($wideSpread) > 0.85", wideSpread > 0.85f)
        val pinchResolved = Xyz3dPadSpec.resolveRawZ(
            source = XyzZSource.PINCH,
            pressure = 1.0f,
            size = 0.02f,
            touchMajorPx = 10f,
            pinchNorm = wideSpread,
        )
        assertEquals(wideSpread, pinchResolved, 0.001f)

        // Exponential smoothing converges smoothly without overshooting
        var smoothed = 0f
        repeat(4) {
            smoothed = Xyz3dPadSpec.smoothZ(smoothed, 1.0f, alpha = 0.28f)
        }
        assertTrue("Smoothed Z ($smoothed) in 0.65..0.85 after 4 steps", smoothed in 0.65f..0.85f)
    }

    @Test
    fun allNineTargetsAndWaypointsThrottleAndHoldOnActiveTrackChannel() {
        val midi = mutableListOf<ByteArray>()
        val sysex = mutableListOf<ByteArray>()
        val ctrl = Xyz3dControllerState()
        assertEquals(10, Xyz3dTarget.entries.size)

        // 1. VECTOR on track T3 (channel index 2): CC 85, 86, 87
        ctrl.selectTarget(Xyz3dTarget.VECTOR)
        ctrl.applyPoint(1.0f, 0.5f, 0.25f, activePart = 2, nowMs = 100L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(3, midi.size)
        assertArrayEquals(byteArrayOf(0xB2.toByte(), 85, 127), midi[0])
        assertArrayEquals(byteArrayOf(0xB2.toByte(), 86, 64), midi[1])
        assertArrayEquals(byteArrayOf(0xB2.toByte(), 87, 32), midi[2])

        // 2. GRIDS on track T2 (channel index 1): CC 16, 17, 18
        midi.clear()
        ctrl.selectTarget(Xyz3dTarget.GRIDS)
        ctrl.applyPoint(0.0f, 1.0f, 0.5f, activePart = 1, nowMs = 120L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 16, 0), midi[0])
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 17, 127), midi[1])
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 18, 64), midi[2])

        // 3. WAYPNTS on track T4 (channel index 3): ED_CRV op 108 WP_ACT_SET_XY >=12ms throttle + CC 87 Z
        midi.clear()
        sysex.clear()
        ctrl.selectTarget(Xyz3dTarget.WAYPNTS)
        ctrl.applyPoint(0.25f, 0.75f, 0.50f, activePart = 3, nowMs = 200L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(1, sysex.size)
        assertEquals(WorkstationSysEx.SYSEX_START, sysex[0][0])
        assertEquals(108.toByte(), sysex[0][5])
        assertEquals(1.toByte(), sysex[0][6]) // WP_ACT_SET_XY
        assertEquals(3.toByte(), sysex[0][7]) // track T4
        assertEquals(32.toByte(), sysex[0][8])
        assertEquals(95.toByte(), sysex[0][9])
        assertEquals(1.toByte(), sysex[0][10])
        assertArrayEquals(byteArrayOf(0xB3.toByte(), 87, 64), midi.last())

        // Burst within < 12ms (at 206ms) must be throttled, then allowed at 212ms
        ctrl.applyPoint(0.50f, 0.80f, 0.50f, activePart = 3, nowMs = 206L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(1, sysex.size)
        ctrl.applyPoint(0.60f, 0.90f, 0.50f, activePart = 3, nowMs = 212L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(2, sysex.size)
        assertEquals(76.toByte(), sysex[1][8])
        assertEquals(114.toByte(), sysex[1][9])

        // Pending throttled coordinate flushes on release if >= 12ms later
        ctrl.applyPoint(0.70f, 0.95f, 0.50f, activePart = 3, nowMs = 216L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(2, sysex.size)
        ctrl.releaseTouch(activePart = 3, nowMs = 230L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(4, sysex.size)
        assertEquals(89.toByte(), sysex[2][8])
        assertEquals(121.toByte(), sysex[2][9])
        assertEquals(64.toByte(), sysex[3][8])
        assertEquals(64.toByte(), sysex[3][9])

        // 4. MOSAIC on track T1 (channel index 0): CC 85, 86, 87
        midi.clear()
        ctrl.selectTarget(Xyz3dTarget.MOSAIC)
        ctrl.applyPoint(0.5f, 0.5f, 1.0f, activePart = 0, nowMs = 300L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 85, 64), midi[0])
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 86, 64), midi[1])
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 87, 127), midi[2])

        // 5. CC 85-88 + HOLD latch pill CC 88 on track T3 (channel index 2)
        midi.clear()
        ctrl.selectTarget(Xyz3dTarget.CC_MATRIX)
        assertTrue(ctrl.toggleHold(activePart = 2) { midi.add(it) })
        assertArrayEquals(byteArrayOf(0xB2.toByte(), 88, 127), midi.last())
        assertFalse(ctrl.toggleHold(activePart = 2) { midi.add(it) })
        assertArrayEquals(byteArrayOf(0xB2.toByte(), 88, 0), midi.last())

        // 6. MPE / AT on track T2 (channel index 1): Pitch Bend 0xE1 + CC 74 + Channel AT 0xD1
        midi.clear()
        ctrl.selectTarget(Xyz3dTarget.MPE_AT)
        ctrl.applyPoint(1.0f, 0.5f, 0.75f, activePart = 1, nowMs = 400L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertArrayEquals(byteArrayOf(0xE1.toByte(), 0x7F, 0x7F), midi[0])
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 74, 64), midi[1])
        assertArrayEquals(byteArrayOf(0xD1.toByte(), 95), midi[2])

        // Unheld release snaps pitch bend to center & aftertouch to 0 on track T2
        midi.clear()
        ctrl.releaseTouch(activePart = 1, nowMs = 420L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertArrayEquals(byteArrayOf(0xE1.toByte(), 0x00, 0x40), midi[0])
        assertArrayEquals(byteArrayOf(0xD1.toByte(), 0x00), midi[1])

        // When Hold is ON, release keeps pitch bend & aftertouch latched
        midi.clear()
        assertTrue(ctrl.toggleHold(activePart = 1) { midi.add(it) })
        ctrl.applyPoint(0.0f, 0.8f, 0.6f, activePart = 1, nowMs = 440L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        midi.clear()
        ctrl.releaseTouch(activePart = 1, nowMs = 460L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertTrue("Hold prevents MPE/AT release reset", midi.isEmpty())

        // 7. TONNETZ on track T3 (channel index 2): ED_CRV op 87 ns=2 sub=6 mode_sel=1
        sysex.clear()
        midi.clear()
        ctrl.selectTarget(Xyz3dTarget.TONNETZ)
        ctrl.applyPoint(0.5f, 0.5f, 0.75f, activePart = 2, nowMs = 500L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(1, sysex.size)
        assertArrayEquals(
            byteArrayOf(
                0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63,
                87, 2, 6, 2, 1, 5, 2, 2,
                0xF7.toByte(),
            ),
            sysex[0],
        )

        // 8. BOIDS on track T2 (channel index 1): ED_CRV op 87 ns=2 sub=6 mode_sel=0
        sysex.clear()
        ctrl.selectTarget(Xyz3dTarget.BOIDS)
        ctrl.applyPoint(1.0f, 0.0f, 0.5f, activePart = 1, nowMs = 550L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(1, sysex.size)
        assertArrayEquals(
            byteArrayOf(
                0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63,
                87, 2, 6, 1, 0, 127, 0, 64,
                0xF7.toByte(),
            ),
            sysex[0],
        )

        // 9. PLATE_2D on track T1 (channel index 0): CC 85-87 + ED_SET P_E0..P_E2
        sysex.clear()
        midi.clear()
        ctrl.selectTarget(Xyz3dTarget.PLATE_2D)
        ctrl.applyPoint(0.75f, 0.25f, 0.50f, activePart = 0, nowMs = 600L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(3, midi.size)
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 85, 95), midi[0])
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 86, 32), midi[1])
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 87, 64), midi[2])
        assertEquals(3, sysex.size)
        assertEquals(WorkstationSysEx.P_E0.toByte(), sysex[0][6])
        assertEquals(WorkstationSysEx.P_E1.toByte(), sysex[1][6])
        assertEquals(WorkstationSysEx.P_E2.toByte(), sysex[2][6])

        // 10. SUPER_MORPH on track T2 (channel index 1): CC 85, CC 74, CC 87
        midi.clear()
        ctrl.selectTarget(Xyz3dTarget.SUPER_MORPH)
        ctrl.applyPoint(0.25f, 0.75f, 1.0f, activePart = 1, nowMs = 640L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(3, midi.size)
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 85, 32), midi[0])
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 74, 95), midi[1])
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 87, 127), midi[2])
    }

    @Test
    fun floatingSquareXyzDrawerSizingClampingAndSafeLcdSnap() {
        assertEquals(275f, XyzDrawerSpec.padSizeDp(0, 1280f, 800f), 0.01f)
        assertEquals(350f, XyzDrawerSpec.padSizeDp(1, 1280f, 800f), 0.01f)
        assertEquals(425f, XyzDrawerSpec.padSizeDp(2, 1280f, 800f), 0.01f)
        val tiny = XyzDrawerSpec.padSizeDp(2, 260f, 260f)
        assertTrue("Drawer clamps to fit tiny containers", tiny <= 228f && tiny >= 140f)

        val lcd = PRect(300f, 40f, 600f, 450f)
        val pad = XyzDrawerSpec.padSizeDp(1, 1280f, 800f)
        val dw = XyzDrawerSpec.drawerWidthDp(pad)
        val dh = XyzDrawerSpec.drawerHeightDp(pad)
        val (snx, sny) = XyzDrawerSpec.snapOutsideLcd(0.5f, 0.2f, dw, dh, 1280f, 800f, lcd)
        val (sx, sy) = XyzDrawerSpec.resolveTopLeftDp(snx, sny, dw, dh, 1280f, 800f)
        assertFalse("Initial drawer position must stay outside 4:3 LCD", XyzDrawerSpec.overlapsRect(sx, sy, dw, dh, lcd))

        val (nx, ny) = XyzDrawerSpec.normFromTopLeftDp(sx, sy, dw, dh, 1280f, 800f)
        val (rx, ry) = XyzDrawerSpec.resolveTopLeftDp(nx, ny, dw, dh, 1280f, 800f)
        assertEquals(sx, rx, 0.5f)
        assertEquals(sy, ry, 0.5f)
    }

    @Test
    fun v526NeutralCenterAutoReturnWhenUnheld() {
        val midi = mutableListOf<ByteArray>()
        val sysex = mutableListOf<ByteArray>()
        val ctrl = Xyz3dControllerState(Xyz3dTarget.PLATE_2D)
        ctrl.holdEnabled = false
        ctrl.applyPoint(0.9f, 0.1f, 0.8f, activePart = 0, nowMs = 100L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        midi.clear()
        ctrl.releaseTouch(activePart = 0, nowMs = 150L, sendMidi = { midi.add(it) }, sendSysEx = { sysex.add(it); true })
        assertEquals(0.5f, ctrl.xNorm, 0.001f)
        assertEquals(0.5f, ctrl.yNorm, 0.001f)
        assertEquals(0.0f, ctrl.zNorm, 0.001f)
        assertEquals("X+00 Y+00 Z000 · T1", ctrl.readoutText(0))
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 85, 64), midi[0])
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 86, 64), midi[1])
        assertArrayEquals(byteArrayOf(0xB0.toByte(), 87, 0), midi[2])
    }

    @Test
    fun ribbonControllerRoutesAllModesOnActiveTrackChannel() {
        val sent = mutableListOf<ByteArray>()
        val ribbon = RibbonControllerState(RibbonMode.PITCH)

        // Pitch Bend on channel 2 (T3)
        ribbon.applyDrag(0.95f, 0.5f, channel = 2) { sent.add(it) }
        assertEquals(0xE2, sent.last()[0].toInt() and 0xFF)
        ribbon.releaseDrag(channel = 2) { sent.add(it) }
        assertArrayEquals(byteArrayOf(0xE2.toByte(), 0x00, 0x40), sent.last())

        // MOD CC 1 on channel 3 (T4)
        sent.clear()
        ribbon.selectMode(RibbonMode.MOD)
        ribbon.applyDrag(0.5f, 0.5f, channel = 3) { sent.add(it) }
        assertArrayEquals(byteArrayOf(0xB3.toByte(), 1, 64), sent.last())

        // XYZ CC 74 + CC 71 + 0xD1 AT on channel 1 (T2)
        sent.clear()
        ribbon.selectMode(RibbonMode.XYZ)
        ribbon.toggleXyzAftertouch()
        ribbon.applyDrag(0.25f, 0.75f, channel = 1) { sent.add(it) }
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 74, 32), sent[0])
        assertArrayEquals(byteArrayOf(0xB1.toByte(), 71, 95), sent[1])
        assertArrayEquals(byteArrayOf(0xD1.toByte(), 95), sent[2])
        ribbon.releaseDrag(channel = 1) { sent.add(it) }
        assertArrayEquals(byteArrayOf(0xD1.toByte(), 0), sent.last())

        // v5.35: SPICE no longer hijacks CC 16 (EN_K1); updates state cleanly without sending CC 16.
        sent.clear()
        ribbon.selectMode(RibbonMode.SPICE)
        ribbon.applyDrag(1.0f, 0.5f, channel = 2) { sent.add(it) }
        assertEquals(127, ribbon.spiceCc16)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun pureKotlinGeometryInvariantsAcrossAllFormFactors() {
        for (k in FaceplateLayout.Kind.entries) {
            val w = FaceplateLayout.workstation(k)
            for (alwaysShowRibbon in listOf(false, true)) {
                val eff = FaceplateLayout.effectiveKeybedRect(w, HostKeybedMode.XYZ_3D, alwaysShowRibbon = alwaysShowRibbon)
                val geo = Xyz3dPadGeometry(PSize(eff.w, eff.h))

                fun inBounds(r: PRect) =
                    r.minX >= -0.01f && r.minY >= -0.01f && r.maxX <= eff.w + 0.01f && r.maxY <= eff.h + 0.01f

                assertTrue("${k.name} always=$alwaysShowRibbon header in bounds", inBounds(geo.headerRect))
                assertTrue("${k.name} always=$alwaysShowRibbon pad in bounds", inBounds(geo.padRect))
                assertTrue("${k.name} always=$alwaysShowRibbon zMeter in bounds", inBounds(geo.zMeterRect))

                assertFalse("${k.name} header vs pad", overlaps(geo.headerRect, geo.padRect))
                assertFalse("${k.name} header vs zMeter", overlaps(geo.headerRect, geo.zMeterRect))
                assertFalse("${k.name} pad vs zMeter", overlaps(geo.padRect, geo.zMeterRect))

                assertEquals(0f, geo.xToNorm(0f), 0.001f)
                assertEquals(1f, geo.xToNorm(geo.padRect.w), 0.001f)
                assertEquals(1f, geo.yToNorm(0f), 0.001f)
                assertEquals(0f, geo.yToNorm(geo.padRect.h), 0.001f)
                assertEquals(0.5f, geo.xToNorm(geo.padRect.w * 0.5f), 0.02f)
                assertEquals(0.5f, geo.yToNorm(geo.padRect.h * 0.5f), 0.02f)
            }
        }
    }
}
