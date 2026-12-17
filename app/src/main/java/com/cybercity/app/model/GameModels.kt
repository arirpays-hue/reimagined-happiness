package com.cybercity.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class DistrictId(val displayName: String, val accentHex: String) {
    SLUMS("שכונת עוני (Slums)", "#FF00AA"),
    NEON_CORE("מרכז ניאון (Neon Core)", "#00E5FF"),
    INDUSTRIAL("אזור תעשייה (Industrial)", "#FF6D00"),
    HARBOR("נמל (Harbor)", "#00E676")
}

@Serializable
enum class Rarity(val displayName: String, val colorHex: String, val multiplier: Float) {
    COMMON("Common", "#B0BEC5", 1.0f),
    UNCOMMON("Uncommon", "#69F0AE", 1.15f),
    RARE("Rare", "#40C4FF", 1.35f),
    EPIC("Epic", "#E040FB", 1.6f),
    LEGENDARY("Legendary", "#FFD740", 1.95f)
}

@Serializable
enum class AmmoType(val displayName: String, val armorPen: Float, val empBonus: Boolean, val splashRadius: Float) {
    STANDARD("רגילה", 0.0f, false, 0.0f),
    ARMOR_PIERCING("חודרת שריון", 0.55f, false, 0.0f),
    SHOCK("הלם EMP", 0.25f, true, 1.5f),
    EXPLOSIVE("נפיצה", 0.45f, false, 4.5f)
}

@Serializable
enum class WeaponCategory {
    PISTOL, SMG, RIFLE, SHOTGUN, SNIPER, TECH, SMART, HEAVY, MELEE
}

@Serializable
data class WeaponDef(
    val id: String,
    val name: String,
    val category: WeaponCategory,
    val rarity: Rarity,
    val damage: Int,
    val fireRate: Float,
    val magSize: Int,
    val range: Float,
    val spread: Float,
    val price: Int,
    val ammoType: AmmoType,
    val isMelee: Boolean = false,
    val colorHex: String = "#00E5FF",
    val description: String = ""
)

@Serializable
enum class CharacterRole {
    CIVILIAN, GANG_LIGHT, GANG_MELEE, GANG_HEAVY, GANG_HACKER, GANG_BOSS,
    NCPD_OFFICER, DRONE, SWAT, MAXTAC, VENDOR_NPC
}

@Serializable
data class CharacterDef(
    val id: String,
    val name: String,
    val role: CharacterRole,
    val gangId: String,
    val maxHealth: Int,
    val speed: Float,
    val damage: Int,
    val weaponId: String,
    val creditDrop: Int,
    val wantedWeight: Int,
    val colorHex: String
)

@Serializable
enum class VehicleType(val displayName: String) {
    SPORTS_CAR("מכונית ספורט"),
    HYPERCAR("הייפרקאר"),
    MOTORCYCLE("אופנוע"),
    POLICE_INTERCEPTOR("ניידת משטרה"),
    ARMORED_VAN("ואן משוריין"),
    STREET_SEDAN("סדאן רחוב"),
    CORP_SEDAN("סדאן תאגיד"),
    NOMAD_TRUCK("טנדר משוריין")
}

@Serializable
data class VehicleDef(
    val id: String,
    val name: String,
    val type: VehicleType,
    val maxSpeed: Float,
    val acceleration: Float,
    val handling: Float,
    val maxHealth: Int,
    val armor: Int,
    val price: Int,
    val colorHex: String,
    val description: String = ""
)

/**
 * All 11 Cyberware slots required by the GDD specification.
 */
@Serializable
enum class CyberwareSlot(val displayName: String) {
    FRONTAL_CORTEX("קליפת המוח הקדמית"),
    OPERATING_SYSTEM("מערכת הפעלה (OS)"),
    ARMS("זרועות (Arms)"),
    SKELETON("שלד (Skeleton)"),
    NERVOUS_SYSTEM("מערכת עצבים"),
    INTEGUMENTARY_SYSTEM("עור ושריון תת-עורי"),
    CIRCULATORY_SYSTEM("מערכת הדם"),
    LEGS("רגליים (Legs)"),
    HANDS("ידיים (Hands)"),
    FACE("פנים ואופטיקה"),
    IMMUNE_SYSTEM("מערכת חיסון")
}

@Serializable
data class CyberwareDef(
    val id: String,
    val name: String,
    val slot: CyberwareSlot,
    val tier: Int,
    val capacityCost: Int,
    val price: Int,
    val exclusiveClinicId: String = "",
    val maxRamBonus: Int = 0,
    val ramRegenBonus: Float = 0f,
    val timeDilationFactor: Float = 1f,
    val sandevistanDuration: Float = 0f,
    val armorBonus: Int = 0,
    val healthBonus: Int = 0,
    val healBonus: Int = 0,
    val doubleJump: Boolean = false,
    val speedBonus: Float = 0f,
    val heatDecayBonus: Float = 0f,
    val faceplateCharges: Int = 0,
    val camoDuration: Float = 0f,
    val meleeDamageBonus: Float = 0f,
    val critChanceBonus: Float = 0f,
    val description: String = ""
)

