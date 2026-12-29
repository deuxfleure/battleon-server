package com.battleon

/**
 * Construction des événements de déplacement à partir d'une action déjà
 * résolue. Ce manager ne déplace aucune carte et ne change aucune règle.
 * Les cartes de pioche restantes ne sont jamais incluses.
 */
object CardMovementEventManager {

    /** Révélation normale : les deux cartes arrivent ensemble au centre. */
    fun recordReveal(before: GameState, after: GameState): GameState {
        val player = after.lastPlayerCard ?: return after
        val opponent = after.lastOpponentCard ?: return after

        return GameplayEventManager.record(
            game = after,
            payload = GameplayEventPayload.CardsRevealed(
                cards = listOf(
                    RevealedCardChange(
                        owner = ChoiceOwner.PLAYER,
                        card = player,
                        deckCountBefore = before.playerDeck.size,
                        deckCountAfter = after.playerDeck.size
                    ),
                    RevealedCardChange(
                        owner = ChoiceOwner.OPPONENT,
                        card = opponent,
                        deckCountBefore = before.opponentDeck.size,
                        deckCountAfter = after.opponentDeck.size
                    )
                )
            )
        )
    }

    /** Remplacement d'une seule carte révélée, notamment par le Tacticien. */
    fun recordSingleReveal(
        before: GameState,
        after: GameState,
        owner: ChoiceOwner
    ): GameState {
        val isPlayer = owner == ChoiceOwner.PLAYER
        val card = (if (isPlayer) after.lastPlayerCard else after.lastOpponentCard)
            ?: return after
        val oldDeck = if (isPlayer) before.playerDeck else before.opponentDeck
        val newDeck = if (isPlayer) after.playerDeck else after.opponentDeck
        if (oldDeck.firstOrNull() != card || oldDeck.drop(1) != newDeck) return after

        return GameplayEventManager.record(
            game = after,
            payload = GameplayEventPayload.CardsRevealed(
                cards = listOf(RevealedCardChange(owner, card, oldDeck.size, newDeck.size))
            )
        )
    }

    /**
     * Enregistre seulement les cartes réellement ajoutées à la défausse
     * par l'action. Les listes avant/après permettent de vérifier le
     * déplacement, sans essayer de deviner une identité à partir du nombre.
     */
    fun recordDiscardArrival(
        before: GameState,
        after: GameState,
        owner: ChoiceOwner,
        source: DiscardArrivalSource,
        cards: List<Card>,
        isRecruitment: Boolean = false
    ): GameState {
        if (cards.isEmpty()) return after
        val isPlayer = owner == ChoiceOwner.PLAYER
        val oldDiscard = if (isPlayer) before.playerDiscard else before.opponentDiscard
        val newDiscard = if (isPlayer) after.playerDiscard else after.opponentDiscard
        if (oldDiscard + cards != newDiscard) return after

        val oldDeck = if (isPlayer) before.playerDeck else before.opponentDeck
        val newDeck = if (isPlayer) after.playerDeck else after.opponentDeck
        if (source == DiscardArrivalSource.DECK &&
            (oldDeck.take(cards.size) != cards || oldDeck.drop(cards.size) != newDeck)
        ) return after

        return GameplayEventManager.record(
            game = after,
            payload = GameplayEventPayload.CardsAddedToDiscard(
                owner = owner,
                source = source,
                cards = cards.toList(),
                deckCountBefore = oldDeck.size,
                deckCountAfter = newDeck.size,
                discardCountBefore = oldDiscard.size,
                discardCountAfter = newDiscard.size,
                previousDiscardTop = oldDiscard.lastOrNull(),
                isRecruitment = source == DiscardArrivalSource.TAVERN && isRecruitment
            )
        )
    }

