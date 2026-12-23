// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// v5.32 First-Run Workspace Setup Dialog (shown once on clean install; never blocks tests or upgraded users).
package com.quixotic7.remotefm1.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.quixotic7.remotefm1.ui.sheet.SheetButton
import com.quixotic7.remotefm1.ui.theme.Palette

@Composable
fun WorkspaceSetupDialog(
    onPickSafFolder: () -> Unit,
    onUseDefaultWorkspace: () -> Unit,
) {
    Dialog(onDismissRequest = onUseDefaultWorkspace) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Palette.sheetSurface)
                .border(1.dp, Palette.sheetAccent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(18.dp)
                .testTag("workspace-setup-dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Choose Your Workspace Folder",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Palette.sheetAccent,
            )
            Text(
                "FrankenLucca Studio stores your Projects, Patterns, MIDI Library, Tunings (.scl/.kbm), States, Config, and Backups together in one unified folder:",
                fontSize = 13.sp,
                color = Palette.sheetText,
            )
            Text(
                "• States/  (automatic session mirror)\n• Backups/  (full .zip archives)\n• Config/  (themes, skins & MIDI maps)\n• data/  (midi, projects, patterns, presets, tunings)",
                fontSize = 12.sp,
                color = Palette.sheetMuted,
            )
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetButton(
                    title = "Choose Folder… (SAF)",
                    accent = true,
                    tag = "workspace-pick-saf-btn",
                    action = onPickSafFolder,
                )
            }
            SheetButton(
                title = "Use Default (/Documents/FrankenLuccaWorkspace)",
                accent = false,
                tag = "workspace-use-default-btn",
                action = onUseDefaultWorkspace,
            )
            Text(
                "Android 11+ asks once for file access so /Documents/FrankenLuccaWorkspace stays visible in all file managers. You can also use + .MID inside DECK › 6 · SEQ › MIDI LIB or change this anytime in Settings › Workspace & Storage.",
                fontSize = 11.sp,
                color = Palette.sheetMuted,
            )
        }
    }
}
