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

enum class ProfileCosmeticRarity {
    COMMON,
    RARE
}

enum class ProfileCosmeticSource {
    STARTER,
    BOOSTER,
    EXCLUSIVE
}

data class ProfileCosmeticDefinition(
    val id: String,
    val type: ProfileCosmeticType,
    val displayName: String,
    val rarity: ProfileCosmeticRarity = ProfileCosmeticRarity.COMMON,
    // Sécurité : un cosmétique doit être explicitement marqué BOOSTER pour être tiré.
    val source: ProfileCosmeticSource = ProfileCosmeticSource.EXCLUSIVE
)

object ProfileCosmeticCatalog {

    const val DEFAULT_AVATAR_ID = "AVATAR_HUMAN_01"
    const val DEFAULT_BATTLE_THEME_ID = "BATTLE_THEME_DEFAULT"
    const val DEFAULT_CARD_BACK_ID = "CARD_BACK_DEFAULT"
    const val EMOTE_SLOT_COUNT = 6
    const val EMPTY_EMOTE_WHEEL_JSON = "[null,null,null,null,null,null]"
    const val TUTORIAL_EMOTE_ID = "EMOTE_HELLO"

    fun emptyEmoteWheel(): List<String?> = List(EMOTE_SLOT_COUNT) { null }

    private val allCosmetics = listOf(
        ProfileCosmeticDefinition(
            id = TUTORIAL_EMOTE_ID,
            type = ProfileCosmeticType.EMOTE,
            displayName = "Salut",
            source = ProfileCosmeticSource.EXCLUSIVE
        ),
        // Variantes de base du booster d’initiation, hors tirages aléatoires.
        ProfileCosmeticDefinition(
            id = "CARD_BASE_COLLECTOR_HUMAN",
            type = ProfileCosmeticType.SKIN,
            displayName = "Le Collecteur — Humain",
            source = ProfileCosmeticSource.EXCLUSIVE
        ),
        ProfileCosmeticDefinition(
            id = "CARD_BASE_COLLECTOR_DEMON",
            type = ProfileCosmeticType.SKIN,
            displayName = "Le Collecteur — Démon",
            source = ProfileCosmeticSource.EXCLUSIVE
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_HUMAN_01",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Humain 1",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_HUMAN_02",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Humain 2",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_BEAST_01",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Bête 1",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_BEAST_02",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Bête 2",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_DEMON_01",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Démon 1",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_DEMON_02",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Démon 2",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = DEFAULT_BATTLE_THEME_ID,
            type = ProfileCosmeticType.BATTLE_THEME,
            displayName = "Par défaut",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = DEFAULT_CARD_BACK_ID,
            type = ProfileCosmeticType.CARD_BACK,
            displayName = "Par défaut",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = "AVATAR_MALVARIS",
            type = ProfileCosmeticType.AVATAR,
            displayName = "Malvaris"
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_NOVICE",
            type = ProfileCosmeticType.TITLE,
            displayName = "Novice",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_ALPHA_TESTER",
            type = ProfileCosmeticType.TITLE,
            displayName = "Alpha testeur"
        ),
        ProfileCosmeticDefinition(
            id = "FACTION_HUMAN",
            type = ProfileCosmeticType.FACTION,
            displayName = "Humain",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = "FACTION_BEAST",
            type = ProfileCosmeticType.FACTION,
            displayName = "Bête",
            source = ProfileCosmeticSource.STARTER
        ),
        ProfileCosmeticDefinition(
            id = "FACTION_DEMON",
            type = ProfileCosmeticType.FACTION,
            displayName = "Démon",
            source = ProfileCosmeticSource.STARTER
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
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_CHICKEN_HUNTER",
            type = ProfileCosmeticType.TITLE,
            displayName = "Le Chasseur de poulets",
            rarity = ProfileCosmeticRarity.COMMON,
            source = ProfileCosmeticSource.BOOSTER
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_PONY_WHISPERER",
            type = ProfileCosmeticType.TITLE,
            displayName = "Celle qui murmure à l’oreille des poneys",
            rarity = ProfileCosmeticRarity.RARE,
            source = ProfileCosmeticSource.BOOSTER
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_BORED",
            type = ProfileCosmeticType.TITLE,
            displayName = "Le Blasé",
            rarity = ProfileCosmeticRarity.COMMON,
            source = ProfileCosmeticSource.BOOSTER
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_RAGER",
            type = ProfileCosmeticType.TITLE,
            displayName = "La Rageuse",
            rarity = ProfileCosmeticRarity.COMMON,
            source = ProfileCosmeticSource.BOOSTER
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_GRANDPA",
            type = ProfileCosmeticType.TITLE,
            displayName = "Le Papy",
            rarity = ProfileCosmeticRarity.COMMON,
            source = ProfileCosmeticSource.BOOSTER
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_GRANDMA",
            type = ProfileCosmeticType.TITLE,
            displayName = "La Mamy",
            rarity = ProfileCosmeticRarity.COMMON,
            source = ProfileCosmeticSource.BOOSTER
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_RAT_TAMER",
            type = ProfileCosmeticType.TITLE,
            displayName = "Le Dompteur de rats",
            rarity = ProfileCosmeticRarity.RARE,
            source = ProfileCosmeticSource.BOOSTER
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_SNAKE_TRAINER",
            type = ProfileCosmeticType.TITLE,
            displayName = "La Dresseuse de serpents",
            rarity = ProfileCosmeticRarity.COMMON,
            source = ProfileCosmeticSource.BOOSTER
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_PIANIST",
            type = ProfileCosmeticType.TITLE,
            displayName = "Le Pianiste",
            rarity = ProfileCosmeticRarity.COMMON,
            source = ProfileCosmeticSource.BOOSTER
        ),
        ProfileCosmeticDefinition(
            id = "TITLE_CELLIST",
            type = ProfileCosmeticType.TITLE,
            displayName = "La Violoncelliste",
            rarity = ProfileCosmeticRarity.COMMON,
            source = ProfileCosmeticSource.BOOSTER
        )
    ) + boosterCosmetics()

