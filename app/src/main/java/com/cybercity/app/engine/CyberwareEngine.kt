package com.cybercity.app.engine

import com.cybercity.app.model.*
import kotlin.math.min

class CyberwareEngine(
    private val cyberwareById: Map<String, CyberwareDef>
) {
    val equipped: MutableMap<CyberwareSlot, CyberwareDef> = mutableMapOf()
    val ownedIds: MutableSet<String> = mutableSetOf()

    fun loadFromSnapshot(snapshot: SaveSnapshot) {
        ownedIds.clear()
        ownedIds.addAll(snapshot.ownedCyberwareIds)
        equipped.clear()
        snapshot.equippedCyberware.forEach { (slot, id) ->
            cyberwareById[id]?.let { equipped[slot] = it }
        }
    }

    fun getCapacityMax(playerLevel: Int, streetCred: Int): Int {
        return 60 + (playerLevel - 1) * 8 + (streetCred / 25) * 4
    }

    fun getCapacityUsed(): Int {
        return equipped.values.sumOf { it.capacityCost }
    }

    fun canInstall(implant: CyberwareDef, playerLevel: Int, streetCred: Int): Pair<Boolean, String> {
        val currentInSlot = equipped[implant.slot]
        val currentUsed = getCapacityUsed()
        val projectedUsed = currentUsed - (currentInSlot?.capacityCost ?: 0) + implant.capacityCost
        val maxCap = getCapacityMax(playerLevel, streetCred)
        if (projectedUsed > maxCap) {
            return false to "חריגה מ-Cyberware Capacity ($projectedUsed / $maxCap)"
        }
        return true to "זמין להתקנה ($projectedUsed / $maxCap)"
    }

    fun equipImplant(implant: CyberwareDef, playerLevel: Int, streetCred: Int): Pair<Boolean, String> {
        val (ok, msg) = canInstall(implant, playerLevel, streetCred)
        if (!ok) return false to msg
        ownedIds.add(implant.id)
        equipped[implant.slot] = implant
        return true to "הותקן שתל ${implant.name} (${implant.slot.displayName})"
    }

    fun unequipSlot(slot: CyberwareSlot): Boolean {
        return equipped.remove(slot) != null
    }

    fun computeStats(playerLevel: Int, streetCred: Int, activeBuffs: List<ActiveBuff>): PlayerStats {
        var maxHealth = 140 + (playerLevel - 1) * 10
        var armor = 15
        var maxRam = 10
        var ramRegen = 1.0f
        var moveSpeed = 7.2f
        var doubleJump = false
        var timeDilation = 1.0f
        var sandevistanDur = 0f
        var camoDur = 0f
        var heatDecay = 0f
        var faceplateCharges = 0
        var meleeMult = 1.0f
        var critChance = 0.08f
        var healBonus = 0

        for (cw in equipped.values) {
            maxHealth += cw.healthBonus
            armor += cw.armorBonus
            maxRam += cw.maxRamBonus
            ramRegen += cw.ramRegenBonus
            moveSpeed += cw.speedBonus
            if (cw.doubleJump) doubleJump = true
            if (cw.timeDilationFactor < timeDilation) {
                timeDilation = cw.timeDilationFactor
                sandevistanDur = maxOf(sandevistanDur, cw.sandevistanDuration)
            }
            camoDur = maxOf(camoDur, cw.camoDuration)
            heatDecay += cw.heatDecayBonus
            faceplateCharges += cw.faceplateCharges
            meleeMult += cw.meleeDamageBonus
            critChance += cw.critChanceBonus
            healBonus += cw.healBonus
        }

        for (buff in activeBuffs) {
            moveSpeed += buff.speedBonus
            armor += buff.armorBonus
        }

        return PlayerStats(
            maxHealth = maxHealth,
            armorRating = armor,
            maxRam = maxRam,
            ramRegenPerSec = ramRegen,
            moveSpeed = moveSpeed,
            doubleJumpEnabled = doubleJump,
            timeDilationFactor = timeDilation,
            sandevistanDuration = sandevistanDur,
            camoDuration = camoDur,
            heatDecayBonus = heatDecay,
            maxFaceplateCharges = faceplateCharges,
            meleeDamageMultiplier = meleeMult,
            critChance = min(0.75f, critChance),
            healBonus = healBonus,
            cyberwareCapacityMax = getCapacityMax(playerLevel, streetCred),
            cyberwareCapacityUsed = getCapacityUsed()
        )
    }

    fun toSnapshotMap(): Map<CyberwareSlot, String> = equipped.mapValues { it.value.id }
}
