package com.cybercity.app.engine

import com.cybercity.app.model.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class QuickhackBeamFx(
    val sx: Float, val sy: Float, val sz: Float,
    val tx: Float, val ty: Float, val tz: Float,
    val r: Float, val g: Float, val b: Float,
    var life: Float = 0.45f
)

class QuickhackEngine {

    var currentRam: Float = 10f
    var scannerActive: Boolean = false
    var lockedTarget: ScannedTargetInfo? = null
    val activeBeams: MutableList<QuickhackBeamFx> = mutableListOf()
    private val cooldowns: MutableMap<QuickhackType, Float> = mutableMapOf()

    fun update(
        dt: Float,
        stats: PlayerStats,
        playerX: Float,
        playerZ: Float,
        playerYawRad: Float,
        entities: List<WorldEntity>,
        nodes: List<SecurityNode>
    ) {
        currentRam = (currentRam + stats.ramRegenPerSec * dt).coerceAtMost(stats.maxRam.toFloat())

        val cdIter = cooldowns.entries.iterator()
        while (cdIter.hasNext()) {
            val e = cdIter.next()
            val rem = e.value - dt
            if (rem <= 0f) cdIter.remove() else e.setValue(rem)
        }

        val bIter = activeBeams.iterator()
        while (bIter.hasNext()) {
            val b = bIter.next()
            b.life -= dt
            if (b.life <= 0f) bIter.remove()
        }

        lockedTarget = if (scannerActive) {
            findBestScannedTarget(playerX, playerZ, playerYawRad, entities, nodes)
        } else null
    }

    private fun findBestScannedTarget(
        px: Float,
        pz: Float,
        yawRad: Float,
        entities: List<WorldEntity>,
        nodes: List<SecurityNode>
    ): ScannedTargetInfo? {
        val fx = sin(yawRad)
        val fz = -cos(yawRad)
        var bestScore = Float.MAX_VALUE
        var best: ScannedTargetInfo? = null

        for (e in entities) {
            if (!e.isAlive) continue
            val dx = e.x - px
            val dz = e.z - pz
            val dist = sqrt(dx * dx + dz * dz)
            if (dist > 45f || dist < 1f) continue
            val dot = (dx * fx + dz * fz) / dist
            if (dot > 0.78f) {
                val score = dist * (1.2f - dot)
                if (score < bestScore) {
                    bestScore = score
                    best = ScannedTargetInfo(
                        label = e.def.name,
                        subLabel = "HP ${e.health.toInt()}/${e.maxHealth.toInt()} | ${e.def.role}",
                        entityUid = e.uid,
                        distanceMeters = dist.toInt()
                    )
                }
            }
        }

        for (n in nodes) {
            val dx = n.x - px
            val dz = n.z - pz
            val dist = sqrt(dx * dx + dz * dz)
            if (dist > 40f) continue
            val dot = (dx * fx + dz * fz) / dist
            if (dot > 0.78f) {
                val score = dist * (1.2f - dot)
                if (score < bestScore) {
                    bestScore = score
                    val status = when {
                        n.type == SecurityNodeType.ATM_SAFE && n.isLooted -> "נפרץ"
                        n.isFriendly -> "ידידותי"
                        n.isDisabled -> "מושבת"
                        else -> "פעיל - ניתן לפריצה"
                    }
                    best = ScannedTargetInfo(
                        label = n.type.displayName,
                        subLabel = status,
                        nodeUid = n.uid,
                        distanceMeters = dist.toInt()
                    )
                }
            }
        }
        return best
    }