    /**
     * Défausse des cartes révélées. L'identité de la carte réellement
     * ajoutée à la défausse peut différer de celle au centre (remplacement).
     * Les cartes déjà détruites ou déplacées ne sont pas inventées ici.
     */
    fun recordRevealedDiscards(
        before: GameState,
        after: GameState,
        playerDiscarded: Card?,
        opponentDiscarded: Card?
    ): GameState {
        val changes = buildList {
            val playerSource = before.lastPlayerCard
            if (playerSource != null && playerDiscarded != null) {
                add(
                    RevealedDiscardChange(
                        owner = ChoiceOwner.PLAYER,
                        previousCard = playerSource,
                        discardedCard = playerDiscarded,
                        discardCountBefore = before.playerDiscard.size,
                        discardCountAfter = after.playerDiscard.size
                    )
                )
            }

            val opponentSource = before.lastOpponentCard
            if (opponentSource != null && opponentDiscarded != null) {
                add(
                    RevealedDiscardChange(
                        owner = ChoiceOwner.OPPONENT,
                        previousCard = opponentSource,
                        discardedCard = opponentDiscarded,
                        discardCountBefore = before.opponentDiscard.size,
                        discardCountAfter = after.opponentDiscard.size
                    )
                )
            }
        }

        if (changes.isEmpty()) return after

        return GameplayEventManager.record(
            game = after,
            payload = GameplayEventPayload.CardsDiscarded(changes)
        )
    }

    /** Placement d'une carte révélée en Embuscade ou Préparation. */
    fun recordTacticalPlacement(
        before: GameState,
        after: GameState,
        owner: ChoiceOwner,
        tacticalCard: TacticalCard
    ): GameState {
        val isPlayer = owner == ChoiceOwner.PLAYER
        val oldCenter = if (isPlayer) before.lastPlayerCard else before.lastOpponentCard
        val newCenter = if (isPlayer) after.lastPlayerCard else after.lastOpponentCard
        val oldTactical = if (isPlayer) before.playerAmbush else before.opponentAmbush
        val newTactical = if (isPlayer) after.playerAmbush else after.opponentAmbush
        if (oldCenter != tacticalCard.card || newCenter != null ||
            oldTactical + tacticalCard != newTactical
        ) return after

        return GameplayEventManager.record(
            game = after,
            payload = GameplayEventPayload.RevealedCardMoved(
                owner = owner,
                card = tacticalCard.card,
                destination = RevealedMoveDestination.TACTICAL_ZONE,
                destinationCountBefore = oldTactical.size,
                destinationCountAfter = newTactical.size,
                previousDestinationTop = oldTactical.lastOrNull()?.card,
                entryType = tacticalCard.entryType
            )
        )
    }

    /** Retour d'une carte déjà publique sur la pioche, sans révéler les autres. */
    fun recordRevealedReturnToDeck(
        before: GameState,
        after: GameState,
        owner: ChoiceOwner
    ): GameState {
        val isPlayer = owner == ChoiceOwner.PLAYER
        val card = (if (isPlayer) before.lastPlayerCard else before.lastOpponentCard)
            ?: return after
        val newCenter = if (isPlayer) after.lastPlayerCard else after.lastOpponentCard
        val oldDeck = if (isPlayer) before.playerDeck else before.opponentDeck
        val newDeck = if (isPlayer) after.playerDeck else after.opponentDeck
        if (newCenter != null || listOf(card) + oldDeck != newDeck) return after

        return GameplayEventManager.record(
            game = after,
            payload = GameplayEventPayload.RevealedCardMoved(
                owner = owner,
                card = card,
                destination = RevealedMoveDestination.DECK,
                destinationCountBefore = oldDeck.size,
                destinationCountAfter = newDeck.size
            )
        )
    }

    /** Raccourci pour une défausse tactique ne concernant qu'un camp. */
    fun recordTacticalReturn(
        before: GameState,
        after: GameState,
        owner: ChoiceOwner,
        indices: List<Int>,
        additionalDiscard: List<Card> = emptyList()
    ): GameState = recordTacticalReturns(
        before = before,
        after = after,
        playerIndices = if (owner == ChoiceOwner.PLAYER) indices else emptyList(),
        opponentIndices = if (owner == ChoiceOwner.OPPONENT) indices else emptyList(),
        additionalPlayerDiscard = if (owner == ChoiceOwner.PLAYER) additionalDiscard else emptyList(),
        additionalOpponentDiscard = if (owner == ChoiceOwner.OPPONENT) additionalDiscard else emptyList()
    )

