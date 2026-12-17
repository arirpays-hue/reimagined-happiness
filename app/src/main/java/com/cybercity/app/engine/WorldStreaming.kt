package com.cybercity.app.engine

import com.cybercity.app.model.DistrictId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class CityBuilding(
    val id: Int,
    val cx: Float,
    val cz: Float,
    val halfW: Float,
    val halfD: Float,
    val height: Float,
    val district: DistrictId,
    val bodyR: Float,
    val bodyG: Float,
    val bodyB: Float,
    val neonR: Float,
    val neonG: Float,
    val neonB: Float
)

data class CityRoad(
    val cx: Float,
    val cz: Float,
    val halfW: Float,
    val halfD: Float
)

class WorldStreaming {

    val worldHalfExtent = 110f
    val allBuildings: List<CityBuilding>
    val roads: List<CityRoad>

    init {
        val built = mutableListOf<CityBuilding>()
        val roadList = mutableListOf<CityRoad>()
        var bid = 1

        // Main orthogonal avenues (clear of buildings for smooth driving)
        val roadCoords = listOf(-80f, -40f, 0f, 40f, 80f)
        for (rc in roadCoords) {
            roadList.add(CityRoad(rc, 0f, 6.5f, worldHalfExtent))
            roadList.add(CityRoad(0f, rc, worldHalfExtent, 6.5f))
        }
        roads = roadList

        // Populate city blocks between roads with district-styled skyscrapers
        val centers = listOf(-100f, -60f, -20f, 20f, 60f, 100f)
        for (bx in centers) {
            for (bz in centers) {
                // Keep central plaza open around spawn (0,0) and keep clinic/shop courtyards clear
                if (abs(bx) < 25f && abs(bz) < 25f) continue
                val district = getDistrictAt(bx, bz)
                val hash = ((bx.toInt() * 73856093) xor (bz.toInt() * 19349663))
                val hBase = when (district) {
                    DistrictId.NEON_CORE -> 24f + abs(hash % 28)
                    DistrictId.INDUSTRIAL -> 12f + abs(hash % 14)
                    DistrictId.SLUMS -> 10f + abs(hash % 16)
                    DistrictId.HARBOR -> 8f + abs(hash % 12)
                }
                val (nr, ng, nb) = when (district) {
                    DistrictId.SLUMS -> Triple(1.0f, 0.08f, 0.65f)
                    DistrictId.NEON_CORE -> Triple(0.0f, 0.9f, 1.0f)
                    DistrictId.INDUSTRIAL -> Triple(1.0f, 0.45f, 0.05f)
                    DistrictId.HARBOR -> Triple(0.05f, 0.92f, 0.48f)
                }
                val shade = 0.08f + (abs(hash % 10) * 0.008f)
                built.add(
                    CityBuilding(
                        id = bid++,
                        cx = bx,
                        cz = bz,
                        halfW = 9.5f,
                        halfD = 9.5f,
                        height = hBase,
                        district = district,
                        bodyR = shade,
                        bodyG = shade + 0.015f,
                        bodyB = shade + 0.04f,
                        neonR = nr,
                        neonG = ng,
                        neonB = nb
                    )
                )
            }
        }
        allBuildings = built
    }

    fun getDistrictAt(x: Float, z: Float): DistrictId {
        return when {
            x < 0f && z < 0f -> DistrictId.SLUMS
            x >= 0f && z < 0f -> DistrictId.NEON_CORE
            x < 0f && z >= 0f -> DistrictId.INDUSTRIAL
            else -> DistrictId.HARBOR
        }
    }

    fun getVisibleBuildings(camX: Float, camZ: Float, viewRadius: Float = 135f): List<CityBuilding> {
        val rSq = viewRadius * viewRadius
        return allBuildings.filter { b ->
            val dx = b.cx - camX
            val dz = b.cz - camZ
            (dx * dx + dz * dz) <= rSq
        }
    }

    /**
     * Resolves circular entity collision against buildings and world bounds.
     * Returns pair (newX, newZ) and whether a collision occurred.
     */
    fun resolveCollision(x: Float, z: Float, radius: Float): Triple<Float, Float, Boolean> {
        var nx = x.coerceIn(-worldHalfExtent + 2f, worldHalfExtent - 2f)
        var nz = z.coerceIn(-worldHalfExtent + 2f, worldHalfExtent - 2f)
        var hit = (nx != x || nz != z)

        for (b in allBuildings) {
            val minX = b.cx - b.halfW - radius
            val maxX = b.cx + b.halfW + radius
            val minZ = b.cz - b.halfD - radius
            val maxZ = b.cz + b.halfD + radius

            if (nx > minX && nx < maxX && nz > minZ && nz < maxZ) {
                val pushLeft = abs(nx - minX)
                val pushRight = abs(maxX - nx)
                val pushTop = abs(nz - minZ)
                val pushBottom = abs(maxZ - nz)
                val smallest = min(min(pushLeft, pushRight), min(pushTop, pushBottom))
                when (smallest) {
                    pushLeft -> nx = minX
                    pushRight -> nx = maxX
                    pushTop -> nz = minZ
                    else -> nz = maxZ
                }
                hit = true
            }
        }
        return Triple(nx, nz, hit)
    }

    fun hasLineOfSight(x1: Float, z1: Float, x2: Float, z2: Float): Boolean {
        val steps = 8
        for (i in 1 until steps) {
            val t = i / steps.toFloat()
            val px = x1 + (x2 - x1) * t
            val pz = z1 + (z2 - z1) * t
            for (b in allBuildings) {
                if (abs(px - b.cx) < b.halfW && abs(pz - b.cz) < b.halfD) {
                    return false
                }
            }
        }
        return true
    }

    fun clampToRoadY(y: Float): Float = max(0f, y)
}
