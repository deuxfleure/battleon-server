package com.battleon

import kotlinx.serialization.Serializable

@Serializable
enum class CombatVictoryReason {
    NONE,
    POWER,
    FLY
}

@Serializable
data class CombatResult(
    val winner: ChoiceOwner? = null,
    val victoryReason: CombatVictoryReason =
        CombatVictoryReason.NONE
) {
    fun hasWon(owner: ChoiceOwner): Boolean {
        return winner == owner
    }

    fun hasLost(owner: ChoiceOwner): Boolean {
        return winner != null && winner != owner
    }

    fun hasWonByFly(owner: ChoiceOwner): Boolean {
        return winner == owner &&
                victoryReason == CombatVictoryReason.FLY
    }
}

object CombatResultResolver {

    fun resolve(
        game: GameState,
        playerCard: Card,
        opponentCard: Card,
        playerPower: Int,
        opponentPower: Int
    ): CombatResult {

        if (playerPower > opponentPower) {
            return CombatResult(
                winner = ChoiceOwner.PLAYER,
                victoryReason = CombatVictoryReason.POWER
            )
        }

        if (opponentPower > playerPower) {
            return CombatResult(
                winner = ChoiceOwner.OPPONENT,
                victoryReason = CombatVictoryReason.POWER
            )
        }

        val playerHasFly = CardEffectManager.hasFly(
            game = game,
            card = playerCard,
            isPlayer = true
        )

        val opponentHasFly = CardEffectManager.hasFly(
            game = game,
            card = opponentCard,
            isPlayer = false
        )

        return when {
            playerHasFly && !opponentHasFly ->
                CombatResult(
                    winner = ChoiceOwner.PLAYER,
                    victoryReason = CombatVictoryReason.FLY
                )

            opponentHasFly && !playerHasFly ->
                CombatResult(
                    winner = ChoiceOwner.OPPONENT,
                    victoryReason = CombatVictoryReason.FLY
                )

            else -> CombatResult()
        }
    }
}