@Serializable
enum class GangId(val displayName: String) {
    NONE("עצמאי"),
    STREET_PUNKS("Neon Vipers"),
    CHROME_BRUISERS("Chrome Bruisers"),
    NET_SYNDICATE("Zero-Day Syndicate"),
    NCPD_CORP("NCPD & MaxTac")
}

@Serializable
enum class ReputationLevel(val displayName: String, val discountPercent: Float, val isHostileOnSight: Boolean) {
    HOSTILE("עוין", 0.0f, true),
    UNFRIENDLY("חשדן", 0.0f, false),
    NEUTRAL("ניטרלי", 0.0f, false),
    FRIENDLY("ידידותי", 0.12f, false),
    ALLIED("בעל ברית", 0.25f, false)
}

@Serializable
data class GangDef(
    val id: GangId,
    val name: String,
    val district: DistrictId,
    val style: String,
    val preferredWeapons: List<String>,
    val colorHex: String,
    val initialReputation: Int,
    val perkDescription: String
)

@Serializable
enum class VendorType(val displayName: String) {
    RIPPERDOC("מרפאת Ripperdoc"),
    WEAPON_DEALER("סוחר נשק / שוק שחור"),
    VEHICLE_GARAGE("מוסך ורכבים"),
    STREET_VENDOR("תרופות, ציוד ומכירת שלל")
}

@Serializable
data class RipperdocClinicDef(
    val id: String,
    val name: String,
    val district: DistrictId,
    val specialty: String,
    val gangId: GangId,
    val trustTier: Int,
    val installFeePercent: Float,
    val x: Float,
    val z: Float,
    val colorHex: String
)

@Serializable
data class VendorDef(
    val id: String,
    val name: String,
    val type: VendorType,
    val district: DistrictId,
    val gangId: GangId,
    val x: Float,
    val z: Float,
    val colorHex: String,
    val description: String
)

@Serializable
data class VendorsPayload(
    val ripperdocs: List<RipperdocClinicDef>,
    val shops: List<VendorDef>
)

@Serializable
enum class VendorItemCategory {
    WEAPON, SPECIAL_AMMO, HEAL_KIT, BUFF_ITEM, VEHICLE, HACK_COMPONENT
}

@Serializable
data class VendorItemDef(
    val id: String,
    val name: String,
    val category: VendorItemCategory,
    val price: Int,
    val description: String,
    val refId: String = "",
    val quantity: Int = 1
)

@Serializable
enum class MissionType(val displayName: String) {
    ASSASSINATION("חיסול יעד"),
    DATA_HACK("פריצה וחילוץ"),
    AREA_DEFENSE("הגנת אזור"),
    VEHICLE_RUN("מרדף / הובלה ברכב")
}

@Serializable
data class MissionDef(
    val id: String,
    val title: String,
    val type: MissionType,
    val district: DistrictId,
    val targetGangId: GangId,
    val clientGangId: GangId,
    val targetX: Float,
    val targetZ: Float,
    val targetCount: Int,
    val rewardCredits: Int,
    val stealthBonusCredits: Int,
    val streetCredReward: Int,
    val timeLimitSec: Int,
    val description: String
)

@Serializable
enum class QuickhackType(
    val displayName: String,
    val ramCost: Int,
    val cooldownSec: Float,
    val targetHint: String
) {
    SHORT_CIRCUIT("קצר חשמלי (Short Circuit)", 4, 3.0f, "אויב / רחפן"),
    OVERHEAT("התחממות יתר (Overheat)", 3, 2.5f, "אויב"),
    OPTICS_REBOOT("אתחול אופטיקה (Optics Reboot)", 3, 4.0f, "עיוורון אויב"),
    CAMERA_DISABLE("השבתת מצלמה", 2, 2.0f, "מצלמת אבטחה"),
    TURRET_FRIENDLY("היפוך טורט לטובתך", 5, 5.0f, "טורט אוטומטי"),
    ATM_SIPHON("פריצה לכספומט / כספת", 3, 6.0f, "כספומט / כספת"),
    CYBERWARE_MALFUNCTION("תקלת שתלים", 4, 4.5f, "בוס / MaxTac"),
    SYSTEM_COLLAPSE("קריסת מערכת", 9, 10.0f, "נטרול מיידי")
}

@Serializable
enum class WantedPhase(val displayName: String) {
    CLEAN("נקי"),
    SEARCHING("חיפוש NCPD"),
    COMBAT_PURSUIT("מרדף אכיפה"),
    COOLDOWN_CLEAR("דעיכת מבוקשות")
}

