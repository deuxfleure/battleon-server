package com.battleon

import kotlin.random.Random

enum class CosmeticBoosterRewardKind {
    COSMETIC,
    DUST
}

/**
 * Résultat d'un tirage AVANT attribution en base.
 * rolledRarity est la rareté tirée, même si un rare est remplacé par un commun.
 * cosmetic contient la rareté réelle du cosmétique ; null pour une compensation.
 */
data class CosmeticBoosterRoll(
    val category: ProfileCosmeticType,
    val rolledRarity: ProfileCosmeticRarity,
    val kind: CosmeticBoosterRewardKind,
    val cosmetic: ProfileCosmeticDefinition? = null,
    val dust: Int = 0
)

/**
 * Moteur pur et déterministe avec un Random fourni.
 * Aucun débit ni déblocage SQL ici : l'ouverture réelle devra appeler ce moteur
 * dans la même transaction que le paiement, la sauvegarde des récompenses
 * et l'enregistrement de la requête d'achat idempotente.
 */
object CosmeticBoosterRules {
    const val DUST_PRICE = 1_000
    const val COSMETIC_TOKEN_PRICE = 1
    const val REWARDS_PER_BOOSTER = 3
    const val RARE_CHANCE_PERCENT = 10
    const val COMMON_DUST_COMPENSATION = 250
    const val RARE_DUST_COMPENSATION = 500

    // Ordre fixe ; aucun nouveau tirage de catégorie en cas d'épuisement.
    private val categoryWeights = linkedMapOf(
        ProfileCosmeticType.AVATAR to 25,
        ProfileCosmeticType.CARD_BACK to 25,
        ProfileCosmeticType.SKIN to 5,
        ProfileCosmeticType.BATTLE_THEME to 5,
        ProfileCosmeticType.TITLE to 15,
        ProfileCosmeticType.EMOTE to 25
    )

    /**
     * Utiliser uniquement au moment de l'ouverture ; le service doit fournir
     * les ID possédés lus sous le verrou du profil.
     * Trois tirages successifs : chaque gain enrichit immédiatement la liste
     * de possessions locale pour protéger aussi contre les doublons dans un booster.
     */
    fun draw(
        ownedCosmeticIds: Set<String>,
        random: Random = Random.Default
    ): List<CosmeticBoosterRoll> {
        val pool = ProfileCosmeticCatalog.boosterPool
        val effectiveOwned = ownedCosmeticIds.toMutableSet()

        return List(REWARDS_PER_BOOSTER) {
            val category = rollCategory(random.nextInt(100))
            val rarity = if (random.nextInt(100) < RARE_CHANCE_PERCENT) {
                ProfileCosmeticRarity.RARE
            } else {
                ProfileCosmeticRarity.COMMON
            }

            val reward = drawOne(
                category = category,
                rolledRarity = rarity,
                ownedCosmeticIds = effectiveOwned,
                catalog = pool,
                random = random
            )
            reward.cosmetic?.let { effectiveOwned.add(it.id) }
            reward
        }
    }

    /**
     * Une catégorie conserve son poids initial, qu'elle soit complétée ou non.
     * Aucun pity, aucune substitution par une autre catégorie.
     */
    internal fun rollCategory(roll: Int): ProfileCosmeticType {
        require(roll in 0..99)
        check(categoryWeights.values.sum() == 100)
        var remaining = roll
        for ((category, weight) in categoryWeights) {
            if (remaining < weight) return category
            remaining -= weight
        }
        error("INVALID_COSMETIC_CATEGORY_WEIGHT")
    }

    /**
     * RARE -> RARE non possédé, sinon COMMON non possédé, sinon 500 poussières.
     * COMMON -> COMMON non possédé, sinon 250 poussières, même s'il reste des rares.
     * Le tarif de compensation dépend de la rareté initialement tirée.
     */
    internal fun drawOne(
        category: ProfileCosmeticType,
        rolledRarity: ProfileCosmeticRarity,
        ownedCosmeticIds: Set<String>,
        catalog: List<ProfileCosmeticDefinition>,
        random: Random
    ): CosmeticBoosterRoll {
        val available = catalog.asSequence()
            .filter { it.source == ProfileCosmeticSource.BOOSTER }
            .filter { it.type == category && it.id !in ownedCosmeticIds }
            .distinctBy { it.id }
            .toList()

        val preferred = available.filter { it.rarity == rolledRarity }

        val candidates = when {
            preferred.isNotEmpty() -> preferred
            rolledRarity == ProfileCosmeticRarity.RARE ->
                available.filter { it.rarity == ProfileCosmeticRarity.COMMON }
            else -> emptyList()
        }

        if (candidates.isNotEmpty()) {
            return CosmeticBoosterRoll(
                category = category,
                rolledRarity = rolledRarity,
                kind = CosmeticBoosterRewardKind.COSMETIC,
                cosmetic = candidates.random(random)
            )
        }

        return CosmeticBoosterRoll(
            category = category,
            rolledRarity = rolledRarity,
            kind = CosmeticBoosterRewardKind.DUST,
            dust = if (rolledRarity == ProfileCosmeticRarity.RARE) {
                RARE_DUST_COMPENSATION
            } else {
                COMMON_DUST_COMPENSATION
            }
        )
    }
}
