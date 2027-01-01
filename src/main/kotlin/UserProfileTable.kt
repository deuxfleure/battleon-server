package com.battleon

import org.jetbrains.exposed.sql.Table

object UserProfile : Table("user_profile") {
    val id = integer("id").autoIncrement()
    val userAuthId = integer("user_auth_id").uniqueIndex()
    val displayName = varchar("display_name", 30)
    val avatar = varchar("avatar", 50).nullable()
    val battleThemeId = varchar("battle_theme_id", 80)
        .default(ProfileCosmeticCatalog.DEFAULT_BATTLE_THEME_ID)
    val cardBackId = varchar("card_back_id", 80)
        .default(ProfileCosmeticCatalog.DEFAULT_CARD_BACK_ID)
    val emoteWheel = text("emote_wheel")
        .default(ProfileCosmeticCatalog.EMPTY_EMOTE_WHEEL_JSON)
    val title = varchar("title", 50).nullable()
    val chosenFaction = varchar("chosen_faction", 30).default("FACTION_HUMAN")
    val tutorialEnabled = bool("tutorial_enabled").default(true)
    // 0 = bienvenue ; 1 = battle pass ; 2 = attente/explication après booster ; 3 = terminé.
    val shopTutorialStep = integer("shop_tutorial_step").default(0)
    // Jamais modifiable depuis les paramètres.
    val starterCosmeticBoosterClaimed = bool("starter_cosmetic_booster_claimed").default(false)
    val shopPopupEnabled = bool("shop_popup_enabled").default(true)
    val soundEnabled = bool("sound_enabled").default(true)
    val musicEnabled = bool("music_enabled").default(true)
    val elo = integer("elo").default(1000)
    val wins = integer("wins").default(0)
    val losses = integer("losses").default(0)
    val gems = integer("gems").default(0)
    val dust = integer("dust").default(0)

    // Progression du joueur
    val xp = long("xp").default(0L)
    val discoveryXp = long("discovery_xp").default(0L)

    // Récompenses de montée de niveau
    val cosmeticTokens = integer("cosmetic_tokens").default(0)
    val craftTokens = integer("craft_tokens").default(0)
    val freeBoosters = integer("free_boosters").default(0)

    val email = varchar("email", 100).nullable()

    val language = varchar("language", 10).default("FR")

    val hasBattlePass = bool("has_battle_pass").default(false)
    val battlePassCoupons = integer("battle_pass_coupons").default(0)

    override val primaryKey = PrimaryKey(id)
}
