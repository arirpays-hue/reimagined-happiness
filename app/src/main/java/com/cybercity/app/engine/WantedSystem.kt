package com.cybercity.app.engine

import com.cybercity.app.model.WantedPhase
import com.cybercity.app.model.WantedState
import kotlin.math.max
import kotlin.math.min

class WantedSystem {

    var state: WantedState = WantedState()
        private set

    fun addHeat(amount: Float, seenByPolice: Boolean = true) {
        val nextHeat = min(500f, state.heat + amount)
        val stars = heatToStars(nextHeat)
        state = state.copy(
            heat = nextHeat,
            stars = stars,
            phase = if (stars > 0) {
                if (seenByPolice) WantedPhase.COMBAT_PURSUIT else WantedPhase.SEARCHING
            } else WantedPhase.CLEAN,
            timeSinceSeenSec = if (seenByPolice) 0f else state.timeSinceSeenSec,
            maxTacDeployed = state.maxTacDeployed || stars >= 5
        )
    }

    fun reportPublicFire() = addHeat(18f, true)
    fun reportCivilianHit() = addHeat(55f, true)
    fun reportVehicleTheftNearPolice() = addHeat(65f, true)
    fun reportPoliceRam() = addHeat(80f, true)
    fun reportOfficerKill(weight: Int) = addHeat(45f * weight.coerceAtLeast(1), true)
    fun reportAggressiveHack() = addHeat(28f, false)

    fun resetViaFaceplate(): Boolean {
        if (state.stars == 0) return false
        state = WantedState(heat = 0f, stars = 0, phase = WantedPhase.CLEAN, timeSinceSeenSec = 0f, maxTacDeployed = false)
        return true
    }

    fun clearAtGarageOrClinic(): Pair<Boolean, String> {
        if (state.stars == 0) return false to "אין מבוקשות פעילה"
        if (state.stars > 2) return false to "מוסכים ומרפאות מנקים עד 2 כוכבים בלבד (השתמש ב-Faceplate)"
        state = WantedState()
        return true to "המבוקשות אופסה דרך שוחד במערכת המקומית"
    }

    fun update(dt: Float, inPoliceLineOfSight: Boolean, camoActive: Boolean, heatDecayBonus: Float) {
        if (state.stars == 0 && state.heat <= 0f) {
            if (state.phase != WantedPhase.CLEAN) {
                state = WantedState()
            }
            return
        }

        val effectivelySeen = inPoliceLineOfSight && !camoActive
        if (effectivelySeen) {
            state = state.copy(
                phase = WantedPhase.COMBAT_PURSUIT,
                timeSinceSeenSec = 0f
            )
            return
        }

        val nextUnseen = state.timeSinceSeenSec + dt * (1f + heatDecayBonus + if (camoActive) 0.8f else 0f)
        val searchThreshold = 4.5f + state.stars * 1.5f
        val phase = when {
            nextUnseen < searchThreshold -> WantedPhase.SEARCHING
            else -> WantedPhase.COOLDOWN_CLEAR
        }

        val decayRate = if (phase == WantedPhase.COOLDOWN_CLEAR) {
            (22f + state.stars * 4f) * (1f + heatDecayBonus)
        } else {
            4f * (1f + heatDecayBonus)
        }

        val nextHeat = max(0f, state.heat - decayRate * dt)
        val nextStars = heatToStars(nextHeat)
        state = state.copy(
            heat = nextHeat,
            stars = nextStars,
            phase = if (nextStars == 0) WantedPhase.CLEAN else phase,
            timeSinceSeenSec = nextUnseen,
            maxTacDeployed = if (nextStars < 5) false else state.maxTacDeployed
        )
    }

    fun desiredPoliceCount(): Int = when (state.stars) {
        0 -> 0
        1 -> 2
        2 -> 4
        3 -> 5
        4 -> 7
        else -> 8
    }

    fun desiredDroneCount(): Int = when (state.stars) {
        0 -> 0
        1 -> 1
        2 -> 2
        3 -> 2
        4 -> 3
        else -> 3
    }

    fun desiredInterceptorCars(): Int = when {
        state.stars >= 4 -> 2
        state.stars == 3 -> 1
        else -> 0
    }

    private fun heatToStars(heat: Float): Int = when {
        heat >= 410f -> 5
        heat >= 300f -> 4
        heat >= 195f -> 3
        heat >= 100f -> 2
        heat >= 25f -> 1
        else -> 0
    }
}
