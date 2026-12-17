package com.cybercity.app.engine

import com.cybercity.app.data.GameCatalog
import com.cybercity.app.model.*
import kotlin.math.roundToInt

class EconomyAndVendorEngine(
    private val catalog: GameCatalog,
    private val cyberwareEngine: CyberwareEngine,
    private val gangEngine: GangAndReputationEngine,
    private val wantedSystem: WantedSystem
) {
    var credits: Int = 2500
        private set

    val ownedWeaponIds: MutableSet<String> = mutableSetOf("w_unity", "w_katana")
    val weaponUpgradeLevels: MutableMap<String, Int> = mutableMapOf()
    val ownedVehicleIds: MutableSet<String> = mutableSetOf("v_galena")
    val lootInventory: MutableList<LootItem> = mutableListOf()
    val ammoReserve: MutableMap<AmmoType, Int> = mutableMapOf(
        AmmoType.STANDARD to 180,
        AmmoType.ARMOR_PIERCING to 40,
        AmmoType.SHOCK to 30,
        AmmoType.EXPLOSIVE to 16
    )
    var healCharges: Int = 4
    val activeBuffs: MutableList<ActiveBuff> = mutableListOf()
    val notices: MutableList<TransactionNotice> = mutableListOf()
    private var noticeSeq = 1L

    fun loadFromSnapshot(snapshot: SaveSnapshot) {
        credits = snapshot.credits
        ownedWeaponIds.clear()
        ownedWeaponIds.addAll(snapshot.ownedWeaponIds)
        weaponUpgradeLevels.clear()
        weaponUpgradeLevels.putAll(snapshot.weaponUpgradeLevels)
        ownedVehicleIds.clear()
        ownedVehicleIds.addAll(snapshot.ownedVehicleIds)
        lootInventory.clear()
        lootInventory.addAll(snapshot.lootInventory)
        ammoReserve.clear()
        ammoReserve.putAll(snapshot.ammoReserve)
        healCharges = snapshot.healCharges
    }

    fun addCredits(amount: Int, reason: String) {
        if (amount <= 0) return
        credits += amount
        pushNotice("+€\$$amount ($reason)", true)
    }

    fun spendCredits(amount: Int, reason: String): Boolean {
        if (amount < 0) return false
        if (credits < amount) {
            pushNotice("אין מספיק כסף: חסר €\$${amount - credits}", false)
            return false
        }
        credits -= amount
        pushNotice("-€\$$amount ($reason)", false)
        return true
    }

    fun pushNotice(text: String, positive: Boolean) {
        notices.add(0, TransactionNotice(noticeSeq++, text, positive))
        if (notices.size > 5) {
            notices.removeAt(notices.lastIndex)
        }
    }

    fun updateTimers(dt: Float) {
        for (i in notices.indices.reversed()) {
            val n = notices[i]
            val rem = n.remainingSec - dt
            if (rem <= 0f) notices.removeAt(i) else notices[i] = n.copy(remainingSec = rem)
        }
        for (i in activeBuffs.indices.reversed()) {
            val b = activeBuffs[i]
            val rem = b.remainingSec - dt
            if (rem <= 0f) activeBuffs.removeAt(i) else activeBuffs[i] = b.copy(remainingSec = rem)
        }
    }

    fun getImplantTotalPrice(implant: CyberwareDef, clinic: RipperdocClinicDef): Int {
        val alreadyOwned = implant.id in cyberwareEngine.ownedIds
        val base = if (alreadyOwned) (implant.price * 0.15f) else implant.price.toFloat()
        val withFee = base * (1f + clinic.installFeePercent)
        val discount = gangEngine.getVendorDiscount(clinic.gangId)
        return (withFee * (1f - discount)).roundToInt().coerceAtLeast(50)
    }

    fun getAvailableImplantsForClinic(clinic: RipperdocClinicDef): List<CyberwareDef> {
        return catalog.cyberware.filter { cw ->
            cw.tier <= clinic.trustTier && (cw.exclusiveClinicId.isEmpty() || cw.exclusiveClinicId == clinic.id)
        }.sortedWith(compareBy<CyberwareDef> { it.slot.ordinal }.thenBy { it.tier })
    }

    fun installCyberwareAtClinic(implant: CyberwareDef, clinic: RipperdocClinicDef): Pair<Boolean, String> {
        if (implant.tier > clinic.trustTier) {
            return false to "מרפאה זו תומכת עד Tier ${clinic.trustTier}"
        }
        val (capOk, capMsg) = cyberwareEngine.canInstall(implant, gangEngine.playerLevel, gangEngine.streetCred)
        if (!capOk) return false to capMsg

        val totalCost = getImplantTotalPrice(implant, clinic)
        if (!spendCredits(totalCost, "השתלת ${implant.name}")) {
            return false to "אין מספיק €\$ (נדרש €\$$totalCost)"
        }
        val (ok, msg) = cyberwareEngine.equipImplant(implant, gangEngine.playerLevel, gangEngine.streetCred)
        if (ok) {
            gangEngine.adjustReputation(clinic.gangId, 2)
        }
        return ok to msg
    }

    fun getDiscountedPrice(basePrice: Int, gangId: GangId): Int {
        val discount = gangEngine.getVendorDiscount(gangId)
        return (basePrice * (1f - discount)).roundToInt().coerceAtLeast(10)
    }

    fun buyWeapon(weapon: WeaponDef, vendor: VendorDef): Pair<Boolean, String> {
        if (weapon.id in ownedWeaponIds) return false to "הנשק כבר בבעלותך"
        val cost = getDiscountedPrice(weapon.price, vendor.gangId)
        if (!spendCredits(cost, weapon.name)) return false to "נדרש €\$$cost"
        ownedWeaponIds.add(weapon.id)
        gangEngine.adjustReputation(vendor.gangId, 2)
        return true to "נרכש נשק ${weapon.name}"
    }

    fun upgradeWeapon(weapon: WeaponDef, vendor: VendorDef): Pair<Boolean, String> {
        if (weapon.id !in ownedWeaponIds) return false to "יש לרכוש את הנשק תחילה"
        val currentLvl = weaponUpgradeLevels[weapon.id] ?: 0
        if (currentLvl >= 5) return false to "הנשק כבר בשדרוג מקסימלי (+5)"
        val cost = getDiscountedPrice((weapon.price * 0.45f * (currentLvl + 1)).roundToInt(), vendor.gangId)
        if (!spendCredits(cost, "שדרוג ${weapon.name} +${currentLvl + 1}")) return false to "נדרש €\$$cost"
        weaponUpgradeLevels[weapon.id] = currentLvl + 1
        return true to "${weapon.name} שודרג לרמה +${currentLvl + 1}"
    }

    fun buyAmmoPack(ammoType: AmmoType, vendor: VendorDef): Pair<Boolean, String> {
        val (qty, baseCost) = when (ammoType) {
            AmmoType.STANDARD -> 60 to 150
            AmmoType.ARMOR_PIERCING -> 40 to 320
            AmmoType.SHOCK -> 35 to 380
            AmmoType.EXPLOSIVE -> 18 to 520
        }
        val cost = getDiscountedPrice(baseCost, vendor.gangId)
        if (!spendCredits(cost, "תחמושת ${ammoType.displayName}")) return false to "נדרש €\$$cost"
        ammoReserve[ammoType] = (ammoReserve[ammoType] ?: 0) + qty
        return true to "נוספו $qty כדורי ${ammoType.displayName}"
    }

    fun buyHealPack(vendor: VendorDef): Pair<Boolean, String> {
        val cost = getDiscountedPrice(240, vendor.gangId)
        if (!spendCredits(cost, "2 ערכות ריפוי")) return false to "נדרש €\$$cost"
        healCharges = (healCharges + 2).coerceAtMost(12)
        return true to "נוספו 2 ערכות ריפוי (סה״כ $healCharges)"
    }

    fun buyBuffConsumable(name: String, baseCost: Int, damageBonus: Float, speedBonus: Float, armorBonus: Int, vendor: VendorDef): Pair<Boolean, String> {
        val cost = getDiscountedPrice(baseCost, vendor.gangId)
        if (!spendCredits(cost, name)) return false to "נדרש €\$$cost"
        activeBuffs.add(ActiveBuff(name = name, damageBonus = damageBonus, speedBonus = speedBonus, armorBonus = armorBonus, remainingSec = 45f))
        return true to "הופעל חיזוק $name ל-45 שניות"
    }

    fun buyVehicle(vehicle: VehicleDef, vendor: VendorDef): Pair<Boolean, String> {
        if (vehicle.id in ownedVehicleIds) return false to "הרכב כבר בבעלותך"
        val cost = getDiscountedPrice(vehicle.price, vendor.gangId)
        if (!spendCredits(cost, "רכב ${vehicle.name}")) return false to "נדרש €\$$cost"
        ownedVehicleIds.add(vehicle.id)
        gangEngine.adjustReputation(vendor.gangId, 3)
        return true to "נרכש רכב ${vehicle.name} ושוגר למוסך!"
    }

    fun payGarageClearWanted(vendor: VendorDef): Pair<Boolean, String> {
        val stars = wantedSystem.state.stars
        if (stars == 0) return false to "אין מבוקשות פעילה"
        if (stars > 2) return false to "מוסך מנקה רק עד 2 כוכבים"
        val cost = getDiscountedPrice(stars * 450, vendor.gangId)
        if (!spendCredits(cost, "ניקוי מבוקשות")) return false to "נדרש €\$$cost"
        return wantedSystem.clearAtGarageOrClinic()
    }

    fun addLootItem(item: LootItem) {
        lootInventory.add(item)
    }

    fun sellLootItem(item: LootItem): Pair<Boolean, String> {
        if (!lootInventory.remove(item)) return false to "הפריט לא נמצא"
        addCredits(item.sellValue, "מכירת ${item.name}")
        return true to "נמכר ${item.name} ב-€\$${item.sellValue}"
    }

    fun sellAllLoot(): Pair<Boolean, String> {
        if (lootInventory.isEmpty()) return false to "אין שלל למכירה"
        val total = lootInventory.sumOf { it.sellValue }
        val count = lootInventory.size
        lootInventory.clear()
        addCredits(total, "מכירת $count פריטי שלל")
        return true to "נמכרו $count פריטים ב-€\$$total"
    }
}
