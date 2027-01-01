package com.battleon

import kotlinx.serialization.Serializable

@Serializable
data class MeResponse(
    val id: Int,
    val username: String,
    val displayName: String,
    val avatar: String?,
    val title: String?,
    val chosenFaction: String,
    val tutorialEnabled: Boolean,
    val shopPopupEnabled: Boolean,
    val soundEnabled: Boolean,
    val musicEnabled: Boolean,
    val gems: Int,
    val dust: Int,
    val wins: Int,
    val losses: Int,
    val email: String?,
    val hasBattlePass: Boolean,
    val battlePassCoupons: Int,
    val permanentRarePity: Int,
    val seasonalRarePity: Int,
    val seasonalBoosterAvailable: Boolean,
    val language: String,
    val xp: Long,
    val discoveryXp: Long,
    val level: Int,
    val rank: Int,
    val elo: Int,
    val cosmeticTokens: Int,
    val craftTokens: Int,
    val freeBoosters: Int,
    val progressionLevels: List<ProgressionLevelResponse>,
    val battleThemeId: String = ProfileCosmeticCatalog.DEFAULT_BATTLE_THEME_ID,
    val cardBackId: String = ProfileCosmeticCatalog.DEFAULT_CARD_BACK_ID,
    val emoteIds: List<String?> = ProfileCosmeticCatalog.emptyEmoteWheel(),
    val shopTutorialStep: Int = 0,
    val starterCosmeticBoosterClaimed: Boolean = false,
)

@Serializable
data class ProgressionLevelResponse(
    val level: Int,
    val requiredXp: Long,
    val rank: Int,
    val reward: PlayerProgressionRules.LevelReward
)

@Serializable
data class UpdateProfileRequest(
    val avatar: String? = null,
    val title: String? = null,
    val language: String? = null,
    val chosenFaction: String? = null,
    val tutorialEnabled: Boolean? = null,
    val shopPopupEnabled: Boolean? = null,
    val soundEnabled: Boolean? = null,
    val musicEnabled: Boolean? = null,
    // null = conserver le choix actuel ; une roue de six null = la vider.
    val battleThemeId: String? = null,
    val cardBackId: String? = null,
    val emoteIds: List<String?>? = null,
    // Préférence de lecture, sans récompense ni modification du flag de booster.
    val shopTutorialStep: Int? = null
)
