package com.battleon

object CardEffectManager {

    // =========================================================
    // 1. COMPTEURS / RÈGLES GÉNÉRALES
    // =========================================================

    fun countCards(
        game: GameState,
        isPlayer: Boolean
    ): Int {
        val deck = if (isPlayer) game.playerDeck else game.opponentDeck
        val discard = if (isPlayer) game.playerDiscard else game.opponentDiscard
        val ambush = if (isPlayer) game.playerAmbush else game.opponentAmbush
        val revealedCard = if (isPlayer) game.lastPlayerCard else game.lastOpponentCard

        val revealedCount = if (revealedCard != null) 1 else 0

        return deck.size +
                discard.size +
                ambush.size +
                revealedCount
    }

    fun countOwnedCardCopies(
        game: GameState,
        owner: ChoiceOwner,
        cardId: CardId
    ): Int {
        val isPlayer = owner == ChoiceOwner.PLAYER

        val deck = if (isPlayer)
            game.playerDeck else game.opponentDeck

        val discard = if (isPlayer)
            game.playerDiscard else game.opponentDiscard

        val ambush = if (isPlayer)
            game.playerAmbush else game.opponentAmbush

        val revealed = if (isPlayer)
            game.lastPlayerCard else game.lastOpponentCard

        return deck.count { it.id == cardId } +
                discard.count { it.id == cardId } +
                ambush.count { it.card.id == cardId } +
                (if (revealed?.id == cardId) 1 else 0)
    }

    fun hasCardInAmbush(
        game: GameState,
        owner: ChoiceOwner,
        cardId: CardId
    ): Boolean {
        val tacticalCards = if (owner == ChoiceOwner.PLAYER) {
            game.playerAmbush
        } else {
            game.opponentAmbush
        }

        return tacticalCards.any {
            it.entryType == TacticalEntryType.AMBUSH &&
                    it.card.id == cardId
        }
    }

    //-----------------------
    // ------ Scrutage-------
    //-----------------------

    fun buildScryActionPendingChoice(
        game: GameState
    ): PendingChoice {
        val scryState = game.activeScryState
            ?: error("Impossible de construire un choix d'action sans activeScryState")

        val options = mutableListOf("SCRY_RETURN")

        if (scryState.canDiscardViewedCards) {
            options += "SCRY_DISCARD"
        }

        val message = if (scryState.resolver == scryState.target) {
            "Scrutage : choisissez quoi faire avec cette carte."
        } else {
            "Scrutage sombre : choisissez quoi faire avec cette carte."
        }

        return PendingChoice(
            type = "SCRY_CHOOSE_ACTION",
            cardId = scryState.sourceCardId,
            options = options,
            message = message,
            owner = scryState.resolver
        )
    }

    fun buildScrySelectCardPendingChoice(
        game: GameState
    ): PendingChoice {
        val scryState = game.activeScryState
            ?: error("Impossible de construire un choix de scrutage sans activeScryState")

        val options = scryState.revealedCards.indices.map { index ->
            "SCRY_CARD:$index"
        }

        val message = if (scryState.resolver == scryState.target) {
            "Scrutage : choisissez une carte de votre pile à traiter, ou terminez."
        } else {
            "Scrutage sombre : choisissez une carte de la pile adverse à traiter, ou terminez."
        }

        return PendingChoice(
            type = "SCRY_SELECT_CARD",
            cardId = scryState.sourceCardId,
            options = options,
            message = message,
            owner = scryState.resolver
        )
    }

    fun startScry(
        game: GameState,
        sourceId: String,
        resolver: ChoiceOwner,
        target: ChoiceOwner,
        amount: Int,
        completionContext: ScryCompletionContext = ScryCompletionContext.CARD_EFFECT,
        canDiscardViewedCards: Boolean = true,
        chainedScry: ChainedScry? = null
    ): GameState {

        if (game.isFinished) return game

        var workingGame = game
        val revealedCards = mutableListOf<Card>()

        val availableCards = when (target) {
            ChoiceOwner.PLAYER ->
                game.playerDeck.size + game.playerDiscard.size

            ChoiceOwner.OPPONENT ->
                game.opponentDeck.size + game.opponentDiscard.size
        }

        val actualAmount = amount.coerceIn(0, availableCards)

        repeat(actualAmount) {

            workingGame = DeckManager.reshuffleDiscardIntoDeckIfNeeded(
                game = workingGame,
                target = target
            )
            if (workingGame.isFinished) {
                // Les cartes déjà sorties pour Scruter sont encore dans
                // revealedCards. Les remettre sur la pioche sans ouvrir de choix.
                return when (target) {
                    ChoiceOwner.PLAYER -> workingGame.copy(
                        playerDeck = revealedCards.toList() + workingGame.playerDeck
                    )
                    ChoiceOwner.OPPONENT -> workingGame.copy(
                        opponentDeck = revealedCards.toList() + workingGame.opponentDeck
                    )
                }
            }

            when (target) {
                ChoiceOwner.PLAYER -> {
                    val nextCard = workingGame.playerDeck.firstOrNull()

                    if (nextCard != null) {
                        revealedCards += nextCard

                        workingGame = workingGame.copy(
                            playerDeck = workingGame.playerDeck.drop(1)
                        )
                    }
                }

                ChoiceOwner.OPPONENT -> {
                    val nextCard = workingGame.opponentDeck.firstOrNull()

                    if (nextCard != null) {
                        revealedCards += nextCard

                        workingGame = workingGame.copy(
                            opponentDeck = workingGame.opponentDeck.drop(1)
                        )
                    }
                }
            }
        }

        if (revealedCards.isEmpty()) {
            return when (completionContext) {
                ScryCompletionContext.CARD_EFFECT -> {
                    if (resolver == ChoiceOwner.PLAYER) {
                        workingGame.copy(
                            playerEffectResolved = true,
                            activeScryState = null,
                            pendingChoice = null,
                            infoMessage = null
                        )
                    } else {
                        workingGame.copy(
                            opponentEffectResolved = true,
                            activeScryState = null,
                            pendingChoice = null,
                            infoMessage = null
                        )
                    }
                }

                ScryCompletionContext.AMBUSH -> {
                    workingGame.copy(
                        activeScryState = null,
                        pendingChoice = null,
                        infoMessage = null
                    )
                }

                ScryCompletionContext.POST_COMBAT -> {
                    if (resolver == ChoiceOwner.PLAYER) {
                        workingGame.copy(
                            playerPostCombatSacrificeHandled = true,
                            activeScryState = null,
                            pendingChoice = null,
                            infoMessage = null
                        )
                    } else {
                        workingGame.copy(
                            opponentPostCombatSacrificeHandled = true,
                            activeScryState = null,
                            pendingChoice = null,
                            infoMessage = null
                        )
                    }
                }

            }
        }

        val newScryState = ScryState(
            sourceCardId = sourceId,
            resolver = resolver,
            target = target,
            amount = amount,
            completionContext = completionContext,
            canDiscardViewedCards = canDiscardViewedCards,
            chainedScry = chainedScry,
            revealedCards = revealedCards,
            cardsToReturnOnTop = emptyList(),
            cardsToDiscard = emptyList(),
            selectedCardIndex = null
        )

        val intermediateGame = workingGame.copy(
            activeScryState = newScryState,
            infoMessage = null
        )

        return intermediateGame.copy(
            pendingChoice = buildScrySelectCardPendingChoice(
                intermediateGame
            )
        )
    }

    fun finalizeScry(game: GameState): GameState {
        if (game.isFinished) return game
        val scryState = game.activeScryState ?: return game

        val chainedScry = scryState.chainedScry

        if (chainedScry != null) {
            val gameAfterCurrentScry = if (scryState.target == ChoiceOwner.PLAYER) {
                game.copy(
                    playerDeck =
                        scryState.cardsToReturnOnTop.reversed() + game.playerDeck,
                    playerDiscard =
                        game.playerDiscard + scryState.cardsToDiscard,
                    activeScryState = null,
                    pendingChoice = null,
                    infoMessage = null
                )
            } else {
                game.copy(
                    opponentDeck =
                        scryState.cardsToReturnOnTop.reversed() + game.opponentDeck,
                    opponentDiscard =
                        game.opponentDiscard + scryState.cardsToDiscard,
                    activeScryState = null,
                    pendingChoice = null,
                    infoMessage = null
                )
            }

            val loggedScry = CardMovementEventManager.recordDiscardArrival(
                before = game,
                after = gameAfterCurrentScry,
                owner = scryState.target,
                source = DiscardArrivalSource.SCRY,
                cards = scryState.cardsToDiscard
            )

            return startScry(
                game = loggedScry,
                sourceId = scryState.sourceCardId,
                resolver = scryState.resolver,
                target = chainedScry.target,
                amount = chainedScry.amount,
                completionContext = scryState.completionContext,
                canDiscardViewedCards = chainedScry.canDiscardViewedCards
            )
        }

        val resolverIsPlayer = scryState.resolver == ChoiceOwner.PLAYER

        val resolvesCardEffect =
            scryState.completionContext == ScryCompletionContext.CARD_EFFECT

        val resolvesPostCombat =
            scryState.completionContext == ScryCompletionContext.POST_COMBAT

        val finalizedGame = if (scryState.target == ChoiceOwner.PLAYER) {
            game.copy(
                // cardsToReturnOnTop garde l'ordre des clics sur "Reposer".
                // On inverse pour que la dernière carte reposée soit la plus profonde,
                // et que la première piochée soit celle choisie en dernier.
                playerDeck = scryState.cardsToReturnOnTop.reversed() + game.playerDeck,
                playerDiscard = game.playerDiscard + scryState.cardsToDiscard,
                activeScryState = null,
                pendingChoice = null,

                playerEffectResolved =
                    if (resolvesCardEffect && resolverIsPlayer) true
                    else game.playerEffectResolved,

                opponentEffectResolved =
                    if (resolvesCardEffect && !resolverIsPlayer) true
                    else game.opponentEffectResolved,

                playerPostCombatSacrificeHandled =
                    if (resolvesPostCombat && resolverIsPlayer) true
                    else game.playerPostCombatSacrificeHandled,

                opponentPostCombatSacrificeHandled =
                    if (resolvesPostCombat && !resolverIsPlayer) true
                    else game.opponentPostCombatSacrificeHandled,

                infoMessage = null
            )
        } else {
            game.copy(
                opponentDeck = scryState.cardsToReturnOnTop.reversed() + game.opponentDeck,
                opponentDiscard = game.opponentDiscard + scryState.cardsToDiscard,
                activeScryState = null,
                pendingChoice = null,

                playerEffectResolved =
                    if (resolvesCardEffect && resolverIsPlayer) true
                    else game.playerEffectResolved,

                opponentEffectResolved =
                    if (resolvesCardEffect && !resolverIsPlayer) true
                    else game.opponentEffectResolved,

                playerPostCombatSacrificeHandled =
                    if (resolvesPostCombat && resolverIsPlayer) true
                    else game.playerPostCombatSacrificeHandled,

                opponentPostCombatSacrificeHandled =
                    if (resolvesPostCombat && !resolverIsPlayer) true
                    else game.opponentPostCombatSacrificeHandled,

                infoMessage = null
            )
        }
        return CardMovementEventManager.recordDiscardArrival(
            before = game,
            after = finalizedGame,
            owner = scryState.target,
            source = DiscardArrivalSource.SCRY,
            cards = scryState.cardsToDiscard
        )
    }

    // =========================================================
    // 2. EFFETS DIFFÉRÉS
    // =========================================================

    fun addDelayedEffect(
        game: GameState,
        effect: DelayedEffect
    ): GameState {
        return game.copy(
            delayedEffects = game.delayedEffects + effect
        )
    }

    // =========================================================
    // 3. BONUS PERSISTANTS / CALCUL DE PUISSANCE / Helper généraux
    // =========================================================

    fun addBurnToken(
        game: GameState,
        target: ChoiceOwner,
        origin: ResourceEventOrigin? = null
    ): GameState {
        return TokenManager.addToken(
            game = game,
            target = target,
            tokenId = TokenManager.TokenIds.BURN,
            amount = 1,
            maxAmount = 1,
            origin = origin
        )
    }

    fun addDiseaseToken(
        game: GameState,
        target: ChoiceOwner,
        origin: ResourceEventOrigin? = null
    ): GameState {
        return TokenManager.addToken(
            game = game,
            target = target,
            tokenId = TokenManager.TokenIds.DISEASE,
            amount = 1,
            maxAmount = 1,
            origin = origin
        )
    }


    // =========================================================
    // VENIMEUX — compétence naturelle et valeur effective
    // =========================================================

    fun getBaseVenomous(card: Card): Int {
        return when (card.id) {
            CardId.SOURNOISE -> 1
            CardId.LAMEERRANTE -> 1
            CardId.CONTAGIEUX -> 1
            CardId.REINEARAIGNEE -> 2
            CardId.ARAIGNEEJUVENILE -> 1

            // Cartes pas encore présentes dans CardId :
            // GRANDEMORSURE -> 2
            // FUNESTE -> 1
            // MAITREDESPOTIONS -> 2
            // BEHEMOTH -> 1
            // OMEGA -> 6

            else -> 0
        }
    }

    // SOURNOISE — VENIMEUX +1 aux cartes du propriétaire
    // tant qu'elle est en Embuscade.
    fun countSournoiseVenomousBonus(
        game: GameState,
        isPlayer: Boolean
    ): Int {
        val tacticalCards = if (isPlayer) {
            game.playerAmbush
        } else {
            game.opponentAmbush
        }

        return tacticalCards.count { tacticalCard ->
            tacticalCard.entryType == TacticalEntryType.AMBUSH &&
                    tacticalCard.card.id == CardId.SOURNOISE
        }
    }

    fun getEffectiveVenomous(
        game: GameState,
        card: Card,
        isPlayer: Boolean,
        currentBonus: Int,
        effectsBlocked: Boolean
    ): Int {
        if (effectsBlocked) return 0

        val sournoiseBonus = countSournoiseVenomousBonus(
            game = game,
            isPlayer = isPlayer
        )

        // REINE ARAIGNÉE — VENIMEUX +1 aux Araignées
        // tant qu'elle est en Préparation.
        val reineAraigneeBonus = if (card.isSpider) {
            countReineAraigneePowerBonus(
                game = game,
                isPlayer = isPlayer
            )
        } else {
            0
        }

        return maxOf(
            0,
            getBaseVenomous(card) +
                    currentBonus +
                    sournoiseBonus +
                    reineAraigneeBonus
        )
    }


    fun addPoisonToken(
        game: GameState,
        target: ChoiceOwner,
        amount: Int = 1,
        source: ChoiceOwner,
        origin: ResourceEventOrigin? = null
    ): GameState {

        if (amount <= 0) return game

        val empoisonneuseActive = if (source != target) {
            val tacticalCards = if (source == ChoiceOwner.PLAYER) {
                game.playerAmbush
            } else {
                game.opponentAmbush
            }

            tacticalCards.any { tacticalCard ->
                tacticalCard.entryType == TacticalEntryType.AMBUSH &&
                        tacticalCard.card.id == CardId.EMPOISONNEUSE
            }
        } else {
            false
        }

        val finalAmount = if (empoisonneuseActive) {
            amount * 2
        } else {
            amount
        }

        return TokenManager.addToken(
            game = game,
            target = target,
            tokenId = TokenManager.TokenIds.POISON,
            amount = finalAmount,
            origin = origin
        )
    }

