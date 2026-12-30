
package com.battleon

enum class EmblemBonusType {
    POWER,
    BRETTEUR
}

object TokenManager {


    object TokenIds {
        const val POISON = "POISON"
        const val BURN = "BURN"
        const val DISEASE = "DISEASE"
        const val BLOOD = "BLOOD"
        const val EMBLEM = "EMBLEM"
    }

    fun getTokenAmount(
        game: GameState,
        target: ChoiceOwner,
        tokenId: String
    ): Int {
        val tokens = when (target) {
            ChoiceOwner.PLAYER -> game.playerTokens
            ChoiceOwner.OPPONENT -> game.opponentTokens
        }

        return tokens
            .firstOrNull { it.tokenId == tokenId }
            ?.amount
            ?: 0
    }

    fun hasToken(
        game: GameState,
        target: ChoiceOwner,
        tokenId: String
    ): Boolean {
        return getTokenAmount(
            game = game,
            target = target,
            tokenId = tokenId
        ) > 0
    }

    private fun hasPaladinInPreparation(
        game: GameState,
        target: ChoiceOwner
    ): Boolean {
        val tacticalCards = when (target) {
            ChoiceOwner.PLAYER -> game.playerAmbush
            ChoiceOwner.OPPONENT -> game.opponentAmbush
        }

        return tacticalCards.any { tacticalCard ->
            tacticalCard.entryType == TacticalEntryType.PREPARATION &&
                    tacticalCard.card.id == CardId.PALADIN
        }
    }

    fun addToken(
        game: GameState,
        target: ChoiceOwner,
        tokenId: String,
        amount: Int = 1,
        maxAmount: Int? = null,
        origin: ResourceEventOrigin? = null
    ): GameState {
        if (game.isFinished || amount <= 0) {
            return game
        }

        val isPaladinProtectedToken =
            tokenId == TokenIds.BURN ||
                    tokenId == TokenIds.DISEASE ||
                    tokenId == TokenIds.POISON

        if (
            isPaladinProtectedToken &&
            hasPaladinInPreparation(
                game = game,
                target = target
            )
        ) {
            return game
        }

        val currentTokens = when (target) {
            ChoiceOwner.PLAYER -> game.playerTokens
            ChoiceOwner.OPPONENT -> game.opponentTokens
        }

        val currentAmount = currentTokens
            .firstOrNull { it.tokenId == tokenId }
            ?.amount
            ?: 0

        val rawNewAmount = currentAmount + amount

        val updatedAmount = if (maxAmount != null) {
            minOf(rawNewAmount, maxAmount)
        } else {
            rawNewAmount
        }

        // Exemple : Brûlure/Maladie déjà présents avec maxAmount = 1.
        // Recevoir à nouveau le même jeton ne change rien.
        if (updatedAmount == currentAmount) {
            return game
        }

        val updatedTokens =
            currentTokens.filterNot { it.tokenId == tokenId } +
                    TokenStack(
                        tokenId = tokenId,
                        amount = updatedAmount
                    )

        var updatedGame = when (target) {
            ChoiceOwner.PLAYER -> game.copy(
                playerTokens = updatedTokens
            )

            ChoiceOwner.OPPONENT -> game.copy(
                opponentTokens = updatedTokens
            )
        }

        val actuallyAdded =
            updatedAmount - currentAmount

        if (actuallyAdded > 0) {
            updatedGame = GameLogManager.tokenGained(
                game = updatedGame,
                owner = target,
                tokenId = tokenId,
                amount = actuallyAdded
            )
        }

        // Enregistrer l'arrivée AVANT un éventuel déclenchement de Poison.
        updatedGame = GameplayEventManager.record(
            game = updatedGame,
            payload = GameplayEventPayload.TokensChanged(
                owner = target,
                tokenId = tokenId,
                tokensBefore = currentTokens,
                tokensAfter = updatedTokens,
                origin = origin
            )
        )

        return resolveImmediateTokenEffects(
            game = updatedGame,
            target = target,
            tokenId = tokenId
        )
    }

