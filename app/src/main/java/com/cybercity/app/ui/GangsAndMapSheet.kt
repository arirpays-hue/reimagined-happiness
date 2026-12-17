package com.cybercity.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybercity.app.engine.GameController
import com.cybercity.app.model.*
import kotlin.math.hypot

@Composable
fun GangsAndMapSheet(
    ui: GameUiState,
    controller: GameController
) {
    var activeTab by remember { mutableIntStateOf(0) }

    ModalFrame(
        title = "מפת העיר, כנופיות וחוזי עולם פתוח",
        subtitle = "מחוז נוכחי: ${ui.currentDistrict.displayName} • Street Cred: ${ui.streetCred} (רמה ${ui.playerLevel})",
        credits = ui.credits,
        accent = CyberPink,
        onClose = { controller.closeModal() }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactCyberButton("חוזים ומשימות (Gigs)", if (activeTab == 0) CyberYellow else Color.Gray) { activeTab = 0 }
            CompactCyberButton("כנופיות ומוניטין", if (activeTab == 1) CyberPink else Color.Gray) { activeTab = 1 }
            CompactCyberButton("מפה ונקודות עניין (Fast Travel)", if (activeTab == 2) CyberCyan else Color.Gray) { activeTab = 2 }
        }

        Spacer(Modifier.height(10.dp))

        when (activeTab) {
            0 -> MissionsListTab(ui, controller)
            1 -> GangsReputationTab(ui, controller)
            else -> WorldLocationsTab(ui, controller)
        }
    }
}

@Composable
private fun ColumnScope.MissionsListTab(ui: GameUiState, controller: GameController) {
    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        items(controller.catalog.missions, key = { it.id }) { m ->
            val isCompleted = m.id in ui.completedMissionIds
            val isActive = ui.activeMission?.def?.id == m.id
            val dist = hypot(m.targetX - ui.playerX, m.targetZ - ui.playerZ).toInt()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isActive) Color(0xFF261D04) else Color(0xFF101624))
                    .border(1.dp, if (isActive) CyberYellow else Color.DarkGray, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${m.title} ${if (isCompleted) "✓" else ""}",
                        color = if (isCompleted) CyberGreen else CyberYellow,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(m.description, color = Color.LightGray, fontSize = 11.sp)
                    Text(
                        "תגמול: €\$${m.rewardCredits} (+€\$${m.stealthBonusCredits} התגנבות) • +${m.streetCredReward} SC • מרחק: ${dist}m",
                        color = CyberCyan,
                        fontSize = 10.sp
                    )
                }
                Button(
                    onClick = { controller.acceptMission(m) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isActive) CyberGreen else CyberYellow,
                        contentColor = Color.Black
                    )
                ) {
                    Text(if (isActive) "פעיל" else "קבל חוזה", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.GangsReputationTab(ui: GameUiState, controller: GameController) {
    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(controller.catalog.gangs, key = { it.id }) { gang ->
            val score = ui.gangReputations[gang.id] ?: 0
            val level = controller.gangEngine.getReputationLevel(gang.id)
            val color = parseComposeColor(gang.colorHex)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF101624))
                    .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(gang.name, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        "${level.displayName} ($score)",
                        color = if (level.isHostileOnSight) CyberRed else CyberGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
                Text("טריטוריה: ${gang.district.displayName} • ${gang.style}", color = Color.White, fontSize = 11.sp)
                Text("הטבת מוניטין: ${gang.perkDescription}", color = CyberCyan, fontSize = 10.sp)
                Spacer(Modifier.height(5.dp))
                LinearProgressIndicator(
                    progress = { ((score + 100f) / 200f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = color,
                    trackColor = Color.DarkGray
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.WorldLocationsTab(ui: GameUiState, controller: GameController) {
    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        item {
            Text("מרפאות Ripperdocs:", color = CyberCyan, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        items(controller.catalog.ripperdocs, key = { it.id }) { clinic ->
            val dist = hypot(clinic.x - ui.playerX, clinic.z - ui.playerZ).toInt()
            LocationRow(
                name = clinic.name,
                subtitle = "${clinic.district.displayName} • ${clinic.specialty} • ${dist}m",
                accent = parseComposeColor(clinic.colorHex),
                onMark = { controller.setWaypointOrFastTravel(clinic.x, clinic.z, clinic.name, false) },
                onTravel = { controller.setWaypointOrFastTravel(clinic.x, clinic.z, clinic.name, true) }
            )
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text("חנויות, שוק שחור ומוסכים:", color = CyberYellow, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        items(controller.catalog.vendors, key = { it.id }) { shop ->
            val dist = hypot(shop.x - ui.playerX, shop.z - ui.playerZ).toInt()
            LocationRow(
                name = shop.name,
                subtitle = "${shop.type.displayName} • ${shop.district.displayName} • ${dist}m",
                accent = parseComposeColor(shop.colorHex),
                onMark = { controller.setWaypointOrFastTravel(shop.x, shop.z, shop.name, false) },
                onTravel = { controller.setWaypointOrFastTravel(shop.x, shop.z, shop.name, true) }
            )
        }
    }
}

@Composable
private fun LocationRow(
    name: String,
    subtitle: String,
    accent: Color,
    onMark: () -> Unit,
    onTravel: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF101624))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(subtitle, color = Color.LightGray, fontSize = 10.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactCyberButton("סמן יעד", CyberYellow, onMark)
            CompactCyberButton("Fast Travel", CyberCyan, onTravel)
        }
    }
}