    fun addBloodToken(
        game: GameState,
        target: ChoiceOwner,
        amount: Int = 1,
        origin: ResourceEventOrigin? = null
    ): GameState {
        return TokenManager.addToken(
            game = game,
            target = target,
            tokenId = TokenManager.TokenIds.BLOOD,
            amount = amount,
            maxAmount = 5,
            origin = origin
        )
    }

    fun addEmblemToken(
        game: GameState,
        target: ChoiceOwner,
        amount: Int = 1,
        origin: ResourceEventOrigin? = null
    ): GameState {
        return TokenManager.addToken(
            game = game,
            target = target,
            tokenId = TokenManager.TokenIds.EMBLEM,
            amount = amount,
            maxAmount = 4,
            origin = origin
        )
    }

    fun createRandomSkeletonCard(): Card {
        val skeletonId = listOf(
            CardId.SQUELETTE_HANTE,
            CardId.SQUELETTE_MALEDICTION,
            CardId.SQUELETTE_FAIBLESSE
        ).random()

        return CardCatalog.getCard(skeletonId)
    }

    fun discardTopCardWithReshuffleIfNeeded(
        game: GameState,
        targetIsPlayer: Boolean
    ): GameState {
        if (game.isFinished) return game

        val target = if (targetIsPlayer) {
            ChoiceOwner.PLAYER
        } else {
            ChoiceOwner.OPPONENT
        }

        val recycledGame = DeckManager.reshuffleDiscardIntoDeckIfNeeded(
            game = game,
            target = target
        )
        if (recycledGame.isFinished) return recycledGame

        val deck = if (targetIsPlayer) {
            recycledGame.playerDeck
        } else {
            recycledGame.opponentDeck
        }

        val discard = if (targetIsPlayer) {
            recycledGame.playerDiscard
        } else {
            recycledGame.opponentDiscard
        }

        val discardedCard = deck.firstOrNull()
            ?: return recycledGame

        val discardedGame = if (targetIsPlayer) {
            recycledGame.copy(
                playerDeck = deck.drop(1),
                playerDiscard = discard + discardedCard
            )
        } else {
            recycledGame.copy(
                opponentDeck = deck.drop(1),
                opponentDiscard = discard + discardedCard
            )
        }
        return CardMovementEventManager.recordDiscardArrival(
            before = recycledGame,
            after = discardedGame,
            owner = target,
            source = DiscardArrivalSource.DECK,
            cards = listOf(discardedCard)
        )
    }

    fun applyBretteur(
        game: GameState,
        owner: ChoiceOwner,
        amount: Int = 1
    ): GameState {
        var updatedGame = game

        val targetIsPlayer = owner != ChoiceOwner.PLAYER

        repeat(amount) {
            updatedGame = discardTopCardWithReshuffleIfNeeded(
                game = updatedGame,
                targetIsPlayer = targetIsPlayer
            )
            if (updatedGame.isFinished) return updatedGame
        }

        return updatedGame
    }

    fun countDemonFrenzyBonus(
        game: GameState,
        isPlayer: Boolean
    ): Int {
        val discard = if (isPlayer) {
            game.playerDiscard
        } else {
            game.opponentDiscard
        }

        return discard.count { it.id == CardId.ROIDEMON }
    }

    // =========================================================
// SAUVAGE — LIEN BÊTES
// =========================================================

    fun countBeastLink(
        game: GameState,
        owner: ChoiceOwner
    ): Int {
        val discard = if (owner == ChoiceOwner.PLAYER) {
            game.playerDiscard
        } else {
            game.opponentDiscard
        }

        return discard.count { it.faction == CardFaction.BEAST }
    }

    fun buildSauvagePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {
        val isPlayer = owner == ChoiceOwner.PLAYER

        val deckCount = if (isPlayer) {
            game.playerDeck.size
        } else {
            game.opponentDeck.size
        }

        val opponentCardId = if (isPlayer) {
            game.lastOpponentCard?.id?.name
        } else {
            game.lastPlayerCard?.id?.name
        }

        return PendingChoice(
            type = "SAUVAGE_DISCARD_CHOICE",
            cardId = CardId.SAUVAGE.name,
            options = listOf(
                "DISCARD:0",
                "DISCARD:1",
                "DISCARD:2",
                "DISCARD:3"
            ),
            message = "SAUVAGE_DISCARD_CHOICE",
            owner = owner,
            deckCount = deckCount,
            beastCount = countBeastLink(game, owner),
            opponentCardId = opponentCardId
        )
    }

    fun countHumanLinkBonus(
        game: GameState,
        isPlayer: Boolean
    ): Int {
        val discard = if (isPlayer) {
            game.playerDiscard
        } else {
            game.opponentDiscard
        }

        return discard.count { it.faction == CardFaction.HUMAN }
    }

    fun countAmbassadricePowerBonus(
        game: GameState,
        isPlayer: Boolean
    ): Int {
        val discard = if (isPlayer) {
            game.playerDiscard
        } else {
            game.opponentDiscard
        }

        val ambassadriceCount = discard.count { it.id == CardId.AMBASSADRICE }
        return ambassadriceCount * 2
    }

    fun countMusicienCollectorBonus(
        game: GameState,
        isPlayer: Boolean
    ): Int {
        val tacticalCards = if (isPlayer) {
            game.playerAmbush
        } else {
            game.opponentAmbush
        }

        return tacticalCards.count { tacticalCard ->
            tacticalCard.entryType == TacticalEntryType.AMBUSH &&
                    tacticalCard.card.id == CardId.MUSICIEN
        }
    }

    fun countReineAraigneePowerBonus(
        game: GameState,
        isPlayer: Boolean
    ): Int {
        val tacticalCards = if (isPlayer) {
            game.playerAmbush
        } else {
            game.opponentAmbush
        }

        return tacticalCards.count { tacticalCard ->
            tacticalCard.entryType == TacticalEntryType.PREPARATION &&
                    tacticalCard.card.id == CardId.REINEARAIGNEE
        }
    }

    fun getEffectivePower(
        game: GameState,
        card: Card,
        ownerGold: Int,
        nextCardPowerBonus: Int,
        isPlayer: Boolean
    ): Int {
        val basePower = when (card.id) {
            CardId.THERMOGUERRIER -> card.power + (ownerGold / 2)
            CardId.BARBAREVIKING -> card.power + countHumanLinkBonus(game, isPlayer)
            CardId.AMBASSADRICE -> card.power + countAmbassadricePowerBonus(game, isPlayer)

            CardId.DISCIPLEDELAFLAMME -> {
                val opponent = if (isPlayer) {
                    ChoiceOwner.OPPONENT
                } else {
                    ChoiceOwner.PLAYER
                }

                val opponentHasBurn = TokenManager.hasToken(
                    game = game,
                    target = opponent,
                    tokenId = TokenManager.TokenIds.BURN
                )

                card.power + if (opponentHasBurn) 2 else 0
            }

            else -> card.power
        }

        var totalPower = basePower + nextCardPowerBonus

        // ROI DÉMON — FRÉNÉSIE
        // Tant qu’un Roi Démon est dans la défausse,
        // les démons gagnent +1 force par exemplaire présent.
        val frenzyBonus = countDemonFrenzyBonus(game, isPlayer)

        if (card.faction == CardFaction.DEMON) {
            totalPower += frenzyBonus
        }

        // MUSICIEN — tant qu'il est en Embuscade,
        // les Collecteurs du propriétaire gagnent +1 Force par Musicien.
        if (card.id == CardId.COLLECTOR ||
            card.id == CardId.COLLECTOR_RECYCLE
        ) {
            totalPower += countMusicienCollectorBonus(
                game = game,
                isPlayer = isPlayer
            )
        }

        // REINE ARAIGNÉE — tant qu'elle est dans la zone tactique,
        // les Araignées de son propriétaire gagnent +1 Force.
        if (card.isSpider) {
            totalPower += countReineAraigneePowerBonus(
                game = game,
                isPlayer = isPlayer
            )
        }

        // Seul l’Œuf d’araignée peut avoir une Force effective de 0.
        // Les bonus (dont la Reine Araignée) restent appliqués normalement.
        val minimumPower = if (card.id == CardId.OEUFDARAIGNEE) 0 else 1
        return maxOf(minimumPower, totalPower)
    }

    fun hasBaseFly(card: Card): Boolean {
        return when (card.id) {
            CardId.VISIONPERCANTE -> true
            else -> false
        }
    }

    fun hasFly(
        game: GameState,
        card: Card,
        isPlayer: Boolean
    ): Boolean {
        val abilitiesBlocked = if (isPlayer) {
            game.playerAbilitiesBlocked
        } else {
            game.opponentAbilitiesBlocked
        }

        if (abilitiesBlocked) return false

        return hasBaseFly(card)
    }

    fun getBaseSharpBlade(card: Card): Int {
        return when (card.id) {
            CardId.LOUPGAROU -> 2
            else -> 0
        }
    }

    fun getSharpBlade(
        game: GameState,
        card: Card,
        isPlayer: Boolean
    ): Int {
        val abilitiesBlocked = if (isPlayer) {
            game.playerAbilitiesBlocked
        } else {
            game.opponentAbilitiesBlocked
        }

        if (abilitiesBlocked) return 0

        return getBaseSharpBlade(card)
    }

    fun hasBrute(
        card: Card,
        nextCardHasBrute: Boolean
    ): Boolean {
        return when (card.id) {
            CardId.VIOLENT,
            CardId.ENCHAINE,
            CardId.BARBAREVIKING -> true
            else -> nextCardHasBrute
        }
    }


    fun getCombatDamageDealt(
        attacker: Card,
        defender: Card,
        attackerPower: Int,
        defenderPower: Int,
        attackerHasWon: Boolean,
        nextCardDamageBonus: Int,
        attackerHasBrute: Boolean,
        enrageCombatDamage: Int = 1,
        replacementDamage: Int? = null,
        attackerSharpBlade: Int = 0
    ): Int {
        if (!attackerHasWon) return 0

        val simulatedAttacker = ChoiceOwner.PLAYER
        val simulatedResult = CombatResult(
            winner = simulatedAttacker,
            victoryReason = CombatVictoryReason.POWER
        )

        val modifiers = buildList {
            val forcedDamage = if (attacker.id == CardId.TRAPPEUR) 0 else replacementDamage
            if (forcedDamage != null) {
                add(CombatDamageModifier(
                    source = when (attacker.id) {
                        CardId.TRAPPEUR -> CombatDamageModifierSource.TRAPPEUR
                        CardId.SAUVAGE -> CombatDamageModifierSource.SAUVAGE
                        else -> CombatDamageModifierSource.CARD_EFFECT
                    },
                    kind = CombatDamageModifierKind.FORCED_REPLACEMENT,
                    amount = forcedDamage
                ))
            }
            if (attackerHasBrute) {
                add(CombatDamageModifier(
                    source = CombatDamageModifierSource.BRUTE,
                    kind = CombatDamageModifierKind.REPLACEMENT,
                    amount = maxOf(1, attackerPower - defenderPower)
                ))
            }
            if (attackerSharpBlade > 0) {
                add(CombatDamageModifier(
                    source = CombatDamageModifierSource.SHARP_BLADE,
                    kind = CombatDamageModifierKind.REPLACEMENT,
                    amount = attackerSharpBlade
                ))
            }
            if (attacker.id == CardId.ENRAGE && enrageCombatDamage > 1) {
                add(CombatDamageModifier(
                    source = CombatDamageModifierSource.ENRAGE,
                    kind = CombatDamageModifierKind.REPLACEMENT,
                    amount = enrageCombatDamage
                ))
            }
            if (nextCardDamageBonus > 0) {
                add(CombatDamageModifier(
                    source = CombatDamageModifierSource.COMBAT_BONUS,
                    kind = CombatDamageModifierKind.ADDITIVE,
                    amount = nextCardDamageBonus
                ))
            }
        }

        // Cette API historique ne retourne qu'un montant, pas le motif de victoire.
        return CombatDamageCalculator.calculate(
            combatResult = simulatedResult,
            attacker = simulatedAttacker,
            modifiers = modifiers
        ).amount
    }


    fun applyFideleEffect(
        game: GameState,
        owner: ChoiceOwner
    ): GameState {
        val ownerIsPlayer = owner == ChoiceOwner.PLAYER

        val ownerHp = if (ownerIsPlayer) {
            game.playerHp
        } else {
            game.opponentHp
        }

        val opponentHp = if (ownerIsPlayer) {
            game.opponentHp
        } else {
            game.playerHp
        }

        val goldGain = if (ownerHp < opponentHp) 2 else 1

        return ResourceManager.gainGold(
            game = game,
            target = owner,
            amount = goldGain,
            origin = ResourceEventOrigin(ResourceEventSourceKind.CARD, owner, CardId.FIDELE)
        )
    }

    // =========================================================
    // 4. PENDING CHOICES — CONSTRUCTION
    // =========================================================

    fun buildAraigneeSoldatPendingChoice(
        owner: ChoiceOwner
    ): PendingChoice {
        return PendingChoice(
            type = "ARAIGNEE_SOLDAT_CHOICE",
            cardId = CardId.ARAIGNEESOLDAT.name,
            options = listOf("BURN_OPPONENT", "COMBATIF"),
            message = "Choisissez un effet pour l'Araignée Soldat.",
            owner = owner
        )
    }

    fun buildOeufAraigneePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {

        val availableSpiders = if (owner == ChoiceOwner.PLAYER) {
            game.playerAvailableSpiderCardIds
        } else {
            game.opponentAvailableSpiderCardIds
        }

        val options = availableSpiders
            .filter { spiderId ->
                spiderId != CardId.OEUFDARAIGNEE &&
                        CardCatalog.getCard(spiderId).isSpider
            }
            .map { spiderId ->
                "SPIDER:${spiderId.name}"
            }

        return PendingChoice(
            type = "OEUF_ARAIGNEE_CHOICE",
            cardId = CardId.OEUFDARAIGNEE.name,
            options = options,
            message = "Choisissez une Araignée à faire éclore.",
            owner = owner
        )
    }

    fun buildNourriceAraigneePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {
        val ownerIsPlayer = owner == ChoiceOwner.PLAYER
        val ownerGold = if (ownerIsPlayer) game.playerGold else game.opponentGold

        val options = if (ownerGold >= 2) {
            listOf("HEAL_SELF", "CREATE_SPIDER_EGG")
        } else {
            listOf("HEAL_SELF")
        }

        val message = if (ownerGold >= 2) {
            "Choisissez un effet pour la Nourrice Araignée."
        } else {
            "Vous n'avez pas assez d'Or pour créer un Œuf d'Araignée."
        }

        return PendingChoice(
            type = "NOURRICE_ARAIGNEE_CHOICE",
            cardId = CardId.NOURRICEARAIGNEE.name,
            options = options,
            message = message,
            owner = owner
        )
    }