    fun executeQuickhack(
        type: QuickhackType,
        px: Float,
        py: Float,
        pz: Float,
        entities: List<WorldEntity>,
        nodes: List<SecurityNode>,
        onCreditsEarned: (Int, String) -> Unit,
        onHackCompletedOnNode: (SecurityNode) -> Unit,
        onEnemyKilled: (WorldEntity) -> Unit,
        wantedSystem: WantedSystem
    ): Pair<Boolean, String> {
        val target = lockedTarget ?: return false to "הפעל סורק וכוון אל אויב, מצלמה, טורט או כספומט"
        val cd = cooldowns[type] ?: 0f
        if (cd > 0f) return false to "${type.displayName} בטעינה (${cd.toInt() + 1} שנ')"
        if (currentRam < type.ramCost) return false to "אין מספיק RAM (נדרש ${type.ramCost})"

        if (target.nodeUid != null) {
            val node = nodes.firstOrNull { it.uid == target.nodeUid } ?: return false to "המטרה נעלמה"
            when {
                type == QuickhackType.CAMERA_DISABLE && node.type == SecurityNodeType.CAMERA -> {
                    currentRam -= type.ramCost
                    cooldowns[type] = type.cooldownSec
                    node.isDisabled = true
                    spawnBeam(px, py, pz, node.x, node.y, node.z, 0f, 0.9f, 1f)
                    onHackCompletedOnNode(node)
                    return true to "מצלמת אבטחה הושבתה!"
                }
                type == QuickhackType.TURRET_FRIENDLY && node.type == SecurityNodeType.TURRET -> {
                    currentRam -= type.ramCost
                    cooldowns[type] = type.cooldownSec
                    node.isFriendly = true
                    node.isDisabled = false
                    spawnBeam(px, py, pz, node.x, node.y, node.z, 0.1f, 1f, 0.4f)
                    onHackCompletedOnNode(node)
                    return true to "טורט אוטומטי הוסב להילחם לצידך!"
                }
                type == QuickhackType.ATM_SIPHON && node.type == SecurityNodeType.ATM_SAFE -> {
                    if (node.isLooted) return false to "הכספומט כבר נפרץ"
                    currentRam -= type.ramCost
                    cooldowns[type] = type.cooldownSec
                    node.isLooted = true
                    val payout = 260 + (node.uid * 47) % 340
                    onCreditsEarned(payout, "פריצת כספומט")
                    wantedSystem.reportAggressiveHack()
                    spawnBeam(px, py, pz, node.x, node.y, node.z, 1f, 0.85f, 0.1f)
                    onHackCompletedOnNode(node)
                    return true to "נפרץ כספומט: +€\$$payout!"
                }
                else -> return false to "Quickhack זה לא מתאים למתקן (${node.type.displayName})"
            }
        }

        if (target.entityUid != null) {
            val entity = entities.firstOrNull { it.uid == target.entityUid && it.isAlive }
                ?: return false to "המטרה כבר מנוטרלת"
            currentRam -= type.ramCost
            cooldowns[type] = type.cooldownSec
            entity.isHostile = true

            val msg = when (type) {
                QuickhackType.SHORT_CIRCUIT -> {
                    val dmg = if (entity.def.role == CharacterRole.DRONE) 160f else 85f
                    entity.health -= dmg
                    entity.stunnedTimer = 2.5f
                    spawnBeam(px, py, pz, entity.x, entity.y + 1.2f, entity.z, 0f, 0.85f, 1f)
                    "קצר חשמלי: -${dmg.toInt()} HP והלם ל-${entity.def.name}"
                }
                QuickhackType.OVERHEAT -> {
                    entity.health -= 45f
                    entity.burnTimer = 5.0f
                    spawnBeam(px, py, pz, entity.x, entity.y + 1.2f, entity.z, 1f, 0.35f, 0.05f)
                    "התחממות יתר הופעלה על ${entity.def.name}"
                }
                QuickhackType.OPTICS_REBOOT -> {
                    entity.blindedTimer = 6.5f
                    spawnBeam(px, py, pz, entity.x, entity.y + 1.4f, entity.z, 0.85f, 0.1f, 1f)
                    "אופטיקה אותחלה — ${entity.def.name} עיוור ל-6.5 שניות"
                }
                QuickhackType.CYBERWARE_MALFUNCTION -> {
                    entity.health -= 60f
                    entity.stunnedTimer = 4.0f
                    entity.dashCooldown = 8.0f
                    spawnBeam(px, py, pz, entity.x, entity.y + 1.2f, entity.z, 1f, 0.1f, 0.45f)
                    "שתלי ${entity.def.name} הושבתו!"
                }
                QuickhackType.SYSTEM_COLLAPSE -> {
                    val dmg = if (entity.def.role == CharacterRole.MAXTAC || entity.def.role == CharacterRole.GANG_BOSS) 260f else entity.maxHealth + 10f
                    entity.health -= dmg
                    spawnBeam(px, py, pz, entity.x, entity.y + 1.2f, entity.z, 1f, 0f, 0.25f)
                    "קריסת מערכת על ${entity.def.name}!"
                }
                else -> {
                    entity.health -= 55f
                    spawnBeam(px, py, pz, entity.x, entity.y + 1.2f, entity.z, 0f, 0.9f, 1f)
                    "האק הוזרק ל-${entity.def.name}"
                }
            }

            if (entity.def.wantedWeight > 0) {
                wantedSystem.reportAggressiveHack()
            }
            if (entity.health <= 0f) {
                entity.isAlive = false
                onEnemyKilled(entity)
            }
            return true to msg
        }

        return false to "אין מטרה סרוקה"
    }

    private fun spawnBeam(sx: Float, sy: Float, sz: Float, tx: Float, ty: Float, tz: Float, r: Float, g: Float, b: Float) {
        activeBeams.add(QuickhackBeamFx(sx, sy, sz, tx, ty, tz, r, g, b))
    }
}
