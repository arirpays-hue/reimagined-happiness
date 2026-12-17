package com.cybercity.app.engine

import com.cybercity.app.model.*

class GangAndReputationEngine(
    val gangsById: Map<GangId, GangDef>
) {
    val reputationScores: MutableMap<GangId, Int> = mutableMapOf(
        GangId.STREET_PUNKS to 5,
        GangId.CHROME_BRUISERS to -15,
        GangId.NET_SYNDICATE to 0,
        GangId.NCPD_CORP to 0
    )

    var streetCred: Int = 20
        private set

    var playerLevel: Int = 1
        private set

    fun loadFromSnapshot(snapshot: SaveSnapshot) {
        reputationScores.clear()
        reputationScores.putAll(snapshot.gangReputations)
        streetCred = snapshot.streetCred
        playerLevel = snapshot.playerLevel
    }

    fun getReputationScore(gangId: GangId): Int = reputationScores[gangId] ?: 0

    fun getReputationLevel(gangId: GangId): ReputationLevel {
        val score = getReputationScore(gangId)
        return when {
            score <= -35 -> ReputationLevel.HOSTILE
            score < -5 -> ReputationLevel.UNFRIENDLY
            score < 25 -> ReputationLevel.NEUTRAL
            score < 60 -> ReputationLevel.FRIENDLY
            else -> ReputationLevel.ALLIED
        }
    }

    fun adjustReputation(gangId: GangId, delta: Int) {
        if (gangId == GangId.NONE) return
        val next = (getReputationScore(gangId) + delta).coerceIn(-100, 100)
        reputationScores[gangId] = next
    }

    fun addStreetCred(amount: Int): Boolean {
        streetCred += amount
        val newLevel = 1 + (streetCred / 60)
        val leveledUp = newLevel > playerLevel
        playerLevel = newLevel
        return leveledUp
    }

    fun isGangHostileInTerritory(gangId: GangId): Boolean {
        if (gangId == GangId.NONE || gangId == GangId.NCPD_CORP) return false
        return getReputationLevel(gangId).isHostileOnSight
    }

    fun getVendorDiscount(gangId: GangId): Float {
        return getReputationLevel(gangId).discountPercent
    }

    fun getDistrictControllingGang(district: DistrictId): GangId {
        return gangsById.values.firstOrNull { it.district == district }?.id ?: GangId.NONE
    }
}