    fun getCanonnierAvailableOptions(
        game: GameState,
        owner: ChoiceOwner
    ): List<String> {

        if (!PhaseManager.isTacticalWindow(game.phase)) {
            return emptyList()
        }

        if (!hasCardInAmbush(game, owner, CardId.CANONNIER)) {
            return emptyList()
        }

        val isPlayer = owner == ChoiceOwner.PLAYER

        val gold = if (isPlayer)
            game.playerGold else game.opponentGold

        val ownerSide = if (isPlayer)
            CardDestroyManager.Side.PLAYER
        else
            CardDestroyManager.Side.OPPONENT

        val enemySide = if (isPlayer)
            CardDestroyManager.Side.OPPONENT
        else
            CardDestroyManager.Side.PLAYER

        val revealedCard = if (isPlayer)
            game.lastPlayerCard else game.lastOpponentCard

        return buildList {

            // FABRICATION — 1 Or
            if (
                gold >= 1 &&
                countOwnedCardCopies(
                    game,
                    owner,
                    CardId.BOULETDECANON
                ) < 2
            ) {
                add("CREATE_CANNONBALL")
            }

            // AUTODESTRUCTION
            if (
                CardDestroyManager.passesFiveCardRule(
                    game,
                    ownerSide
                ) &&
                CardDestroyManager.eligibleIndices(
                    game = game,
                    owner = enemySide,
                    zone = CardDestroyManager.Zone.DISCARD,
                    cause = CardDestroyManager.Cause.OPPONENT_EFFECT
                ).isNotEmpty()
            ) {
                add("DESTROY_ENEMY_CARD")
            }

            // TIR DE CANON — 2 Or
            if (
                game.phase == TurnPhase.AMBUSH_BEFORE_POST_COMBAT &&
                gold >= 2 &&
                revealedCard?.id == CardId.BOULETDECANON &&
                CardDestroyManager.canDestroy(
                    game = game,
                    owner = ownerSide,
                    zone = CardDestroyManager.Zone.REVEALED,
                    card = revealedCard,
                    cause = CardDestroyManager.Cause.OWN_EFFECT
                )
            ) {
                add("FIRE_CANNON")
            }
        }
    }

    fun buildOniFleauDeGivrePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice? {

        val ownerIsPlayer = owner == ChoiceOwner.PLAYER

        val targetAmbush = if (ownerIsPlayer) {
            game.opponentAmbush
        } else {
            game.playerAmbush
        }

        val ownerGold = if (ownerIsPlayer) {
            game.playerGold
        } else {
            game.opponentGold
        }


        val targetSide = if (ownerIsPlayer) {
            CardDestroyManager.Side.OPPONENT
        } else {
            CardDestroyManager.Side.PLAYER
        }

        val eligibleIndices = CardDestroyManager.eligibleIndices(
            game = game,
            owner = targetSide,
            zone = CardDestroyManager.Zone.AMBUSH,
            cause = CardDestroyManager.Cause.OPPONENT_EFFECT
        )

        // Seules les cartes destructibles ET abordables sont proposées.
        val options = eligibleIndices.mapNotNull { index ->
            val destructionCost = targetAmbush[index].card.cost + 1

            if (ownerGold >= destructionCost) {
                "DESTROY:$index"
            } else {
                null
            }
        }


        // Aucune cible autorisée ou abordable : pas de fenêtre.
        if (options.isEmpty()) {
            return null
        }

        return PendingChoice(
            type = "ONI_FLEAU_DE_GIVRE_CHOICE",
            cardId = CardId.ONIFLEAUDEGIVRE.name,
            options = options + "PASS",
            message = "ONI_FLEAU_DE_GIVRE_CHOICE",
            owner = owner,
            ownerGold = ownerGold
        )
    }

    fun buildDebusquerPendingChoice(
        game: GameState,
        owner: ChoiceOwner,
        sourceCardId: CardId
    ): PendingChoice? {

        val opponentAmbush = if (owner == ChoiceOwner.PLAYER) {
            game.opponentAmbush
        } else {
            game.playerAmbush
        }

        // Aucune carte adverse à débusquer.
        if (opponentAmbush.isEmpty()) {
            return null
        }

        return PendingChoice(
            type = "DEBUSQUER_CHOICE",
            cardId = sourceCardId.name,
            options = opponentAmbush.indices.map { index ->
                "DISCARD:$index"
            } + "PASS",
            message = "DEBUSQUER_CHOICE",
            owner = owner
        )
    }

    fun buildMalinSecondPendingChoice(
        owner: ChoiceOwner
    ): PendingChoice {

        return PendingChoice(
            type = "MALIN_SECOND_CHOICE",
            cardId = CardId.MALIN.name,
            options = listOf(
                "SCRY_1",
                "NEXT_POWER_1"
            ),
            message = "Malin : choisissez votre deuxième effet.",
            owner = owner
        )
    }

    fun buildEnragePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {
        val ownerIsPlayer = owner == ChoiceOwner.PLAYER

        val ownerGold = if (ownerIsPlayer) {
            game.playerGold
        } else {
            game.opponentGold
        }

        val purchasedOptions = if (ownerIsPlayer) {
            game.playerEnragePurchasedOptions
        } else {
            game.opponentEnragePurchasedOptions
        }

        val options = buildList {
            if (ownerGold >= 2 && "ENRAGE_COMBAT_2" !in purchasedOptions) {
                add("ENRAGE_COMBAT_2")
            }

            if (ownerGold >= 3 && "ENRAGE_COMBAT_3" !in purchasedOptions) {
                add("ENRAGE_COMBAT_3")
            }

            if (ownerGold >= 2 && "ENRAGE_DIRECT_1" !in purchasedOptions) {
                add("ENRAGE_DIRECT_1")
            }

            if (ownerGold >= 3 && "ENRAGE_DIRECT_2" !in purchasedOptions) {
                add("ENRAGE_DIRECT_2")
            }

            add("ENRAGE_CLOSE")
        }

        return PendingChoice(
            type = "ENRAGE_CHOICE",
            cardId = CardId.ENRAGE.name,
            options = options,
            message = "Choisissez les améliorations de l'Enragé.",
            owner = owner,
            ownerGold = ownerGold
        )
    }

    fun buildExperienceLaboratoirePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {
        val ownerIsPlayer = owner == ChoiceOwner.PLAYER

        val ownerCard = if (ownerIsPlayer) {
            game.lastPlayerCard
        } else {
            game.lastOpponentCard
        } ?: error("L'Expérience de Laboratoire n'est pas révélée")

        val opponentCard = if (ownerIsPlayer) {
            game.lastOpponentCard
        } else {
            game.lastPlayerCard
        } ?: error("La carte adverse n'est pas révélée")

        val ownerGold = if (ownerIsPlayer) {
            game.playerGold
        } else {
            game.opponentGold
        }

        val opponentGold = if (ownerIsPlayer) {
            game.opponentGold
        } else {
            game.playerGold
        }

        val ownerPowerBonus = if (ownerIsPlayer) {
            game.playerCurrentCardPowerBonus
        } else {
            game.opponentCurrentCardPowerBonus
        }

        val opponentPowerBonus = if (ownerIsPlayer) {
            game.opponentCurrentCardPowerBonus
        } else {
            game.playerCurrentCardPowerBonus
        }

        val alreadyHasBrute = if (ownerIsPlayer) {
            game.playerCurrentCardHasBruteBonus
        } else {
            game.opponentCurrentCardHasBruteBonus
        }

        val options = buildList {
            if (ownerGold >= 1) {
                add("LAB_POWER")
            }

            if (ownerGold >= 2 && !alreadyHasBrute) {
                add("LAB_BRUTE")
            }

            add("LAB_CLOSE")
        }

        return PendingChoice(
            type = "EXPERIENCE_LABORATOIRE_CHOICE",
            cardId = CardId.EXPERIENCEDELABORATOIRE.name,
            options = options,
            message = "Améliorez L’Expérience de Laboratoire pour ce tour.",
            owner = owner,
            ownerGold = ownerGold,
            ownerCurrentPower = getEffectivePower(
                game = game,
                card = ownerCard,
                ownerGold = ownerGold,
                nextCardPowerBonus = ownerPowerBonus,
                isPlayer = ownerIsPlayer
            ),
            opponentCurrentPower = getEffectivePower(
                game = game,
                card = opponentCard,
                ownerGold = opponentGold,
                nextCardPowerBonus = opponentPowerBonus,
                isPlayer = !ownerIsPlayer
            )
        )
    }

    fun startChamaneSubterfuge(
        game: GameState,
        owner: ChoiceOwner
    ): GameState {
        if (game.isFinished) return game
        val ownerIsPlayer = owner == ChoiceOwner.PLAYER

        val recycledGame = DeckManager.reshuffleBothDiscardsIntoDecksIfNeeded(game)
        if (recycledGame.isFinished) return recycledGame

        val playerDeck = recycledGame.playerDeck
        val opponentDeck = recycledGame.opponentDeck
        val playerDiscard = recycledGame.playerDiscard
        val opponentDiscard = recycledGame.opponentDiscard

        val ownTopCard = if (ownerIsPlayer) {
            playerDeck.firstOrNull()
        } else {
            opponentDeck.firstOrNull()
        }

        val opponentTopCard = if (ownerIsPlayer) {
            opponentDeck.firstOrNull()
        } else {
            playerDeck.firstOrNull()
        }

        val ownerSide = if (ownerIsPlayer) {
            CardDestroyManager.Side.PLAYER
        } else {
            CardDestroyManager.Side.OPPONENT
        }

        val canDestroyOwnTopCard = ownTopCard != null &&
                CardDestroyManager.canDestroy(
                    game = recycledGame,
                    owner = ownerSide,
                    zone = CardDestroyManager.Zone.DECK,
                    card = ownTopCard,
                    cause = CardDestroyManager.Cause.OWN_EFFECT
                )

        val options = if (canDestroyOwnTopCard) {
            listOf("DISCARD_OPPONENT_TOP", "DESTROY_OWN_TOP")
        } else {
            listOf("DISCARD_OPPONENT_TOP")
        }

        val message = if (canDestroyOwnTopCard) {
            "Subterfuge : choisissez quelle carte traiter."
        } else {
            "Subterfuge : nombre de cartes insuffisant pour détruire votre carte. Vous devez défausser la carte adverse."
        }

        return recycledGame.copy(
            playerDeck = playerDeck,
            opponentDeck = opponentDeck,
            playerDiscard = playerDiscard,
            opponentDiscard = opponentDiscard,
            pendingChoice = PendingChoice(
                type = "CHAMANE_SUBTERFUGE",
                cardId = CardId.CHAMANE.name,
                options = options,
                message = message,
                owner = owner,
                previewOwnTopCard = ownTopCard,
                previewOpponentTopCard = opponentTopCard
            ),
            infoMessage = null
        )
    }

    fun buildVampireDamagePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {
        val hp = if (owner == ChoiceOwner.PLAYER) {
            game.playerHp
        } else {
            game.opponentHp
        }

        val maxAmount = hp.coerceIn(0, 2)

        return PendingChoice(
            type = "VAMPIRE_DAMAGE_CHOICE",
            cardId = CardId.SEIGNEURVAMPIRE.name,
            options = (0..maxAmount).map { "HP:$it" },
            message = "Combien de PV souhaitez-vous dépenser ?",
            owner = owner
        )
    }

    fun buildPostCombatSacrificePendingChoice(
        cardId: CardId,
        owner: ChoiceOwner
    ): PendingChoice {
        val message = when (cardId) {
            CardId.DEVINDELUMIERE ->
                "Sacrifier Le Devin de Lumière après le combat pour gagner 1 PV ?"

            CardId.DEVINDESTENEBRES ->
                "Sacrifier Le Devin des Ténèbres après le combat pour infliger 1 dégât à l'adversaire ?"

            CardId.AGILE ->
                "Sacrifier L'Agile après le combat pour gagner 2 Or ?"

            CardId.GARDEVAUDOU ->
                "Sacrifier Le Garde Vaudou après le combat pour gagner 3 Or ?"

            CardId.CONTAGIEUX ->
                "Sacrifier Contagieux après le combat pour infliger 2 jetons Poison à l'adversaire ?"

            CardId.OEIL ->
                "Sacrifier L'Œil après le combat pour gagner 2 PV ?"

            CardId.SEIGNEURVAMPIRE ->
                "Sacrifier Le Seigneur Vampire pour gagner 3 PV et détruire une carte de la défausse adverse ?"

            else ->
                "Voulez-vous sacrifier cette carte après le combat ?"
        }

        return PendingChoice(
            type = "POST_COMBAT_SACRIFICE",
            cardId = cardId.name,
            options = listOf("SACRIFICE_YES", "SACRIFICE_NO"),
            message = message,
            owner = owner
        )
    }

    fun normalizePredictionCardId(cardId: CardId): CardId {
        return when (cardId) {
            CardId.COLLECTOR_RECYCLE -> CardId.COLLECTOR

            CardId.SQUELETTE_MALEDICTION,
            CardId.SQUELETTE_FAIBLESSE -> CardId.SQUELETTE_HANTE

            else -> cardId
        }
    }


    fun buildMasterOfCarnagesPendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {

        // TODO (Cartes État) : exclure les cartes État des prédictions.
        // Ces cartes n'ont pas de valeur de force et font sauter le combat.

        val deck = if (owner == ChoiceOwner.PLAYER) {
            game.playerDeck.ifEmpty {
                game.playerDiscard + CardCatalog.getCard(CardId.MAITREDESCARNAGES)
            }
        } else {
            game.opponentDeck.ifEmpty {
                game.opponentDiscard + CardCatalog.getCard(CardId.MAITREDESCARNAGES)
            }
        }

        val availableOptions = deck
            .map { card ->
                "CARD:${normalizePredictionCardId(card.id).name}"
            }
            .shuffled()


        return PendingChoice(
            type = "MASTER_OF_CARNAGES_CHOICE",
            cardId = CardId.MAITREDESCARNAGES.name,
            options = availableOptions,
            message = "Choisissez un nom de carte pour Le Maître des Carnages",
            owner = owner
        )
    }
    fun buildAgilePendingChoice(
        owner: ChoiceOwner
    ): PendingChoice {
        return PendingChoice(
            type = "AGILE_DECK_DISCARD",
            cardId = CardId.AGILE.name,
            options = listOf("DISCARD_DECK", "PASS"),
            message = "Voulez-vous défausser votre deck ?",
            owner = owner
        )
    }

    fun buildLameErrantePendingChoice(
        owner: ChoiceOwner
    ): PendingChoice {
        return PendingChoice(
            type = "LAME_ERRANTE_DODGE",
            cardId = CardId.LAMEERRANTE.name,
            options = listOf("DODGE", "PASS"),
            message = "",
            owner = owner
        )
    }

    fun buildBadGeniePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {

        val discard = if (owner == ChoiceOwner.PLAYER) {
            game.playerDiscard
        } else {
            game.opponentDiscard
        }

        val ownerSide = if (owner == ChoiceOwner.PLAYER) {
            CardDestroyManager.Side.PLAYER
        } else {
            CardDestroyManager.Side.OPPONENT
        }

        val discardOptions = CardDestroyManager.eligibleIndices(
            game = game,
            owner = ownerSide,
            zone = CardDestroyManager.Zone.DISCARD,
            cause = CardDestroyManager.Cause.OWN_EFFECT
        ).map { index ->
            "CARD:${discard[index].id.name}"
        }.distinct()


        val selfOption = if (
            CardDestroyManager.eligibleIndices(
                game = game,
                owner = ownerSide,
                zone = CardDestroyManager.Zone.REVEALED,
                cause = CardDestroyManager.Cause.SACRIFICE
            ).isNotEmpty()
        ) {
            listOf("SELF")
        } else {
            emptyList()
        }

        val options = discardOptions + selfOption + "PASS"

        return PendingChoice(
            type = "BAD_GENIE_WEAPON",
            cardId = CardId.MAUVAISGENIE.name,
            options = options,
            message = "Choisissez une carte à détruire dans votre défausse, Mauvais Génie lui-même, ou passez.",
            owner = owner
        )
    }

