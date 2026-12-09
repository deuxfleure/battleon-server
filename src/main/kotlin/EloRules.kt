package com.battleon

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

object EloRules {

    const val INITIAL_ELO = 1000
    const val MIN_ELO = 0

    private const val K_FACTOR = 20
    private const val ELO_SCALE = 400.0

    private const val LOW_RANK_DIVISOR = 1
    private const val MID_RANK_DIVISOR = 2
    private const val HIGH_RANK_DIVISOR = 3

    private const val CONSOLATION_DIVISOR = 2

    @Serializable
    data class EloChange(
        val previousElo: Int,
        val baseChange: Int,
        val rankBonus: Int,
        val finalChange: Int,
        val newElo: Int
    )

    /**
     * Probabilité théorique de victoire.
     */
    fun getExpectedScore(
        ownElo: Int,
        opponentElo: Int
    ): Double {

        val difference =
            opponentElo.toDouble() - ownElo.toDouble()

        return 1.0 / (
                1.0 + 10.0.pow(difference / ELO_SCALE)
                )
    }

    /**
     * Bonus de victoire contre un rang supérieur.
     */
    fun getVictoryRankBonus(
        ownRank: Int,
        opponentRank: Int
    ): Int {

        val rankDifference =
            (opponentRank - ownRank).coerceAtLeast(0)

        val divisor = when (ownRank) {
            in 1..4 -> LOW_RANK_DIVISOR
            in 5..8 -> MID_RANK_DIVISOR
            else -> HIGH_RANK_DIVISOR
        }

        return rankDifference / divisor
    }

    /**
     * Bonus de consolation en cas de défaite naturelle.
     */
    fun getDefeatRankBonus(
        ownRank: Int,
        opponentRank: Int
    ): Int {

        val rankDifference =
            (opponentRank - ownRank).coerceAtLeast(0)

        return rankDifference / CONSOLATION_DIVISOR
    }

    /**
     * Calcul de la variation d'Elo d'un joueur.
     */
    fun calculateChange(
        ownElo: Int,
        opponentElo: Int,
        ownRank: Int,
        opponentRank: Int,
        won: Boolean,
        allowConsolation: Boolean
    ): EloChange {

        require(ownElo >= MIN_ELO)
        require(opponentElo >= MIN_ELO)

        require(
            ownRank in 1..PlayerProgressionRules.MAX_RANK
        )

        require(
            opponentRank in 1..PlayerProgressionRules.MAX_RANK
        )

        val expectedScore = getExpectedScore(
            ownElo = ownElo,
            opponentElo = opponentElo
        )

        val baseChange = if (won) {
            (K_FACTOR * (1.0 - expectedScore))
                .roundToInt()
        } else {
            -(K_FACTOR * expectedScore)
                .roundToInt()
        }

        val rankBonus = when {
            won -> getVictoryRankBonus(
                ownRank,
                opponentRank
            )

            allowConsolation -> getDefeatRankBonus(
                ownRank,
                opponentRank
            )

            else -> 0
        }

        val newElo = (
                ownElo + baseChange + rankBonus
                ).coerceAtLeast(MIN_ELO)

        return EloChange(
            previousElo = ownElo,
            baseChange = baseChange,
            rankBonus = rankBonus,
            finalChange = newElo - ownElo,
            newElo = newElo
        )
    }
}