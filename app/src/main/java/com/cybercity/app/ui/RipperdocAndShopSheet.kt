package com.cybercity.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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

@Composable
fun RipperdocSheet(
    ui: GameUiState,
    controller: GameController
) {
    val clinic = ui.selectedClinic ?: controller.catalog.ripperdocs.first()
    var selectedSlot by remember { mutableStateOf<CyberwareSlot?>(null) }
    val availableImplants = remember(clinic.id, selectedSlot) {
        controller.economy.getAvailableImplantsForClinic(clinic)
            .filter { selectedSlot == null || it.slot == selectedSlot }
    }
    val discountPct = (controller.gangEngine.getVendorDiscount(clinic.gangId) * 100).toInt()

    ModalFrame(
        title = "מרפאת RIPPERDOC: ${clinic.name}",
        subtitle = "${clinic.district.displayName} • ${clinic.specialty} • Tier ${clinic.trustTier} • הנחת מוניטין: $discountPct%",
        credits = ui.credits,
        accent = CyberCyan,
        onClose = { controller.closeModal() }
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(controller.catalog.ripperdocs) { c ->
                CompactCyberButton(
                    label = c.name,
                    accent = if (c.id == clinic.id) CyberCyan else Color.Gray
                ) { controller.openRipperdocModal(c) }
            }
        }

        Spacer(Modifier.height(6.dp))

        val used = ui.stats.cyberwareCapacityUsed
        val maxCap = ui.stats.cyberwareCapacityMax
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0E1626))
                .padding(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Cyberware Capacity: $used / $maxCap", color = CyberCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("HP ${ui.stats.maxHealth} | ARM ${ui.stats.armorRating} | RAM ${ui.stats.maxRam}", color = Color.White, fontSize = 11.sp)
            }
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { (used.toFloat() / maxCap.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(7.dp),
                color = if (used > maxCap * 0.85f) CyberPink else CyberCyan,
                trackColor = Color.DarkGray
            )
        }

        Spacer(Modifier.height(8.dp))

        // All 11 Cyberware Slots Filter Row
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            item {
                SlotChip("הכל (11)", selectedSlot == null, equippedName = null) { selectedSlot = null }
            }
            items(CyberwareSlot.entries) { slot ->
                val eq = ui.equippedCyberware[slot]
                SlotChip(
                    label = slot.displayName,
                    selected = selectedSlot == slot,
                    equippedName = eq?.name
                ) { selectedSlot = slot }
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(availableImplants, key = { it.id }) { cw ->
                val isEquipped = ui.equippedCyberware[cw.slot]?.id == cw.id
                val totalPrice = controller.economy.getImplantTotalPrice(cw, clinic)
                val (canCap, capMsg) = controller.cyberwareEngine.canInstall(cw, ui.playerLevel, ui.streetCred)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isEquipped) Color(0xFF0B2A33) else Color(0xFF101522))
                        .border(1.dp, if (isEquipped) CyberGreen else CyberCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "${cw.name}  [Tier ${cw.tier} • ${cw.slot.displayName}]",
                            color = if (cw.tier >= 4) CyberYellow else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(cw.description, color = Color.LightGray, fontSize = 11.sp)
                        Text(
                            text = "עומס Capacity: ${cw.capacityCost} • $capMsg",
                            color = if (canCap) CyberCyan else CyberRed,
                            fontSize = 10.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (isEquipped) {
                        Button(
                            onClick = { controller.unequipImplantSlot(cw.slot) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.DarkGray)
                        ) {
                            Text("הסר", fontSize = 11.sp)
                        }
                    } else {
                        Button(
                            onClick = { controller.installImplant(cw) },
                            enabled = canCap && ui.credits >= totalPrice,
                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = Color.Black)
                        ) {
                            Text("התקן €\$$totalPrice", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VendorShopSheet(
    ui: GameUiState,
    controller: GameController
) {
    val vendor = ui.selectedVendor ?: controller.catalog.vendors.first()
    val discountPct = (controller.gangEngine.getVendorDiscount(vendor.gangId) * 100).toInt()

    ModalFrame(
        title = "${vendor.type.displayName}: ${vendor.name}",
        subtitle = "${vendor.district.displayName} • ${vendor.description} • הנחת כנופיה: $discountPct%",
        credits = ui.credits,
        accent = CyberYellow,
        onClose = { controller.closeModal() }
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(controller.catalog.vendors) { v ->
                CompactCyberButton(
                    label = v.name,
                    accent = if (v.id == vendor.id) CyberYellow else Color.Gray
                ) { controller.openVendorModal(v) }
            }
        }

        Spacer(Modifier.height(8.dp))

        when (vendor.type) {
            VendorType.WEAPON_DEALER -> WeaponDealerContent(ui, vendor, controller)
            VendorType.VEHICLE_GARAGE -> VehicleGarageContent(ui, vendor, controller)
            VendorType.STREET_VENDOR -> StreetVendorContent(ui, vendor, controller)
            VendorType.RIPPERDOC -> Text("פתח את מסך ה-Ripperdoc להתקנת שתלים.", color = CyberCyan)
        }
    }
}

@Composable
private fun ColumnScope.WeaponDealerContent(ui: GameUiState, vendor: VendorDef, controller: GameController) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(AmmoType.entries) { ammo ->
            CompactCyberButton("קנה תחמושת ${ammo.displayName}", CyberCyan) {
                controller.buyAmmoAtVendor(ammo)
            }
        }
    }

    Spacer(Modifier.height(8.dp))

    val currentEq = ui.equippedWeapon
    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        items(controller.catalog.weapons, key = { it.id }) { w ->
            val owned = w.id in ui.ownedWeaponIds
            val lvl = ui.weaponUpgradeLevels[w.id] ?: 0
            val cost = controller.economy.getDiscountedPrice(w.price, vendor.gangId)
            val dmgDiff = if (currentEq != null) w.damage - currentEq.damage else 0
            val diffText = when {
                dmgDiff > 0 -> "(+$dmgDiff נזק מהנוכחי)"
                dmgDiff < 0 -> "($dmgDiff נזק)"
                else -> ""
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF101624))
                    .border(1.dp, parseComposeColor(w.rarity.colorHex).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${w.name}${if (lvl > 0) " +$lvl" else ""}  [${w.rarity.displayName}]",
                        color = parseComposeColor(w.rarity.colorHex),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        "נזק: ${w.damage} $diffText • קצב: ${w.fireRate}/s • תחמושת: ${w.ammoType.displayName}",
                        color = Color.White,
                        fontSize = 11.sp
                    )
                    Text(w.description, color = Color.LightGray, fontSize = 10.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (owned) {
                        Button(
                            onClick = { controller.upgradeWeaponAtVendor(w) },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = Color.Black)
                        ) {
                            Text("שדרג +1", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { controller.buyOrEquipWeapon(w) },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberGreen, contentColor = Color.Black)
                        ) {
                            Text(if (ui.equippedWeapon?.id == w.id) "מצויד" else "צייד", fontSize = 11.sp)
                        }
                    } else {
                        Button(
                            onClick = { controller.buyOrEquipWeapon(w) },
                            enabled = ui.credits >= cost,
                            colors = ButtonDefaults.buttonColors(containerColor = CyberYellow, contentColor = Color.Black)
                        ) {
                            Text("קנה €\$$cost", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.VehicleGarageContent(ui: GameUiState, vendor: VendorDef, controller: GameController) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        CompactCyberButton("תקן רכב (€\$220)", CyberGreen) { controller.repairVehicleAtGarage() }
        CompactCyberButton("שפר מנוע (€\$750)", CyberCyan) { controller.tuneVehicleAtGarage(false) }
        CompactCyberButton("שפר שריון (€\$750)", CyberYellow) { controller.tuneVehicleAtGarage(true) }
        CompactCyberButton("נקה מבוקשות (1-2★)", CyberPink) { controller.clearWantedAtGarage() }
    }

    Spacer(Modifier.height(8.dp))

    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        items(controller.catalog.vehicles, key = { it.id }) { v ->
            val owned = v.id in ui.ownedVehicleIds
            val cost = controller.economy.getDiscountedPrice(v.price, vendor.gangId)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF101624))
                    .border(1.dp, parseComposeColor(v.colorHex).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${v.name} (${v.type.displayName})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("מהירות: ${(v.maxSpeed * 3.6f).toInt()} קמ"ש • HP: ${v.maxHealth} • שריון: ${v.armor}", color = CyberCyan, fontSize = 11.sp)
                    Text(v.description, color = Color.LightGray, fontSize = 10.sp)
                }
                Button(
                    onClick = { controller.buyOrSummonVehicle(v) },
                    enabled = owned || ui.credits >= cost,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (owned) CyberGreen else CyberYellow,
                        contentColor = Color.Black
                    )
                ) {
                    Text(if (owned) "שגר לרחוב" else "קנה €\$$cost", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.StreetVendorContent(ui: GameUiState, vendor: VendorDef, controller: GameController) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CompactCyberButton("2 ערכות ריפוי (€\$240)", CyberGreen) { controller.buyHealAtVendor() }
        CompactCyberButton("משקה Synth-Boost (+מהירות)", CyberCyan) {
            controller.buyBuffAtVendor("Synth-Boost", 180, 0f, 1.8f, 0)
        }
        CompactCyberButton("מנת Combat-Stim (+25% נזק)", CyberPink) {
            controller.buyBuffAtVendor("Combat-Stim", 260, 0.25f, 0f, 20)
        }
        if (ui.lootInventory.isNotEmpty()) {
            CompactCyberButton("מכור הכל (${ui.lootInventory.size})", CyberYellow) { controller.sellAllLoot() }
        }
    }

    Spacer(Modifier.height(10.dp))
    Text("שלל למכירה (${ui.lootInventory.size} פריטים):", color = CyberYellow, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    Spacer(Modifier.height(4.dp))

    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (ui.lootInventory.isEmpty()) {
            item {
                Text("אין כרגע שלל בתיק. חסל אויבים ואסוף שלל מהקרקע כדי להמיר ל-€$.", color = Color.LightGray, fontSize = 12.sp)
            }
        } else {
            items(ui.lootInventory, key = { it.id }) { loot ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF101624))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(loot.name, color = parseComposeColor(loot.rarity.colorHex), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(loot.category, color = Color.LightGray, fontSize = 10.sp)
                    }
                    Button(
                        onClick = { controller.sellLoot(loot) },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberGreen, contentColor = Color.Black)
                    ) {
                        Text("מכור +€\$${loot.sellValue}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotChip(label: String, selected: Boolean, equippedName: String?, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) Color(0xFF0A3342) else Color(0xFF121826))
            .border(1.dp, if (selected) CyberCyan else Color.DarkGray, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (selected) CyberCyan else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        if (equippedName != null) {
            Text(equippedName, color = CyberGreen, fontSize = 9.sp)
        }
    }
}

@Composable
fun ModalFrame(
    title: String,
    subtitle: String,
    credits: Int,
    accent: Color,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC04060D))
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xF5090E1A))
                .border(1.5.dp, accent, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = accent, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    Text(subtitle, color = Color.LightGray, fontSize = 11.sp)
                }
                Text("€\$$credits", color = CyberYellow, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 12.dp))
                Button(
                    onClick = onClose,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberPink, contentColor = Color.White)
                ) {
                    Text("סגור", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}