    fun removeToken(
        game: GameState,
        target: ChoiceOwner,
        tokenId: String,
        amount: Int
    ): GameState {
        if (game.isFinished || amount <= 0) {
            return game
        }

        val currentTokens = when (target) {
            ChoiceOwner.PLAYER -> game.playerTokens
            ChoiceOwner.OPPONENT -> game.opponentTokens
        }

        val currentAmount = currentTokens
            .firstOrNull { it.tokenId == tokenId }
            ?.amount
            ?: return game

        val remainingAmount =
            maxOf(0, currentAmount - amount)

        val updatedTokens =
            currentTokens.filterNot { it.tokenId == tokenId } +
                    if (remainingAmount > 0) {
                        listOf(
                            TokenStack(
                                tokenId = tokenId,
                                amount = remainingAmount
                            )
                        )
                    } else {
                        emptyList()
                    }

        val removedAmount =
            currentAmount - remainingAmount

        var updatedGame = when (target) {
            ChoiceOwner.PLAYER -> game.copy(
                playerTokens = updatedTokens
            )

            ChoiceOwner.OPPONENT -> game.copy(
                opponentTokens = updatedTokens
            )
        }

        if (removedAmount > 0) {
            updatedGame = GameLogManager.tokenRemoved(
                game = updatedGame,
                owner = target,
                tokenId = tokenId,
                amount = removedAmount
            )
        }

        if (removedAmount > 0) {
            updatedGame = GameplayEventManager.record(
                game = updatedGame,
                payload = GameplayEventPayload.TokensChanged(
                    owner = target,
                    tokenId = tokenId,
                    tokensBefore = currentTokens,
                    tokensAfter = updatedTokens
                )
            )
        }

        return updatedGame
    }

    fun removeAllToken(
        game: GameState,
        target: ChoiceOwner,
        tokenId: String
    ): GameState {
        val currentAmount = getTokenAmount(
            game = game,
            target = target,
            tokenId = tokenId
        )

        if (currentAmount <= 0) {
            return game
        }

        return removeToken(
            game = game,
            target = target,
            tokenId = tokenId,
            amount = currentAmount
        )
    }


    fun activateToken(
        game: GameState,
        owner: ChoiceOwner,
        tokenId: String,
        option: String? = null
    ): GameState {
        if (game.isFinished) return game

        return when (tokenId) {
            TokenIds.EMBLEM -> {
                val (bonusType, targetIsOpponent) = when (option) {
                    "POWER:SELF" -> EmblemBonusType.POWER to false
                    "POWER:OPPONENT" -> EmblemBonusType.POWER to true
                    "BRETTEUR:SELF" -> EmblemBonusType.BRETTEUR to false
                    "BRETTEUR:OPPONENT" -> EmblemBonusType.BRETTEUR to true
                    else -> return game
                }

                val target = if (targetIsOpponent) {
                    when (owner) {
                        ChoiceOwner.PLAYER -> ChoiceOwner.OPPONENT
                        ChoiceOwner.OPPONENT -> ChoiceOwner.PLAYER
                    }
                } else {
                    owner
                }

                activateEmblem(
                    game = game,
                    owner = owner,
                    target = target,
                    bonusType = bonusType
                )
            }

            else -> game
        }
    }

    /**
     * Consomme un Emblème appartenant à owner
     * et applique le bonus à la carte révélée de target.
     */
    fun activateEmblem(
        game: GameState,
        owner: ChoiceOwner,
        target: ChoiceOwner,
        bonusType: EmblemBonusType
    ): GameState {
        if (game.isFinished || !TacticalActionManager.canActivateEmblem(game, owner)) {
            return game
        }

        val targetCard = when (target) {
            ChoiceOwner.PLAYER -> game.lastPlayerCard
            ChoiceOwner.OPPONENT -> game.lastOpponentCard
        }

        if (targetCard == null) {
            return game
        }

        val updatedGame = removeToken(
            game = game,
            target = owner,
            tokenId = TokenIds.EMBLEM,
            amount = 1
        )

        return when (target) {
            ChoiceOwner.PLAYER -> when (bonusType) {
                EmblemBonusType.POWER -> updatedGame.copy(
                    playerCurrentCardPowerBonus =
                        updatedGame.playerCurrentCardPowerBonus + 1
                )

                EmblemBonusType.BRETTEUR -> updatedGame.copy(
                    playerCurrentCardBretteurBonus =
                        updatedGame.playerCurrentCardBretteurBonus + 1
                )
            }

            ChoiceOwner.OPPONENT -> when (bonusType) {
                EmblemBonusType.POWER -> updatedGame.copy(
                    opponentCurrentCardPowerBonus =
                        updatedGame.opponentCurrentCardPowerBonus + 1
                )

                EmblemBonusType.BRETTEUR -> updatedGame.copy(
                    opponentCurrentCardBretteurBonus =
                        updatedGame.opponentCurrentCardBretteurBonus + 1
                )
            }
        }
    }


