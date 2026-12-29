package com.battleon

object DeckManager {

    private fun needsReshuffle(game: GameState, target: ChoiceOwner): Boolean {
        return when (target) {
            ChoiceOwner.PLAYER ->
                game.playerDeck.isEmpty() && game.playerDiscard.isNotEmpty()

            ChoiceOwner.OPPONENT ->
                game.opponentDeck.isEmpty() && game.opponentDiscard.isNotEmpty()
        }
    }

    /**
     * Lorsque les deux pioches doivent être renouvelées au même moment,
     * départager les joueurs avant de modifier leurs ressources :
     * moins de PV, puis moins d'or, puis tirage aléatoire.
     * Aucun PREMS ni aucune Force ne s'applique au mélange lui-même.
     *
     * Le premier mélange qui termine la partie interrompt le second.
     */
    fun reshuffleBothDiscardsIntoDecksIfNeeded(game: GameState): GameState {
        if (game.isFinished) return game

        val playerNeedsReshuffle = needsReshuffle(game, ChoiceOwner.PLAYER)
        val opponentNeedsReshuffle = needsReshuffle(game, ChoiceOwner.OPPONENT)

        if (!playerNeedsReshuffle) {
            return reshuffleDiscardIntoDeckIfNeeded(game, ChoiceOwner.OPPONENT)
        }
        if (!opponentNeedsReshuffle) {
            return reshuffleDiscardIntoDeckIfNeeded(game, ChoiceOwner.PLAYER)
        }

        val order = determineResolutionOrder(
            playerHasPrems = false,
            opponentHasPrems = false,
            playerPower = 0,
            opponentPower = 0,
            playerHp = game.playerHp,
            opponentHp = game.opponentHp,
            playerGold = game.playerGold,
            opponentGold = game.opponentGold
        )

        val first = when (order) {
            ResolutionOrder.PLAYER_FIRST -> ChoiceOwner.PLAYER
            ResolutionOrder.OPPONENT_FIRST -> ChoiceOwner.OPPONENT
        }
        val second = when (first) {
            ChoiceOwner.PLAYER -> ChoiceOwner.OPPONENT
            ChoiceOwner.OPPONENT -> ChoiceOwner.PLAYER
        }

        val firstGame = reshuffleDiscardIntoDeckIfNeeded(game, first)
        if (firstGame.isFinished) return firstGame

        return reshuffleDiscardIntoDeckIfNeeded(firstGame, second)
    }

    fun reshuffleDiscardIntoDeckIfNeeded(
        game: GameState,
        target: ChoiceOwner
    ): GameState {
        if (game.isFinished || !needsReshuffle(game, target)) return game

        val discard = when (target) {
            ChoiceOwner.PLAYER -> game.playerDiscard
            ChoiceOwner.OPPONENT -> game.opponentDiscard
        }

        val reshuffledDeck = discard.shuffled()

        val reshuffledGame = when (target) {
            ChoiceOwner.PLAYER -> game.copy(
                playerDeck = reshuffledDeck,
                playerDiscard = emptyList()
            )

            ChoiceOwner.OPPONENT -> game.copy(
                opponentDeck = reshuffledDeck,
                opponentDiscard = emptyList()
            )
        }

        // Le déplacement des cartes et le retrait de Maladie font
        // partie du mélange : ils doivent être acquis même si son
        // gain d'or termine immédiatement la partie.
        // L'événement de déplacement précède le retrait de Maladie
        // et le gain d'or (qui peut mettre immédiatement fin à la partie).
        val eventGame = CardMovementEventManager.recordReshuffle(
            before = game,
            after = reshuffledGame,
            owner = target
        )

        val curedGame = TokenManager.onDiscardReshuffledIntoDeck(
            game = eventGame,
            target = target
        )

        return ResourceManager.gainGold(
            game = curedGame,
            target = target,
            amount = 1,
            origin = ResourceEventOrigin(
                kind = ResourceEventSourceKind.RESHUFFLE,
                owner = target
            )
        )
    }
}
