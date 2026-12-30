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

    // Poids du premier tirage et du second tirage éventuel, hors première catégorie.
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
     * Au plus un nouveau tirage de catégorie par récompense, uniquement si le
     * premier aurait donné de la poussière. La rareté initiale ne change jamais.
     */
    fun draw(
        ownedCosmeticIds: Set<String>,
        random: Random = Random.Default
    ): List<CosmeticBoosterRoll> {
        val pool = ProfileCosmeticCatalog.boosterPool
        // Une catégorie sans aucun cosmétique éligible n'est pas encore
        // ouverte aux boosters. Ne pas confondre avec une catégorie complétée
        // par le joueur : celle-ci reste dans le tirage.
        val activeCategories = pool.map { it.type }.toSet()
        val activeWeights = categoryWeights.filterKeys { it in activeCategories }
        val totalWeight = activeWeights.values.sum()
        check(totalWeight > 0) { "EMPTY_COSMETIC_BOOSTER_POOL" }
        val effectiveOwned = ownedCosmeticIds.toMutableSet()

        return List(REWARDS_PER_BOOSTER) {
            val category = rollCategory(random.nextInt(totalWeight), activeWeights)
            val rarity = if (random.nextInt(100) < RARE_CHANCE_PERCENT) {
                ProfileCosmeticRarity.RARE
            } else {
                ProfileCosmeticRarity.COMMON
            }

            val firstReward = drawOne(
                category = category,
                rolledRarity = rarity,
                ownedCosmeticIds = effectiveOwned,
                catalog = pool,
                random = random
            )

            // Une seule seconde chance, dans une catégorie différente.
            // On ne filtre PAS selon les possessions : si cette catégorie est
            // également épuisée pour la rareté tirée, la compensation s'applique.
            val reward = if (firstReward.kind == CosmeticBoosterRewardKind.DUST) {
                val retryWeights = activeWeights.filterKeys { it != category }
                val retryTotalWeight = retryWeights.values.sum()
                if (retryTotalWeight > 0) {
                    val retryCategory = rollCategory(
                        random.nextInt(retryTotalWeight),
                        retryWeights
                    )
                    drawOne(
                        category = retryCategory,
                        rolledRarity = rarity,
                        ownedCosmeticIds = effectiveOwned,
                        catalog = pool,
                        random = random
                    )
                } else {
                    firstReward
                }
            } else {
                firstReward
            }

            // Inclure immédiatement le gain final pour les tirages suivants.
            reward.cosmetic?.let { effectiveOwned.add(it.id) }
            reward
        }
    }

    /**
     * Le tirage ne porte que sur les catégories existantes dans le catalogue
     * des boosters. Leurs poids relatifs ne changent pas selon les possessions.
     * Lorsque les six catégories sont ouvertes, leur total vaut exactement 100.
     * Aucun pity. Pour l'unique seconde chance, les poids relatifs des autres
     * catégories sont conservés.
     */
    internal fun rollCategory(roll: Int): ProfileCosmeticType =
        rollCategory(roll, categoryWeights)

    private fun rollCategory(
        roll: Int,
        weights: Map<ProfileCosmeticType, Int>
    ): ProfileCosmeticType {
        require(roll in 0 until weights.values.sum())
        var remaining = roll
        for ((category, weight) in weights) {
            if (remaining < weight) return category
            remaining -= weight
        }
        error("INVALID_COSMETIC_CATEGORY_WEIGHT")
    }

    /**
     * Évaluation d'une seule catégorie, sans effectuer de second tirage ici.
     * RARE -> RARE non possédé, sinon COMMON non possédé, sinon compensation potentielle.
     * COMMON -> COMMON non possédé, sinon compensation potentielle, même s'il reste des rares.
     * Le tarif final dépend de la rareté initialement tirée : 250 ou 500 poussières.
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
