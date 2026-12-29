package com.battleon

/**
 * Point central de modification des ressources.
 *
 * Les dégâts et coûts en PV devront d'abord être résolus
 * par le gestionnaire dédié aux protections.
 *
 * Les effets réellement simultanés doivent être enregistrés
 * dans une seule opération atomique, sans évaluation intermédiaire.
 */
object ResourceManager {

    fun hp(game: GameState, owner: ChoiceOwner): Int = when (owner) {
        ChoiceOwner.PLAYER -> game.playerHp
        ChoiceOwner.OPPONENT -> game.opponentHp
    }

    fun gold(game: GameState, owner: ChoiceOwner): Int = when (owner) {
        ChoiceOwner.PLAYER -> game.playerGold
        ChoiceOwner.OPPONENT -> game.opponentGold
    }

    /**
     * Conserve les règles et les messages de TokenManager.heal().
     * Maladie bloque les soins, pas les autres variations de PV.
     */
    fun heal(
        game: GameState,
        target: ChoiceOwner,
        amount: Int
    ): GameState {
        if (game.isFinished || amount <= 0) return game

        if (TokenManager.hasToken(game, target, TokenManager.TokenIds.DISEASE)) {
            return GameLogManager.healBlocked(
                game = game,
                owner = target,
                amount = amount,
                tokenId = TokenManager.TokenIds.DISEASE
            )
        }

        val newHp = Math.addExact(hp(game, target), amount)

        val loggedGame = GameLogManager.heal(
            game = game,
            owner = target,
            amount = amount
        )

        return when (target) {
            ChoiceOwner.PLAYER -> commitResolvedResources(
                game = loggedGame,
                playerHp = newHp
            )
            ChoiceOwner.OPPONENT -> commitResolvedResources(
                game = loggedGame,
                opponentHp = newHp
            )
        }
    }

    fun gainGold(
        game: GameState,
        target: ChoiceOwner,
        amount: Int
    ): GameState {
        require(amount >= 0) { "NEGATIVE_GOLD_GAIN" }
        if (game.isFinished || amount == 0) return game

        return setGold(game, target, Math.addExact(gold(game, target), amount))
    }

    /**
     * Perte imposée : limitée à l'or réellement disponible.
     */
    fun loseGold(
        game: GameState,
        target: ChoiceOwner,
        amount: Int
    ): GameState {
        require(amount >= 0) { "NEGATIVE_GOLD_LOSS" }
        if (game.isFinished || amount == 0) return game

        val newGold = (gold(game, target) - amount).coerceAtLeast(0)
        return setGold(game, target, newGold)
    }

    fun canSpendGold(
        game: GameState,
        owner: ChoiceOwner,
        amount: Int
    ): Boolean {
        return !game.isFinished && amount >= 0 && gold(game, owner) >= amount
    }

    /**
     * Coût volontaire : paiement intégral ou refus.
     * null = paiement impossible. L'appelant ne doit alors pas
     * accorder la carte achetée ni l'effet payé.
     *
     * Pour un achat, valider l'intégralité de l'action avant
     * de modifier la taverne et les ressources.
     */
    fun spendGold(
        game: GameState,
        owner: ChoiceOwner,
        amount: Int
    ): GameState? {
        if (!canSpendGold(game, owner, amount)) return null

        return setGold(game, owner, gold(game, owner) - amount)
    }

    /**
     * Transfert imposé : le débit et le crédit sont simultanés,
     * à concurrence de l'or réellement disponible.
     */
    fun transferGold(
        game: GameState,
        from: ChoiceOwner,
        to: ChoiceOwner,
        amount: Int
    ): GameState {
        require(amount >= 0) { "NEGATIVE_GOLD_TRANSFER" }
        if (game.isFinished || amount == 0 || from == to) return game

        val transferred = minOf(amount, gold(game, from))
        if (transferred <= 0) return game

        val remaining = gold(game, from) - transferred
        val received = Math.addExact(gold(game, to), transferred)

        return when (from) {
            ChoiceOwner.PLAYER -> commitResolvedResources(
                game = game,
                playerGold = remaining,
                opponentGold = received
            )
            ChoiceOwner.OPPONENT -> commitResolvedResources(
                game = game,
                playerGold = received,
                opponentGold = remaining
            )
        }
    }

    private fun setGold(
        game: GameState,
        target: ChoiceOwner,
        newGold: Int
    ): GameState = when (target) {
        ChoiceOwner.PLAYER -> commitResolvedResources(game, playerGold = newGold)
        ChoiceOwner.OPPONENT -> commitResolvedResources(game, opponentGold = newGold)
    }

    /**
     * POINT BAS NIVEAU INTERNE.
     *
     * Les valeurs transmises doivent avoir été calculées et validées
     * par le gestionnaire approprié : ne jamais appeler cette fonction
     * pour contourner Maladie, les protections ou les règles de paiement.
     *
     * Il s'agit de valeurs finales, pas de deltas.
     * Permet de grouper des modifications intrinsèquement simultanées.
     */
    internal fun commitResolvedResources(
        game: GameState,
        playerHp: Int = game.playerHp,
        opponentHp: Int = game.opponentHp,
        playerGold: Int = game.playerGold,
        opponentGold: Int = game.opponentGold
    ): GameState {
        if (game.isFinished) return game

        require(
            playerHp >= 0 && opponentHp >= 0 &&
                    playerGold >= 0 && opponentGold >= 0
        ) { "NEGATIVE_RESOURCES" }

        if (
            playerHp == game.playerHp &&
            opponentHp == game.opponentHp &&
            playerGold == game.playerGold &&
            opponentGold == game.opponentGold
        ) {
            return game
        }

        val updatedGame = game.copy(
            playerHp = playerHp,
            opponentHp = opponentHp,
            playerGold = playerGold,
            opponentGold = opponentGold
        )

        return WinConditionManager.finalizeIfNeeded(updatedGame)
    }
}
