package com.cybercity.app.engine

import com.cybercity.app.data.GameCatalog
import com.cybercity.app.model.*
import kotlin.math.*
import kotlin.random.Random

class AiDirector(
    private val catalog: GameCatalog,
    private val world: WorldStreaming,
    private val gangEngine: GangAndReputationEngine
) {
    val entities: MutableList<WorldEntity> = mutableListOf()
    val securityNodes: MutableList<SecurityNode> = mutableListOf()
    private var entitySeq = 1
    private var nodeSeq = 1
    private var spawnTickTimer = 0f

    fun populateInitialWorld() {
        entities.clear()
        securityNodes.clear()

        // Ambient civilians
        val civDefs = catalog.characters.filter { it.role == CharacterRole.CIVILIAN }
        repeat(10) { i ->
            val def = civDefs[i % civDefs.size]
            val x = (Random.nextFloat() * 140f) - 70f
            val z = (Random.nextFloat() * 140f) - 70f
            spawnEntity(def, x, z, isHostile = false)
        }

        // District gang patrols
        spawnDistrictSquad(DistrictId.SLUMS, GangId.STREET_PUNKS, -52f, -45f, 4)
        spawnDistrictSquad(DistrictId.INDUSTRIAL, GangId.CHROME_BRUISERS, -55f, 52f, 4)
        spawnDistrictSquad(DistrictId.NEON_CORE, GangId.NET_SYNDICATE, 48f, -48f, 4)
        spawnDistrictSquad(DistrictId.HARBOR, GangId.NET_SYNDICATE, 54f, 48f, 3)

        // Security Nodes: Cameras, Turrets, and ATMs/Safes across all 4 districts
        val nodeCoords = listOf(
            Triple(SecurityNodeType.ATM_SAFE, -24f, -34f),
            Triple(SecurityNodeType.ATM_SAFE, 32f, -26f),
            Triple(SecurityNodeType.ATM_SAFE, -30f, 36f),
            Triple(SecurityNodeType.ATM_SAFE, 28f, 32f),
            Triple(SecurityNodeType.ATM_SAFE, 56f, -52f),
            Triple(SecurityNodeType.ATM_SAFE, 62f, -56f),
            Triple(SecurityNodeType.CAMERA, -46f, -32f),
            Triple(SecurityNodeType.CAMERA, 44f, -38f),
            Triple(SecurityNodeType.CAMERA, -48f, 46f),
            Triple(SecurityNodeType.CAMERA, 48f, 44f),
            Triple(SecurityNodeType.TURRET, -60f, -56f),
            Triple(SecurityNodeType.TURRET, 58f, -54f),
            Triple(SecurityNodeType.TURRET, -62f, 62f),
            Triple(SecurityNodeType.TURRET, 60f, 56f)
        )
        for ((type, x, z) in nodeCoords) {
            val (rx, rz, _) = world.resolveCollision(x, z, 1.0f)
            securityNodes.add(
                SecurityNode(
                    uid = nodeSeq++,
                    type = type,
                    district = world.getDistrictAt(rx, rz),
                    x = rx,
                    y = if (type == SecurityNodeType.CAMERA) 3.4f else 1.2f,
                    z = rz
                )
            )
        }
    }

    fun spawnMissionObjectives(mission: MissionDef) {
        val gangChars = catalog.characters.filter {
            it.gangId == mission.targetGangId.name &&
                it.role != CharacterRole.CIVILIAN &&
                it.role != CharacterRole.VENDOR_NPC
        }
        if (gangChars.isEmpty()) return

        if (mission.type == MissionType.DATA_HACK) {
            repeat(mission.targetCount) { i ->
                val angle = i * 2.1f
                val nx = mission.targetX + cos(angle) * 6f
                val nz = mission.targetZ + sin(angle) * 6f
                val (rx, rz, _) = world.resolveCollision(nx, nz, 1.0f)
                securityNodes.add(
                    SecurityNode(
                        uid = nodeSeq++,
                        type = SecurityNodeType.ATM_SAFE,
                        district = mission.district,
                        x = rx, y = 1.2f, z = rz
                    )
                )
            }
        }

        val isBossMission = mission.title.contains("בוס")
        val count = if (isBossMission) 1 else mission.targetCount.coerceAtMost(6)
        repeat(count) { i ->
            val def = if (isBossMission) {
                gangChars.firstOrNull { it.role == CharacterRole.GANG_BOSS } ?: gangChars.last()
            } else {
                gangChars[i % gangChars.size]
            }
            val angle = i * 1.4f
            spawnEntity(
                def = def,
                x = mission.targetX + cos(angle) * 7f,
                z = mission.targetZ + sin(angle) * 7f,
                isHostile = false,
                isMissionTarget = true
            )
        }
    }

    fun spawnStreetEncounterNear(px: Float, pz: Float) {
        if (entities.count { it.isAlive } > 36) return
        val angle = Random.nextFloat() * 6.28f
        val sx = (px + cos(angle) * 38f).coerceIn(-90f, 90f)
        val sz = (pz + sin(angle) * 38f).coerceIn(-90f, 90f)
        val district = world.getDistrictAt(sx, sz)
        val gangId = gangEngine.getDistrictControllingGang(district)
        spawnDistrictSquad(district, gangId, sx, sz, 2)
    }

    private fun spawnDistrictSquad(district: DistrictId, gangId: GangId, cx: Float, cz: Float, count: Int) {
        val pool = catalog.characters.filter { it.gangId == gangId.name && it.role != CharacterRole.GANG_BOSS }
        if (pool.isEmpty()) return
        repeat(count) { i ->
            val def = pool[i % pool.size]
            spawnEntity(def, cx + (i - 1) * 4.5f, cz + (i % 2) * 4.0f, isHostile = gangEngine.isGangHostileInTerritory(gangId))
        }
    }

    fun spawnEntity(def: CharacterDef, x: Float, z: Float, isHostile: Boolean, isMissionTarget: Boolean = false): WorldEntity {
        val (rx, rz, _) = world.resolveCollision(x, z, 0.8f)
        val y = if (def.role == CharacterRole.DRONE) 2.8f else 0f
        val e = WorldEntity(
            uid = entitySeq++,
            def = def,
            x = rx, y = y, z = rz,
            yaw = Random.nextFloat() * 6.28f,
            health = def.maxHealth.toFloat(),
            maxHealth = def.maxHealth.toFloat(),
            isHostile = isHostile,
            isMissionTarget = isMissionTarget
        )
        entities.add(e)
        return e
    }

    fun update(
        dt: Float,
        playerX: Float,
        playerY: Float,
        playerZ: Float,
        camoActive: Boolean,
        wantedSystem: WantedSystem,
        vehiclePhysics: VehiclePhysics,
        combat: CombatAndPool,
        onEnemyKilled: (WorldEntity) -> Unit
    ): Boolean {
        // 1. Wanted escalation spawning (NCPD -> Drones -> Interceptors -> SWAT -> MaxTac)
        spawnTickTimer -= dt
        if (spawnTickTimer <= 0f) {
            spawnTickTimer = 3.0f
            maintainWantedForces(playerX, playerZ, wantedSystem, vehiclePhysics)
        }

        // Clean dead entities occasionally
        entities.removeAll { !it.isAlive }

        var policeHasLos = false

        // 2. Update Entities AI
        for (e in entities) {
            if (!e.isAlive) continue

            // Burn DoT from Overheat Quickhack
            if (e.burnTimer > 0f) {
                e.burnTimer -= dt
                e.health -= 18f * dt
                if (e.health <= 0f) {
                    e.isAlive = false
                    onEnemyKilled(e)
                    continue
                }
            }

            if (e.stunnedTimer > 0f) {
                e.stunnedTimer -= dt
                continue
            }
            if (e.blindedTimer > 0f) e.blindedTimer -= dt
            if (e.fireCooldown > 0f) e.fireCooldown -= dt
            if (e.dashCooldown > 0f) e.dashCooldown -= dt

            val dx = playerX - e.x
            val dz = playerZ - e.z
            val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
            val isLawEnforcement = e.def.role in setOf(CharacterRole.NCPD_OFFICER, CharacterRole.SWAT, CharacterRole.MAXTAC, CharacterRole.DRONE) && e.def.gangId == GangId.NCPD_CORP.name

            // Territory hostility check for gangs
            val gangEnum = runCatching { GangId.valueOf(e.def.gangId) }.getOrDefault(GangId.NONE)
            if (!e.isHostile && gangEngine.isGangHostileInTerritory(gangEnum) && dist < 24f && !camoActive) {
                e.isHostile = true
            }
            if (isLawEnforcement && wantedSystem.state.stars > 0) {
                e.isHostile = true
            }

            if (e.def.role == CharacterRole.CIVILIAN) {
                // Simple ambient street walking
                e.yaw += (sin(e.uid + dt) * 0.3f) * dt
                val nx = e.x + sin(e.yaw) * e.def.speed * 0.5f * dt
                val nz = e.z - cos(e.yaw) * e.def.speed * 0.5f * dt
                val (rx, rz, hit) = world.resolveCollision(nx, nz, 0.5f)
                e.x = rx; e.z = rz
                if (hit) e.yaw += 1.8f
                continue
            }

            if (e.isHostile && !camoActive && e.blindedTimer <= 0f) {
                val hasLos = dist < 44f && world.hasLineOfSight(e.x, e.z, playerX, playerZ)
                if (isLawEnforcement && hasLos) {
                    policeHasLos = true
                }

                e.yaw = atan2(dx, -dz)
                val preferredRange = when (e.def.role) {
                    CharacterRole.GANG_MELEE, CharacterRole.MAXTAC -> 3.0f
                    CharacterRole.DRONE -> 14.0f
                    else -> 16.0f
                }

                // MaxTac Sandevistan burst dash!
                val speedBoost = if (e.def.role == CharacterRole.MAXTAC && e.dashCooldown <= 0f && dist in 6f..24f) {
                    e.dashCooldown = 4.5f
                    2.6f
                } else 1.0f

                if (dist > preferredRange) {
                    val nx = e.x + (dx / dist) * e.def.speed * speedBoost * dt
                    val nz = e.z + (dz / dist) * e.def.speed * speedBoost * dt
                    val (rx, rz, _) = world.resolveCollision(nx, nz, 0.65f)
                    e.x = rx; e.z = rz
                }

                if (hasLos && e.fireCooldown <= 0f && dist < 42f) {
                    e.fireCooldown = when (e.def.role) {
                        CharacterRole.MAXTAC -> 0.55f
                        CharacterRole.SWAT -> 0.8f
                        CharacterRole.GANG_BOSS -> 0.7f
                        else -> 1.25f
                    }
                    combat.fireEnemyShot(
                        sx = e.x, sy = e.y + 1.3f, sz = e.z,
                        tx = playerX, ty = playerY + 1.0f, tz = playerZ,
                        damage = e.def.damage.toFloat()
                    )
                }
            } else {
                // Idle patrol
                val nx = e.x + sin(e.yaw) * 1.4f * dt
                val nz = e.z - cos(e.yaw) * 1.4f * dt
                val (rx, rz, hit) = world.resolveCollision(nx, nz, 0.6f)
                e.x = rx; e.z = rz
                if (hit) e.yaw += 2.0f
            }
        }

        // 3. Update Security Nodes (Cameras detect player, Turrets fire at player or enemies if hacked!)
        for (node in securityNodes) {
            if (node.isDisabled) continue
            if (node.fireCooldown > 0f) node.fireCooldown -= dt

            if (node.type == SecurityNodeType.CAMERA && !camoActive) {
                val dist = hypot(playerX - node.x, playerZ - node.z)
                if (dist < 18f && wantedSystem.state.stars > 0) {
                    policeHasLos = true
                }
            }

            if (node.type == SecurityNodeType.TURRET && node.fireCooldown <= 0f) {
                if (node.isFriendly) {
                    val nearestHostile = entities
                        .filter { it.isAlive && it.isHostile }
                        .minByOrNull { hypot(it.x - node.x, it.z - node.z) }
                    if (nearestHostile != null && hypot(nearestHostile.x - node.x, nearestHostile.z - node.z) < 34f) {
                        node.fireCooldown = 0.55f
                        combat.fireEnemyShot(node.x, node.y + 0.5f, node.z, nearestHostile.x, nearestHostile.y + 1.1f, nearestHostile.z, 28f, isFriendlyTurret = true)
                    }
                } else if (!camoActive && wantedSystem.state.stars >= 2) {
                    val dist = hypot(playerX - node.x, playerZ - node.z)
                    if (dist < 28f && world.hasLineOfSight(node.x, node.z, playerX, playerZ)) {
                        node.fireCooldown = 0.9f
                        combat.fireEnemyShot(node.x, node.y + 0.5f, node.z, playerX, playerY + 1.0f, playerZ, 16f, isFriendlyTurret = false)
                    }
                }
            }
        }

        return policeHasLos
    }

    private fun maintainWantedForces(
        px: Float,
        pz: Float,
        wantedSystem: WantedSystem,
        vehiclePhysics: VehiclePhysics
    ) {
        val stars = wantedSystem.state.stars
        if (stars == 0) {
            // Despawn NCPD pursuit units once clean
            entities.removeAll { it.def.gangId == GangId.NCPD_CORP.name && !it.isMissionTarget }
            return
        }

        val currentOfficers = entities.count { it.isAlive && it.def.gangId == GangId.NCPD_CORP.name && it.def.role != CharacterRole.DRONE }
        val desiredOfficers = wantedSystem.desiredPoliceCount()
        if (currentOfficers < desiredOfficers) {
            val rolePool = when {
                stars >= 5 -> listOf("c_maxtac_mantis", "c_maxtac_heavy")
                stars == 4 -> listOf("c_swat_trooper", "c_swat_shield")
                else -> listOf("c_ncpd_beat", "c_ncpd_tactical")
            }
            val chosenId = rolePool[Random.nextInt(rolePool.size)]
            val def = catalog.charactersById[chosenId]
            if (def != null) {
                val angle = Random.nextFloat() * 6.28f
                spawnEntity(def, px + cos(angle) * 32f, pz + sin(angle) * 32f, isHostile = true)
            }
        }

        val currentDrones = entities.count { it.isAlive && it.def.role == CharacterRole.DRONE && it.def.gangId == GangId.NCPD_CORP.name }
        if (currentDrones < wantedSystem.desiredDroneCount()) {
            catalog.charactersById["c_ncpd_drone"]?.let { def ->
                val angle = Random.nextFloat() * 6.28f
                spawnEntity(def, px + cos(angle) * 26f, pz + sin(angle) * 26f, isHostile = true)
            }
        }

        val currentInterceptors = vehiclePhysics.vehicles.count { it.isPoliceChaser && it.health > 0f }
        if (currentInterceptors < wantedSystem.desiredInterceptorCars()) {
            vehiclePhysics.spawnPoliceInterceptor(px, pz)
        }
    }
}