    // Les cosmétiques de boosters ne sont jamais déverrouillés par défaut.
    private fun boosterCosmetics(): List<ProfileCosmeticDefinition> = listOf(
        // AVATAR
        booster("AVATAR_HUMAN_03", ProfileCosmeticType.AVATAR, "Humain 3", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_HUMAN_04", ProfileCosmeticType.AVATAR, "Humain 4", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_HUMAN_05", ProfileCosmeticType.AVATAR, "Humain 5", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_HUMAN_06", ProfileCosmeticType.AVATAR, "Humain 6", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_HUMAN_07", ProfileCosmeticType.AVATAR, "Humain 7", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_HUMAN_08", ProfileCosmeticType.AVATAR, "Humain 8", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_HUMAN_09", ProfileCosmeticType.AVATAR, "Humain 9", ProfileCosmeticRarity.RARE),
        booster("AVATAR_BEAST_03", ProfileCosmeticType.AVATAR, "Bête 3", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_BEAST_04", ProfileCosmeticType.AVATAR, "Bête 4", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_BEAST_05", ProfileCosmeticType.AVATAR, "Bête 5", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_BEAST_06", ProfileCosmeticType.AVATAR, "Bête 6", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_BEAST_07", ProfileCosmeticType.AVATAR, "Bête 7", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_BEAST_08", ProfileCosmeticType.AVATAR, "Bête 8", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_BEAST_09", ProfileCosmeticType.AVATAR, "Bête 9", ProfileCosmeticRarity.RARE),
        booster("AVATAR_DEMON_03", ProfileCosmeticType.AVATAR, "Démon 3", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_DEMON_04", ProfileCosmeticType.AVATAR, "Démon 4", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_DEMON_05", ProfileCosmeticType.AVATAR, "Démon 5", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_DEMON_06", ProfileCosmeticType.AVATAR, "Démon 6", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_DEMON_07", ProfileCosmeticType.AVATAR, "Démon 7", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_DEMON_08", ProfileCosmeticType.AVATAR, "Démon 8", ProfileCosmeticRarity.COMMON),
        booster("AVATAR_DEMON_09", ProfileCosmeticType.AVATAR, "Démon 9", ProfileCosmeticRarity.RARE),
        // CARD_BACK
        booster("CARD_BACK_01", ProfileCosmeticType.CARD_BACK, "Dos de carte 01", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_02", ProfileCosmeticType.CARD_BACK, "Dos de carte 02", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_03", ProfileCosmeticType.CARD_BACK, "Dos de carte 03", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_04", ProfileCosmeticType.CARD_BACK, "Dos de carte 04", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_05", ProfileCosmeticType.CARD_BACK, "Dos de carte 05", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_06", ProfileCosmeticType.CARD_BACK, "Dos de carte 06", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_07", ProfileCosmeticType.CARD_BACK, "Dos de carte 07", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_08", ProfileCosmeticType.CARD_BACK, "Dos de carte 08", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_09", ProfileCosmeticType.CARD_BACK, "Dos de carte 09", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_10", ProfileCosmeticType.CARD_BACK, "Dos de carte 10", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_11", ProfileCosmeticType.CARD_BACK, "Dos de carte 11", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_12", ProfileCosmeticType.CARD_BACK, "Dos de carte 12", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_13", ProfileCosmeticType.CARD_BACK, "Dos de carte 13", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_14", ProfileCosmeticType.CARD_BACK, "Dos de carte 14", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_15", ProfileCosmeticType.CARD_BACK, "Dos de carte 15", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_16", ProfileCosmeticType.CARD_BACK, "Dos de carte 16", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_17", ProfileCosmeticType.CARD_BACK, "Dos de carte 17", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_18", ProfileCosmeticType.CARD_BACK, "Dos de carte 18", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_19", ProfileCosmeticType.CARD_BACK, "Dos de carte 19", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_20", ProfileCosmeticType.CARD_BACK, "Dos de carte 20", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_21", ProfileCosmeticType.CARD_BACK, "Dos de carte 21", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_22", ProfileCosmeticType.CARD_BACK, "Dos de carte 22", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_23", ProfileCosmeticType.CARD_BACK, "Dos de carte 23", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_24", ProfileCosmeticType.CARD_BACK, "Dos de carte 24", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_25", ProfileCosmeticType.CARD_BACK, "Dos de carte 25", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_26", ProfileCosmeticType.CARD_BACK, "Dos de carte 26", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_27", ProfileCosmeticType.CARD_BACK, "Dos de carte 27", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_28", ProfileCosmeticType.CARD_BACK, "Dos de carte 28", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_29", ProfileCosmeticType.CARD_BACK, "Dos de carte 29", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_30", ProfileCosmeticType.CARD_BACK, "Dos de carte 30", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_31", ProfileCosmeticType.CARD_BACK, "Dos de carte 31", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_32", ProfileCosmeticType.CARD_BACK, "Dos de carte 32", ProfileCosmeticRarity.COMMON),
        booster("CARD_BACK_BARBARE", ProfileCosmeticType.CARD_BACK, "Dos de carte — Barbare", ProfileCosmeticRarity.RARE),
        booster("CARD_BACK_SORCERESS", ProfileCosmeticType.CARD_BACK, "Dos de carte — Sorcière", ProfileCosmeticRarity.RARE),
        booster("CARD_BACK_PALADIN", ProfileCosmeticType.CARD_BACK, "Dos de carte — Paladin", ProfileCosmeticRarity.RARE),
        booster("CARD_BACK_DJINN", ProfileCosmeticType.CARD_BACK, "Dos de carte — Djinn", ProfileCosmeticRarity.RARE),
        booster("CARD_BACK_WARLORD", ProfileCosmeticType.CARD_BACK, "Dos de carte — Seigneur de guerre", ProfileCosmeticRarity.RARE),
        booster("CARD_BACK_VAMPIRE", ProfileCosmeticType.CARD_BACK, "Dos de carte — Vampire", ProfileCosmeticRarity.RARE),
        booster("CARD_BACK_ENIGME", ProfileCosmeticType.CARD_BACK, "Dos de carte — Énigme", ProfileCosmeticRarity.RARE),
        booster("CARD_BACK_SANGUINAIRE", ProfileCosmeticType.CARD_BACK, "Dos de carte — Sanguinaire", ProfileCosmeticRarity.RARE),
        booster("CARD_BACK_SACREDGUARDIAN", ProfileCosmeticType.CARD_BACK, "Dos de carte — Gardien sacré", ProfileCosmeticRarity.RARE),
        // SKIN
        booster("CARD_ALTER_CURSED_01", ProfileCosmeticType.SKIN, "Le Maudit — Alter 01", ProfileCosmeticRarity.COMMON),
        booster("CARD_ALTER_WARRIOR_01", ProfileCosmeticType.SKIN, "Le Guerrier — Alter 01", ProfileCosmeticRarity.COMMON),
        booster("CARD_ALTER_HEALER_01", ProfileCosmeticType.SKIN, "Le Guérisseur — Alter 01", ProfileCosmeticRarity.COMMON),
        booster("CARD_ALTER_COLLECTOR_01", ProfileCosmeticType.SKIN, "Le Collecteur — Alter 01", ProfileCosmeticRarity.RARE),
        booster("CARD_ALTER_COLLECTOR_02", ProfileCosmeticType.SKIN, "Le Collecteur — Alter 02", ProfileCosmeticRarity.RARE),
        booster("CARD_ALTER_COLLECTOR_03", ProfileCosmeticType.SKIN, "Le Collecteur — Alter 03", ProfileCosmeticRarity.RARE),
        booster("CARD_ALTER_COLLECTOR_04", ProfileCosmeticType.SKIN, "Le Collecteur — Alter 04", ProfileCosmeticRarity.RARE),
        // BATTLE_THEME
        booster("BATTLE_THEME_01", ProfileCosmeticType.BATTLE_THEME, "Fond de combat 01", ProfileCosmeticRarity.COMMON),
        booster("BATTLE_THEME_02", ProfileCosmeticType.BATTLE_THEME, "Fond de combat 02", ProfileCosmeticRarity.COMMON),
        booster("BATTLE_THEME_03", ProfileCosmeticType.BATTLE_THEME, "Fond de combat 03", ProfileCosmeticRarity.COMMON),
        booster("BATTLE_THEME_04", ProfileCosmeticType.BATTLE_THEME, "Fond de combat 04", ProfileCosmeticRarity.COMMON),
        booster("BATTLE_THEME_05", ProfileCosmeticType.BATTLE_THEME, "Fond de combat 05", ProfileCosmeticRarity.COMMON),
        booster("BATTLE_THEME_06", ProfileCosmeticType.BATTLE_THEME, "Fond de combat 06", ProfileCosmeticRarity.COMMON),
        booster("BATTLE_THEME_07", ProfileCosmeticType.BATTLE_THEME, "Fond de combat 07", ProfileCosmeticRarity.COMMON),
        booster("BATTLE_THEME_08", ProfileCosmeticType.BATTLE_THEME, "Fond de combat 08", ProfileCosmeticRarity.COMMON),
        booster("BATTLE_THEME_09", ProfileCosmeticType.BATTLE_THEME, "Fond de combat 09", ProfileCosmeticRarity.COMMON),
        booster("BATTLE_THEME_10", ProfileCosmeticType.BATTLE_THEME, "Fond de combat 10", ProfileCosmeticRarity.RARE),
        // EMOTE
        booster("EMOTE_KISS", ProfileCosmeticType.EMOTE, "Bisou", ProfileCosmeticRarity.COMMON),
        booster("EMOTE_ANGRY", ProfileCosmeticType.EMOTE, "Colère", ProfileCosmeticRarity.COMMON),
        booster("EMOTE_LAUGH", ProfileCosmeticType.EMOTE, "Rire", ProfileCosmeticRarity.COMMON),
        booster("EMOTE_SAD", ProfileCosmeticType.EMOTE, "Tristesse", ProfileCosmeticRarity.COMMON),
        booster("EMOTE_WELL_PLAYED", ProfileCosmeticType.EMOTE, "Bien joué", ProfileCosmeticRarity.COMMON),
        booster("EMOTE_THINKING", ProfileCosmeticType.EMOTE, "Réflexion", ProfileCosmeticRarity.COMMON),
        booster("EMOTE_SURPRISE", ProfileCosmeticType.EMOTE, "Surprise", ProfileCosmeticRarity.COMMON),
        booster("EMOTE_TAUNT", ProfileCosmeticType.EMOTE, "Provocation", ProfileCosmeticRarity.RARE),
        booster("EMOTE_VICTORY", ProfileCosmeticType.EMOTE, "Victoire", ProfileCosmeticRarity.RARE)
    )

    private fun booster(
        id: String,
        type: ProfileCosmeticType,
        displayName: String,
        rarity: ProfileCosmeticRarity
    ) = ProfileCosmeticDefinition(
        id = id,
        type = type,
        displayName = displayName,
        rarity = rarity,
        source = ProfileCosmeticSource.BOOSTER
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

    // Les déblocages historiques restent exactement les mêmes.
    // Aucun cosmétique de départ ou exclusif ne participe aux tirages.
    val boosterPool: List<ProfileCosmeticDefinition> =
        allCosmetics.filter {
            it.source == ProfileCosmeticSource.BOOSTER &&
                    it.id !in defaultUnlockedIds
        }

    // Ordre déterministe de révélation du booster d'initiation.
    val tutorialBoosterIds = listOf(
        "CARD_BASE_COLLECTOR_HUMAN",
        "CARD_BASE_COLLECTOR_DEMON",
        TUTORIAL_EMOTE_ID
    )

    fun findById(id: String): ProfileCosmeticDefinition? {
        return allCosmetics.find { it.id == id }
    }
}
