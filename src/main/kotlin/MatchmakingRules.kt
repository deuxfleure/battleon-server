package com.battleon

object MatchmakingRules {

    const val ALTERNATIVE_OFFER_INTERVAL_SECONDS = 600L
    const val SEARCH_INACTIVITY_TIMEOUT_SECONDS = 30L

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
}