    /**
     * API conservée pour les effets existants.
     * Le gestionnaire des ressources applique Maladie, le log du soin
     * et le contrôle immédiat du résultat.
     */
    fun heal(
        game: GameState,
        target: ChoiceOwner,
        amount: Int,
        origin: ResourceEventOrigin? = null
    ): GameState {
        return ResourceManager.heal(game, target, amount, origin)
    }

    fun onDiscardReshuffledIntoDeck(
        game: GameState,
        target: ChoiceOwner
    ): GameState {
        return removeAllToken(
            game = game,
            target = target,
            tokenId = TokenIds.DISEASE
        )
    }

    private fun resolveImmediateTokenEffects(
        game: GameState,
        target: ChoiceOwner,
        tokenId: String
    ): GameState {
        return when (tokenId) {
            TokenIds.POISON -> resolvePoison(
                game = game,
                target = target
            )

            else -> game
        }
    }


    private fun resolvePoison(
        game: GameState,
        target: ChoiceOwner
    ): GameState {
        var updatedGame = game

        // Chaque paquet de trois jetons constitue un déclenchement distinct.
        // Une protection empêche la perte de PV, pas la consommation des jetons.
        while (
            !updatedGame.isFinished &&
            getTokenAmount(
                game = updatedGame,
                target = target,
                tokenId = TokenIds.POISON
            ) >= 3
        ) {
            updatedGame = removeToken(
                game = updatedGame,
                target = target,
                tokenId = TokenIds.POISON,
                amount = 3
            )

            val damage = DamageManager.applyDamage(
                game = updatedGame,
                request = DamageRequest(
                    target = target,
                    type = DamageType.POISON,
                    amount = 1
                )
            )

            updatedGame = GameLogManager.tokenTriggered(
                game = damage.game,
                owner = target,
                tokenId = TokenIds.POISON,
                value = damage.actualDamage
            )

            // Aucun nouveau déclenchement ni déplacement de cartes après
            // une perte de PV fatale.
            if (updatedGame.isFinished) return updatedGame

            if (damage.actualDamage > 0) {
                updatedGame = returnSournoisesToDiscard(
                    game = updatedGame,
                    poisonedOwner = target
                )
            }
        }

        return updatedGame
    }

    /**
     * SOURNOISE : dès que son adversaire perd réellement un PV par Poison,
     * toutes les Sournoises alliées en Embuscade rejoignent leur défausse.
     * Les dégâts bloqués ne déclenchent pas cet effet.
     */
    private fun returnSournoisesToDiscard(
        game: GameState,
        poisonedOwner: ChoiceOwner
    ): GameState {
        fun isSournoiseInAmbush(tacticalCard: TacticalCard): Boolean {
            return tacticalCard.card.id == CardId.SOURNOISE &&
                    tacticalCard.entryType == TacticalEntryType.AMBUSH
        }

        return when (poisonedOwner) {
            ChoiceOwner.PLAYER -> {
                val sournoises = game.opponentAmbush.filter(::isSournoiseInAmbush)
                if (sournoises.isEmpty()) game else {
                    val discardedGame = game.copy(
                        opponentAmbush = game.opponentAmbush.filterNot(::isSournoiseInAmbush),
                        opponentDiscard = game.opponentDiscard + sournoises.map { it.card }
                    )
                    CardMovementEventManager.recordTacticalReturn(
                        before = game,
                        after = discardedGame,
                        owner = ChoiceOwner.OPPONENT,
                        indices = game.opponentAmbush.indices.filter {
                            isSournoiseInAmbush(game.opponentAmbush[it])
                        }
                    )
                }
            }

            ChoiceOwner.OPPONENT -> {
                val sournoises = game.playerAmbush.filter(::isSournoiseInAmbush)
                if (sournoises.isEmpty()) game else {
                    val discardedGame = game.copy(
                        playerAmbush = game.playerAmbush.filterNot(::isSournoiseInAmbush),
                        playerDiscard = game.playerDiscard + sournoises.map { it.card }
                    )
                    CardMovementEventManager.recordTacticalReturn(
                        before = game,
                        after = discardedGame,
                        owner = ChoiceOwner.PLAYER,
                        indices = game.playerAmbush.indices.filter {
                            isSournoiseInAmbush(game.playerAmbush[it])
                        }
                    )
                }
            }
        }
    }
}
