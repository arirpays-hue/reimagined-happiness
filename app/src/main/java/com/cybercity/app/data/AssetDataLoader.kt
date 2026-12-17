package com.cybercity.app.data

import android.content.Context
import com.cybercity.app.model.*
import kotlinx.serialization.json.Json

data class GameCatalog(
    val weapons: List<WeaponDef>,
    val weaponsById: Map<String, WeaponDef>,
    val characters: List<CharacterDef>,
    val charactersById: Map<String, CharacterDef>,
    val vehicles: List<VehicleDef>,
    val vehiclesById: Map<String, VehicleDef>,
    val cyberware: List<CyberwareDef>,
    val cyberwareById: Map<String, CyberwareDef>,
    val gangs: List<GangDef>,
    val gangsById: Map<GangId, GangDef>,
    val ripperdocs: List<RipperdocClinicDef>,
    val vendors: List<VendorDef>,
    val missions: List<MissionDef>
)

class AssetDataLoader(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun readAsset(path: String): String {
        return context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun loadCatalog(): GameCatalog {
        val weapons: List<WeaponDef> = json.decodeFromString(readAsset("data/weapons.json"))
        val characters: List<CharacterDef> = json.decodeFromString(readAsset("data/characters.json"))
        val vehicles: List<VehicleDef> = json.decodeFromString(readAsset("data/vehicles.json"))
        val cyberware: List<CyberwareDef> = json.decodeFromString(readAsset("data/cyberware.json"))
        val gangs: List<GangDef> = json.decodeFromString(readAsset("data/gangs.json"))
        val vendorsPayload: VendorsPayload = json.decodeFromString(readAsset("data/vendors.json"))
        val missions: List<MissionDef> = json.decodeFromString(readAsset("data/missions.json"))

        return GameCatalog(
            weapons = weapons,
            weaponsById = weapons.associateBy { it.id },
            characters = characters,
            charactersById = characters.associateBy { it.id },
            vehicles = vehicles,
            vehiclesById = vehicles.associateBy { it.id },
            cyberware = cyberware,
            cyberwareById = cyberware.associateBy { it.id },
            gangs = gangs,
            gangsById = gangs.associateBy { it.id },
            ripperdocs = vendorsPayload.ripperdocs,
            vendors = vendorsPayload.shops,
            missions = missions
        )
    }
}
