package com.cybercity.app.engine

import com.cybercity.app.model.*
import kotlin.math.hypot
import kotlin.random.Random

class WorldClockAndMissionEngine(
    val allMissions: List<MissionDef>
) {
    var clock: WorldClockState = WorldClockState()
        private set

    var activeMission: ActiveMissionState? = null
        private set

    val completedMissionIds: MutableSet<String> = mutableSetOf()
    private var weatherTimer = 65f
    private var streetEncounterTimer = 35f

    fun loadFromSnapshot(snapshot: SaveSnapshot) {
        completedMissionIds.clear()
        completedMissionIds.addAll(snapshot.completedMissionIds)
        clock = clock.copy(hourFloat = snapshot.worldHour, dayCount = snapshot.worldDay)
    }

    fun startMission(mission: MissionDef, onSpawnObjectives: (MissionDef) -> Unit): Pair<Boolean, String> {
        activeMission = ActiveMissionState(def = mission)
        onSpawnObjectives(mission)
        return true to "הופעל חוזה: ${mission.title}"
    }

    fun abandonMission() {
        activeMission = null
    }

    fun recordMissionProgress(
        delta: Int = 1,
        onMissionCompleted: (MissionDef, Int, Int) -> Unit
    ) {
        val current = activeMission ?: return
        val nextProg = current.progress + delta
        if (nextProg >= current.def.targetCount) {
            val stealthBonus = if (!current.alertedEnemy) current.def.stealthBonusCredits else 0
            completedMissionIds.add(current.def.id)
            activeMission = null
            onMissionCompleted(current.def, current.def.rewardCredits + stealthBonus, current.def.streetCredReward)
        } else {
            activeMission = current.copy(progress = nextProg)
        }
    }

    fun markMissionAlerted() {
        val current = activeMission ?: return
        if (!current.alertedEnemy) {
            activeMission = current.copy(alertedEnemy = true)
        }
    }

    fun update(
        dt: Float,
        playerX: Float,
        playerZ: Float,
        inVehicle: Boolean,
        onMissionCompleted: (MissionDef, Int, Int) -> Unit,
        onMissionFailed: (String) -> Unit,
        onSpawnStreetEncounter: (Float, Float) -> Unit
    ) {
        // 1 game hour per ~35 real seconds
        var nextHour = clock.hourFloat + dt * (1f / 35f)
        var nextDay = clock.dayCount
        if (nextHour >= 24f) {
            nextHour -= 24f
            nextDay++
        }
        weatherTimer -= dt
        val nextWeather = if (weatherTimer <= 0f) {
            weatherTimer = 55f + Random.nextFloat() * 45f
            WeatherType.entries[Random.nextInt(WeatherType.entries.size)]
        } else clock.weather

        clock = WorldClockState(hourFloat = nextHour, dayCount = nextDay, weather = nextWeather)

        // Dynamic street encounters (gang shootouts / loot ambushes)
        streetEncounterTimer -= dt
        if (streetEncounterTimer <= 0f) {
            streetEncounterTimer = 42f + Random.nextFloat() * 25f
            onSpawnStreetEncounter(playerX, playerZ)
        }

        val current = activeMission ?: return
        val remTime = current.remainingTimeSec - dt
        if (remTime <= 0f) {
            activeMission = null
            onMissionFailed("נגמר הזמן לחוזה: ${current.def.title}")
            return
        }
        activeMission = current.copy(remainingTimeSec = remTime)

        // Vehicle Run completion on arrival at target point
        if (current.def.type == MissionType.VEHICLE_RUN && inVehicle) {
            val dist = hypot(playerX - current.def.targetX, playerZ - current.def.targetZ)
            if (dist < 11f) {
                recordMissionProgress(1, onMissionCompleted)
            }
        }
    }
}
