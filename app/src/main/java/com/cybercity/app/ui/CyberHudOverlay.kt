package com.cybercity.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybercity.app.engine.GameController
import com.cybercity.app.model.*
import kotlin.math.hypot

val CyberBgDark = Color(0xCC070B14)
val CyberCyan = Color(0xFF00E5FF)
val CyberPink = Color(0xFFFF007F)
val CyberYellow = Color(0xFFFFEA00)
val CyberGreen = Color(0xFF00E676)
val CyberRed = Color(0xFFFF1744)

@Composable
fun CyberHudOverlay(
    ui: GameUiState,
    controller: GameController
) {
    Box(modifier = Modifier.fillMaxSize()) {

        // Look-around drag pad
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        controller.addLookDelta(
                            deltaYawRad = dragAmount.x * 0.0045f,
                            deltaPitchRad = -dragAmount.y * 0.0032f
                        )
                    }
                }
        )

        // Install FX Neon Flash
        if (ui.installFxTimer > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CyberCyan.copy(alpha = (ui.installFxTimer * 0.25f).coerceIn(0f, 0.3f)))
            )
        }

        // Sandevistan / Camo tint border
        if (ui.sandevistanActive || ui.camoActive) {
            val borderCol = if (ui.sandevistanActive) CyberYellow else CyberCyan
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(3.dp, borderCol.copy(alpha = 0.7f))
            )
        }

        // Center Crosshair / Scanner Reticle
        Box(modifier = Modifier.align(Alignment.Center)) {
            val retColor = if (ui.scannerActive) CyberCyan else Color.White.copy(alpha = 0.8f)
            Box(
                modifier = Modifier
                    .size(if (ui.scannerActive) 34.dp else 10.dp)
                    .border(
                        width = if (ui.scannerActive) 2.dp else 1.5.dp,
                        color = retColor,
                        shape = CircleShape
                    )
            )
        }

        // TOP-LEFT: Health, Armor, RAM, Credits, Street Cred & Transaction Feed
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .width(230.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(CyberBgDark)
                .border(1.dp, CyberCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "€\$${ui.credits}",
                    color = CyberYellow,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    text = "LVL ${ui.playerLevel} | SC ${ui.streetCred}",
                    color = CyberGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            HudBar("HP ${ui.health.toInt()}/${ui.maxHealth}  (ARM ${ui.armor})", ui.health / ui.maxHealth.coerceAtLeast(1), CyberPink)
            HudBar("RAM ${ui.ram.toInt()}/${ui.maxRam}", ui.ram / ui.maxRam.coerceAtLeast(1), CyberCyan)

            if (ui.activeBuffs.isNotEmpty()) {
                Text(
                    text = ui.activeBuffs.joinToString(" • ") { "${it.name} (${it.remainingSec.toInt()}s)" },
                    color = CyberGreen,
                    fontSize = 10.sp
                )
            }

            ui.transactions.take(3).forEach { tx ->
                Text(
                    text = tx.text,
                    color = if (tx.isPositive) CyberGreen else CyberRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // TOP-CENTER: Wanted 5-Star Banner, Boss Bar, Scanned Target & Status Toast
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (ui.wanted.stars > 0) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xDD1A0010))
                        .border(1.dp, CyberRed, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "★".repeat(ui.wanted.stars) + "☆".repeat(5 - ui.wanted.stars),
                        color = if (ui.wanted.stars == 5) CyberCyan else CyberRed,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (ui.wanted.stars == 5) "MAXTAC DEPLOYED" else ui.wanted.phase.displayName,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (ui.bossName.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .width(240.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(CyberBgDark)
                        .border(1.dp, CyberRed, RoundedCornerShape(6.dp))
                        .padding(6.dp)
                ) {
                    Text(ui.bossName, color = CyberRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    LinearProgressIndicator(
                        progress = { ui.bossHealthRatio },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = CyberRed,
                        trackColor = Color.DarkGray
                    )
                }
            }

            if (ui.scannerActive && ui.scannedTarget != null) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xDD001D26))
                        .border(1.dp, CyberCyan, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "SCAN: ${ui.scannedTarget.label} (${ui.scannedTarget.distanceMeters}m)",
                        color = CyberCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(ui.scannedTarget.subLabel, color = Color.White, fontSize = 11.sp)
                }
            }

            if (ui.statusToast.isNotEmpty()) {
                Text(
                    text = ui.statusToast,
                    color = CyberYellow,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(CyberBgDark)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // TOP-RIGHT: Live Mini-Map, World Clock, Weather, District, Active Mission & Quick Menu Buttons
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyberBgDark)
                        .border(1.dp, CyberCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "יום ${ui.clock.dayCount} • ${ui.clock.formattedTime()} • ${ui.clock.weather.displayName}",
                        color = CyberCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = ui.currentDistrict.displayName,
                        color = Color.White,
                        fontSize = 11.sp
                    )
                }

                // Radar Mini-Map
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xDD040812))
                        .border(1.5.dp, CyberCyan, RoundedCornerShape(10.dp))
                        .clickable { controller.openGangsAndMapModal() }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawLine(Color(0x3300E5FF), Offset(cx, 0f), Offset(cx, size.height), 1f)
                        drawLine(Color(0x3300E5FF), Offset(0f, cy), Offset(size.width, cy), 1f)

                        for (blip in ui.minimapBlips) {
                            val bx = (cx + blip.relX * (cx - 6f)).coerceIn(4f, size.width - 4f)
                            val by = (cy + blip.relZ * (cy - 6f)).coerceIn(4f, size.height - 4f)
                            val col = parseComposeColor(blip.colorHex)
                            drawCircle(color = col, radius = blip.sizeDp, center = Offset(bx, by))
                        }
                        drawCircle(color = Color.White, radius = 4.5f, center = Offset(cx, cy))
                    }
                    Text(
                        text = "MAP",
                        color = CyberCyan,
                        fontSize = 9.sp,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp)
                    )
                }
            }

            // Active Mission Pill
            ui.activeMission?.let { m ->
                Column(
                    modifier = Modifier
                        .width(210.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xDD1A1400))
                        .border(1.dp, CyberYellow, RoundedCornerShape(8.dp))
                        .padding(7.dp)
                ) {
                    Text(m.def.title, color = CyberYellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "התקדמות: ${m.progress}/${m.def.targetCount} • זמן: ${m.remainingTimeSec.toInt()}s",
                        color = Color.White,
                        fontSize = 10.sp
                    )
                }
            }

            // Quick Access Buttons
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactCyberButton("Ripperdoc", CyberCyan) { controller.openRipperdocModal() }
                CompactCyberButton("חנויות", CyberYellow) { controller.openVendorModal() }
                CompactCyberButton("כנופיות/מפה", CyberPink) { controller.openGangsAndMapModal() }
            }
        }

        // CONTEXTUAL INTERACTION PROMPTS
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (ui.scannerActive) 74.dp else 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ui.nearbyRipperdoc?.let { clinic ->
                Button(
                    onClick = { controller.openRipperdocModal(clinic) },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = Color.Black)
                ) {
                    Text("כניסה לריפדוק: ${clinic.name}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            ui.nearbyVendor?.let { shop ->
                Button(
                    onClick = { controller.openVendorModal(shop) },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberYellow, contentColor = Color.Black)
                ) {
                    Text("פתיחת חנות: ${shop.name}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (ui.canEnterVehicle || ui.inVehicle) {
                Button(
                    onClick = { controller.toggleEnterExitVehicle() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (ui.inVehicle) CyberPink else CyberGreen,
                        contentColor = Color.Black
                    )
                ) {
                    Text(
                        if (ui.inVehicle) "יציאה מ-${ui.currentVehicleName}" else "כניסה ל-${ui.nearbyVehicleName}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // SCANNER QUICKHACK BAR
        if (ui.scannerActive) {
            LazyRow(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp, start = 150.dp, end = 170.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xE602121A))
                    .border(1.dp, CyberCyan, RoundedCornerShape(10.dp))
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(QuickhackType.entries) { qh ->
                    val enoughRam = ui.ram >= qh.ramCost
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (enoughRam) Color(0xFF0A2E3D) else Color(0xFF1F1F24))
                            .border(1.dp, if (enoughRam) CyberCyan else Color.Gray, RoundedCornerShape(6.dp))
                            .clickable(enabled = enoughRam) { controller.castQuickhack(qh) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(qh.displayName, color = if (enoughRam) Color.White else Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text("RAM ${qh.ramCost} • ${qh.targetHint}", color = CyberCyan, fontSize = 9.sp)
                    }
                }
            }
        }

        // BOTTOM-LEFT: Virtual Movement / Driving Joystick
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp)
        ) {
            VirtualJoystick(
                label = if (ui.inVehicle) "DRIVE" else "MOVE",
                onMove = { x, y ->
                    controller.moveInputX = x
                    controller.moveInputY = y
                }
            )
        }

        // BOTTOM-RIGHT: Combat, Cyberware Abilities, Weapon Info & Speedometer
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (ui.inVehicle) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyberBgDark)
                        .border(1.dp, CyberCyan, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text("${ui.vehicleSpeedKmh} KM/H", color = CyberCyan, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text(ui.currentVehicleName, color = Color.White, fontSize = 11.sp)
                    LinearProgressIndicator(
                        progress = { ui.vehicleHealthRatio },
                        modifier = Modifier.width(120.dp).height(5.dp),
                        color = CyberGreen,
                        trackColor = Color.DarkGray
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    CompactCyberButton(
                        if (ui.scannerActive) "סורק ON" else "סורק",
                        if (ui.scannerActive) CyberCyan else Color.LightGray
                    ) { controller.toggleScanner() }
                    CompactCyberButton(
                        if (ui.sandevistanActive) "SANDY ${ui.sandevistanRemaining.toInt()}s" else "Sandevistan",
                        CyberYellow
                    ) { controller.toggleSandevistan() }
                    CompactCyberButton(
                        if (ui.camoActive) "CAMO ${ui.camoRemaining.toInt()}s" else "Camo",
                        CyberCyan
                    ) { controller.toggleOpticalCamo() }
                    if (ui.faceplateCharges > 0 || ui.wanted.stars > 0) {
                        CompactCyberButton("Faceplate (${ui.faceplateCharges})", CyberPink) {
                            controller.triggerFaceplateReset()
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    CompactCyberButton("קפיצה", Color.White) { controller.jump() }
                    CompactCyberButton("Dash", CyberCyan) { controller.dash() }
                    CompactCyberButton("ריפוי (${ui.healCharges})", CyberGreen) { controller.useHealCharge() }
                    CompactCyberButton("טען", CyberYellow) { controller.reloadWeapon() }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(CyberBgDark)
                            .border(1.dp, CyberPink.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .clickable { controller.cycleWeapon() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        val wName = ui.equippedWeapon?.name ?: "Weapon"
                        val lvlStr = if (ui.weaponUpgradeLevel > 0) " +${ui.weaponUpgradeLevel}" else ""
                        Text("$wName$lvlStr", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        val ammoLine = if (ui.equippedWeapon?.isMelee == true) {
                            "קפא"פ • החלף נשק"
                        } else {
                            "${ui.ammoInMag} / ${ui.ammoReserveCount} • ${ui.equippedAmmoType.displayName}"
                        }
                        Text(
                            text = ammoLine,
                            color = CyberCyan,
                            fontSize = 10.sp,
                            modifier = Modifier.clickable { controller.cycleAmmoType() }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(CyberPink.copy(alpha = 0.85f))
                            .border(2.dp, Color.White, CircleShape)
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val anyPressed = event.changes.any { it.pressed }
                                        controller.firingHeld = anyPressed
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("FIRE", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun HudBar(label: String, ratio: Float, color: Color) {
    Column {
        Text(label, color = Color.White, fontSize = 10.sp)
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = color,
            trackColor = Color(0xFF1A2233)
        )
    }
}

@Composable
fun CompactCyberButton(label: String, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(CyberBgDark)
            .border(1.dp, accent.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        Text(label, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun VirtualJoystick(
    label: String,
    onMove: (Float, Float) -> Unit
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadiusPx = 110f

    Box(
        modifier = Modifier
            .size(124.dp)
            .clip(CircleShape)
            .background(Color(0x77091020))
            .border(2.dp, CyberCyan.copy(alpha = 0.6f), CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    }
                ) { change, dragAmount ->
                    change.consume()
                    val candidate = knobOffset + dragAmount
                    val len = hypot(candidate.x, candidate.y)
                    val clamped = if (len > maxRadiusPx) {
                        Offset(candidate.x / len * maxRadiusPx, candidate.y / len * maxRadiusPx)
                    } else candidate
                    knobOffset = clamped
                    onMove(clamped.x / maxRadiusPx, -clamped.y / maxRadiusPx)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = CyberCyan.copy(alpha = 0.8f),
                radius = 28f,
                center = center + knobOffset
            )
        }
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

fun parseComposeColor(hex: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        CyberCyan
    }
}
