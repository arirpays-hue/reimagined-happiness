package com.cybercity.app.engine

import com.cybercity.app.data.GameCatalog
import com.cybercity.app.model.*
import kotlin.math.*

class VehiclePhysics(
    private val catalog: GameCatalog,
    private val world: WorldStreaming
) {
    val vehicles: MutableList<VehicleInstance> = mutableListOf()
    var activeVehicle: VehicleInstance? = null
    private var nextUid = 100

    fun spawnInitialWorldVehicles() {
        vehicles.clear()
        val spawns = listOf(
            Triple("v_quadra", 12f, -8f),
            Triple("v_yaiba", -10f, -12f),
            Triple("v_mizutani", 38f, -42f),
            Triple("v_colby", -38f, 38f),
            Triple("v_ncpd_int", 42f, 12f),
            Triple("v_galena", -16f, 8f),
            Triple("v_caliburn", 50f, -38f),
            Triple("v_maxtac_av", -42f, 52f)
        )
        for ((defId, x, z) in spawns) {
            val def = catalog.vehiclesById[defId] ?: continue
            vehicles.add(
                VehicleInstance(
                    uid = nextUid++,
                    def = def,
                    x = x,
                    y = 0f,
                    z = z,
                    yaw = 0f,
                    isPlayerOwned = defId == "v_galena"
                )
            )
        }
    }

    fun spawnOwnedVehicleNear(def: VehicleDef, x: Float, z: Float): VehicleInstance {
        val inst = VehicleInstance(
            uid = nextUid++,
            def = def,
            x = x + 4f,
            y = 0f,
            z = z + 4f,
            yaw = 0f,
            isPlayerOwned = true
        )
        vehicles.add(inst)
        return inst
    }

    fun spawnPoliceInterceptor(px: Float, pz: Float): VehicleInstance? {
        val def = catalog.vehiclesById["v_ncpd_int"] ?: return null
        val angle = (nextUid * 1.7f)
        val sx = (px + cos(angle) * 48f).coerceIn(-95f, 95f)
        val sz = (pz + sin(angle) * 48f).coerceIn(-95f, 95f)
        val (rx, rz, _) = world.resolveCollision(sx, sz, 2.5f)
        val car = VehicleInstance(
            uid = nextUid++,
            def = def,
            x = rx,
            y = 0f,
            z = rz,
            yaw = atan2(px - rx, -(pz - rz)),
            isPoliceChaser = true
        )
        vehicles.add(car)
        return car
    }

    fun findNearestVehicle(px: Float, pz: Float, maxDist: Float = 6.0f): VehicleInstance? {
        var best: VehicleInstance? = null
        var bestD = maxDist * maxDist
        for (v in vehicles) {
            if (v.health <= 0f) continue
            val dx = v.x - px
            val dz = v.z - pz
            val d2 = dx * dx + dz * dz
            if (d2 < bestD) {
                bestD = d2
                best = v
            }
        }
        return best
    }

    fun enterNearestVehicle(px: Float, pz: Float, wantedSystem: WantedSystem): Pair<Boolean, String> {
        val v = findNearestVehicle(px, pz) ?: return false to "אין רכב קרוב"
        activeVehicle = v
        if (v.def.type == VehicleType.POLICE_INTERCEPTOR || !v.isPlayerOwned) {
            if (v.def.type == VehicleType.POLICE_INTERCEPTOR) {
                wantedSystem.reportVehicleTheftNearPolice()
            }
        }
        return true to "נכנסת ל-${v.def.name}"
    }

    fun exitVehicle(): Pair<Float, Float>? {
        val v = activeVehicle ?: return null
        v.speed *= 0.25f
        val exitX = v.x + cos(v.yaw) * 3.0f
        val exitZ = v.z + sin(v.yaw) * 3.0f
        val (rx, rz, _) = world.resolveCollision(exitX, exitZ, 0.8f)
        activeVehicle = null
        return rx to rz
    }

    fun repairActiveOrNearest(px: Float, pz: Float): VehicleInstance? {
        val target = activeVehicle ?: findNearestVehicle(px, pz, 18f) ?: return null
        target.health = target.maxHealth
        return target
    }

    fun tuneVehicle(px: Float, pz: Float, upgradeArmor: Boolean): Pair<Boolean, String> {
        val target = activeVehicle ?: findNearestVehicle(px, pz, 22f)
            ?: vehicles.firstOrNull { it.isPlayerOwned }
            ?: return false to "אין רכב לשדרוג בקרבת המוסך"
        return if (upgradeArmor) {
            if (target.armorUpgradeLevel >= 3) return false to "שריון הרכב כבר במקסימום"
            target.armorUpgradeLevel++
            target.maxHealth += 120f
            target.health = target.maxHealth
            true to "שריון ${target.def.name} שודרג לרמה ${target.armorUpgradeLevel}"
        } else {
            if (target.speedUpgradeLevel >= 3) return false to "מנוע הרכב כבר במקסימום"
            target.speedUpgradeLevel++
            true to "מנוע ${target.def.name} שודרג לרמה ${target.speedUpgradeLevel}"
        }
    }

    fun updateDriving(
        dt: Float,
        throttle: Float,
        steer: Float,
        entities: List<WorldEntity>,
        wantedSystem: WantedSystem,
        onEntityKilled: (WorldEntity) -> Unit
    ) {
        val car = activeVehicle ?: return
        val maxSpd = car.def.maxSpeed * (1f + car.speedUpgradeLevel * 0.14f)
        val accel = car.def.acceleration * (1f + car.speedUpgradeLevel * 0.15f)

        if (abs(throttle) > 0.05f) {
            car.speed += throttle * accel * dt
        } else {
            // Natural rolling friction
            val drag = 9.5f * dt
            car.speed = when {
                abs(car.speed) <= drag -> 0f
                car.speed > 0f -> car.speed - drag
                else -> car.speed + drag
            }
        }
        car.speed = car.speed.coerceIn(-maxSpd * 0.45f, maxSpd)

        if (abs(car.speed) > 0.3f) {
            val dirSign = if (car.speed >= 0f) 1f else -1f
            car.yaw += steer * car.def.handling * dirSign * dt
        }

        val nx = car.x + sin(car.yaw) * car.speed * dt
        val nz = car.z - cos(car.yaw) * car.speed * dt
        val (rx, rz, collided) = world.resolveCollision(nx, nz, 1.85f)
        car.x = rx
        car.z = rz
        if (collided && abs(car.speed) > 10f) {
            car.health = max(10f, car.health - abs(car.speed) * 0.7f)
            car.speed *= -0.25f
        }

        // Check ramming other vehicles (including police cars)
        for (other in vehicles) {
            if (other.uid == car.uid || other.health <= 0f) continue
            val dx = other.x - car.x
            val dz = other.z - car.z
            val d2 = dx * dx + dz * dz
            if (d2 < 9.0f && abs(car.speed) > 8f) {
                other.health -= abs(car.speed) * 2.2f
                car.speed *= 0.4f
                if (other.isPoliceChaser || other.def.type == VehicleType.POLICE_INTERCEPTOR) {
                    wantedSystem.reportPoliceRam()
                }
            }
        }

        // Check hitting pedestrians / enemies while driving
        if (abs(car.speed) > 6.5f) {
            for (e in entities) {
                if (!e.isAlive) continue
                val dx = e.x - car.x
                val dz = e.z - car.z
                if (dx * dx + dz * dz < 5.5f) {
                    e.health -= abs(car.speed) * 4.8f
                    if (e.def.role == CharacterRole.CIVILIAN) {
                        wantedSystem.reportCivilianHit()
                    } else if (e.def.wantedWeight > 0) {
                        wantedSystem.reportPoliceRam()
                    }
                    if (e.health <= 0f) {
                        e.isAlive = false
                        onEntityKilled(e)
                    }
                }
            }
        }
    }

    fun updatePoliceInterceptors(dt: Float, targetX: Float, targetZ: Float, wantedStars: Int) {
        val iter = vehicles.iterator()
        while (iter.hasNext()) {
            val car = iter.next()
            if (!car.isPoliceChaser || car.uid == activeVehicle?.uid) continue
            if (car.health <= 0f || wantedStars < 3) {
                if (wantedStars == 0) iter.remove()
                continue
            }
            val dx = targetX - car.x
            val dz = targetZ - car.z
            val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
            val desiredYaw = atan2(dx, -dz)
            car.yaw = desiredYaw
            val chaseSpeed = if (dist > 11f) 24f else 6f
            car.speed = chaseSpeed
            val nx = car.x + sin(car.yaw) * chaseSpeed * dt
            val nz = car.z - cos(car.yaw) * chaseSpeed * dt
            val (rx, rz, _) = world.resolveCollision(nx, nz, 1.85f)
            car.x = rx
            car.z = rz
        }
    }
}
