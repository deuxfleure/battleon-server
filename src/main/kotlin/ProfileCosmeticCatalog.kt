package com.battleon

enum class ProfileCosmeticType {
    AVATAR,
    TITLE,
    FACTION,
    BATTLE_THEME,
    CARD_BACK,
    EMOTE,
    SKIN
}

data class ProfileCosmeticDefinition(
    val id: String,
    val type: ProfileCosmeticType,
    val displayName: String
)

object ProfileCosmeticCatalog {

    const val DEFAULT_AVATAR_ID = "AVATAR_HUMAN_01"
    const val DEFAULT_BATTLE_THEME_ID = "BATTLE_THEME_DEFAULT"
    const val DEFAULT_CARD_BACK_ID = "CARD_BACK_DEFAULT"
    const val EMOTE_SLOT_COUNT = 6
    const val EMPTY_EMOTE_WHEEL_JSON = "[null,null,null,null,null,null]"

    fun emptyEmoteWheel(): List<String?> = List(EMOTE_SLOT_COUNT) { null }

    private val allCosmetics = listOf(
        ProfileCosmeticDefinition(
            id = "AVATAR_HUMAN_01",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Humain 1"
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_HUMAN_02",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Humain 2"
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_BEAST_01",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Bête 1"
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_BEAST_02",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Bête 2"
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_DEMON_01",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Démon 1"
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_DEMON_02",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Démon 2"
        ),
        ProfileCosmeticDefinition(
            id = DEFAULT_BATTLE_THEME_ID,
            type = ProfileCosmeticType.BATTLE_THEME,
            displayName = "Par défaut"
        ),
        ProfileCosmeticDefinition(
            id = DEFAULT_CARD_BACK_ID,
            type = ProfileCosmeticType.CARD_BACK,
            displayName = "Par défaut"
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_MALVARIS",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Malvaris"
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_NOVICE",
            type = ProfileCosmeticType.TITLE,
            displayName = "Novice"
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_ALPHA_TESTER",
            type = ProfileCosmeticType.TITLE,
            displayName = "Alpha testeur"
        ),
        ProfileCosmeticDefinition(
            id = "FACTION_HUMAN",
            type = ProfileCosmeticType.FACTION,
            displayName = "Humain"
        ),
        ProfileCosmeticDefinition(
            id = "FACTION_BEAST",
            type = ProfileCosmeticType.FACTION,
            displayName = "Bête"
        ),
        ProfileCosmeticDefinition(
            id = "FACTION_DEMON",
            type = ProfileCosmeticType.FACTION,
            displayName = "Démon"
        ),
        ProfileCosmeticDefinition(
            id = "title_test_account",
            type = ProfileCosmeticType.TITLE,
            displayName = "Compte de test"
        ),
        ProfileCosmeticDefinition(
            id = "title_the_primordial",
            type = ProfileCosmeticType.TITLE,
            displayName = "Le Primordial"
        )
    )

    private val defaultUnlockedIds = setOf(
        "AVATAR_HUMAN_01",
        "AVATAR_HUMAN_02",
        "AVATAR_BEAST_01",
        "AVATAR_BEAST_02",
        "AVATAR_DEMON_01",
        "AVATAR_DEMON_02",
        DEFAULT_BATTLE_THEME_ID,
        DEFAULT_CARD_BACK_ID,
        "TITLE_NOVICE",
        "TITLE_ALPHA_TESTER",
        "FACTION_HUMAN",
        "FACTION_BEAST",
        "FACTION_DEMON",
        "title_test_account",
        "title_the_primordial"
    )

    val defaultUnlocked: List<ProfileCosmeticDefinition> =
        allCosmetics.filter { it.id in defaultUnlockedIds }

    fun findById(id: String): ProfileCosmeticDefinition? {
        return allCosmetics.find { it.id == id }
    }
}
