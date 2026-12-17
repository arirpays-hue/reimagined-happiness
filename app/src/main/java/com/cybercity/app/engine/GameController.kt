package com.cybercity.app.engine

import android.content.Context
import com.cybercity.app.data.AssetDataLoader
import com.cybercity.app.data.GameCatalog
import com.cybercity.app.data.SaveStateManager
import com.cybercity.app.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.*

class GameController(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val catalog: GameCatalog = AssetDataLoader(context).loadCatalog()
    private val saveManager = SaveStateManager(context)

    val world = WorldStreaming()
    val cyberwareEngine = CyberwareEngine(catalog.cyberwareById)
    val wantedSystem = WantedSystem()
    val gangEngine = GangAndReputationEngine(catalog.gangsById)
    val economy = EconomyAndVendorEngine(catalog, cyberwareEngine, gangEngine, wantedSystem)
    val quickhackEngine = QuickhackEngine()
    val vehiclePhysics = VehiclePhysics(catalog, world)
    val combat = CombatAndPool(world)
    val clockAndMissions = WorldClockAndMissionEngine(catalog.missions)
    val aiDirector = AiDirector(catalog, world, gangEngine)

    // Player spatial state
    @Volatile var playerX = 0f
    @Volatile var playerY = 0f
    @Volatile var playerZ = 0f
    @Volatile var playerYawRad = 0f
    @Volatile var playerPitchRad = 0f
    private var velY = 0f
    private var jumpsUsed = 0
    private var dashTimer = 0f
    private var dashCooldown = 0f

    // Player live combat state
    private var playerHealth = 140f
    private var equippedWeaponId = "w_unity"
    private var ammoInMag = 12
    private var equippedAmmoType = AmmoType.STANDARD
    private var fireCooldown = 0f
    private var sandevistanRemaining = 0f
    private var camoRemaining = 0f
    private var faceplateChargesLeft = 0
    private var installFxTimer = 0f
    private var statusToast = ""
    private var statusToastTimer = 0f

    // Input state from Compose HUD
    @Volatile var moveInputX = 0f
    @Volatile var moveInputY = 0f
    @Volatile var firingHeld = false

    // UI modal & waypoint state
    private var activeModal = ActiveModalSheet.NONE
    private var selectedClinic: RipperdocClinicDef? = null
    private var selectedVendor: VendorDef? = null
    private var waypointX: Float? = null
    private var waypointZ: Float? = null
    private var waypointLabel = ""

    private var uiSyncAccum = 0f
    private var autoSaveAccum = 0f

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    init {
        vehiclePhysics.spawnInitialWorldVehicles()
        aiDirector.populateInitialWorld()
        scope.launch {
            val snap = saveManager.loadSnapshot()
            applySnapshot(snap)
        }
    }

    private fun applySnapshot(snap: SaveSnapshot) {
        synchronized(this) {
            cyberwareEngine.loadFromSnapshot(snap)
            gangEngine.loadFromSnapshot(snap)
            economy.loadFromSnapshot(snap)
            clockAndMissions.loadFromSnapshot(snap)

            playerX = snap.playerX
            playerZ = snap.playerZ
            equippedWeaponId = snap.equippedWeaponId
            equippedAmmoType = snap.equippedAmmoType
            val weapon = catalog.weaponsById[equippedWeaponId] ?: catalog.weapons.first()
            ammoInMag = weapon.magSize
            val stats = currentStats()
            playerHealth = stats.maxHealth.toFloat()
            quickhackEngine.currentRam = stats.maxRam.toFloat()
            faceplateChargesLeft = stats.maxFaceplateCharges
            emitUiSnapshot()
        }
    }

    fun saveGameNow() {
        val snapshot = synchronized(this) {
            SaveSnapshot(
                credits = economy.credits,
                streetCred = gangEngine.streetCred,
                playerLevel = gangEngine.playerLevel,
                playerX = playerX,
                playerZ = playerZ,
                equippedWeaponId = equippedWeaponId,
                ownedWeaponIds = economy.ownedWeaponIds.toList(),
                weaponUpgradeLevels = economy.weaponUpgradeLevels.toMap(),
                equippedAmmoType = equippedAmmoType,
                ammoReserve = economy.ammoReserve.toMap(),
                healCharges = economy.healCharges,
                equippedCyberware = cyberwareEngine.toSnapshotMap(),
                ownedCyberwareIds = cyberwareEngine.ownedIds.toList(),
                ownedVehicleIds = economy.ownedVehicleIds.toList(),
                gangReputations = gangEngine.reputationScores.toMap(),
                completedMissionIds = clockAndMissions.completedMissionIds.toList(),
                lootInventory = economy.lootInventory.toList(),
                worldHour = clockAndMissions.clock.hourFloat,
                worldDay = clockAndMissions.clock.dayCount
            )
        }
        scope.launch { saveManager.saveSnapshot(snapshot) }
    }

    fun currentStats(): PlayerStats =
        cyberwareEngine.computeStats(gangEngine.playerLevel, gangEngine.streetCred, economy.activeBuffs)

    fun addLookDelta(deltaYawRad: Float, deltaPitchRad: Float) {
        playerYawRad += deltaYawRad
        playerPitchRad = (playerPitchRad + deltaPitchRad).coerceIn(-0.65f, 0.72f)
    }

    fun stepFrame(rawDt: Float) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        synchronized(this) {
            if (activeModal != ActiveModalSheet.NONE) {
                if (installFxTimer > 0f) installFxTimer = max(0f, installFxTimer - dt)
                return
            }

            val stats = currentStats()
            if (sandevistanRemaining > 0f) sandevistanRemaining = max(0f, sandevistanRemaining - dt)
            if (camoRemaining > 0f) camoRemaining = max(0f, camoRemaining - dt)
            if (dashTimer > 0f) dashTimer = max(0f, dashTimer - dt)
            if (dashCooldown > 0f) dashCooldown = max(0f, dashCooldown - dt)
            if (fireCooldown > 0f) fireCooldown = max(0f, fireCooldown - dt)
            if (installFxTimer > 0f) installFxTimer = max(0f, installFxTimer - dt)
            if (statusToastTimer > 0f) {
                statusToastTimer -= dt
                if (statusToastTimer <= 0f) statusToast = ""
            }

            val worldDt = if (sandevistanRemaining > 0f) dt * stats.timeDilationFactor else dt

            // 1. Movement / Vehicle Driving
            val activeCar = vehiclePhysics.activeVehicle
            if (activeCar != null) {
                vehiclePhysics.updateDriving(
                    dt = dt,
                    throttle = moveInputY,
                    steer = moveInputX,
                    entities = aiDirector.entities,
                    wantedSystem = wantedSystem,
                    onEntityKilled = ::handleEntityKilled
                )
                playerX = activeCar.x
                playerY = 0.6f
                playerZ = activeCar.z
                playerYawRad = activeCar.yaw
            } else {
                updateFootMovement(dt, stats)
            }

            // 2. Combat Firing
            if (firingHeld && fireCooldown <= 0f && activeCar == null) {
                triggerFire(stats)
            }

            // 3. Projectiles & Loot pickup
            combat.updateProjectiles(
                dt = worldDt,
                playerX = playerX,
                playerY = playerY,
                playerZ = playerZ,
                entities = aiDirector.entities,
                vehicles = vehiclePhysics.vehicles,
                wantedSystem = wantedSystem,
                onPlayerDamaged = { dmg -> applyDamageToPlayer(dmg, stats) },
                onEnemyKilled = ::handleEntityKilled
            )
            combat.collectNearbyLoot(playerX, playerZ) { creds, loot ->
                if (creds > 0) economy.addCredits(creds, "איסוף שלל")
                if (loot != null) {
                    economy.addLootItem(loot)
                    showToast("נאסף שלל: ${loot.name}")
                }
            }

            // 4. Quickhacks & Scanner
            quickhackEngine.update(
                dt = dt,
                stats = stats,
                playerX = playerX,
                playerZ = playerZ,
                playerYawRad = playerYawRad,
                entities = aiDirector.entities,
                nodes = aiDirector.securityNodes
            )

            // 5. AI Director & Police Interceptors
            val policeHasLos = aiDirector.update(
                dt = worldDt,
                playerX = playerX,
                playerY = playerY,
                playerZ = playerZ,
                camoActive = camoRemaining > 0f,
                wantedSystem = wantedSystem,
                vehiclePhysics = vehiclePhysics,
                combat = combat,
                onEnemyKilled = ::handleEntityKilled
            )
            vehiclePhysics.updatePoliceInterceptors(worldDt, playerX, playerZ, wantedSystem.state.stars)

            // 6. Wanted System
            wantedSystem.update(
                dt = dt,
                inPoliceLineOfSight = policeHasLos,
                camoActive = camoRemaining > 0f,
                heatDecayBonus = stats.heatDecayBonus
            )

            // 7. Economy timers, World Clock & Missions
            economy.updateTimers(dt)
            clockAndMissions.update(
                dt = dt,
                playerX = playerX,
                playerZ = playerZ,
                inVehicle = activeCar != null,
                onMissionCompleted = ::handleMissionCompleted,
                onMissionFailed = { msg -> showToast(msg) },
                onSpawnStreetEncounter = { px, pz -> aiDirector.spawnStreetEncounterNear(px, pz) }
            )

            uiSyncAccum += dt
            if (uiSyncAccum >= 0.08f) {
                uiSyncAccum = 0f
                emitUiSnapshot()
            }
            autoSaveAccum += dt
            if (autoSaveAccum >= 18f) {
                autoSaveAccum = 0f
                saveGameNow()
            }
        }
    }

    private fun updateFootMovement(dt: Float, stats: PlayerStats) {
        val speed = stats.moveSpeed * (if (dashTimer > 0f) 2.5f else 1.0f)
        val forwardX = sin(playerYawRad)
        val forwardZ = -cos(playerYawRad)
        val rightX = cos(playerYawRad)
        val rightZ = sin(playerYawRad)

        val vx = (forwardX * moveInputY + rightX * moveInputX) * speed
        val vz = (forwardZ * moveInputY + rightZ * moveInputX) * speed

        val (rx, rz, _) = world.resolveCollision(playerX + vx * dt, playerZ + vz * dt, 0.55f)
        playerX = rx
        playerZ = rz

        // Gravity & Jumping (supports Double Jump with Reinforced Tendons)
        if (playerY > 0f || velY > 0f) {
            playerY += velY * dt
            velY -= 21f * dt
            if (playerY <= 0f) {
                playerY = 0f
                velY = 0f
                jumpsUsed = 0
            }
        }
    }

    private fun triggerFire(stats: PlayerStats) {
        val weapon = catalog.weaponsById[equippedWeaponId] ?: return
        if (!weapon.isMelee) {
            if (ammoInMag <= 0) {
                reloadWeapon()
                return
            }
            ammoInMag--
        }
        fireCooldown = 1f / weapon.fireRate.coerceAtLeast(0.4f)
        val lvl = economy.weaponUpgradeLevels[weapon.id] ?: 0
        combat.firePlayerWeapon(
            weapon = weapon,
            upgradeLevel = lvl,
            ammoType = equippedAmmoType,
            stats = stats,
            activeBuffs = economy.activeBuffs,
            px = playerX,
            py = playerY + 1.55f,
            pz = playerZ,
            yawRad = playerYawRad,
            pitchRad = playerPitchRad,
            entities = aiDirector.entities,
            vehicles = vehiclePhysics.vehicles,
            wantedSystem = wantedSystem,
            onEnemyKilled = ::handleEntityKilled
        )
    }

    private fun applyDamageToPlayer(rawDamage: Float, stats: PlayerStats) {
        val mitigation = 100f / (100f + stats.armorRating * 1.4f)
        val dmg = (rawDamage * mitigation).coerceAtLeast(2f)
        playerHealth -= dmg
        clockAndMissions.markMissionAlerted()

        if (playerHealth <= 0f) {
            val hasSecondHeart = cyberwareEngine.equipped[CyberwareSlot.CIRCULATORY_SYSTEM]?.id == "cw_circ_secondheart"
            if (hasSecondHeart && economy.healCharges > 0) {
                economy.healCharges--
                playerHealth = stats.maxHealth * 0.85f
                showToast("Second Heart הפעיל החייאה אוטומטית!")
            } else {
                val hospitalFee = min(400, economy.credits / 5)
                if (hospitalFee > 0) economy.spendCredits(hospitalFee, "פינוי Trauma Team")
                playerX = 0f; playerZ = 0f; playerY = 0f
                vehiclePhysics.activeVehicle = null
                wantedSystem.resetViaFaceplate()
                playerHealth = stats.maxHealth.toFloat()
                showToast("פינוי Trauma Team למרכז העיר")
            }
        }
    }

    private fun handleEntityKilled(e: WorldEntity) {
        combat.spawnLootDrop(e.x, e.z, e.def.creditDrop, e.def.name)
        val gangEnum = runCatching { GangId.valueOf(e.def.gangId) }.getOrDefault(GangId.NONE)
        if (gangEnum != GangId.NONE && gangEnum != GangId.NCPD_CORP) {
            gangEngine.adjustReputation(gangEnum, -5)
            gangEngine.addStreetCred(8)
        }
        if (e.def.wantedWeight > 0) {
            wantedSystem.reportOfficerKill(e.def.wantedWeight)
            gangEngine.addStreetCred(12)
        }

        val mission = clockAndMissions.activeMission
        if (mission != null && (e.isMissionTarget || gangEnum == mission.def.targetGangId)) {
            if (mission.def.type == MissionType.ASSASSINATION || mission.def.type == MissionType.AREA_DEFENSE) {
                clockAndMissions.recordMissionProgress(1, ::handleMissionCompleted)
            }
        }
    }

    private fun handleMissionCompleted(mission: MissionDef, totalCredits: Int, credReward: Int) {
        economy.addCredits(totalCredits, "חוזה הושלם")
        val leveled = gangEngine.addStreetCred(credReward)
        gangEngine.adjustReputation(mission.clientGangId, 14)
        gangEngine.adjustReputation(mission.targetGangId, -10)
        val extra = if (leveled) " | עלית לרמה ${gangEngine.playerLevel}!" else ""
        showToast("חוזה הושלם: +€\$$totalCredits (+$credReward Street Cred)$extra")
        waypointX = null; waypointZ = null; waypointLabel = ""
        saveGameNow()
    }

    // --- Player Actions from Compose HUD ---

    fun jump() = synchronized(this) {
        if (vehiclePhysics.activeVehicle != null) return
        val maxJumps = if (currentStats().doubleJumpEnabled) 2 else 1
        if (jumpsUsed < maxJumps) {
            velY = if (jumpsUsed == 0) 8.4f else 9.2f
            jumpsUsed++
            if (jumpsUsed == 2) showToast("Double Jump!")
        }
    }

    fun dash() = synchronized(this) {
        if (vehiclePhysics.activeVehicle != null || dashCooldown > 0f) return
        dashTimer = 0.24f
        dashCooldown = 1.6f
    }

    fun reloadWeapon() = synchronized(this) {
        val weapon = catalog.weaponsById[equippedWeaponId] ?: return
        if (weapon.isMelee) return
        val needed = weapon.magSize - ammoInMag
        if (needed <= 0) return
        val avail = economy.ammoReserve[equippedAmmoType] ?: 0
        if (avail <= 0) {
            showToast("אזלה תחמושת ${equippedAmmoType.displayName}!")
            return
        }
        val take = min(needed, avail)
        ammoInMag += take
        economy.ammoReserve[equippedAmmoType] = avail - take
        emitUiSnapshot()
    }

    fun cycleWeapon() = synchronized(this) {
        val owned = economy.ownedWeaponIds.toList()
        if (owned.isEmpty()) return
        val idx = owned.indexOf(equippedWeaponId)
        val nextId = owned[(idx + 1) % owned.size]
        equipWeaponById(nextId)
    }

    fun equipWeaponById(id: String) = synchronized(this) {
        if (id !in economy.ownedWeaponIds) return
        val w = catalog.weaponsById[id] ?: return
        equippedWeaponId = id
        ammoInMag = w.magSize
        equippedAmmoType = w.ammoType
        showToast("נשק פעיל: ${w.name}")
        emitUiSnapshot()
    }

    fun cycleAmmoType() = synchronized(this) {
        val all = AmmoType.entries
        equippedAmmoType = all[(equippedAmmoType.ordinal + 1) % all.size]
        showToast("תחמושת: ${equippedAmmoType.displayName}")
        emitUiSnapshot()
    }

    fun useHealCharge() = synchronized(this) {
        val stats = currentStats()
        if (economy.healCharges <= 0) {
            showToast("אין ערכות ריפוי! קנה אצל MedTech")
            return
        }
        if (playerHealth >= stats.maxHealth) return
        economy.healCharges--
        val healAmt = 65f + stats.healBonus
        playerHealth = min(stats.maxHealth.toFloat(), playerHealth + healAmt)
        showToast("ריפוי +${healAmt.toInt()} HP")
        emitUiSnapshot()
    }

    fun toggleSandevistan() = synchronized(this) {
        val stats = currentStats()
        if (stats.sandevistanDuration <= 0f) {
            showToast("התקן Sandevistan אצל Ripperdoc כדי להאט זמן")
            return
        }
        if (sandevistanRemaining > 0f) {
            sandevistanRemaining = 0f
        } else {
            sandevistanRemaining = stats.sandevistanDuration
            showToast("Sandevistan פעיל (${(stats.timeDilationFactor * 100).toInt()}% זמן)")
        }
        emitUiSnapshot()
    }

    fun toggleOpticalCamo() = synchronized(this) {
        val stats = currentStats()
        if (stats.camoDuration <= 0f) {
            showToast("התקן Optical Camo אצל Ripperdoc להסוואה")
            return
        }
        if (camoRemaining > 0f) {
            camoRemaining = 0f
        } else {
            camoRemaining = stats.camoDuration
            showToast("Optical Camo הופעל — קו ראייה מנותק")
        }
        emitUiSnapshot()
    }

    fun triggerFaceplateReset() = synchronized(this) {
        if (faceplateChargesLeft <= 0) {
            showToast("התקן Behavioral Faceplate אצל Ripperdoc לאיפוס מבוקשות")
            return
        }
        if (wantedSystem.resetViaFaceplate()) {
            faceplateChargesLeft--
            showToast("Faceplate שינה זהות! המבוקשות אופסה ל-0★")
        } else {
            showToast("אין מבוקשות פעילה כרגע")
        }
        emitUiSnapshot()
    }

    fun toggleScanner() = synchronized(this) {
        quickhackEngine.scannerActive = !quickhackEngine.scannerActive
        emitUiSnapshot()
    }

    fun castQuickhack(type: QuickhackType) = synchronized(this) {
        val (_, msg) = quickhackEngine.executeQuickhack(
            type = type,
            px = playerX,
            py = playerY + 1.5f,
            pz = playerZ,
            entities = aiDirector.entities,
            nodes = aiDirector.securityNodes,
            onCreditsEarned = { amt, reason -> economy.addCredits(amt, reason) },
            onHackCompletedOnNode = { _ ->
                val m = clockAndMissions.activeMission
                if (m != null && m.def.type == MissionType.DATA_HACK) {
                    clockAndMissions.recordMissionProgress(1, ::handleMissionCompleted)
                }
            },
            onEnemyKilled = ::handleEntityKilled,
            wantedSystem = wantedSystem
        )
        showToast(msg)
        emitUiSnapshot()
    }

    fun toggleEnterExitVehicle() = synchronized(this) {
        if (vehiclePhysics.activeVehicle != null) {
            val pos = vehiclePhysics.exitVehicle()
            if (pos != null) {
                playerX = pos.first
                playerZ = pos.second
                playerY = 0f
                showToast("יצאת מהרכב")
            }
        } else {
            val (_, msg) = vehiclePhysics.enterNearestVehicle(playerX, playerZ, wantedSystem)
            showToast(msg)
        }
        emitUiSnapshot()
    }

    fun openRipperdocModal(clinic: RipperdocClinicDef? = null) = synchronized(this) {
        selectedClinic = clinic ?: findNearbyRipperdoc() ?: catalog.ripperdocs.first()
        activeModal = ActiveModalSheet.RIPPERDOC
        emitUiSnapshot()
    }

    fun openVendorModal(vendor: VendorDef? = null) = synchronized(this) {
        selectedVendor = vendor ?: findNearbyVendor() ?: catalog.vendors.first()
        activeModal = ActiveModalSheet.SHOP
        emitUiSnapshot()
    }

    fun openGangsAndMapModal() = synchronized(this) {
        activeModal = ActiveModalSheet.GANGS_AND_MAP
        emitUiSnapshot()
    }

    fun closeModal() = synchronized(this) {
        activeModal = ActiveModalSheet.NONE
        emitUiSnapshot()
    }

    // --- Modal Shop / Ripperdoc / Mission Actions ---

    fun installImplant(implant: CyberwareDef) = synchronized(this) {
        val clinic = selectedClinic ?: catalog.ripperdocs.first()
        val (ok, msg) = economy.installCyberwareAtClinic(implant, clinic)
        if (ok) {
            installFxTimer = 1.2f
            val stats = currentStats()
            playerHealth = min(playerHealth + implant.healthBonus, stats.maxHealth.toFloat())
            faceplateChargesLeft = stats.maxFaceplateCharges
            saveGameNow()
        }
        showToast(msg)
        emitUiSnapshot()
    }

    fun unequipImplantSlot(slot: CyberwareSlot) = synchronized(this) {
        if (cyberwareEngine.unequipSlot(slot)) {
            showToast("הוסר שתל מ-${slot.displayName}")
            emitUiSnapshot()
        }
    }

    fun buyOrEquipWeapon(weapon: WeaponDef) = synchronized(this) {
        val vendor = selectedVendor ?: catalog.vendors.first()
        if (weapon.id in economy.ownedWeaponIds) {
            equipWeaponById(weapon.id)
        } else {
            val (ok, msg) = economy.buyWeapon(weapon, vendor)
            if (ok) {
                equipWeaponById(weapon.id)
                saveGameNow()
            }
            showToast(msg)
            emitUiSnapshot()
        }
    }

    fun upgradeWeaponAtVendor(weapon: WeaponDef) = synchronized(this) {
        val vendor = selectedVendor ?: catalog.vendors.first()
        val (ok, msg) = economy.upgradeWeapon(weapon, vendor)
        if (ok) saveGameNow()
        showToast(msg)
        emitUiSnapshot()
    }

    fun buyAmmoAtVendor(ammoType: AmmoType) = synchronized(this) {
        val vendor = selectedVendor ?: catalog.vendors.first()
        val (_, msg) = economy.buyAmmoPack(ammoType, vendor)
        showToast(msg)
        emitUiSnapshot()
    }

    fun buyHealAtVendor() = synchronized(this) {
        val vendor = selectedVendor ?: catalog.vendors.first()
        val (_, msg) = economy.buyHealPack(vendor)
        showToast(msg)
        emitUiSnapshot()
    }

    fun buyBuffAtVendor(name: String, cost: Int, dmgBonus: Float, spdBonus: Float, armBonus: Int) = synchronized(this) {
        val vendor = selectedVendor ?: catalog.vendors.first()
        val (_, msg) = economy.buyBuffConsumable(name, cost, dmgBonus, spdBonus, armBonus, vendor)
        showToast(msg)
        emitUiSnapshot()
    }

    fun buyOrSummonVehicle(vehicle: VehicleDef) = synchronized(this) {
        val vendor = selectedVendor ?: catalog.vendors.first()
        if (vehicle.id in economy.ownedVehicleIds) {
            vehiclePhysics.spawnOwnedVehicleNear(vehicle, playerX, playerZ)
            showToast("${vehicle.name} שוגר אליך לרחוב!")
        } else {
            val (ok, msg) = economy.buyVehicle(vehicle, vendor)
            if (ok) {
                vehiclePhysics.spawnOwnedVehicleNear(vehicle, playerX, playerZ)
                saveGameNow()
            }
            showToast(msg)
        }
        emitUiSnapshot()
    }

    fun repairVehicleAtGarage() = synchronized(this) {
        val vendor = selectedVendor ?: catalog.vendors.first()
        val cost = economy.getDiscountedPrice(220, vendor.gangId)
        if (!economy.spendCredits(cost, "תיקון רכב")) {
            showToast("נדרש €\$$cost לתיקון")
            return
        }
        val repaired = vehiclePhysics.repairActiveOrNearest(playerX, playerZ)
        showToast(if (repaired != null) "${repaired.def.name} תוקן ל-100%" else "הרכב הקרוב תוקן")
        emitUiSnapshot()
    }

    fun tuneVehicleAtGarage(upgradeArmor: Boolean) = synchronized(this) {
        val vendor = selectedVendor ?: catalog.vendors.first()
        val cost = economy.getDiscountedPrice(750, vendor.gangId)
        if (!economy.spendCredits(cost, if (upgradeArmor) "שיפור שריון רכב" else "שיפור מנוע רכב")) {
            showToast("נדרש €\$$cost לשיפור")
            return
        }
        val (_, msg) = vehiclePhysics.tuneVehicle(playerX, playerZ, upgradeArmor)
        showToast(msg)
        emitUiSnapshot()
    }

    fun clearWantedAtGarage() = synchronized(this) {
        val vendor = selectedVendor ?: catalog.vendors.first()
        val (_, msg) = economy.payGarageClearWanted(vendor)
        showToast(msg)
        emitUiSnapshot()
    }

    fun sellLoot(item: LootItem) = synchronized(this) {
        val (_, msg) = economy.sellLootItem(item)
        showToast(msg)
        emitUiSnapshot()
    }

    fun sellAllLoot() = synchronized(this) {
        val (_, msg) = economy.sellAllLoot()
        showToast(msg)
        emitUiSnapshot()
    }

    fun acceptMission(mission: MissionDef) = synchronized(this) {
        val (_, msg) = clockAndMissions.startMission(mission) { def ->
            aiDirector.spawnMissionObjectives(def)
        }
        waypointX = mission.targetX
        waypointZ = mission.targetZ
        waypointLabel = mission.title
        activeModal = ActiveModalSheet.NONE
        showToast(msg)
        emitUiSnapshot()
    }

    fun setWaypointOrFastTravel(x: Float, z: Float, label: String, fastTravel: Boolean) = synchronized(this) {
        if (fastTravel) {
            if (wantedSystem.state.stars > 0) {
                showToast("לא ניתן לבצע Fast Travel בזמן מבוקשות פעילה!")
                return
            }
            val (rx, rz, _) = world.resolveCollision(x + 3f, z + 3f, 0.8f)
            vehiclePhysics.activeVehicle = null
            playerX = rx
            playerZ = rz
            playerY = 0f
            activeModal = ActiveModalSheet.NONE
            showToast("הגעת ל-$label")
        } else {
            waypointX = x
            waypointZ = z
            waypointLabel = label
            showToast("סומן יעד במפה: $label")
        }
        emitUiSnapshot()
    }

    private fun findNearbyRipperdoc(): RipperdocClinicDef? {
        return catalog.ripperdocs.firstOrNull { hypot(it.x - playerX, it.z - playerZ) < 11f }
    }

    private fun findNearbyVendor(): VendorDef? {
        return catalog.vendors.firstOrNull { hypot(it.x - playerX, it.z - playerZ) < 11f }
    }

    private fun showToast(msg: String) {
        statusToast = msg
        statusToastTimer = 3.2f
    }

    private fun buildMinimapBlips(): List<MinimapBlip> {
        val blips = mutableListOf<MinimapBlip>()
        val range = 70f
        fun addIfInRange(wx: Float, wz: Float, hex: String, label: String, size: Float) {
            val dx = wx - playerX
            val dz = wz - playerZ
            if (abs(dx) <= range && abs(dz) <= range) {
                blips.add(MinimapBlip(dx / range, dz / range, hex, label, size))
            }
        }
        catalog.ripperdocs.forEach { addIfInRange(it.x, it.z, "#00E5FF", "R", 8f) }
        catalog.vendors.forEach { addIfInRange(it.x, it.z, "#FFD740", "$", 7f) }
        vehiclePhysics.vehicles.forEach { v ->
            if (v.health > 0f && v.uid != vehiclePhysics.activeVehicle?.uid) {
                addIfInRange(v.x, v.z, if (v.isPoliceChaser) "#2979FF" else "#B0BEC5", "V", 5.5f)
            }
        }
        aiDirector.entities.forEach { e ->
            if (e.isAlive && e.def.role != CharacterRole.CIVILIAN) {
                val hex = when {
                    e.def.role == CharacterRole.MAXTAC -> "#00E676"
                    e.def.gangId == GangId.NCPD_CORP.name -> "#2979FF"
                    e.isHostile || e.isMissionTarget -> "#FF1744"
                    else -> "#FF9100"
                }
                addIfInRange(e.x, e.z, hex, "", if (e.isMissionTarget) 7.5f else 5f)
            }
        }
        waypointX?.let { wx ->
            waypointZ?.let { wz ->
                val dx = (wx - playerX).coerceIn(-range, range)
                val dz = (wz - playerZ).coerceIn(-range, range)
                blips.add(MinimapBlip(dx / range, dz / range, "#FFEA00", "★", 9f))
            }
        }
        return blips
    }

    private fun emitUiSnapshot() {
        val stats = currentStats()
        val weapon = catalog.weaponsById[equippedWeaponId] ?: catalog.weapons.firstOrNull()
        val activeCar = vehiclePhysics.activeVehicle
        val nearCar = if (activeCar == null) vehiclePhysics.findNearestVehicle(playerX, playerZ) else null
        val activeBoss = aiDirector.entities.firstOrNull {
            it.isAlive && (it.def.role == CharacterRole.MAXTAC || it.def.role == CharacterRole.GANG_BOSS) &&
                hypot(it.x - playerX, it.z - playerZ) < 42f
        }

        _uiState.value = GameUiState(
            health = playerHealth.coerceAtLeast(0f),
            maxHealth = stats.maxHealth,
            armor = stats.armorRating,
            ram = quickhackEngine.currentRam,
            maxRam = stats.maxRam,
            credits = economy.credits,
            streetCred = gangEngine.streetCred,
            playerLevel = gangEngine.playerLevel,
            currentDistrict = world.getDistrictAt(playerX, playerZ),
            stats = stats,
            wanted = wantedSystem.state,
            clock = clockAndMissions.clock,
            equippedWeapon = weapon,
            weaponUpgradeLevel = weapon?.let { economy.weaponUpgradeLevels[it.id] ?: 0 } ?: 0,
            ammoInMag = ammoInMag,
            ammoReserveCount = economy.ammoReserve[equippedAmmoType] ?: 0,
            equippedAmmoType = equippedAmmoType,
            healCharges = economy.healCharges,
            inVehicle = activeCar != null,
            currentVehicleName = activeCar?.def?.name ?: "",
            vehicleSpeedKmh = activeCar?.let { abs(it.speed * 3.6f).toInt() } ?: 0,
            vehicleHealthRatio = activeCar?.let { (it.health / it.maxHealth).coerceIn(0f, 1f) } ?: 1f,
            canEnterVehicle = activeCar == null && nearCar != null,
            nearbyVehicleName = nearCar?.def?.name ?: "",
            nearbyRipperdoc = findNearbyRipperdoc(),
            nearbyVendor = findNearbyVendor(),
            scannerActive = quickhackEngine.scannerActive,
            scannedTarget = quickhackEngine.lockedTarget,
            sandevistanActive = sandevistanRemaining > 0f,
            sandevistanRemaining = sandevistanRemaining,
            camoActive = camoRemaining > 0f,
            camoRemaining = camoRemaining,
            faceplateCharges = faceplateChargesLeft,
            activeMission = clockAndMissions.activeMission,
            activeBuffs = economy.activeBuffs.toList(),
            transactions = economy.notices.toList(),
            statusToast = statusToast,
            installFxTimer = installFxTimer,
            activeModal = activeModal,
            selectedClinic = selectedClinic,
            selectedVendor = selectedVendor,
            gangReputations = gangEngine.reputationScores.toMap(),
            equippedCyberware = cyberwareEngine.equipped.toMap(),
            ownedWeaponIds = economy.ownedWeaponIds.toSet(),
            ownedCyberwareIds = cyberwareEngine.ownedIds.toSet(),
            ownedVehicleIds = economy.ownedVehicleIds.toSet(),
            weaponUpgradeLevels = economy.weaponUpgradeLevels.toMap(),
            completedMissionIds = clockAndMissions.completedMissionIds.toSet(),
            lootInventory = economy.lootInventory.toList(),
            minimapBlips = buildMinimapBlips(),
            waypointX = waypointX,
            waypointZ = waypointZ,
            waypointLabel = waypointLabel,
            playerX = playerX,
            playerZ = playerZ,
            playerYawDeg = Math.toDegrees(playerYawRad.toDouble()).toFloat(),
            bossName = activeBoss?.def?.name ?: "",
            bossHealthRatio = activeBoss?.let { (it.health / it.maxHealth).coerceIn(0f, 1f) } ?: 0f
        )
    }
}