@Serializable
data class WantedState(
    val heat: Float = 0f,
    val stars: Int = 0,
    val phase: WantedPhase = WantedPhase.CLEAN,
    val timeSinceSeenSec: Float = 0f,
    val maxTacDeployed: Boolean = false
)

@Serializable
enum class WeatherType(val displayName: String) {
    CLEAR("בהיר"),
    HAZE("אובך ניאון"),
    NEON_RAIN("גשם סייברפאנק"),
    CYBER_FOG("ערפל כבד")
}

@Serializable
data class WorldClockState(
    val hourFloat: Float = 21.5f,
    val dayCount: Int = 1,
    val weather: WeatherType = WeatherType.NEON_RAIN
) {
    val isNight: Boolean get() = hourFloat < 6.0f || hourFloat >= 19.0f
    fun formattedTime(): String {
        val totalMinutes = ((hourFloat % 24f) * 60f).toInt()
        val h = (totalMinutes / 60) % 24
        val m = totalMinutes % 60
        return "%02d:%02d".format(h, m)
    }
}

@Serializable
data class LootItem(
    val id: String,
    val name: String,
    val rarity: Rarity,
    val sellValue: Int,
    val category: String
)

@Serializable
data class ActiveBuff(
    val name: String,
    val damageBonus: Float = 0f,
    val speedBonus: Float = 0f,
    val armorBonus: Int = 0,
    val remainingSec: Float = 30f
)

@Serializable
data class PlayerStats(
    val maxHealth: Int = 140,
    val armorRating: Int = 15,
    val maxRam: Int = 10,
    val ramRegenPerSec: Float = 1.1f,
    val moveSpeed: Float = 7.2f,
    val doubleJumpEnabled: Boolean = false,
    val timeDilationFactor: Float = 1.0f,
    val sandevistanDuration: Float = 0f,
    val camoDuration: Float = 0f,
    val heatDecayBonus: Float = 0f,
    val maxFaceplateCharges: Int = 0,
    val meleeDamageMultiplier: Float = 1.0f,
    val critChance: Float = 0.08f,
    val healBonus: Int = 0,
    val cyberwareCapacityMax: Int = 65,
    val cyberwareCapacityUsed: Int = 0
)

data class TransactionNotice(
    val id: Long,
    val text: String,
    val isPositive: Boolean,
    val remainingSec: Float = 3.2f
)

data class WorldEntity(
    val uid: Int,
    val def: CharacterDef,
    var x: Float,
    var y: Float,
    var z: Float,
    var yaw: Float,
    var health: Float,
    var maxHealth: Float,
    var isHostile: Boolean = false,
    var fireCooldown: Float = 0f,
    var stunnedTimer: Float = 0f,
    var blindedTimer: Float = 0f,
    var burnTimer: Float = 0f,
    var dashCooldown: Float = 0f,
    var isMissionTarget: Boolean = false,
    var isAlive: Boolean = true
)

data class VehicleInstance(
    val uid: Int,
    val def: VehicleDef,
    var x: Float,
    var y: Float,
    var z: Float,
    var yaw: Float,
    var speed: Float = 0f,
    var health: Float = def.maxHealth.toFloat(),
    var maxHealth: Float = def.maxHealth.toFloat(),
    var speedUpgradeLevel: Int = 0,
    var armorUpgradeLevel: Int = 0,
    var isPlayerOwned: Boolean = false,
    var isPoliceChaser: Boolean = false
)

enum class SecurityNodeType(val displayName: String) {
    CAMERA("מצלמת אבטחה"),
    TURRET("טורט אוטומטי"),
    ATM_SAFE("כספומט / כספת")
}

data class SecurityNode(
    val uid: Int,
    val type: SecurityNodeType,
    val district: DistrictId,
    var x: Float,
    var y: Float,
    var z: Float,
    var isDisabled: Boolean = false,
    var isFriendly: Boolean = false,
    var isLooted: Boolean = false,
    var fireCooldown: Float = 0f
)

data class GroundLootDrop(
    val uid: Int,
    var x: Float,
    var z: Float,
    val credits: Int,
    val item: LootItem?,
    var active: Boolean = true
)

data class ActiveMissionState(
    val def: MissionDef,
    val progress: Int = 0,
    val remainingTimeSec: Float = def.timeLimitSec.toFloat(),
    val alertedEnemy: Boolean = false
)

