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

    fun emptyEmoteWheel(): List<String?> = List(EMOTE_SLOT_COUNT) { null }

    private val allCosmetics = listOf(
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

    fun findById(id: String): ProfileCosmeticDefinition? {
        return allCosmetics.find { it.id == id }
    }
}
