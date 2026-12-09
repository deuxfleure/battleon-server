package com.battleon

import kotlinx.serialization.Serializable

object PlayerProgressionRules {

    const val DAILY_XP_CAP = 500L
    const val MAX_REWARDED_LEVEL = 100
    const val MAX_RANK = 11

    // XP attribuée en fin de partie
    const val RANKED_WIN_XP = 50L
    const val PVP_WIN_XP = 30L
    const val PVP_LOSS_XP = 10L
    const val TRAINING_WIN_XP = 15L
    const val SOLO_FIRST_WIN_XP = 50L
    const val SOLO_REPEAT_WIN_XP = 15L

    private const val LEVEL_100_XP = 252_450L

    fun isForcedDefeatXpEligible(
        remainingHp: Int,
        startingHp: Int
    ): Boolean {
        require(startingHp > 0)

        return remainingHp.toLong() * 2 < startingHp
    }

    /**
     * XP totale nécessaire pour atteindre un niveau.
     */
    fun getRequiredXp(level: Int): Long {
        require(level >= 1)

        val n = level.toLong()

        return if (level <= 100) {
            25L * n * (n + 1L) - 50L
        } else {
            val k = n - 100L

            LEVEL_100_XP +
                    5_000L * k +
                    1_250L * k * (k + 1L)
        }
    }

    /**
     * Niveau correspondant à l'XP totale du joueur.
     */
    fun getLevel(totalXp: Long): Int {
        require(totalXp >= 0L)

        var level = 1

        while (totalXp >= getRequiredXp(level + 1)) {
            level++
        }

        return level
    }

    /**
     * Rang correspondant au niveau du joueur.
     */
    fun getRank(level: Int): Int {
        require(level >= 1)

        return (level / 10 + 1)
            .coerceAtMost(MAX_RANK)
    }

    /**
     * Plafond cumulatif d'XP standard.
     *
     * Le premier jour correspond à daysSinceLaunch = 1.
     */
    fun getStandardXpCap(daysSinceLaunch: Long?): Long {
        if (daysSinceLaunch == null) {
            return Long.MAX_VALUE
        }

        return daysSinceLaunch.coerceAtLeast(0L) *
                DAILY_XP_CAP
    }

    /**
     * XP standard encore accessible au joueur.
     *
     * L'XP de découverte est exclue du plafond.
     */
    fun getRemainingStandardXp(
        totalXp: Long,
        discoveryXp: Long,
        daysSinceLaunch: Long?
    ): Long {
        require(totalXp >= 0L)
        require(discoveryXp in 0L..totalXp)

        val standardXp = totalXp - discoveryXp
        val cap = getStandardXpCap(daysSinceLaunch)

        return (cap - standardXp).coerceAtLeast(0L)
    }

    /**
     * Récompenses obtenues en atteignant un niveau.
     */
    @Serializable
    data class LevelReward(
        val gems: Int = 0,
        val dust: Int = 0,
        val cosmeticTokens: Int = 0,
        val craftTokens: Int = 0,
        val freeBoosters: Int = 0,
        val unlockedPaquetSlots: List<Int> = emptyList()
    )

    fun getLevelReward(level: Int): LevelReward {
        require(level >= 1)

        if (level == 1 || level > MAX_REWARDED_LEVEL) {
            return LevelReward()
        }

        val reward = when {
            level % 25 == 0 ->
                LevelReward(freeBoosters = 3)

            level % 10 == 0 ->
                LevelReward(craftTokens = 1)

            level % 5 == 0 ->
                LevelReward(cosmeticTokens = 1)

            level % 2 == 0 ->
                LevelReward(gems = 250)

            else ->
                LevelReward(dust = 50)
        }

        val unlockedSlots = when (level) {
            PaquetRules.SLOT_3_UNLOCK_LEVEL ->
                listOf(3)

            PaquetRules.SLOT_4_UNLOCK_LEVEL ->
                listOf(4)

            else ->
                emptyList()
        }

        return reward.copy(
            unlockedPaquetSlots = unlockedSlots
        )
    }
}