@Serializable
data class SaveSnapshot(
    val credits: Int = 2500,
    val streetCred: Int = 20,
    val playerLevel: Int = 1,
    val playerX: Float = 0f,
    val playerZ: Float = 0f,
    val equippedWeaponId: String = "w_unity",
    val ownedWeaponIds: List<String> = listOf("w_unity", "w_katana"),
    val weaponUpgradeLevels: Map<String, Int> = emptyMap(),
    val equippedAmmoType: AmmoType = AmmoType.STANDARD,
    val ammoReserve: Map<AmmoType, Int> = mapOf(
        AmmoType.STANDARD to 180,
        AmmoType.ARMOR_PIERCING to 40,
        AmmoType.SHOCK to 30,
        AmmoType.EXPLOSIVE to 16
    ),
    val healCharges: Int = 4,
    val equippedCyberware: Map<CyberwareSlot, String> = mapOf(
        CyberwareSlot.OPERATING_SYSTEM to "cw_os_deck1",
        CyberwareSlot.FACE to "cw_face_kiroshi1"
    ),
    val ownedCyberwareIds: List<String> = listOf("cw_os_deck1", "cw_face_kiroshi1"),
    val ownedVehicleIds: List<String> = listOf("v_galena"),
    val gangReputations: Map<GangId, Int> = mapOf(
        GangId.STREET_PUNKS to 5,
        GangId.CHROME_BRUISERS to -15,
        GangId.NET_SYNDICATE to 0,
        GangId.NCPD_CORP to 0
    ),
    val completedMissionIds: List<String> = emptyList(),
    val lootInventory: List<LootItem> = emptyList(),
    val worldHour: Float = 21.5f,
    val worldDay: Int = 1
)

enum class ActiveModalSheet {
    NONE, RIPPERDOC, SHOP, GANGS_AND_MAP
}

data class ScannedTargetInfo(
    val label: String,
    val subLabel: String,
    val entityUid: Int? = null,
    val nodeUid: Int? = null,
    val distanceMeters: Int = 0
)

data class MinimapBlip(
    val relX: Float,
    val relZ: Float,
    val colorHex: String,
    val label: String,
    val sizeDp: Float = 6f
)

data class GameUiState(
    val health: Float = 140f,
    val maxHealth: Int = 140,
    val armor: Int = 15,
    val ram: Float = 10f,
    val maxRam: Int = 10,
    val credits: Int = 2500,
    val streetCred: Int = 20,
    val playerLevel: Int = 1,
    val currentDistrict: DistrictId = DistrictId.NEON_CORE,
    val stats: PlayerStats = PlayerStats(),
    val wanted: WantedState = WantedState(),
    val clock: WorldClockState = WorldClockState(),
    val equippedWeapon: WeaponDef? = null,
    val weaponUpgradeLevel: Int = 0,
    val ammoInMag: Int = 12,
    val ammoReserveCount: Int = 180,
    val equippedAmmoType: AmmoType = AmmoType.STANDARD,
    val healCharges: Int = 4,
    val inVehicle: Boolean = false,
    val currentVehicleName: String = "",
    val vehicleSpeedKmh: Int = 0,
    val vehicleHealthRatio: Float = 1f,
    val canEnterVehicle: Boolean = false,
    val nearbyVehicleName: String = "",
    val nearbyRipperdoc: RipperdocClinicDef? = null,
    val nearbyVendor: VendorDef? = null,
    val scannerActive: Boolean = false,
    val scannedTarget: ScannedTargetInfo? = null,
    val sandevistanActive: Boolean = false,
    val sandevistanRemaining: Float = 0f,
    val camoActive: Boolean = false,
    val camoRemaining: Float = 0f,
    val faceplateCharges: Int = 0,
    val activeMission: ActiveMissionState? = null,
    val activeBuffs: List<ActiveBuff> = emptyList(),
    val transactions: List<TransactionNotice> = emptyList(),
    val statusToast: String = "",
    val installFxTimer: Float = 0f,
    val activeModal: ActiveModalSheet = ActiveModalSheet.NONE,
    val selectedClinic: RipperdocClinicDef? = null,
    val selectedVendor: VendorDef? = null,
    val gangReputations: Map<GangId, Int> = emptyMap(),
    val equippedCyberware: Map<CyberwareSlot, CyberwareDef> = emptyMap(),
    val ownedWeaponIds: Set<String> = emptySet(),
    val ownedCyberwareIds: Set<String> = emptySet(),
    val ownedVehicleIds: Set<String> = emptySet(),
    val weaponUpgradeLevels: Map<String, Int> = emptyMap(),
    val completedMissionIds: Set<String> = emptySet(),
    val lootInventory: List<LootItem> = emptyList(),
    val minimapBlips: List<MinimapBlip> = emptyList(),
    val waypointX: Float? = null,
    val waypointZ: Float? = null,
    val waypointLabel: String = "",
    val playerX: Float = 0f,
    val playerZ: Float = 0f,
    val playerYawDeg: Float = 0f,
    val bossName: String = "",
    val bossHealthRatio: Float = 0f
)