    fun buildManipulateurPendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {

        val discard = if (owner == ChoiceOwner.PLAYER) {
            game.playerDiscard
        } else {
            game.opponentDiscard
        }

        val ownerSide = if (owner == ChoiceOwner.PLAYER) {
            CardDestroyManager.Side.PLAYER
        } else {
            CardDestroyManager.Side.OPPONENT
        }

        val discardOptions = CardDestroyManager.eligibleIndices(
            game = game,
            owner = ownerSide,
            zone = CardDestroyManager.Zone.DISCARD,
            cause = CardDestroyManager.Cause.OWN_EFFECT
        ).map { index ->
            "CARD:${discard[index].id.name}"
        }.distinct()

        return PendingChoice(
            type = "MANIPULATEUR_POWER",
            cardId = CardId.MANIPULATEUR.name,
            options = discardOptions + "PASS",
            message = "Choisissez une carte à détruire pour renforcer votre prochaine carte, ou passez.",
            owner = owner
        )
    }

    fun buildEnvouteusePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {

        val discard = if (owner == ChoiceOwner.PLAYER) {
            game.playerDiscard
        } else {
            game.opponentDiscard
        }


        val ownerSide = if (owner == ChoiceOwner.PLAYER) {
            CardDestroyManager.Side.PLAYER
        } else {
            CardDestroyManager.Side.OPPONENT
        }

        val discardOptions = CardDestroyManager.eligibleIndices(
            game = game,
            owner = ownerSide,
            zone = CardDestroyManager.Zone.DISCARD,
            cause = CardDestroyManager.Cause.OWN_EFFECT
        ).map { index ->
            "CARD:${discard[index].id.name}"
        }.distinct()


        val options = discardOptions + "PASS"

        return PendingChoice(
            type = "ENVOUTEUSE_HEAL",
            cardId = CardId.ENVOUTEUSE.name,
            options = options,
            message = "Choisissez une carte à détruire dans votre défausse, ou passez.",
            owner = owner
        )
    }

    // =========================================================
// RECYCLER
// =========================================================

    fun buildRecyclePendingChoice(
        game: GameState,
        owner: ChoiceOwner,
        sourceId: CardId
    ): PendingChoice? {

        if (game.tavernType != TavernType.INDIVIDUAL) {
            return null
        }

        val tavern = if (owner == ChoiceOwner.PLAYER) {
            game.playerTavern
        } else {
            game.opponentTavern
        } ?: return null

        val options = tavern.slots.mapIndexedNotNull { index, slot ->

            if (slot.isAvailable && slot.card != null) {
                "RECYCLE:$index"
            } else {
                null
            }
        }

        if (options.isEmpty()) {
            return null
        }

        return PendingChoice(
            type = "RECYCLE_CHOICE",
            cardId = sourceId.name,
            options = options + "PASS",
            message = "Choisissez une carte de votre taverne à recycler, ou passez.",
            owner = owner
        )
    }

    fun buildEnigmePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {

        val ownerSide = if (owner == ChoiceOwner.PLAYER) {
            CardDestroyManager.Side.PLAYER
        } else {
            CardDestroyManager.Side.OPPONENT
        }

        val discard = if (owner == ChoiceOwner.PLAYER) {
            game.playerDiscard
        } else {
            game.opponentDiscard
        }

        val destroyOptions = CardDestroyManager.eligibleIndices(
            game = game,
            owner = ownerSide,
            zone = CardDestroyManager.Zone.DISCARD,
            cause = CardDestroyManager.Cause.OWN_EFFECT
        ).map { index ->
            "CARD:${discard[index].id.name}"
        }.distinct()

        return PendingChoice(
            type = "ENIGME_CHOICE",
            cardId = CardId.ENIGME.name,
            options = listOf(
                "SCRY",
                "DARK_SCRY",
                "COLLECT",
                "BURN",
                "DISEASE"
            ) + destroyOptions,
            message = "Choisissez un effet pour L'Énigme",
            owner = owner
        )
    }

    fun buildMagePendingChoice(
        owner: ChoiceOwner
    ): PendingChoice{
        return PendingChoice(
            type = "MAGE_CHOICE",
            cardId = CardId.MAGE.name,
            options = listOf(
                "BRUTE",
                "POWER"
            ),
            message = "Choisissez un effet pour Le Mage",
            owner = owner
        )
    }

    fun buildTacticienPendingChoice(
        owner: ChoiceOwner
    ): PendingChoice {
        return PendingChoice(
            type = "TACTICIEN_REPLACE_REVEALED",
            cardId = CardId.TACTICIEN.name,
            options = listOf("REPLACE", "PASS"),
            message = "Vous pouvez faire défausser la carte révélée adverse. Si vous le faites, elle est remplacée par une nouvelle carte.",
            owner = owner
        )
    }



    fun buildEspieglePendingChoice(
        owner: ChoiceOwner
    ): PendingChoice {
        return PendingChoice(
            type = "ESPIEGLE_CHOICE",
            cardId = CardId.ESPIEGLE.name,
            options = listOf("ESPIEGLE_RETURN", "PASS"),
            message = "Renvoyer la carte adverse au sommet de son deck ?",
            owner = owner
        )
    }