    /**
     * Enregistre exactement les occurrences retirées par leurs indices.
     * Une carte créée en même temps (ex. Œuf de la Reine Araignée) n'est
     * pas présentée comme une carte provenant de l'embuscade.
     */
    fun recordTacticalReturns(
        before: GameState,
        after: GameState,
        playerIndices: List<Int> = emptyList(),
        opponentIndices: List<Int> = emptyList(),
        additionalPlayerDiscard: List<Card> = emptyList(),
        additionalOpponentDiscard: List<Card> = emptyList()
    ): GameState {
        fun change(
            owner: ChoiceOwner,
            indices: List<Int>,
            additionalDiscard: List<Card>
        ): TacticalDiscardChange? {
            if (indices.isEmpty()) return null
            val isPlayer = owner == ChoiceOwner.PLAYER
            val oldTactical = if (isPlayer) before.playerAmbush else before.opponentAmbush
            val newTactical = if (isPlayer) after.playerAmbush else after.opponentAmbush
            val oldDiscard = if (isPlayer) before.playerDiscard else before.opponentDiscard
            val newDiscard = if (isPlayer) after.playerDiscard else after.opponentDiscard
            val indexSet = indices.toSet()
            if (indexSet.size != indices.size || indices.any { it !in oldTactical.indices }) return null

            val cards = indices.map { oldTactical[it] }
            if (oldTactical.filterIndexed { i, _ -> i !in indexSet } != newTactical ||
                oldDiscard + cards.map { it.card } + additionalDiscard != newDiscard
            ) return null

            return TacticalDiscardChange(
                owner = owner,
                cards = cards,
                tacticalCountBefore = oldTactical.size,
                tacticalCountAfter = newTactical.size,
                tacticalTopBefore = oldTactical.lastOrNull()?.card,
                tacticalTopAfter = newTactical.lastOrNull()?.card,
                discardCountBefore = oldDiscard.size,
                discardCountAfter = newDiscard.size,
                discardTopBefore = oldDiscard.lastOrNull(),
                discardTopAfter = newDiscard.lastOrNull()
            )
        }

        val changes = listOfNotNull(
            change(ChoiceOwner.PLAYER, playerIndices, additionalPlayerDiscard),
            change(ChoiceOwner.OPPONENT, opponentIndices, additionalOpponentDiscard)
        )
        if (changes.isEmpty()) return after
        return GameplayEventManager.record(
            game = after,
            payload = GameplayEventPayload.TacticalCardsDiscarded(changes)
        )
    }

    /** Le nombre de cartes et l'ancien dessus de défausse sont publics. */
    fun recordReshuffle(
        before: GameState,
        after: GameState,
        owner: ChoiceOwner
    ): GameState {
        val isPlayer = owner == ChoiceOwner.PLAYER
        val oldDiscard = if (isPlayer) before.playerDiscard else before.opponentDiscard
        val newDiscard = if (isPlayer) after.playerDiscard else after.opponentDiscard
        val oldDeckCount = if (isPlayer) before.playerDeck.size else before.opponentDeck.size
        val newDeckCount = if (isPlayer) after.playerDeck.size else after.opponentDeck.size

        return GameplayEventManager.record(
            game = after,
            payload = GameplayEventPayload.DeckReshuffled(
                owner = owner,
                movedCardCount = oldDiscard.size - newDiscard.size,
                deckCountBefore = oldDeckCount,
                deckCountAfter = newDeckCount,
                discardCountBefore = oldDiscard.size,
                discardCountAfter = newDiscard.size,
                previousDiscardTop = oldDiscard.lastOrNull()
            )
        )
    }
}
