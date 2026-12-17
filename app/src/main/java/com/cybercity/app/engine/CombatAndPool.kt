package com.cybercity.app.engine

import com.cybercity.app.model.*
import kotlin.math.*
import kotlin.random.Random

class PooledProjectile {
    var active = false
    var x = 0f
    var y = 0f
    var z = 0f
    var vx = 0f
    var vy = 0f
    var vz = 0f
    var damage = 0f
    var fromPlayer = true
    var ammoType = AmmoType.STANDARD
    var life = 0f
    var r = 0f
    var g = 0.9f
    var b = 1f
}

class CombatAndPool(
    private val world: WorldStreaming
) {
    // Pre-allocated Object Pool for 60 FPS zero-GC bullet rendering
    val projectiles: Array<PooledProjectile> = Array(96) { PooledProjectile() }
    val groundLoot: MutableList<GroundLootDrop> = mutableListOf()
    private var lootSeq = 1
    var muzzleFlashTimer = 0f

    fun firePlayerWeapon(
        weapon: WeaponDef,
        upgradeLevel: Int,
        ammoType: AmmoType,
        stats: PlayerStats,
        activeBuffs: List<ActiveBuff>,
        px: Float,
        py: Float,
        pz: Float,
        yawRad: Float,
        pitchRad: Float,
        entities: List<WorldEntity>,
        vehicles: List<VehicleInstance>,
        wantedSystem: WantedSystem,
        onEnemyKilled: (WorldEntity) -> Unit
    ) {
        muzzleFlashTimer = 0.08f
        val buffBonus = activeBuffs.sumOf { it.damageBonus.toDouble() }.toFloat()
        val isCrit = Random.nextFloat() < stats.critChance
        val critMult = if (isCrit) 1.65f else 1.0f
        val upgradeMult = 1f + upgradeLevel * 0.14f
        val baseDmg = weapon.damage * upgradeMult * (1f + buffBonus) * critMult

        if (weapon.isMelee) {
            val meleeDmg = baseDmg * stats.meleeDamageMultiplier
            val fx = sin(yawRad)
            val fz = -cos(yawRad)
            for (e in entities) {
                if (!e.isAlive) continue
                val dx = e.x - px
                val dz = e.z - pz
                val dist = sqrt(dx * dx + dz * dz)
                if (dist <= weapon.range) {
                    val dot = (dx * fx + dz * fz) / dist.coerceAtLeast(0.1f)
                    if (dot > 0.35f) {
                        applyDamageToEntity(e, meleeDmg, ammoType, wantedSystem, onEnemyKilled)
                    }
                }
            }
            return
        }

        // Public discharge alerts nearby NCPD
        if (entities.any { it.isAlive && (it.def.role == CharacterRole.NCPD_OFFICER || it.def.role == CharacterRole.CIVILIAN) && hypot(it.x - px, it.z - pz) < 28f }) {
            wantedSystem.reportPublicFire()
        }

        val pellets = if (weapon.category == WeaponCategory.SHOTGUN) 5 else 1
        val speed = if (weapon.category == WeaponCategory.SNIPER) 125f else 85f
        for (i in 0 until pellets) {
            val spX = (Random.nextFloat() - 0.5f) * weapon.spread
            val spY = (Random.nextFloat() - 0.5f) * weapon.spread
            val dirX = sin(yawRad + spX) * cos(pitchRad + spY)
            val dirY = sin(pitchRad + spY)
            val dirZ = -cos(yawRad + spX) * cos(pitchRad + spY)

            val (r, g, b) = when (ammoType) {
                AmmoType.STANDARD -> Triple(0.0f, 0.92f, 1.0f)
                AmmoType.ARMOR_PIERCING -> Triple(1.0f, 0.85f, 0.15f)
                AmmoType.SHOCK -> Triple(0.25f, 0.65f, 1.0f)
                AmmoType.EXPLOSIVE -> Triple(1.0f, 0.25f, 0.1f)
            }
            spawnProjectile(
                x = px + dirX * 0.8f,
                y = py - 0.1f,
                z = pz + dirZ * 0.8f,
                vx = dirX * speed,
                vy = dirY * speed,
                vz = dirZ * speed,
                damage = baseDmg / pellets,
                fromPlayer = true,
                ammoType = ammoType,
                life = (weapon.range / speed).coerceAtLeast(0.35f),
                r = r, g = g, b = b
            )
        }
    }

    fun fireEnemyShot(sx: Float, sy: Float, sz: Float, tx: Float, ty: Float, tz: Float, damage: Float, isFriendlyTurret: Boolean = false) {
        val dx = tx - sx
        val dy = ty - sy
        val dz = tz - sz
        val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.1f)
        val speed = 46f
        spawnProjectile(
            x = sx, y = sy, z = sz,
            vx = (dx / dist) * speed,
            vy = (dy / dist) * speed,
            vz = (dz / dist) * speed,
            damage = damage,
            fromPlayer = isFriendlyTurret,
            ammoType = AmmoType.STANDARD,
            life = 2.0f,
            r = if (isFriendlyTurret) 0.1f else 1.0f,
            g = if (isFriendlyTurret) 1.0f else 0.15f,
            b = if (isFriendlyTurret) 0.4f else 0.25f
        )
    }

    private fun spawnProjectile(
        x: Float, y: Float, z: Float,
        vx: Float, vy: Float, vz: Float,
        damage: Float, fromPlayer: Boolean, ammoType: AmmoType,
        life: Float, r: Float, g: Float, b: Float
    ) {
        val slot = projectiles.firstOrNull { !it.active } ?: projectiles[0]
        slot.active = true
        slot.x = x; slot.y = y; slot.z = z
        slot.vx = vx; slot.vy = vy; slot.vz = vz
        slot.damage = damage
        slot.fromPlayer = fromPlayer
        slot.ammoType = ammoType
        slot.life = life
        slot.r = r; slot.g = g; slot.b = b
    }

    fun updateProjectiles(
        dt: Float,
        playerX: Float,
        playerY: Float,
        playerZ: Float,
        entities: List<WorldEntity>,
        vehicles: List<VehicleInstance>,
        wantedSystem: WantedSystem,
        onPlayerDamaged: (Float) -> Unit,
        onEnemyKilled: (WorldEntity) -> Unit
    ) {
        if (muzzleFlashTimer > 0f) muzzleFlashTimer = max(0f, muzzleFlashTimer - dt)

        for (p in projectiles) {
            if (!p.active) continue
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            p.life -= dt
            if (p.life <= 0f || p.y < 0f) {
                p.active = false
                continue
            }

            // Building hit
            val (_, _, hitWall) = world.resolveCollision(p.x, p.z, 0.2f)
            if (hitWall) {
                if (p.ammoType.splashRadius > 0f && p.fromPlayer) {
                    applySplash(p.x, p.z, p.ammoType.splashRadius, p.damage * 0.65f, p.ammoType, entities, wantedSystem, onEnemyKilled)
                }
                p.active = false
                continue
            }

            if (p.fromPlayer) {
                var hitSomething = false
                for (e in entities) {
                    if (!e.isAlive) continue
                    val dx = e.x - p.x
                    val dz = e.z - p.z
                    val dy = (e.y + 1.0f) - p.y
                    if (dx * dx + dz * dz < 1.35f && abs(dy) < 1.35f) {
                        applyDamageToEntity(e, p.damage, p.ammoType, wantedSystem, onEnemyKilled)
                        if (p.ammoType.splashRadius > 0f) {
                            applySplash(p.x, p.z, p.ammoType.splashRadius, p.damage * 0.55f, p.ammoType, entities, wantedSystem, onEnemyKilled)
                        }
                        hitSomething = true
                        break
                    }
                }
                if (!hitSomething) {
                    for (v in vehicles) {
                        if (v.health <= 0f) continue
                        val dx = v.x - p.x
                        val dz = v.z - p.z
                        if (dx * dx + dz * dz < 3.6f && p.y < 2.2f) {
                            v.health -= p.damage
                            hitSomething = true
                            break
                        }
                    }
                }
                if (hitSomething) p.active = false
            } else {
                val dx = playerX - p.x
                val dz = playerZ - p.z
                val dy = (playerY + 1.1f) - p.y
                if (dx * dx + dz * dz < 1.2f && abs(dy) < 1.4f) {
                    onPlayerDamaged(p.damage)
                    p.active = false
                }
            }
        }
    }

    private fun applySplash(
        cx: Float, cz: Float, radius: Float, dmg: Float, ammoType: AmmoType,
        entities: List<WorldEntity>, wantedSystem: WantedSystem, onEnemyKilled: (WorldEntity) -> Unit
    ) {
        val r2 = radius * radius
        for (e in entities) {
            if (!e.isAlive) continue
            val dx = e.x - cx
            val dz = e.z - cz
            if (dx * dx + dz * dz <= r2) {
                applyDamageToEntity(e, dmg, ammoType, wantedSystem, onEnemyKilled)
            }
        }
    }

    private fun applyDamageToEntity(
        e: WorldEntity,
        damage: Float,
        ammoType: AmmoType,
        wantedSystem: WantedSystem,
        onEnemyKilled: (WorldEntity) -> Unit
    ) {
        val bonus = if (ammoType.empBonus && e.def.role == CharacterRole.DRONE) 1.6f else 1.0f
        e.health -= damage * bonus * (1f + ammoType.armorPen * 0.25f)
        if (ammoType.empBonus) e.stunnedTimer = max(e.stunnedTimer, 1.2f)
        e.isHostile = true

        if (e.def.role == CharacterRole.CIVILIAN) {
            wantedSystem.reportCivilianHit()
        }
        if (e.health <= 0f && e.isAlive) {
            e.isAlive = false
            onEnemyKilled(e)
        }
    }

    fun spawnLootDrop(x: Float, z: Float, credits: Int, enemyName: String) {
        val roll = Random.nextFloat()
        val item = if (roll < 0.65f) {
            val rarity = when {
                roll < 0.08f -> Rarity.LEGENDARY
                roll < 0.20f -> Rarity.EPIC
                roll < 0.40f -> Rarity.RARE
                else -> Rarity.UNCOMMON
            }
            val names = listOf("שבב ניאון פגום", "מוד כוונת טק", "ליבת RAM ישנה", "מכלול סרוו", "חיישן Kiroshi")
            val picked = names[lootSeq % names.size]
            LootItem(
                id = "loot_${lootSeq}",
                name = "$picked (${rarity.displayName})",
                rarity = rarity,
                sellValue = (95 * rarity.multiplier).toInt(),
                category = "Loot ($enemyName)"
            )
        } else null
        groundLoot.add(GroundLootDrop(lootSeq++, x, z, credits, item))
        if (groundLoot.size > 30) groundLoot.removeAt(0)
    }

    fun collectNearbyLoot(px: Float, pz: Float, onPickup: (Int, LootItem?) -> Unit) {
        val iter = groundLoot.iterator()
        while (iter.hasNext()) {
            val drop = iter.next()
            if (!drop.active) {
                iter.remove()
                continue
            }
            val dx = drop.x - px
            val dz = drop.z - pz
            if (dx * dx + dz * dz < 9.0f) {
                onPickup(drop.credits, drop.item)
                drop.active = false
                iter.remove()
            }
        }
    }
}
