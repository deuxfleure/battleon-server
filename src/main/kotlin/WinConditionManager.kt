package com.battleon

/**
 * Centralise la finalisation naturelle d'une partie.
 *
 * Les conditions standard restent définies dans evaluateGameResult
 * (GameRules.kt) : il n'y a pas de seconde copie des seuils.
 *
 * Ne persiste pas la partie et ne distribue aucune récompense.
 * GameManager conserve ces responsabilités, sous son verrou habituel.
 */
object WinConditionManager {

    fun evaluate(game: GameState): GameOutcome {
        if (game.isFinished) {
            return GameOutcome(
                isFinished = true,
                result = game.result
            )
        }

        return evaluateGameResult(
            playerHp = game.playerHp,
            opponentHp = game.opponentHp,
            playerGold = game.playerGold,
            opponentGold = game.opponentGold
        )
    }

    /**
     * À appeler après une action atomique entièrement résolue,
     * protections comprises, avant toute autre action indépendante.
     */
    fun finalizeIfNeeded(
        game: GameState,
        nowMillis: Long = System.currentTimeMillis()
    ): GameState {
        if (game.isFinished) return game

        val outcome = evaluate(game)

        if (!outcome.isFinished) return game

        return finishNaturally(
            game = game,
            result = requireNotNull(outcome.result),
            victoryCondition = requireNotNull(outcome.victoryCondition),
            nowMillis = nowMillis
        )
    }

    /**
     * Point d'entrée d'une future condition de victoire alternative.
     * Le moteur de mission devra avoir validé l'objectif avant cet appel.
     */
    fun declareVictory(
        game: GameState,
        winner: ChoiceOwner,
        nowMillis: Long = System.currentTimeMillis(),
        alternativeConditionId: String? = null
    ): GameState {
        if (game.isFinished) return game

        val result = when (winner) {
            ChoiceOwner.PLAYER -> "WIN"
            ChoiceOwner.OPPONENT -> "LOSS"
        }

        return finishNaturally(
            game = game,
            result = result,
            victoryCondition = VictoryCondition.ALTERNATIVE,
            nowMillis = nowMillis,
            alternativeConditionId = alternativeConditionId
        )
    }

    private fun finishNaturally(
        game: GameState,
        result: String,
        victoryCondition: VictoryCondition,
        nowMillis: Long,
        alternativeConditionId: String? = null
    ): GameState {
        if (game.isFinished) return game

        require(result == "WIN" || result == "LOSS") {
            "INVALID_NATURAL_GAME_RESULT"
        }

        val finishedGame = game.copy(
            isFinished = true,
            result = result,
            resultStatus = GameResultStatus.PENDING,
            endReason = GameEndReason.NATURAL,
            finishedAtMillis = nowMillis,

            // Conserver la phase réelle de la dernière action.
            // Aucune nouvelle phase ne doit ensuite être ouverte.
            phaseExecutionStatus = PhaseExecutionStatus.RESOLVED,
            phaseResolutionRequested = false,
            phaseDeadlineAtMillis = null,
            playerAdvanceReady = false,
            opponentAdvanceReady = false,

            // Interrompre les interactions.
            pendingChoice = null,
            activeScryState = null,

            // Fermer les fenêtres tactiques.
            tacticalWindowStatus = TacticalWindowStatus.CLOSED,
            currentAmbushActor = null,
            ambushPriorityPlayerFirst = null,
            ambushActionMenuOpen = false,
            playerHasTacticalAction = false,
            opponentHasTacticalAction = false,
            playerHasAmbushAction = false,
            opponentHasAmbushAction = false,
            playerTacticalExtensionUsed = false,
            opponentTacticalExtensionUsed = false,
            playerPassedCurrentAmbushWindow = true,
            opponentPassedCurrentAmbushWindow = true,

            // Annuler les intentions d'achat non résolues.
            shopRoundState = ShopRoundState.IDLE,
            currentShopBuyerIsPlayer = null,
            shopPriorityPlayerFirst = null,
            playerPendingShopPurchaseCardId = null,
            opponentPendingShopPurchaseCardId = null,
            playerPendingShopPurchaseSlotIndex = null,
            opponentPendingShopPurchaseSlotIndex = null,
            playerPassedShop = true,
            opponentPassedShop = true
        )

        return GameplayEventManager.recordFinished(
            game = finishedGame,
            victoryCondition = victoryCondition,
            alternativeConditionId = alternativeConditionId
        )
    }
}