    fun buildAraigneeGeantePendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): PendingChoice {

        val side = if (owner == ChoiceOwner.PLAYER) {
            CardDestroyManager.Side.PLAYER
        } else {
            CardDestroyManager.Side.OPPONENT
        }

        val eligibleIndices = CardDestroyManager.eligibleIndices(
            game = game,
            owner = side,
            zone = CardDestroyManager.Zone.DISCARD,
            cause = CardDestroyManager.Cause.REPLACEMENT,
            bypassFiveCardRule = true
        )

        val options = eligibleIndices.map { index ->
            "DISCARD:$index"
        } + "PASS"

        return PendingChoice(
            type = "ARAIGNEE_GEANTE_CHOICE",
            cardId = CardId.ARAIGNEEGEANTE.name,
            options = options,
            message = "Remplacer une carte de la défausse par un Œuf d'Araignée ?",
            owner = owner
        )
    }

    // =========================================================
    // 5. PENDING CHOICES — RÉSOLUTION
    // =========================================================

    fun resolvePendingChoice(game: GameState, choice: String): GameState {
        if (game.isFinished) return game
        val pendingChoice = game.pendingChoice ?: return game
        val actingOwner = pendingChoice.owner
        val ownerIsPlayer = actingOwner == ChoiceOwner.PLAYER
        val enemyOwner = if (ownerIsPlayer) ChoiceOwner.OPPONENT else ChoiceOwner.PLAYER

        fun cardOrigin(cardId: CardId) = ResourceEventOrigin(
            kind = ResourceEventSourceKind.CARD,
            owner = actingOwner,
            cardId = cardId
        )

        return when (pendingChoice.type) {

            "CANONNIER_DESTROY_CHOICE" -> {

                val owner = pendingChoice.owner

                val ownerSide = if (ownerIsPlayer)
                    CardDestroyManager.Side.PLAYER
                else
                    CardDestroyManager.Side.OPPONENT

                val enemySide = if (ownerIsPlayer)
                    CardDestroyManager.Side.OPPONENT
                else
                    CardDestroyManager.Side.PLAYER

                when {
                    choice !in pendingChoice.options -> {
                        game.copy(infoMessage = "Choix invalide")
                    }

                    choice == "PASS" -> {
                        game.copy(
                            pendingChoice = null,
                            infoMessage = null
                        )
                    }

                    "DESTROY_ENEMY_CARD" !in
                            getCanonnierAvailableOptions(game, owner) -> {
                        game.copy(infoMessage = "Action indisponible")
                    }

                    else -> {

                        val targetIndex = choice
                            .removePrefix("DISCARD:")
                            .toIntOrNull() ?: -1

                        val selfDestruction = CardDestroyManager.destroyById(
                            game = game,
                            owner = ownerSide,
                            zone = CardDestroyManager.Zone.AMBUSH,
                            cardId = CardId.CANONNIER,
                            cause = CardDestroyManager.Cause.OWN_EFFECT
                        )

                        if (!selfDestruction.destroyed) {
                            game.copy(infoMessage = "Destruction impossible")
                        } else {

                            val enemyDestruction = CardDestroyManager.destroyAt(
                                game = selfDestruction.game,
                                owner = enemySide,
                                zone = CardDestroyManager.Zone.DISCARD,
                                index = targetIndex,
                                cause = CardDestroyManager.Cause.OPPONENT_EFFECT
                            )

                            if (!enemyDestruction.destroyed) {
                                game.copy(infoMessage = "Cible invalide")
                            } else {
                                enemyDestruction.game.copy(
                                    pendingChoice = null,
                                    infoMessage = null
                                )
                            }
                        }
                    }
                }
            }

            "CANONNIER_ACTION_CHOICE" -> {

                val availableOptions = getCanonnierAvailableOptions(
                    game = game,
                    owner = pendingChoice.owner
                )

                when {
                    choice !in pendingChoice.options -> {
                        game.copy(infoMessage = "Choix invalide")
                    }

                    choice == "PASS" -> {
                        game.copy(
                            pendingChoice = null,
                            infoMessage = null
                        )
                    }

                    choice !in availableOptions -> {
                        game.copy(infoMessage = "Action indisponible")
                    }

                    choice == "CREATE_CANNONBALL" -> {

                        val cannonball = CardCatalog.getCard(
                            CardId.BOULETDECANON
                        )

                        val createdGame = if (ownerIsPlayer) {
                            game.copy(
                                playerDiscard = game.playerDiscard + cannonball,
                                pendingChoice = null,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                opponentDiscard = game.opponentDiscard + cannonball,
                                pendingChoice = null,
                                infoMessage = null
                            )
                        }

                        ResourceManager.spendGold(createdGame, actingOwner, 1, cardOrigin(CardId.CANONNIER))
                            ?: game.copy(infoMessage = "Or insuffisant")
                    }

                    choice == "DESTROY_ENEMY_CARD" -> {

                        val enemySide = if (ownerIsPlayer)
                            CardDestroyManager.Side.OPPONENT
                        else
                            CardDestroyManager.Side.PLAYER

                        val eligibleIndices = CardDestroyManager.eligibleIndices(
                            game = game,
                            owner = enemySide,
                            zone = CardDestroyManager.Zone.DISCARD,
                            cause = CardDestroyManager.Cause.OPPONENT_EFFECT
                        )

                        game.copy(
                            pendingChoice = PendingChoice(
                                type = "CANONNIER_DESTROY_CHOICE",
                                cardId = CardId.CANONNIER.name,
                                options = eligibleIndices.map { "DISCARD:$it" } + "PASS",
                                message = "Canonnier : choisissez une carte adverse à détruire",
                                owner = pendingChoice.owner
                            ),
                            infoMessage = null
                        )
                    }

                    choice == "FIRE_CANNON" -> {

                        val ownerSide = if (ownerIsPlayer)
                            CardDestroyManager.Side.PLAYER
                        else
                            CardDestroyManager.Side.OPPONENT

                        val destruction = CardDestroyManager.destroyRevealed(
                            game = game,
                            owner = ownerSide,
                            cause = CardDestroyManager.Cause.OWN_EFFECT
                        )

                        if (!destruction.destroyed) {
                            game.copy(infoMessage = "Destruction impossible")
                        } else {

                            val paidGame = ResourceManager.spendGold(
                                game = destruction.game.copy(
                                    pendingChoice = null,
                                    infoMessage = null
                                ),
                                owner = actingOwner,
                                amount = 2,
                                origin = cardOrigin(CardId.CANONNIER)
                            ) ?: return game.copy(infoMessage = "Or insuffisant")

                            if (paidGame.isFinished) return paidGame

                            DamageManager.applyDamage(
                                game = paidGame,
                                request = DamageRequest(
                                    target = enemyOwner,
                                    type = DamageType.CARD_EFFECT,
                                    amount = 2,
                                    origin = DamageOrigin(owner = actingOwner, cardId = CardId.CANONNIER)
                                )
                            ).game
                        }
                    }

                    else -> game
                }
            }

            "MOUCHERON_ACTION_CHOICE" -> {

                if (choice !in pendingChoice.options) {
                    game.copy(infoMessage = "Choix invalide")
                } else {

                    val clearedGame = game.copy(
                        pendingChoice = null,
                        infoMessage = null
                    )

                    when (choice) {

                        "SCRY" -> {
                            startScry(
                                game = clearedGame,
                                sourceId = CardId.MOUCHERON.name,
                                resolver = pendingChoice.owner,
                                target = pendingChoice.owner,
                                amount = 1,
                                completionContext = ScryCompletionContext.AMBUSH,
                                canDiscardViewedCards = true
                            )
                        }

                        "HEADS", "TAILS" -> {

                            val flippedGame = CoinFlipManager.resolve(
                                game = clearedGame,
                                owner = pendingChoice.owner,
                                sourceCardId = CardId.MOUCHERON,
                                chosenFace = CoinFace.valueOf(choice)
                            )

                            val event = flippedGame.coinFlipEvents.last()

                            if (event.isSuccess) {
                                TokenManager.heal(
                                    game = flippedGame,
                                    target = pendingChoice.owner,
                                    amount = 1,
                                    origin = cardOrigin(CardId.MOUCHERON)
                                )
                            } else {
                                flippedGame
                            }
                        }

                        else -> game
                    }
                }
            }


            "ESPIEGLE_CHOICE" -> {
                if (choice !in pendingChoice.options) {
                    game.copy(infoMessage = "Choix invalide")
                } else {
                    val target = if (ownerIsPlayer) {
                        game.lastOpponentCard
                    } else {
                        game.lastPlayerCard
                    }

                    val updatedGame = if (
                        choice == "ESPIEGLE_RETURN" &&
                        target != null
                    ) {
                        if (ownerIsPlayer) {
                            game.copy(
                                opponentDeck = listOf(target) + game.opponentDeck,
                                lastOpponentCard = null,
                                opponentDisplayedTurnCard = null
                            )
                        } else {
                            game.copy(
                                playerDeck = listOf(target) + game.playerDeck,
                                lastPlayerCard = null,
                                playerDisplayedTurnCard = null
                            )
                        }
                    } else {
                        game
                    }

                    val movedGame = CardMovementEventManager.recordRevealedReturnToDeck(
                        before = game,
                        after = updatedGame,
                        owner = if (ownerIsPlayer) ChoiceOwner.OPPONENT else ChoiceOwner.PLAYER
                    )

                    val advancedGame =
                        PostCombatEffectResolver.advanceEffectProgress(
                            game = movedGame,
                            owner = pendingChoice.owner
                        )

                    advancedGame.copy(
                        pendingChoice = null,
                        infoMessage = null
                    )
                }
            }


            // -------------------------------------------------
            // SAUVAGE — Défausse de 0 à 3 cartes
            // -------------------------------------------------
            "SAUVAGE_DISCARD_CHOICE" -> {

                val amount = choice
                    .takeIf { it in pendingChoice.options }
                    ?.takeIf { it.startsWith("DISCARD:") }
                    ?.removePrefix("DISCARD:")
                    ?.toIntOrNull()

                if (amount == null || amount !in 0..3) {
                    game.copy(infoMessage = "Choix invalide")
                } else {

                    var updatedGame = game

                    repeat(amount) {
                        updatedGame = discardTopCardWithReshuffleIfNeeded(
                            game = updatedGame,
                            targetIsPlayer = ownerIsPlayer
                        )
                        if (updatedGame.isFinished) return updatedGame
                    }

                    val beastCount = countBeastLink(
                        game = updatedGame,
                        owner = pendingChoice.owner
                    )

                    val powerBonus = if (beastCount >= 4) 3 else 0

                    if (ownerIsPlayer) {
                        updatedGame.copy(
                            playerCurrentCardPowerBonus =
                                updatedGame.playerCurrentCardPowerBonus + powerBonus,
                            pendingChoice = null,
                            playerEffectResolved = true,
                            infoMessage = null
                        )
                    } else {
                        updatedGame.copy(
                            opponentCurrentCardPowerBonus =
                                updatedGame.opponentCurrentCardPowerBonus + powerBonus,
                            pendingChoice = null,
                            opponentEffectResolved = true,
                            infoMessage = null
                        )
                    }
                }
            }

            // -------------------------------------------------
            // ONI FLÉAU DE GIVRE — Destruction en zone tactique
            // -------------------------------------------------
            "ONI_FLEAU_DE_GIVRE_CHOICE" -> {

                if (choice !in pendingChoice.options) {
                    game.copy(infoMessage = "Choix invalide")
                } else if (choice == "PASS") {
                    game.copy(
                        pendingChoice = null,
                        playerEffectResolved =
                            if (ownerIsPlayer) true else game.playerEffectResolved,
                        opponentEffectResolved =
                            if (!ownerIsPlayer) true else game.opponentEffectResolved,
                        infoMessage = null
                    )
                } else {
                    val index = choice.removePrefix("DESTROY:").toIntOrNull()

                    val targetAmbush = if (ownerIsPlayer) {
                        game.opponentAmbush
                    } else {
                        game.playerAmbush
                    }

                    val ownerGold = if (ownerIsPlayer) {
                        game.playerGold
                    } else {
                        game.opponentGold
                    }

                    if (index == null || index !in targetAmbush.indices) {
                        game.copy(infoMessage = "Choix invalide")
                    } else {
                        val destructionCost = targetAmbush[index].card.cost + 1


                        when {
                            ownerGold < destructionCost -> {
                                game.copy(infoMessage = "Or insuffisant")
                            }

                            else -> {
                                val targetSide = if (ownerIsPlayer) {
                                    CardDestroyManager.Side.OPPONENT
                                } else {
                                    CardDestroyManager.Side.PLAYER
                                }

                                val destruction = CardDestroyManager.destroyAt(
                                    game = game,
                                    owner = targetSide,
                                    zone = CardDestroyManager.Zone.AMBUSH,
                                    index = index,
                                    cause = CardDestroyManager.Cause.OPPONENT_EFFECT
                                )

                                if (!destruction.destroyed) {
                                    game.copy(infoMessage = "Destruction impossible")
                                } else {
                                    val resolvedGame = destruction.game.copy(
                                        pendingChoice = null,
                                        playerEffectResolved = ownerIsPlayer || destruction.game.playerEffectResolved,
                                        opponentEffectResolved = !ownerIsPlayer || destruction.game.opponentEffectResolved,
                                        infoMessage = null
                                    )
                                    ResourceManager.spendGold(
                                        game = resolvedGame,
                                        owner = actingOwner,
                                        amount = destructionCost,
                                        origin = cardOrigin(CardId.ONIFLEAUDEGIVRE)
                                    ) ?: game.copy(infoMessage = "Or insuffisant")
                                }
                            }
                        }

                    }
                }
            }

            // -------------------------------------------------
            // Lame Errante
            // -------------------------------------------------
            "LAME_ERRANTE_DODGE" -> {
                if (choice !in pendingChoice.options) {
                    game.copy(infoMessage = "Choix invalide")
                } else {
                    val useDodge = choice == "DODGE"

                    val paidGame = if (useDodge) {
                        val payment = DamageManager.payHp(
                            game = game,
                            owner = actingOwner,
                            amount = 1,
                            origin = DamageOrigin(owner = actingOwner, cardId = CardId.LAMEERRANTE)
                        ) ?: return game.copy(infoMessage = "PV insuffisants")
                        payment.game
                    } else {
                        game
                    }

                    if (paidGame.isFinished) return paidGame

                    paidGame.copy(
                        combatCancelledByDodge =
                            paidGame.combatCancelledByDodge || useDodge,

                        pendingChoice = null,
                        playerEffectResolved =
                            if (ownerIsPlayer) true else paidGame.playerEffectResolved,
                        opponentEffectResolved =
                            if (!ownerIsPlayer) true else paidGame.opponentEffectResolved,
                        infoMessage = null
                    )
                }
            }

            // -------------------------------------------------
            // MALIN — Deuxième choix
            // -------------------------------------------------
            "MALIN_SECOND_CHOICE" -> {
                when (choice) {

                    "SCRY_1" -> {

                        // Le deuxième choix de Malin est consommé.
                        val updatedGame = if (ownerIsPlayer) {
                            game.copy(
                                pendingChoice = null,
                                playerPostCombatEffectProgress =
                                    game.playerPostCombatEffectProgress?.copy(
                                        nextEffectIndex = 2,
                                        completed = true
                                    ),
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                pendingChoice = null,
                                opponentPostCombatEffectProgress =
                                    game.opponentPostCombatEffectProgress?.copy(
                                        nextEffectIndex = 2,
                                        completed = true
                                    ),
                                infoMessage = null
                            )
                        }

                        // Réutilisation du système de scrutage existant.
                        startScry(
                            game = updatedGame,
                            sourceId = CardId.MALIN.name,
                            resolver = pendingChoice.owner,
                            target = pendingChoice.owner,
                            amount = 1,
                            completionContext = ScryCompletionContext.POST_COMBAT
                        )
                    }

                    "NEXT_POWER_1" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                playerNextCardPowerBonus = game.playerNextCardPowerBonus + 1,
                                pendingChoice = null,
                                playerPostCombatEffectProgress =
                                    game.playerPostCombatEffectProgress?.copy(
                                        nextEffectIndex = 2,
                                        completed = true
                                    ),
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                opponentNextCardPowerBonus = game.opponentNextCardPowerBonus + 1,
                                pendingChoice = null,
                                opponentPostCombatEffectProgress =
                                    game.opponentPostCombatEffectProgress?.copy(
                                        nextEffectIndex = 2,
                                        completed = true
                                    ),
                                infoMessage = null
                            )
                        }
                    }

                    else -> game.copy(infoMessage = "Choix invalide")
                }
            }

            // -------------------------------------------------
            // TRAPPEUR — CHOIX DE L'ACTION
            // -------------------------------------------------
            "TRAPPEUR_ACTION_CHOICE" -> {
                if (choice !in pendingChoice.options) {
                    game.copy(infoMessage = "Choix invalide")
                } else {
                    when (choice) {

                        "PASS" -> {
                            game.copy(
                                pendingChoice = null,
                                infoMessage = null
                            )
                        }

                        "DEBUSQUER" -> {
                            val enemyAmbush = if (ownerIsPlayer) {
                                game.opponentAmbush
                            } else {
                                game.playerAmbush
                            }

                            game.copy(
                                pendingChoice = PendingChoice(
                                    type = "TRAPPEUR_DEBUSQUER_CHOICE",
                                    cardId = CardId.TRAPPEUR.name,
                                    options = enemyAmbush.indices.map { "DISCARD:$it" } +
                                            "PASS",
                                    message = "Trappeur : choisissez une carte adverse à débusquer",
                                    owner = pendingChoice.owner
                                ),
                                infoMessage = null
                            )
                        }

                        "COUNTER" -> {
                            val options = mutableListOf<String>()

                            // Avant la révélation, aucune carte du tour
                            // en cours ne peut encore être contrée.
                            if (game.phase != TurnPhase.AMBUSH_BEFORE_REVEAL) {
                                if (game.lastPlayerCard != null) {
                                    options.add("COUNTER_PLAYER")
                                }

                                if (game.lastOpponentCard != null) {
                                    options.add("COUNTER_OPPONENT")
                                }
                            }

                            options.add("PASS")

                            game.copy(
                                pendingChoice = PendingChoice(
                                    type = "TRAPPEUR_COUNTER_CHOICE",
                                    cardId = CardId.TRAPPEUR.name,
                                    options = options,
                                    message = "Trappeur : choisissez la carte dont les effets seront contrés",
                                    owner = pendingChoice.owner
                                ),
                                infoMessage = null
                            )
                        }

                        else -> game.copy(infoMessage = "Choix invalide")
                    }
                }
            }

            // -------------------------------------------------
            // TRAPPEUR — CONTRER UNE CARTE
            // -------------------------------------------------
            "TRAPPEUR_COUNTER_CHOICE" -> {
                if (choice !in pendingChoice.options) {
                    game.copy(infoMessage = "Choix invalide")
                } else if (choice == "PASS") {
                    game.copy(
                        pendingChoice = null,
                        infoMessage = null
                    )
                } else {
                    val ownerAmbush = if (ownerIsPlayer) {
                        game.playerAmbush
                    } else {
                        game.opponentAmbush
                    }

                    val trapperIndex = ownerAmbush.indexOfFirst {
                        it.card.id == CardId.TRAPPEUR &&
                                it.entryType == TacticalEntryType.PREPARATION
                    }

                    if (trapperIndex < 0) {
                        game.copy(infoMessage = "Trappeur introuvable")
                    } else {
                        val trapper = ownerAmbush[trapperIndex].card

                        val discardedGame = if (ownerIsPlayer) {
                            game.copy(
                                playerAmbush = game.playerAmbush.filterIndexed { index, _ ->
                                    index != trapperIndex
                                },
                                playerDiscard = game.playerDiscard + trapper,
                                playerAbilitiesBlocked =
                                    game.playerAbilitiesBlocked || choice == "COUNTER_PLAYER",
                                opponentAbilitiesBlocked =
                                    game.opponentAbilitiesBlocked || choice == "COUNTER_OPPONENT",
                                pendingChoice = null,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                opponentAmbush = game.opponentAmbush.filterIndexed { index, _ ->
                                    index != trapperIndex
                                },
                                opponentDiscard = game.opponentDiscard + trapper,
                                playerAbilitiesBlocked =
                                    game.playerAbilitiesBlocked || choice == "COUNTER_PLAYER",
                                opponentAbilitiesBlocked =
                                    game.opponentAbilitiesBlocked || choice == "COUNTER_OPPONENT",
                                pendingChoice = null,
                                infoMessage = null
                            )
                        }
                        CardMovementEventManager.recordTacticalReturn(
                            before = game,
                            after = discardedGame,
                            owner = pendingChoice.owner,
                            indices = listOf(trapperIndex)
                        )
                    }
                }
            }

            // -------------------------------------------------
            // TRAPPEUR — DÉBUSQUER UNE CARTE ADVERSE
            // -------------------------------------------------
            "TRAPPEUR_DEBUSQUER_CHOICE" -> {
                if (choice !in pendingChoice.options) {
                    game.copy(infoMessage = "Choix invalide")
                } else if (choice == "PASS") {
                    game.copy(
                        pendingChoice = null,
                        infoMessage = null
                    )
                } else {
                    val targetAmbush = if (ownerIsPlayer) {
                        game.opponentAmbush
                    } else {
                        game.playerAmbush
                    }

                    val trapperAmbush = if (ownerIsPlayer) {
                        game.playerAmbush
                    } else {
                        game.opponentAmbush
                    }

                    val targetIndex = choice.removePrefix("DISCARD:").toIntOrNull()

                    val trapperIndex = trapperAmbush.indexOfFirst {
                        it.card.id == CardId.TRAPPEUR &&
                                it.entryType == TacticalEntryType.PREPARATION
                    }

                    when {
                        targetIndex == null || targetIndex !in targetAmbush.indices ->
                            game.copy(infoMessage = "Cible invalide")

                        trapperIndex < 0 ->
                            game.copy(infoMessage = "Trappeur introuvable")

                        else -> {
                            val targetCard = targetAmbush[targetIndex].card
                            val trapperCard = trapperAmbush[trapperIndex].card

                            val discardedGame = if (ownerIsPlayer) {
                                game.copy(
                                    opponentAmbush = game.opponentAmbush.filterIndexed { index, _ ->
                                        index != targetIndex
                                    },
                                    opponentDiscard = game.opponentDiscard + targetCard,

                                    playerAmbush = game.playerAmbush.filterIndexed { index, _ ->
                                        index != trapperIndex
                                    },
                                    playerDiscard = game.playerDiscard + trapperCard,

                                    pendingChoice = null,
                                    infoMessage = null
                                )
                            } else {
                                game.copy(
                                    playerAmbush = game.playerAmbush.filterIndexed { index, _ ->
                                        index != targetIndex
                                    },
                                    playerDiscard = game.playerDiscard + targetCard,

                                    opponentAmbush = game.opponentAmbush.filterIndexed { index, _ ->
                                        index != trapperIndex
                                    },
                                    opponentDiscard = game.opponentDiscard + trapperCard,

                                    pendingChoice = null,
                                    infoMessage = null
                                )
                            }
                            CardMovementEventManager.recordTacticalReturns(
                                before = game,
                                after = discardedGame,
                                playerIndices = listOf(if (ownerIsPlayer) trapperIndex else targetIndex),
                                opponentIndices = listOf(if (ownerIsPlayer) targetIndex else trapperIndex)
                            )
                        }
                    }
                }
            }

            // -------------------------------------------------
            // Débusquer
            // -------------------------------------------------

            "DEBUSQUER_CHOICE" -> {

                val targetIsPlayer = pendingChoice.owner == ChoiceOwner.OPPONENT

                val targetAmbush = if (targetIsPlayer) {
                    game.playerAmbush
                } else {
                    game.opponentAmbush
                }

                // Vérifie que le choix est réellement proposé.
                if (choice !in pendingChoice.options) {
                    game.copy(infoMessage = "Choix invalide")
                } else {

                    val resolvedGame = when {

                        choice == "PASS" -> {
                            game.copy(
                                pendingChoice = null,
                                infoMessage = null
                            )
                        }

                        choice.startsWith("DISCARD:") -> {
                            val index = choice.removePrefix("DISCARD:").toIntOrNull()

                            if (index == null || index !in targetAmbush.indices) {
                                game.copy(infoMessage = "Choix invalide")
                            } else {
                                val selectedCard = targetAmbush[index].card

                                val discardedGame = if (targetIsPlayer) {
                                    game.copy(
                                        playerAmbush = game.playerAmbush.filterIndexed { i, _ ->
                                            i != index
                                        },
                                        playerDiscard = game.playerDiscard + selectedCard,
                                        pendingChoice = null,
                                        infoMessage = null
                                    )
                                } else {
                                    game.copy(
                                        opponentAmbush = game.opponentAmbush.filterIndexed { i, _ ->
                                            i != index
                                        },
                                        opponentDiscard = game.opponentDiscard + selectedCard,
                                        pendingChoice = null,
                                        infoMessage = null
                                    )
                                }
                                CardMovementEventManager.recordTacticalReturn(
                                    before = game,
                                    after = discardedGame,
                                    owner = if (targetIsPlayer) ChoiceOwner.PLAYER else ChoiceOwner.OPPONENT,
                                    indices = listOf(index)
                                )
                            }
                        }

                        else -> game.copy(infoMessage = "Choix invalide")
                    }

                    // On avance uniquement si Débusquer est réellement terminé.
                    if (resolvedGame.pendingChoice == null) {
                        PostCombatEffectResolver.advanceEffectProgress(
                            game = resolvedGame,
                            owner = pendingChoice.owner
                        )
                    } else {
                        resolvedGame
                    }
                }
            }

            // -------------------------------------------------
            // ARAIGNÉE GÉANTE
            // -------------------------------------------------
            "ARAIGNEE_GEANTE_CHOICE" -> {
                when {

                    choice == "PASS" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                pendingChoice = null,
                                playerPostCombatSacrificeHandled = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                pendingChoice = null,
                                opponentPostCombatSacrificeHandled = true,
                                infoMessage = null
                            )
                        }
                    }


                    choice.startsWith("DISCARD:") && choice in pendingChoice.options -> {
                        val index = choice.removePrefix("DISCARD:").toIntOrNull()

                        if (index == null) {
                            game.copy(infoMessage = "Choix invalide")
                        } else {
                            val ownerSide = if (ownerIsPlayer) {
                                CardDestroyManager.Side.PLAYER
                            } else {
                                CardDestroyManager.Side.OPPONENT
                            }

                            val destruction = CardDestroyManager.destroyForReplacement(
                                game = game,
                                owner = ownerSide,
                                zone = CardDestroyManager.Zone.DISCARD,
                                index = index,
                                bypassFiveCardRule = true
                            )

                            if (!destruction.destroyed) {
                                destruction.game.copy(
                                    infoMessage = when (destruction.failure) {
                                        CardDestroyManager.Failure.NO_TARGET ->
                                            "Choix invalide"
                                        else ->
                                            "Remplacement impossible"
                                    }
                                )
                            } else {
                                val egg = CardCatalog.getCard(CardId.OEUFDARAIGNEE)
                                val updatedGame = destruction.game

                                if (ownerIsPlayer) {
                                    updatedGame.copy(
                                        playerDiscard = updatedGame.playerDiscard + egg,
                                        pendingChoice = null,
                                        playerPostCombatSacrificeHandled = true,
                                        infoMessage = null
                                    )
                                } else {
                                    updatedGame.copy(
                                        opponentDiscard = updatedGame.opponentDiscard + egg,
                                        pendingChoice = null,
                                        opponentPostCombatSacrificeHandled = true,
                                        infoMessage = null
                                    )
                                }
                            }
                        }
                    }


                    else -> {
                        game.copy(infoMessage = "Choix invalide")
                    }
                }
            }

            // -------------------------------------------------
            // OEUF D'ARAIGNÉE
            // -------------------------------------------------
            "OEUF_ARAIGNEE_CHOICE" -> {

                if (
                    !choice.startsWith("SPIDER:") ||
                    choice !in pendingChoice.options
                ) {
                    return game.copy(infoMessage = "Choix invalide")
                }

                val spiderName = choice.removePrefix("SPIDER:")
                val spiderId = try {
                    CardId.valueOf(spiderName)
                } catch (e: Exception) {
                    return game.copy(infoMessage = "Araignée invalide")
                }

                val spiderCard = CardCatalog.getCard(spiderId)


                val destruction = CardDestroyManager.destroyForReplacement(
                    game = game,
                    owner = if (ownerIsPlayer) {
                        CardDestroyManager.Side.PLAYER
                    } else {
                        CardDestroyManager.Side.OPPONENT
                    },
                    zone = CardDestroyManager.Zone.REVEALED,
                    index = 0,
                    bypassFiveCardRule = true
                )

                if (!destruction.destroyed) {
                    return destruction.game.copy(
                        pendingChoice = null,
                        playerPostCombatSacrificeHandled =
                            if (ownerIsPlayer) true
                            else game.playerPostCombatSacrificeHandled,
                        opponentPostCombatSacrificeHandled =
                            if (!ownerIsPlayer) true
                            else game.opponentPostCombatSacrificeHandled,
                        infoMessage = "Remplacement impossible"
                    )
                }

                val updatedGame = destruction.game

                return if (ownerIsPlayer) {
                    updatedGame.copy(
                        playerDiscard = updatedGame.playerDiscard + spiderCard,
                        pendingChoice = null,
                        playerPostCombatSacrificeHandled = true,
                        infoMessage = null
                    )
                } else {
                    updatedGame.copy(
                        opponentDiscard = updatedGame.opponentDiscard + spiderCard,
                        pendingChoice = null,
                        opponentPostCombatSacrificeHandled = true,
                        infoMessage = null
                    )
                }

            }

            // -------------------------------------------------
            // NOURRICE ARAIGNÉE
            // -------------------------------------------------
            "NOURRICE_ARAIGNEE_CHOICE" -> {
                when (choice) {

                    "HEAL_SELF" -> {
                        val healedGame = TokenManager.heal(
                            game = game,
                            target = pendingChoice.owner,
                            amount = 1,
                            origin = cardOrigin(CardId.NOURRICEARAIGNEE)
                        )
                        if (healedGame.isFinished) return healedGame

                        if (ownerIsPlayer) {
                            healedGame.copy(
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            healedGame.copy(
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    "CREATE_SPIDER_EGG" -> {
                        val egg = CardCatalog.getCard(CardId.OEUFDARAIGNEE)
                        val createdGame = if (ownerIsPlayer) {
                            game.copy(
                                playerDiscard = game.playerDiscard + egg,
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                opponentDiscard = game.opponentDiscard + egg,
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                        ResourceManager.spendGold(createdGame, actingOwner, 2, cardOrigin(CardId.NOURRICEARAIGNEE))
                            ?: game.copy(infoMessage = "Or insuffisant")
                    }

                    else -> {
                        game.copy(
                            infoMessage = "Choix invalide"
                        )
                    }
                }
            }

            // -------------------------------------------------
            // ARAIGNÉE SOLDAT
            // -------------------------------------------------
            "ARAIGNEE_SOLDAT_CHOICE" -> {
                when (choice) {

                    "COMBATIF" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                playerNextCardPowerBonus = game.playerNextCardPowerBonus + 1,
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                opponentNextCardPowerBonus = game.opponentNextCardPowerBonus + 1,
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    "BURN_OPPONENT" -> {
                        val target = if (ownerIsPlayer) {
                            ChoiceOwner.OPPONENT
                        } else {
                            ChoiceOwner.PLAYER
                        }

                        val burnedGame = addBurnToken(
                            game = game,
                            target = target,
                            origin = cardOrigin(CardId.ARAIGNEESOLDAT)
                        )

                        if (ownerIsPlayer) {
                            burnedGame.copy(
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            burnedGame.copy(
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    else -> {
                        game.copy(
                            infoMessage = "Choix invalide"
                        )
                    }
                }
            }


            // -------------------------------------------------
            // AGILE
            // -------------------------------------------------
            "AGILE_DECK_DISCARD" -> {
                when (choice) {

                    "PASS" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    "DISCARD_DECK" -> {
                        val discardedGame = if (ownerIsPlayer) {
                            game.copy(
                                playerDiscard = game.playerDiscard + game.playerDeck,
                                playerDeck = emptyList(),
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                opponentDiscard = game.opponentDiscard + game.opponentDeck,
                                opponentDeck = emptyList(),
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                        CardMovementEventManager.recordDiscardArrival(
                            before = game,
                            after = discardedGame,
                            owner = pendingChoice.owner,
                            source = DiscardArrivalSource.DECK,
                            cards = if (ownerIsPlayer) game.playerDeck else game.opponentDeck
                        )
                    }

                    else -> {
                        game.copy(
                            infoMessage = "Choix invalide"
                        )
                    }
                }
            }

            // -------------------------------------------------
            // CHAMANE
            // -------------------------------------------------
            "CHAMANE_SUBTERFUGE" -> {

                val ownerIsPlayer = pendingChoice.owner == ChoiceOwner.PLAYER

                when (choice) {

                    "DISCARD_OPPONENT_TOP" -> {
                        val updatedGame = CardEffectManager.discardTopCardWithReshuffleIfNeeded(
                            game = game,
                            targetIsPlayer = !ownerIsPlayer
                        )
                        if (updatedGame.isFinished) return updatedGame

                        if (ownerIsPlayer) {
                            updatedGame.copy(
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            updatedGame.copy(
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }



                    "DESTROY_OWN_TOP" -> {
                        val ownerSide = if (ownerIsPlayer) {
                            CardDestroyManager.Side.PLAYER
                        } else {
                            CardDestroyManager.Side.OPPONENT
                        }

                        val destruction = CardDestroyManager.destroyTopOfDeck(
                            game = game,
                            owner = ownerSide,
                            cause = CardDestroyManager.Cause.OWN_EFFECT
                        )

                        if (!destruction.destroyed) {
                            destruction.game.copy(
                                infoMessage = when (destruction.failure) {
                                    CardDestroyManager.Failure.FIVE_CARD_MINIMUM ->
                                        "Règle des 5 cartes"

                                    CardDestroyManager.Failure.CARD_IMMUNE ->
                                        "Cette carte est indestructible"

                                    CardDestroyManager.Failure.NO_TARGET ->
                                        "Aucune carte à détruire"

                                    else -> "Destruction impossible"
                                }
                            )
                        } else {
                            val updatedGame = destruction.game

                            if (ownerIsPlayer) {
                                updatedGame.copy(
                                    pendingChoice = null,
                                    playerEffectResolved = true,
                                    infoMessage = null
                                )
                            } else {
                                updatedGame.copy(
                                    pendingChoice = null,
                                    opponentEffectResolved = true,
                                    infoMessage = null
                                )
                            }
                        }
                    }



                    else -> {
                        game.copy(
                            infoMessage = "Choix invalide"
                        )
                    }
                }
            }

            // -------------------------------------------------
            // SENTINELLE — destruction à l'achat
            // -------------------------------------------------

            "SENTINELLE_BUY_DESTROY" -> {
                if (choice !in pendingChoice.options) {
                    game.copy(infoMessage = "Choix invalide")
                } else {

                    when {
                        choice == "PASS" -> {
                            game.copy(
                                pendingChoice = null,
                                infoMessage = null
                            )
                        }

                        choice.startsWith("DISCARD:") -> {
                            val index = choice.removePrefix("DISCARD:").toIntOrNull()

                            val ownerSide = if (ownerIsPlayer) {
                                CardDestroyManager.Side.PLAYER
                            } else {
                                CardDestroyManager.Side.OPPONENT
                            }

                            val destruction = if (index != null) {
                                CardDestroyManager.destroyForReplacement(
                                    game = game,
                                    owner = ownerSide,
                                    zone = CardDestroyManager.Zone.DISCARD,
                                    index = index,
                                    bypassFiveCardRule = true
                                )
                            } else null

                            if (destruction?.destroyed == true) {
                                destruction.game.copy(
                                    pendingChoice = null,
                                    infoMessage = null
                                )
                            } else {
                                game.copy(
                                    infoMessage = "Destruction impossible"
                                )
                            }
                        }

                        else -> game.copy(infoMessage = "Choix invalide")
                    }
                }
            }


            //-------------------------------------------------
            // SCRUTER
            //-------------------------------------------------
            "SCRY_SELECT_CARD" -> {
                val scryState = game.activeScryState
                    ?: return game.copy(infoMessage = "Aucun scrutage en cours")

                when {

                    choice.startsWith("SCRY_CARD:") -> {
                        val index = choice.removePrefix("SCRY_CARD:").toIntOrNull()
                            ?: return game.copy(infoMessage = "Choix invalide")

                        if (index !in scryState.revealedCards.indices) {
                            return game.copy(infoMessage = "Choix invalide")
                        }

                        val updatedScryState = scryState.copy(
                            selectedCardIndex = index
                        )

                        val updatedGame = game.copy(
                            activeScryState = updatedScryState,
                            infoMessage = null
                        )

                        updatedGame.copy(
                            pendingChoice = buildScryActionPendingChoice(updatedGame)
                        )
                    }

                    else -> {
                        game.copy(infoMessage = "Choix invalide")
                    }
                }
            }
            "SCRY_CHOOSE_ACTION" -> {
                val scryState = game.activeScryState
                    ?: return game.copy(infoMessage = "Aucun scrutage en cours")

                val selectedIndex = scryState.selectedCardIndex
                    ?: return game.copy(infoMessage = "Aucune carte scrutée sélectionnée")

                if (selectedIndex !in scryState.revealedCards.indices) {
                    return game.copy(infoMessage = "Choix invalide")
                }

                val selectedCard = scryState.revealedCards[selectedIndex]

                val remainingRevealedCards = scryState.revealedCards.filterIndexed { index, _ ->
                    index != selectedIndex
                }

                when (choice) {
                    "SCRY_RETURN" -> {
                        val updatedScryState = scryState.copy(
                            revealedCards = remainingRevealedCards,
                            cardsToReturnOnTop = scryState.cardsToReturnOnTop + selectedCard,
                            selectedCardIndex = null
                        )

                        val updatedGame = game.copy(
                            activeScryState = updatedScryState,
                            infoMessage = null
                        )

                        updatedGame.copy(
                            pendingChoice = if (updatedScryState.revealedCards.isEmpty()) {
                                null
                            } else {
                                buildScrySelectCardPendingChoice(updatedGame)
                            }
                        ).let { intermediate ->
                            if (intermediate.pendingChoice == null) {
                                finalizeScry(intermediate)
                            } else {
                                intermediate
                            }
                        }
                    }

                    "SCRY_DISCARD" -> {
                        if (!scryState.canDiscardViewedCards) {
                            return game.copy(infoMessage = "Cette carte ne peut pas être défaussée")
                        }

                        val updatedScryState = scryState.copy(
                            revealedCards = remainingRevealedCards,
                            cardsToDiscard = scryState.cardsToDiscard + selectedCard,
                            selectedCardIndex = null
                        )

                        val updatedGame = game.copy(
                            activeScryState = updatedScryState,
                            infoMessage = null
                        )

                        updatedGame.copy(
                            pendingChoice = if (updatedScryState.revealedCards.isEmpty()) {
                                null
                            } else {
                                buildScrySelectCardPendingChoice(updatedGame)
                            }
                        ).let { intermediate ->
                            if (intermediate.pendingChoice == null) {
                                finalizeScry(intermediate)
                            } else {
                                intermediate
                            }
                        }
                    }

                    else -> {
                        game.copy(infoMessage = "Choix invalide")
                    }
                }
            }

            "LYCANTHROPE_CHOICE" -> {

                if (choice !in pendingChoice.options) {
                    return game.copy(infoMessage = "Choix invalide")
                }

                val replacementCardId = if (choice == "TRANSFORM") {
                    CardId.LOUPGAROU
                } else {
                    null
                }

                if (ownerIsPlayer) {
                    game.copy(
                        playerDiscardReplacementCardId = replacementCardId,
                        playerPostCombatSacrificeHandled = true,
                        pendingChoice = null,
                        infoMessage = null
                    )
                } else {
                    game.copy(
                        opponentDiscardReplacementCardId = replacementCardId,
                        opponentPostCombatSacrificeHandled = true,
                        pendingChoice = null,
                        infoMessage = null
                    )
                }
            }

            "VAMPIRE_DAMAGE_CHOICE" -> {
                val amount = choice.removePrefix("HP:").toIntOrNull()

                if (
                    choice !in pendingChoice.options ||
                    amount == null ||
                    amount !in 0..2
                ) {
                    return game.copy(infoMessage = "Choix invalide")
                }

                val origin = DamageOrigin(owner = actingOwner, cardId = CardId.SEIGNEURVAMPIRE)

                val payment = DamageManager.payHp(
                    game = game,
                    owner = actingOwner,
                    amount = amount,
                    origin = origin
                ) ?: return game.copy(infoMessage = "Choix invalide")

                if (payment.game.isFinished) return payment.game

                // L'attaque utilise le montant choisi, même si le Vampire
                // a bénéficié d'une protection pendant son paiement.
                val attack = DamageManager.applyDamage(
                    game = payment.game,
                    request = DamageRequest(
                        target = enemyOwner,
                        type = DamageType.CARD_EFFECT,
                        amount = amount,
                        origin = origin
                    )
                )

                if (attack.game.isFinished) return attack.game

                attack.game.copy(
                    pendingChoice = null,
                    playerEffectResolved = ownerIsPlayer || attack.game.playerEffectResolved,
                    opponentEffectResolved = !ownerIsPlayer || attack.game.opponentEffectResolved,
                    infoMessage = null
                )
            }

            "VAMPIRE_DESTROY_CHOICE" -> {
                val index = choice.removePrefix("DISCARD:").toIntOrNull()

                if (choice !in pendingChoice.options || index == null) {
                    return game.copy(infoMessage = "Choix invalide")
                }

                val enemySide = if (ownerIsPlayer) {
                    CardDestroyManager.Side.OPPONENT
                } else {
                    CardDestroyManager.Side.PLAYER
                }

                val destruction = CardDestroyManager.destroyAt(
                    game = game,
                    owner = enemySide,
                    zone = CardDestroyManager.Zone.DISCARD,
                    index = index,
                    cause = CardDestroyManager.Cause.OPPONENT_EFFECT
                )

                destruction.game.copy(
                    pendingChoice = null,
                    infoMessage = if (destruction.destroyed) {
                        null
                    } else {
                        "Destruction impossible"
                    }
                )
            }

            // -------------------------------------------------
            // SACRIFICE POST-COMBAT
            // -------------------------------------------------
            "POST_COMBAT_SACRIFICE" -> {
                when (choice) {

                    "SACRIFICE_NO" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                pendingChoice = null,
                                playerPostCombatSacrificeHandled = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                pendingChoice = null,
                                opponentPostCombatSacrificeHandled = true,
                                infoMessage = null
                            )
                        }
                    }


                    "SACRIFICE_YES" -> {
                        val ownerSide = if (ownerIsPlayer) {
                            CardDestroyManager.Side.PLAYER
                        } else {
                            CardDestroyManager.Side.OPPONENT
                        }

                        val destruction = CardDestroyManager.destroyRevealed(
                            game = game,
                            owner = ownerSide,
                            cause = CardDestroyManager.Cause.SACRIFICE
                        )

                        if (!destruction.destroyed) {
                            destruction.game.copy(
                                pendingChoice = null,
                                playerPostCombatSacrificeHandled =
                                    if (ownerIsPlayer) true
                                    else game.playerPostCombatSacrificeHandled,
                                opponentPostCombatSacrificeHandled =
                                    if (!ownerIsPlayer) true
                                    else game.opponentPostCombatSacrificeHandled,
                                infoMessage = when (destruction.failure) {
                                    CardDestroyManager.Failure.FIVE_CARD_MINIMUM ->
                                        "Règle des 5 cartes"
                                    else -> "Sacrifice impossible"
                                }
                            )
                        } else {
                            val destroyedGame = destruction.game

                            val rewardedGame = when (pendingChoice.cardId) {
                                CardId.AGILE.name -> {
                                    ResourceManager.gainGold(destroyedGame, actingOwner, 2, cardOrigin(CardId.AGILE))
                                }

                                CardId.SEIGNEURVAMPIRE.name -> {
                                    TokenManager.heal(
                                        game = destroyedGame,
                                        target = pendingChoice.owner,
                                        amount = 3,
                                        origin = cardOrigin(CardId.SEIGNEURVAMPIRE)
                                    )
                                }

                                CardId.DEVINDELUMIERE.name -> {
                                    TokenManager.heal(
                                        game = destroyedGame,
                                        target = pendingChoice.owner,
                                        amount = 1,
                                        origin = cardOrigin(CardId.DEVINDELUMIERE)
                                    )
                                }

                                CardId.DEVINDESTENEBRES.name -> {
                                    DamageManager.applyDamage(
                                        game = destroyedGame,
                                        request = DamageRequest(
                                            target = enemyOwner,
                                            type = DamageType.CARD_EFFECT,
                                            amount = 1,
                                            origin = DamageOrigin(owner = actingOwner, cardId = CardId.DEVINDESTENEBRES)
                                        )
                                    ).game
                                }

                                CardId.OEIL.name -> {
                                    TokenManager.heal(
                                        game = destroyedGame,
                                        target = pendingChoice.owner,
                                        amount = 2,
                                        origin = cardOrigin(CardId.OEIL)
                                    )
                                }

                                CardId.GARDEVAUDOU.name -> {
                                    ResourceManager.gainGold(destroyedGame, actingOwner, 3, cardOrigin(CardId.GARDEVAUDOU))
                                }

                                CardId.CONTAGIEUX.name -> {
                                    addPoisonToken(
                                        game = destroyedGame,
                                        target = if (ownerIsPlayer) {
                                            ChoiceOwner.OPPONENT
                                        } else {
                                            ChoiceOwner.PLAYER
                                        },
                                        source = pendingChoice.owner,
                                        amount = 2,
                                        origin = cardOrigin(CardId.CONTAGIEUX)
                                    )
                                }

                                else -> destroyedGame
                            }

                            if (rewardedGame.isFinished) return rewardedGame

                            val completedGame = rewardedGame.copy(
                                pendingChoice = null,
                                playerPostCombatSacrificeHandled =
                                    if (ownerIsPlayer) true
                                    else rewardedGame.playerPostCombatSacrificeHandled,
                                opponentPostCombatSacrificeHandled =
                                    if (!ownerIsPlayer) true
                                    else rewardedGame.opponentPostCombatSacrificeHandled,
                                infoMessage = null
                            )

                            if (pendingChoice.cardId == CardId.SEIGNEURVAMPIRE.name) {
                                val enemySide = if (ownerIsPlayer) {
                                    CardDestroyManager.Side.OPPONENT
                                } else {
                                    CardDestroyManager.Side.PLAYER
                                }

                                val options = CardDestroyManager.eligibleIndices(
                                    game = completedGame,
                                    owner = enemySide,
                                    zone = CardDestroyManager.Zone.DISCARD,
                                    cause = CardDestroyManager.Cause.OPPONENT_EFFECT
                                ).map { "DISCARD:$it" }

                                if (options.isNotEmpty()) {
                                    completedGame.copy(
                                        pendingChoice = PendingChoice(
                                            type = "VAMPIRE_DESTROY_CHOICE",
                                            cardId = CardId.SEIGNEURVAMPIRE.name,
                                            options = options,
                                            message = "Choisissez une carte adverse à détruire",
                                            owner = pendingChoice.owner
                                        )
                                    )
                                } else {
                                    completedGame
                                }
                            } else {
                                completedGame
                            }
                        }
                    }


                    else -> {
                        game.copy(
                            infoMessage = "Choix invalide"
                        )
                    }
                }
            }

            // -------------------------------------------------
            // MAITRE DES CARNAGES
            // -------------------------------------------------
            "MASTER_OF_CARNAGES_CHOICE" -> {
                if (choice !in pendingChoice.options) {
                    game.copy(
                        infoMessage = "Choix invalide"
                    )
                } else {
                    // On reçoit un choix sous forme "CARD:WARRIOR"
                    // On enlève le préfixe pour ne garder que le vrai nom technique de la carte
                    val selectedCardName = choice.removePrefix("CARD:")

                    val predictionEffect = NextRevealPredictionEffect(
                        sourceCardId = CardId.MAITREDESCARNAGES,
                        predictedCardName = selectedCardName,
                        powerBonusOnMatch = 5
                    )

                    if (ownerIsPlayer) {
                        game.copy(
                            playerNextRevealPredictionEffect = predictionEffect,
                            pendingChoice = null,
                            playerEffectResolved = true,
                            infoMessage = null
                        )
                    } else {
                        game.copy(
                            opponentNextRevealPredictionEffect = predictionEffect,
                            pendingChoice = null,
                            opponentEffectResolved = true,
                            infoMessage = null
                        )
                    }
                }
            }
            // -------------------------------------------------
            // MAUVAIS GÉNIE
            // -------------------------------------------------
            "BAD_GENIE_WEAPON" -> {
                when {
                    choice == "PASS" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    choice == "SELF" -> {
                        val ownerSide = if (ownerIsPlayer) {
                            CardDestroyManager.Side.PLAYER
                        } else {
                            CardDestroyManager.Side.OPPONENT
                        }

                        if (
                            choice !in pendingChoice.options ||
                            CardDestroyManager.eligibleIndices(
                                game = game,
                                owner = ownerSide,
                                zone = CardDestroyManager.Zone.REVEALED,
                                cause = CardDestroyManager.Cause.SACRIFICE
                            ).isEmpty()
                        ) {
                            game.copy(
                                infoMessage = "Règle des 5 cartes"
                            )
                        } else {
                            addDelayedEffect(
                                if (ownerIsPlayer) {
                                    game.copy(
                                        pendingChoice = null,
                                        playerEffectResolved = true,
                                        infoMessage = null
                                    )
                                } else {
                                    game.copy(
                                        pendingChoice = null,
                                        opponentEffectResolved = true,
                                        infoMessage = null
                                    )
                                },
                                DelayedEffect(
                                    timing = DelayedEffectTiming.END_TURN,
                                    type = DelayedEffectType.DESTROY_REVEALED_CARD,
                                    target = if (ownerIsPlayer) {
                                        DelayedEffectTarget.PLAYER
                                    } else {
                                        DelayedEffectTarget.OPPONENT
                                    }
                                )
                            )
                        }
                    }


                    choice.startsWith("CARD:") -> {
                        val targetCardId = choice.removePrefix("CARD:")
                        val cardId = CardId.entries.firstOrNull {
                            it.name == targetCardId
                        }

                        val ownerSide = if (ownerIsPlayer) {
                            CardDestroyManager.Side.PLAYER
                        } else {
                            CardDestroyManager.Side.OPPONENT
                        }

                        if (cardId == null || choice !in pendingChoice.options) {
                            game.copy(infoMessage = "Choix invalide")
                        } else {
                            val destruction = CardDestroyManager.destroyById(
                                game = game,
                                owner = ownerSide,
                                zone = CardDestroyManager.Zone.DISCARD,
                                cardId = cardId,
                                cause = CardDestroyManager.Cause.OWN_EFFECT
                            )

                            if (destruction.destroyed) {
                                if (ownerIsPlayer) {
                                    destruction.game.copy(
                                        pendingChoice = null,
                                        playerEffectResolved = true,
                                        infoMessage = null
                                    )
                                } else {
                                    destruction.game.copy(
                                        pendingChoice = null,
                                        opponentEffectResolved = true,
                                        infoMessage = null
                                    )
                                }
                            } else {
                                game.copy(
                                    infoMessage = "Destruction impossible"
                                )
                            }
                        }
                    }


                    else -> {
                        game.copy(
                            infoMessage = "Choix invalide"
                        )
                    }
                }
            }

            // -------------------------------------------------
            // MANIPULATEUR
            // -------------------------------------------------
            "MANIPULATEUR_POWER" -> {
                when {
                    choice == "PASS" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    choice.startsWith("CARD:") -> {
                        val targetCardId = choice.removePrefix("CARD:")

                        val ownerSide = if (ownerIsPlayer) {
                            CardDestroyManager.Side.PLAYER
                        } else {
                            CardDestroyManager.Side.OPPONENT
                        }

                        val sourceDiscard = if (ownerIsPlayer) {
                            game.playerDiscard
                        } else {
                            game.opponentDiscard
                        }

                        val targetIndex = sourceDiscard.indexOfFirst {
                            it.id.name == targetCardId
                        }

                        if (choice !in pendingChoice.options || targetIndex < 0) {
                            game.copy(infoMessage = "Choix invalide")
                        } else {
                            val destroyedCard = sourceDiscard[targetIndex]

                            val destruction = CardDestroyManager.destroyAt(
                                game = game,
                                owner = ownerSide,
                                zone = CardDestroyManager.Zone.DISCARD,
                                index = targetIndex,
                                cause = CardDestroyManager.Cause.OWN_EFFECT
                            )

                            if (!destruction.destroyed) {
                                game.copy(infoMessage = "Destruction impossible")
                            } else {
                                if (ownerIsPlayer) {
                                    destruction.game.copy(
                                        playerNextCardPowerBonus =
                                            destruction.game.playerNextCardPowerBonus + destroyedCard.power,
                                        pendingChoice = null,
                                        playerEffectResolved = true,
                                        infoMessage = null
                                    )
                                } else {
                                    destruction.game.copy(
                                        opponentNextCardPowerBonus =
                                            destruction.game.opponentNextCardPowerBonus + destroyedCard.power,
                                        pendingChoice = null,
                                        opponentEffectResolved = true,
                                        infoMessage = null
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        game.copy(infoMessage = "Choix invalide")
                    }
                }
            }

            // -------------------------------------------------
            // ENVOUTEUSE
            // -------------------------------------------------
            "ENVOUTEUSE_HEAL" -> {
                when {
                    choice == "PASS" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }


                    choice.startsWith("CARD:") -> {
                        val targetCardId = choice.removePrefix("CARD:")

                        val ownerSide = if (ownerIsPlayer) {
                            CardDestroyManager.Side.PLAYER
                        } else {
                            CardDestroyManager.Side.OPPONENT
                        }

                        val sourceDiscard = if (ownerIsPlayer) {
                            game.playerDiscard
                        } else {
                            game.opponentDiscard
                        }

                        val targetIndex = sourceDiscard.indexOfFirst {
                            it.id.name == targetCardId
                        }

                        if (choice !in pendingChoice.options || targetIndex < 0) {
                            game.copy(infoMessage = "Choix invalide")
                        } else {
                            val destroyedCard = sourceDiscard[targetIndex]

                            val destruction = CardDestroyManager.destroyAt(
                                game = game,
                                owner = ownerSide,
                                zone = CardDestroyManager.Zone.DISCARD,
                                index = targetIndex,
                                cause = CardDestroyManager.Cause.OWN_EFFECT
                            )

                            if (!destruction.destroyed) {
                                game.copy(infoMessage = "Destruction impossible")
                            } else {
                                val healAmount = destroyedCard.power / 2

                                val healedGame = TokenManager.heal(
                                    game = destruction.game,
                                    target = pendingChoice.owner,
                                    amount = healAmount,
                                    origin = cardOrigin(CardId.ENVOUTEUSE)
                                )
                                if (healedGame.isFinished) return healedGame

                                if (ownerIsPlayer) {
                                    healedGame.copy(
                                        pendingChoice = null,
                                        playerEffectResolved = true,
                                        infoMessage = null
                                    )
                                } else {
                                    healedGame.copy(
                                        pendingChoice = null,
                                        opponentEffectResolved = true,
                                        infoMessage = null
                                    )
                                }
                            }
                        }
                    }


                    else -> {
                        game.copy(
                            infoMessage = "Choix invalide"
                        )
                    }
                }
            }

            "RECYCLE_CHOICE" -> {

                if (choice !in pendingChoice.options) {
                    return game.copy(infoMessage = "Choix invalide")
                }

                if (choice == "PASS") {
                    return game.copy(
                        pendingChoice = null,
                        playerEffectResolved = if (ownerIsPlayer) {
                            true
                        } else {
                            game.playerEffectResolved
                        },
                        opponentEffectResolved = if (!ownerIsPlayer) {
                            true
                        } else {
                            game.opponentEffectResolved
                        },
                        infoMessage = null
                    )
                }

                if (
                    game.tavernType != TavernType.INDIVIDUAL ||
                    !choice.startsWith("RECYCLE:")
                ) {
                    return game.copy(infoMessage = "Choix invalide")
                }

                val slotIndex = choice
                    .removePrefix("RECYCLE:")
                    .toIntOrNull()
                    ?: return game.copy(infoMessage = "Emplacement invalide")

                val tavern = if (ownerIsPlayer) {
                    game.playerTavern
                } else {
                    game.opponentTavern
                } ?: return game.copy(infoMessage = "Taverne introuvable")

                if (
                    IndividualTavernManager.getAvailableCard(
                        tavern = tavern,
                        slotIndex = slotIndex
                    ) == null
                ) {
                    return game.copy(infoMessage = "Carte indisponible")
                }

                val updatedTavern = IndividualTavernManager.recycleCard(
                    tavern = tavern,
                    slotIndex = slotIndex
                )

                if (ownerIsPlayer) {
                    game.copy(
                        playerTavern = updatedTavern,
                        pendingChoice = null,
                        playerEffectResolved = true,
                        infoMessage = null
                    )
                } else {
                    game.copy(
                        opponentTavern = updatedTavern,
                        pendingChoice = null,
                        opponentEffectResolved = true,
                        infoMessage = null
                    )
                }
            }

            "ENIGME_CHOICE" -> {

                if (choice !in pendingChoice.options) {
                    return game.copy(infoMessage = "Choix invalide")
                }

                val owner = pendingChoice.owner

                val enemy = if (ownerIsPlayer) {
                    ChoiceOwner.OPPONENT
                } else {
                    ChoiceOwner.PLAYER
                }

                val clearedGame = game.copy(
                    pendingChoice = null,
                    infoMessage = null
                )

                if (choice == "SCRY" || choice == "DARK_SCRY") {
                    return startScry(
                        game = clearedGame,
                        sourceId = CardId.ENIGME.name,
                        resolver = owner,
                        target = if (choice == "SCRY") owner else enemy,
                        amount = 1,
                        canDiscardViewedCards = true
                    )
                }

                val updatedGame = when {

                    choice == "COLLECT" -> {
                        ResourceManager.gainGold(clearedGame, owner, 1, cardOrigin(CardId.ENIGME))
                    }

                    choice == "BURN" -> {
                        addBurnToken(
                            game = clearedGame,
                            target = enemy,
                            origin = cardOrigin(CardId.ENIGME)
                        )
                    }

                    choice == "DISEASE" -> {
                        addDiseaseToken(
                            game = clearedGame,
                            target = enemy,
                            origin = cardOrigin(CardId.ENIGME)
                        )
                    }

                    choice.startsWith("CARD:") -> {

                        val cardName = choice.removePrefix("CARD:")

                        val discard = if (ownerIsPlayer) {
                            game.playerDiscard
                        } else {
                            game.opponentDiscard
                        }

                        val index = discard.indexOfFirst {
                            it.id.name == cardName
                        }

                        val destruction = CardDestroyManager.destroyAt(
                            game = clearedGame,
                            owner = if (ownerIsPlayer) {
                                CardDestroyManager.Side.PLAYER
                            } else {
                                CardDestroyManager.Side.OPPONENT
                            },
                            zone = CardDestroyManager.Zone.DISCARD,
                            index = index,
                            cause = CardDestroyManager.Cause.OWN_EFFECT
                        )

                        if (!destruction.destroyed) {
                            return game.copy(
                                infoMessage = "Destruction impossible"
                            )
                        }

                        destruction.game
                    }

                    else -> {
                        return game.copy(infoMessage = "Choix invalide")
                    }
                }

                if (updatedGame.isFinished) return updatedGame

                updatedGame.copy(
                    pendingChoice = null,
                    playerEffectResolved =
                        if (ownerIsPlayer) true
                        else updatedGame.playerEffectResolved,
                    opponentEffectResolved =
                        if (!ownerIsPlayer) true
                        else updatedGame.opponentEffectResolved,
                    infoMessage = null
                )
            }


            // -------------------------------------------------
            // MAGE — CHOIX PRINCIPAL
            // -------------------------------------------------
            "MAGE_CHOICE" -> {
                when (choice) {
                    "BRUTE" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                playerNextCardHasBrute = true,
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                opponentNextCardHasBrute = true,
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    "POWER" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                playerNextCardPowerBonus = game.playerNextCardPowerBonus + 2,
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                opponentNextCardPowerBonus = game.opponentNextCardPowerBonus + 2,
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    else -> {
                        game.copy(
                            infoMessage = "Choix invalide"
                        )
                    }
                }
            }


            // -------------------------------------------------
            // TACTICIEN
            // -------------------------------------------------
            "TACTICIEN_REPLACE_REVEALED" -> {
                when (choice) {
                    "PASS" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    "REPLACE" -> {
                        if (ownerIsPlayer) {
                            val oldOpponentCard = game.lastOpponentCard
                                ?: return game.copy(
                                    infoMessage = "Aucune carte adverse à remplacer"
                                )

                            var workingGame = game.copy(
                                opponentDiscard = game.opponentDiscard + oldOpponentCard,
                                lastOpponentCard = null,
                                opponentDisplayedTurnCard = null
                            )

                            workingGame = CardMovementEventManager.recordRevealedDiscards(
                                before = game,
                                after = workingGame,
                                playerDiscarded = null,
                                opponentDiscarded = oldOpponentCard
                            )
                            workingGame = DeckManager.reshuffleDiscardIntoDeckIfNeeded(
                                game = workingGame,
                                target = ChoiceOwner.OPPONENT
                            )
                            if (workingGame.isFinished) return workingGame

                            val newOpponentCard = workingGame.opponentDeck.firstOrNull()
                                ?: return workingGame.copy(
                                    infoMessage = "Impossible de révéler une nouvelle carte"
                                )

                            val revealedGame = workingGame.copy(
                                opponentDeck = workingGame.opponentDeck.drop(1),
                                lastOpponentCard = newOpponentCard,
                                opponentDisplayedTurnCard = newOpponentCard,

                                opponentCurrentCardPowerBonus = 0,
                                opponentCurrentCardDamageBonus = 0,
                                opponentCurrentCardHasBruteBonus = false,

                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                            CardMovementEventManager.recordSingleReveal(
                                before = workingGame,
                                after = revealedGame,
                                owner = ChoiceOwner.OPPONENT
                            )

                        } else {
                            val oldPlayerCard = game.lastPlayerCard
                                ?: return game.copy(
                                    infoMessage = "Aucune carte adverse à remplacer"
                                )

                            var workingGame = game.copy(
                                playerDiscard = game.playerDiscard + oldPlayerCard,
                                lastPlayerCard = null,
                                playerDisplayedTurnCard = null
                            )

                            workingGame = CardMovementEventManager.recordRevealedDiscards(
                                before = game,
                                after = workingGame,
                                playerDiscarded = oldPlayerCard,
                                opponentDiscarded = null
                            )
                            workingGame = DeckManager.reshuffleDiscardIntoDeckIfNeeded(
                                game = workingGame,
                                target = ChoiceOwner.PLAYER
                            )
                            if (workingGame.isFinished) return workingGame

                            val newPlayerCard = workingGame.playerDeck.firstOrNull()
                                ?: return workingGame.copy(
                                    infoMessage = "Impossible de révéler une nouvelle carte"
                                )

                            val revealedGame = workingGame.copy(
                                playerDeck = workingGame.playerDeck.drop(1),
                                lastPlayerCard = newPlayerCard,
                                playerDisplayedTurnCard = newPlayerCard,

                                playerCurrentCardPowerBonus = 0,
                                playerCurrentCardDamageBonus = 0,
                                playerCurrentCardHasBruteBonus = false,

                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                            CardMovementEventManager.recordSingleReveal(
                                before = workingGame,
                                after = revealedGame,
                                owner = ChoiceOwner.PLAYER
                            )
                        }
                    }

                    else -> {
                        game.copy(
                            infoMessage = "Choix invalide"
                        )
                    }
                }
            }

            // -------------------------------------------------
// ENRAGÉ — ACHATS D'OPTIONS
// -------------------------------------------------
            "ENRAGE_CHOICE" -> {
                val costs = mapOf(
                    "ENRAGE_COMBAT_2" to 2,
                    "ENRAGE_COMBAT_3" to 3,
                    "ENRAGE_DIRECT_1" to 2,
                    "ENRAGE_DIRECT_2" to 3
                )

                when {
                    choice == "ENRAGE_CLOSE" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    choice in costs -> {
                        val cost = costs.getValue(choice)

                        val purchasedOptions = if (ownerIsPlayer) {
                            game.playerEnragePurchasedOptions
                        } else {
                            game.opponentEnragePurchasedOptions
                        }

                        val gold = if (ownerIsPlayer) {
                            game.playerGold
                        } else {
                            game.opponentGold
                        }

                        when {
                            choice !in pendingChoice.options ||
                                    choice in purchasedOptions -> {
                                game.copy(infoMessage = "Option indisponible")
                            }

                            gold < cost -> {
                                game.copy(infoMessage = "Or insuffisant")
                            }

                            else -> {
                                val updatedOptions = purchasedOptions + choice
                                val purchasedDamage = when (choice) {
                                    "ENRAGE_COMBAT_2" -> 2
                                    "ENRAGE_COMBAT_3" -> 3
                                    else -> 1
                                }

                                val withPurchasedOption = if (ownerIsPlayer) {
                                    game.copy(
                                        playerEnragePurchasedOptions = updatedOptions,
                                        playerEnrageCombatDamage = maxOf(
                                            game.playerEnrageCombatDamage, purchasedDamage
                                        ),
                                        infoMessage = null
                                    )
                                } else {
                                    game.copy(
                                        opponentEnragePurchasedOptions = updatedOptions,
                                        opponentEnrageCombatDamage = maxOf(
                                            game.opponentEnrageCombatDamage, purchasedDamage
                                        ),
                                        infoMessage = null
                                    )
                                }

                                val paidGame = ResourceManager.spendGold(
                                    game = withPurchasedOption,
                                    owner = actingOwner,
                                    amount = cost,
                                    origin = cardOrigin(CardId.ENRAGE)
                                ) ?: return game.copy(infoMessage = "Or insuffisant")

                                if (paidGame.isFinished) return paidGame

                                val directDamage = when (choice) {
                                    "ENRAGE_DIRECT_1" -> 1
                                    "ENRAGE_DIRECT_2" -> 2
                                    else -> 0
                                }

                                val updatedGame = if (directDamage > 0) {
                                    DamageManager.applyDamage(
                                        game = paidGame,
                                        request = DamageRequest(
                                            target = enemyOwner,
                                            type = DamageType.CARD_EFFECT,
                                            amount = directDamage,
                                            origin = DamageOrigin(owner = actingOwner, cardId = CardId.ENRAGE)
                                        )
                                    ).game
                                } else {
                                    paidGame
                                }

                                if (updatedGame.isFinished) return updatedGame

                                updatedGame.copy(
                                    pendingChoice = buildEnragePendingChoice(
                                        game = updatedGame,
                                        owner = pendingChoice.owner
                                    )
                                )
                            }
                        }
                    }

                    else -> game.copy(infoMessage = "Choix invalide")
                }
            }

            // -------------------------------------------------
            // EXPÉRIENCE DE LABORATOIRE
            // -------------------------------------------------
            "EXPERIENCE_LABORATOIRE_CHOICE" -> {
                when (choice) {

                    "LAB_POWER" -> {
                        if (choice !in pendingChoice.options) {
                            game.copy(
                                infoMessage = "Choix invalide"
                            )
                        } else if (ownerIsPlayer) {
                            if (game.playerGold < 1) {
                                game.copy(
                                    infoMessage = "Or insuffisant"
                                )
                            } else {
                                val updatedGame = ResourceManager.spendGold(
                                    game = game.copy(
                                        playerCurrentCardPowerBonus =
                                            game.playerCurrentCardPowerBonus + 1,
                                        infoMessage = null
                                    ),
                                    owner = actingOwner,
                                    amount = 1,
                                    origin = cardOrigin(CardId.EXPERIENCEDELABORATOIRE)
                                ) ?: return game.copy(infoMessage = "Or insuffisant")

                                if (updatedGame.isFinished) return updatedGame

                                updatedGame.copy(
                                    pendingChoice = buildExperienceLaboratoirePendingChoice(
                                        game = updatedGame,
                                        owner = pendingChoice.owner
                                    )
                                )
                            }
                        } else {
                            if (game.opponentGold < 1) {
                                game.copy(
                                    infoMessage = "Or insuffisant"
                                )
                            } else {
                                val updatedGame = ResourceManager.spendGold(
                                    game = game.copy(
                                        opponentCurrentCardPowerBonus =
                                            game.opponentCurrentCardPowerBonus + 1,
                                        infoMessage = null
                                    ),
                                    owner = actingOwner,
                                    amount = 1,
                                    origin = cardOrigin(CardId.EXPERIENCEDELABORATOIRE)
                                ) ?: return game.copy(infoMessage = "Or insuffisant")

                                if (updatedGame.isFinished) return updatedGame

                                updatedGame.copy(
                                    pendingChoice = buildExperienceLaboratoirePendingChoice(
                                        game = updatedGame,
                                        owner = pendingChoice.owner
                                    )
                                )
                            }
                        }
                    }

                    "LAB_BRUTE" -> {
                        if (choice !in pendingChoice.options) {
                            game.copy(
                                infoMessage = "Choix invalide"
                            )
                        } else if (ownerIsPlayer) {
                            if (game.playerGold < 2) {
                                game.copy(
                                    infoMessage = "Or insuffisant"
                                )
                            } else if (game.playerCurrentCardHasBruteBonus) {
                                game.copy(
                                    infoMessage = "BRUTE déjà actif"
                                )
                            } else {
                                val updatedGame = ResourceManager.spendGold(
                                    game = game.copy(
                                        playerCurrentCardHasBruteBonus = true,
                                        infoMessage = null
                                    ),
                                    owner = actingOwner,
                                    amount = 2,
                                    origin = cardOrigin(CardId.EXPERIENCEDELABORATOIRE)
                                ) ?: return game.copy(infoMessage = "Or insuffisant")

                                if (updatedGame.isFinished) return updatedGame

                                updatedGame.copy(
                                    pendingChoice = buildExperienceLaboratoirePendingChoice(
                                        game = updatedGame,
                                        owner = pendingChoice.owner
                                    )
                                )
                            }
                        } else {
                            if (game.opponentGold < 2) {
                                game.copy(
                                    infoMessage = "Or insuffisant"
                                )
                            } else if (game.opponentCurrentCardHasBruteBonus) {
                                game.copy(
                                    infoMessage = "BRUTE déjà actif"
                                )
                            } else {
                                val updatedGame = ResourceManager.spendGold(
                                    game = game.copy(
                                        opponentCurrentCardHasBruteBonus = true,
                                        infoMessage = null
                                    ),
                                    owner = actingOwner,
                                    amount = 2,
                                    origin = cardOrigin(CardId.EXPERIENCEDELABORATOIRE)
                                ) ?: return game.copy(infoMessage = "Or insuffisant")

                                if (updatedGame.isFinished) return updatedGame

                                updatedGame.copy(
                                    pendingChoice = buildExperienceLaboratoirePendingChoice(
                                        game = updatedGame,
                                        owner = pendingChoice.owner
                                    )
                                )
                            }
                        }
                    }

                    "LAB_CLOSE" -> {
                        if (ownerIsPlayer) {
                            game.copy(
                                pendingChoice = null,
                                playerEffectResolved = true,
                                infoMessage = null
                            )
                        } else {
                            game.copy(
                                pendingChoice = null,
                                opponentEffectResolved = true,
                                infoMessage = null
                            )
                        }
                    }

                    else -> {
                        game.copy(
                            infoMessage = "Choix invalide"
                        )
                    }
                }
            }

            // -------------------------------------------------
            // NON GÉRÉ
            // -------------------------------------------------
            else -> {
                game.copy(
                    infoMessage = "Choix non géré"
                )
            }
        }
    }


}