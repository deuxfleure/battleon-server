package com.battleon

data class GameOutcome(
    val isFinished: Boolean,
    val result: String? = null,
    val victoryCondition: VictoryCondition? = null
)

fun evaluateGameResult(
    playerHp: Int,
    opponentHp: Int,
    playerGold: Int,
    opponentGold: Int
): GameOutcome {
    return when {
        opponentHp <= 0 -> GameOutcome(
            isFinished = true,
            result = "WIN",
            victoryCondition = VictoryCondition.HP_DEPLETED
        )

        playerHp <= 0 -> GameOutcome(
            isFinished = true,
            result = "LOSS",
            victoryCondition = VictoryCondition.HP_DEPLETED
        )

        playerGold >= 50 -> GameOutcome(
            isFinished = true,
            result = "WIN",
            victoryCondition = VictoryCondition.GOLD_TARGET
        )

        opponentGold >= 50 -> GameOutcome(
            isFinished = true,
            result = "LOSS",
            victoryCondition = VictoryCondition.GOLD_TARGET
        )

        playerHp >= 40 -> GameOutcome(
            isFinished = true,
            result = "WIN",
            victoryCondition = VictoryCondition.HP_TARGET
        )

        opponentHp >= 40 -> GameOutcome(
            isFinished = true,
            result = "LOSS",
            victoryCondition = VictoryCondition.HP_TARGET
        )

        else -> GameOutcome(
            isFinished = false,
            result = null
        )
    }
}

enum class ResolutionOrder {
    PLAYER_FIRST,
    OPPONENT_FIRST
}

fun hasPrems(card: Card): Boolean {
    return when (card.id) {
        CardId.TACTICIEN -> true
        else -> false
    }
}

fun determineResolutionOrder(
    playerHasPrems: Boolean,
    opponentHasPrems: Boolean,
    playerPower: Int,
    opponentPower: Int,
    playerHp: Int,
    opponentHp: Int,
    playerGold: Int,
    opponentGold: Int
): ResolutionOrder {
    // 1. PREMS
    if (playerHasPrems && !opponentHasPrems) {
        return ResolutionOrder.PLAYER_FIRST
    }
    if (opponentHasPrems && !playerHasPrems) {
        return ResolutionOrder.OPPONENT_FIRST
    }

    // 2. plus faible force agit d'abord
    if (playerPower < opponentPower) {
        return ResolutionOrder.PLAYER_FIRST
    }
    if (opponentPower < playerPower) {
        return ResolutionOrder.OPPONENT_FIRST
    }

    // 3. moins de PV agit d'abord
    if (playerHp < opponentHp) {
        return ResolutionOrder.PLAYER_FIRST
    }
    if (opponentHp < playerHp) {
        return ResolutionOrder.OPPONENT_FIRST
    }

    // 4. moins d'or agit d'abord
    if (playerGold < opponentGold) {
        return ResolutionOrder.PLAYER_FIRST
    }
    if (opponentGold < playerGold) {
        return ResolutionOrder.OPPONENT_FIRST
    }

    // 5. aléatoire
    return if ((0..1).random() == 0) {
        ResolutionOrder.PLAYER_FIRST
    } else {
        ResolutionOrder.OPPONENT_FIRST
    }
}