package com.battleon

object MatchmakingRules {

    const val ALTERNATIVE_OFFER_INTERVAL_SECONDS = 600L
    const val SEARCH_INACTIVITY_TIMEOUT_SECONDS = 30L

    // Récompenses de patience
    const val PATIENCE_XP_DELAY_SECONDS = 300L
    const val PATIENCE_GEMS_DELAY_SECONDS = 600L
    const val PATIENCE_DUST_DELAY_SECONDS = 900L
    const val PATIENCE_SECRET_DELAY_SECONDS = 3600L

    const val PATIENCE_XP_REWARD = 5L
    const val PATIENCE_GEMS_REWARD = 5
    const val PATIENCE_DUST_REWARD = 5

    // Probabilités du tirage secret
    const val SECRET_DRAW_RANGE = 10_000
    const val SECRET_CRAFT_CHANCES = 1
    const val SECRET_BOOSTER_CHANCES = 10
    const val SECRET_COSMETIC_CHANCES = 20

    /**
     * Tolérance de différence de collection.
     * Modes Classique et Saisonnier.
     */
    fun getCollectionTolerance(
        elapsedSeconds: Long
    ): Int {
        return when {
            elapsedSeconds < 30L -> 10
            elapsedSeconds < 60L -> 25
            elapsedSeconds < 90L -> 50
            elapsedSeconds < 120L -> 75
            else -> Int.MAX_VALUE
        }
    }

    /**
     * Tolérance de différence Elo.
     * Mode Classé.
     */
    fun getEloTolerance(
        elapsedSeconds: Long
    ): Int {
        return when {
            elapsedSeconds < 30L -> 50
            elapsedSeconds < 60L -> 100
            elapsedSeconds < 120L -> 150
            elapsedSeconds < 180L -> 200
            elapsedSeconds < 300L -> 300
            elapsedSeconds < 420L -> 400
            elapsedSeconds < 600L -> 500
            else -> Int.MAX_VALUE
        }
    }

    fun isPatienceRewardEligible(
        mode: MatchmakingMode
    ): Boolean {
        return when (mode) {
            MatchmakingMode.QUICK,
            MatchmakingMode.SEASON,
            MatchmakingMode.DECKBUILDING -> true

            MatchmakingMode.RANKED -> false
        }
    }

}