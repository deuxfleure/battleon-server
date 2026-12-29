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
        amount: Int,
        origin: ResourceEventOrigin? = null
    ): GameState {
        if (game.isFinished || amount <= 0) return game

        val hpBefore = hp(game, target)
        val blocked = TokenManager.hasToken(game, target, TokenManager.TokenIds.DISEASE)
        val newHp = if (blocked) hpBefore else Math.addExact(hpBefore, amount)

        val eventGame = GameplayEventManager.record(
            game = game,
            payload = GameplayEventPayload.HealResolved(
                target = target,
                requestedAmount = amount,
                hpBefore = hpBefore,
                hpAfter = newHp,
                actualHealing = newHp - hpBefore,
                blockedByTokenId = if (blocked) TokenManager.TokenIds.DISEASE else null,
                origin = origin
            )
        )

        if (blocked) {
            return GameLogManager.healBlocked(
                game = eventGame,
                owner = target,
                amount = amount,
                tokenId = TokenManager.TokenIds.DISEASE
            )
        }

        val loggedGame = GameLogManager.heal(
            game = eventGame,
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
        amount: Int,
        origin: ResourceEventOrigin? = null
    ): GameState {
        require(amount >= 0) { "NEGATIVE_GOLD_GAIN" }
        if (game.isFinished || amount == 0) return game

        return resolveGoldChange(
            game = game,
            target = target,
            newGold = Math.addExact(gold(game, target), amount),
            requestedAmount = amount,
            kind = GoldEventKind.GAIN,
            origin = origin
        )
    }

    /**
     * Perte imposée : limitée à l'or réellement disponible.
     */
    fun loseGold(
        game: GameState,
        target: ChoiceOwner,
        amount: Int,
        origin: ResourceEventOrigin? = null
    ): GameState {
        require(amount >= 0) { "NEGATIVE_GOLD_LOSS" }
        if (game.isFinished || amount == 0) return game

        val newGold = (gold(game, target) - amount).coerceAtLeast(0)
        return resolveGoldChange(
            game = game,
            target = target,
            newGold = newGold,
            requestedAmount = amount,
            kind = GoldEventKind.LOSS,
            origin = origin
        )
    }

    fun canSpendGold(game: GameState, owner: ChoiceOwner, amount: Int): Boolean {
        return !game.isFinished && amount >= 0 && gold(game, owner) >= amount
    }

    /**
     * Coût volontaire : paiement intégral ou refus.
     * null = paiement impossible. L'appelant ne doit alors pas
     * accorder la carte achetée ni l'effet payé.
     * Pour un achat, valider l'intégralité de l'action avant
     * de modifier la taverne et les ressources.
     */
    fun spendGold(
        game: GameState,
        owner: ChoiceOwner,
        amount: Int,
        origin: ResourceEventOrigin? = null
    ): GameState? {
        if (!canSpendGold(game, owner, amount)) return null
        if (amount == 0) return game

        return resolveGoldChange(
            game = game,
            target = owner,
            newGold = gold(game, owner) - amount,
            requestedAmount = amount,
            kind = GoldEventKind.SPEND,
            origin = origin
        )
    }

    /**
     * Transfert imposé : le débit et le crédit sont simultanés,
     * à concurrence de l'or réellement disponible.
     */
    fun transferGold(
        game: GameState,
        from: ChoiceOwner,
        to: ChoiceOwner,
        amount: Int,
        origin: ResourceEventOrigin? = null
    ): GameState {
        require(amount >= 0) { "NEGATIVE_GOLD_TRANSFER" }
        if (game.isFinished || amount == 0 || from == to) return game

        val fromBefore = gold(game, from)
        val toBefore = gold(game, to)
        val transferred = minOf(amount, fromBefore)
        if (transferred <= 0) return game
        val remaining = fromBefore - transferred
        val received = Math.addExact(toBefore, transferred)

        val eventGame = GameplayEventManager.record(
            game = game,
            payload = GameplayEventPayload.GoldResolved(
                kind = GoldEventKind.TRANSFER,
                requestedAmount = amount,
                actualAmount = transferred,
                changes = listOf(
                    GoldChange(from, fromBefore, remaining),
                    GoldChange(to, toBefore, received)
                ),
                origin = origin
            )
        )

        return when (from) {
            ChoiceOwner.PLAYER -> commitResolvedResources(
                game = eventGame,
                playerGold = remaining,
                opponentGold = received
            )
            ChoiceOwner.OPPONENT -> commitResolvedResources(
                game = eventGame,
                playerGold = received,
                opponentGold = remaining
            )
        }
    }

    private fun resolveGoldChange(
        game: GameState,
        target: ChoiceOwner,
        newGold: Int,
        requestedAmount: Int,
        kind: GoldEventKind,
        origin: ResourceEventOrigin?
    ): GameState {
        val before = gold(game, target)
        // Un coût gratuit ou une perte nulle n'est pas un mouvement d'or.
        if (before == newGold) return game

        val eventGame = GameplayEventManager.record(
            game = game,
            payload = GameplayEventPayload.GoldResolved(
                kind = kind,
                requestedAmount = requestedAmount,
                actualAmount = kotlin.math.abs(newGold - before),
                changes = listOf(GoldChange(target, before, newGold)),
                origin = origin
            )
        )

        return when (target) {
            ChoiceOwner.PLAYER -> commitResolvedResources(eventGame, playerGold = newGold)
            ChoiceOwner.OPPONENT -> commitResolvedResources(eventGame, opponentGold = newGold)
        }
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
