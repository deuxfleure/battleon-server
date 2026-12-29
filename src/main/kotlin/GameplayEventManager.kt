package com.battleon

/**
 * Journal immuable des événements de gameplay du serveur.
 *
 * Pas d'I/O, pas de DB, pas de déclenchement de récompenses ni de
 * temporisation. L'événement et le nouvel état sont enregistrés ensemble
 * par l'orchestrateur de partie sous le verrou existant.
 *
 * Ce journal sert au transport temps réel, pas à l'archivage statistique.
 * Seuls les derniers événements sont conservés dans l'état de la partie.
 * Les identifiants restent croissants même après éviction des plus anciens.
 */
object GameplayEventManager {

    const val RETAINED_EVENT_COUNT = 256

    fun record(
        game: GameState,
        payload: GameplayEventPayload
    ): GameState {
        if (game.isFinished) return game
        require(payload !is GameplayEventPayload.GameFinished) {
            "USE_RECORD_FINISHED"
        }
        return append(game, payload, game.phase)
    }

    /**
     * Appelé exclusivement au moment de la transition vers l'état terminal.
     * Évite de créer un doublon si la fin est revérifiée ou republiée.
     * phase peut être celle précédant un forfait si l'ancien moteur
     * impose artificiellement POST_COMBAT au résultat.
     */
    fun recordFinished(
        game: GameState,
        victoryCondition: VictoryCondition? = null,
        alternativeConditionId: String? = null,
        phase: TurnPhase = game.phase
    ): GameState {
        if (!game.isFinished) return game
        if (game.gameplayEvents.lastOrNull()?.payload is GameplayEventPayload.GameFinished) {
            return game
        }

        val result = requireNotNull(game.result)
        val winner = when (result) {
            "WIN" -> ChoiceOwner.PLAYER
            "LOSS" -> ChoiceOwner.OPPONENT
            else -> null
        }

        return append(
            game = game,
            payload = GameplayEventPayload.GameFinished(
                result = result,
                winner = winner,
                endReason = game.endReason,
                victoryCondition = victoryCondition,
                alternativeConditionId = alternativeConditionId,
                playerHp = game.playerHp,
                opponentHp = game.opponentHp,
                playerGold = game.playerGold,
                opponentGold = game.opponentGold
            ),
            phase = phase
        )
    }

    private fun append(
        game: GameState,
        payload: GameplayEventPayload,
        phase: TurnPhase
    ): GameState {
        val event = GameplayEvent(
            eventId = Math.addExact(game.gameplayEvents.lastOrNull()?.eventId ?: 0L, 1L),
            turnNumber = game.turnNumber,
            phase = phase,
            payload = payload
        )
        // Ne jamais modifier la liste du précédent snapshot : elle peut
        // encore servir à une réponse réseau concurrente. La copie est
        // bornée à RETAINED_EVENT_COUNT références, quelle que soit la
        // durée de la partie, et les événements eux-mêmes sont réutilisés.
        val history = game.gameplayEvents
        val keep = minOf(history.size, RETAINED_EVENT_COUNT - 1)
        val retained = buildList<GameplayEvent>(keep + 1) {
            addAll(history.subList(history.size - keep, history.size))
            add(event)
        }

        return game.copy(gameplayEvents = retained)
    }
}
