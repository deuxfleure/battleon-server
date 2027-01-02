package com.battleon

object GameStateMapper {

    // =====================================================
    // CONVERSION DE L'ÉTAT DE PARTIE
    // =====================================================

    /**
     * Valeur publique de la carte révélée : même calcul que le moteur.
     * Aucun effet n'est exécuté et aucun état de jeu n'est modifié ici.
     * Après le combat, conserver la force qui a effectivement servi à
     * sa résolution, même si les bonus sont déjà consommés.
     */
    private fun displayPower(state: GameState, isPlayer: Boolean): Int? {
        val revealed = if (isPlayer) state.lastPlayerCard else state.lastOpponentCard
        val displayed = if (isPlayer) state.playerDisplayedTurnCard else state.opponentDisplayedTurnCard

        val combatResolved = when (state.phase) {
            TurnPhase.AMBUSH_BEFORE_POST_COMBAT,
            TurnPhase.POST_COMBAT,
            TurnPhase.COMBAT_CLEANUP,
            TurnPhase.AMBUSH_BEFORE_SHOP,
            TurnPhase.SHOP_RESOLUTION,
            TurnPhase.END_TURN -> true
            // Une victoire immédiate pendant les dégâts de combat peut
            // terminer la partie sans ouvrir la phase suivante.
            TurnPhase.COMBAT -> state.isFinished && state.combatResult.winner != null
            else -> false
        }

        if (combatResolved) {
            val card = revealed ?: displayed ?: return null
            if (state.combatCancelledByDodge) return null
            val power = if (isPlayer) state.playerEffectivePower else state.opponentEffectivePower
            // Les valeurs de combat à 0 après ESQUIVE ne sont pas un malus.
            // Seul l'oeuf peut réellement avoir une force effective de 0.
            if (power == 0 && card.id != CardId.OEUFDARAIGNEE) return null
            return power
        }

        return when (state.phase) {
            TurnPhase.REVEAL,
            TurnPhase.AMBUSH_BEFORE_EFFECTS,
            TurnPhase.EFFECTS,
            TurnPhase.AMBUSH_BEFORE_COMBAT,
            TurnPhase.COMBAT -> {
                val card = revealed ?: return null
                CardEffectManager.getEffectivePower(
                    game = state,
                    card = card,
                    ownerGold = if (isPlayer) state.playerGold else state.opponentGold,
                    nextCardPowerBonus = if (isPlayer) state.playerCurrentCardPowerBonus
                    else state.opponentCurrentCardPowerBonus,
                    isPlayer = isPlayer
                )
            }
            else -> null
        }
    }

    fun toResponse(
        game: GameState,
        userId: Int,
        eventCursor: GameplayEventCursor? = null
    ): GameStateResponse {

        val owner = when (userId) {
            game.playerUserId -> ChoiceOwner.PLAYER
            game.opponentUserId -> ChoiceOwner.OPPONENT
            else -> {
                System.err.println(
                    "[WARNING][SECURITY][GAME_STATE_ACCESS] " +
                            "userId=$userId gameId=${game.gameId}"
                )

                throw IllegalArgumentException(
                    "USER_NOT_PART_OF_GAME"
                )
            }
        }

        val isPlayer = owner == ChoiceOwner.PLAYER

        val state = GameManager.withAmbushAvailability(game)
        val actionMenu = TacticalActionManager.getMenuAvailability(state, owner)

        return GameStateResponse(

            // =============================================
            // 1. IDENTITÉ DE LA PARTIE
            // =============================================

            gameId = state.gameId,
            mode = state.mode,
            isCardTrial = state.isCardTrial,
            soloMissionId = state.soloMissionId,
            soloDifficulty = state.soloDifficulty,

            // =============================================
            // 2. AVANCEMENT DE LA PARTIE
            // =============================================

            turnNumber = state.turnNumber,
            phase = state.phase,

            phaseEnteredAtMillis = state.phaseEnteredAtMillis,
            phaseResolutionRequested = state.phaseResolutionRequested,

            phaseExecutionStatus = state.phaseExecutionStatus,
            tacticalWindowStatus = state.tacticalWindowStatus,
            tacticalWindowId = state.tacticalWindowId,

            playerHasTacticalAction = state.playerHasTacticalAction,
            opponentHasTacticalAction = state.opponentHasTacticalAction,

            playerTacticalExtensionUsed = state.playerTacticalExtensionUsed,
            opponentTacticalExtensionUsed = state.opponentTacticalExtensionUsed,

            phaseDeadlineAtMillis = state.phaseDeadlineAtMillis,
            serverNowAtMillis = System.currentTimeMillis(),

            // =============================================
            // 3. FIN DE PARTIE
            // =============================================

            isFinished = state.isFinished,
            result = state.result,
            resultStatus = state.resultStatus,
            endReason = state.endReason,

            rewards = mapRewards(state, owner),

            // =============================================
            // 4. ÉTAT DE PRÉPARATION DES JOUEURS
            // =============================================

            playerReady = state.playerReady,
            opponentReady = state.opponentReady,

            playerAdvanceReady = state.playerAdvanceReady,
            opponentAdvanceReady = state.opponentAdvanceReady,

            // =============================================
            // 5. IDENTITÉ DES JOUEURS
            // =============================================

            playerName = state.playerName,
            opponentName = state.opponentName,

            playerUserId = state.playerUserId,
            opponentUserId = state.opponentUserId,
            // Le joueur ne découvre les emotes adverses qu'à leur envoi.
            playerCosmetics = if (isPlayer) state.playerCosmetics else
                state.playerCosmetics?.copy(emoteIds = ProfileCosmeticCatalog.emptyEmoteWheel()),
            opponentCosmetics = if (!isPlayer) state.opponentCosmetics else
                state.opponentCosmetics?.copy(emoteIds = ProfileCosmeticCatalog.emptyEmoteWheel()),
            emoteAvailableAtMillis = if (isPlayer) state.playerEmoteAvailableAtMillis
            else state.opponentEmoteAvailableAtMillis,

            // =============================================
            // 6. RESSOURCES PRINCIPALES
            // =============================================

            playerHp = state.playerHp,
            opponentHp = state.opponentHp,

            playerGold = state.playerGold,
            opponentGold = state.opponentGold,

            // =============================================
            // 7. ZONES DE CARTES
            // =============================================

            playerDeckCount = state.playerDeck.size,
            opponentDeckCount = state.opponentDeck.size,

            playerDiscard = state.playerDiscard,
            opponentDiscard = state.opponentDiscard,

            playerAmbush = state.playerAmbush,
            opponentAmbush = state.opponentAmbush,

            playerAvailableRuneIds = state.playerAvailableRuneIds,
            opponentAvailableRuneIds = state.opponentAvailableRuneIds,

            // =============================================
            // 8. FENÊTRE TACTIQUE
            // =============================================

            ambushPriorityPlayerFirst = state.ambushPriorityPlayerFirst,
            currentAmbushActor = state.currentAmbushActor,

            ambushActionMenuOpen = state.ambushActionMenuOpen,

            availableTokenActionIds = actionMenu.tokenIds,
            availableDiscardActionCardIds = actionMenu.discardCardIds.map { it.name },

            playerHasAmbushAction = state.playerHasAmbushAction,
            opponentHasAmbushAction = state.opponentHasAmbushAction,

            playerPassedCurrentAmbushWindow =
                state.playerPassedCurrentAmbushWindow,

            opponentPassedCurrentAmbushWindow =
                state.opponentPassedCurrentAmbushWindow,

            // =============================================
            // 9. JETONS
            // =============================================

            playerTokens = state.playerTokens,
            opponentTokens = state.opponentTokens,

            // =============================================
            // 10. BONUS TEMPORAIRES
            // =============================================

            playerNextCardPowerBonus = state.playerNextCardPowerBonus,
            opponentNextCardPowerBonus = state.opponentNextCardPowerBonus,

            playerNextCardDamageBonus = state.playerNextCardDamageBonus,
            opponentNextCardDamageBonus = state.opponentNextCardDamageBonus,

            playerNextCardHasBrute = state.playerNextCardHasBrute,
            opponentNextCardHasBrute = state.opponentNextCardHasBrute,

            // =============================================
            // 11. CARTES RÉVÉLÉES
            // =============================================

            lastPlayerCard = state.lastPlayerCard,
            lastOpponentCard = state.lastOpponentCard,

            playerDisplayedTurnCard = state.playerDisplayedTurnCard,
            opponentDisplayedTurnCard = state.opponentDisplayedTurnCard,

            playerEffectivePower = state.playerEffectivePower,
            opponentEffectivePower = state.opponentEffectivePower,
            playerLivePower = displayPower(state, isPlayer = true),
            opponentLivePower = displayPower(state, isPlayer = false),

            // =============================================
            // 12. ANIMATIONS DE COMBAT
            // =============================================

            combatDamageToPlayer = state.combatDamageToPlayer,
            combatDamageToOpponent = state.combatDamageToOpponent,

            effectAnimationOrder = state.effectAnimationOrder,

            // =============================================
            // 13. TAVERNE
            // =============================================

            tavernType = state.tavernType,

            shopEntries = state.shopEntries,

            playerTavern = mapTavern(state.playerTavern),
            opponentTavern = mapTavern(state.opponentTavern),

            playerPurchasedCardCounts = state.playerPurchasedCardCounts,
            opponentPurchasedCardCounts = state.opponentPurchasedCardCounts,

            playerPendingShopPurchaseCardId =
                if (isPlayer) state.playerPendingShopPurchaseCardId
                else null,

            opponentPendingShopPurchaseCardId =
                if (!isPlayer) state.opponentPendingShopPurchaseCardId
                else null,

            playerPendingShopPurchaseSlotIndex =
                if (isPlayer) state.playerPendingShopPurchaseSlotIndex
                else null,

            opponentPendingShopPurchaseSlotIndex =
                if (!isPlayer) state.opponentPendingShopPurchaseSlotIndex
                else null,

            playerShopStatus =
                if (isPlayer) state.playerShopStatus
                else ShopPurchaseStatus.NONE,

            opponentShopStatus =
                if (!isPlayer) state.opponentShopStatus
                else ShopPurchaseStatus.NONE,

            shopPriorityPlayerFirst = state.shopPriorityPlayerFirst,
            currentShopBuyerIsPlayer = state.currentShopBuyerIsPlayer,

            shopRoundState = state.shopRoundState,

            coinFlipEvents = state.coinFlipEvents,

            shopRoundResultId = state.shopRoundResultId,

            playerLastShopRoundStatus =
                if (isPlayer ||
                    state.playerLastShopRoundStatus == ShopPurchaseStatus.PURCHASE_COMPLETED
                ) {
                    state.playerLastShopRoundStatus
                } else {
                    ShopPurchaseStatus.NONE
                },

            opponentLastShopRoundStatus =
                if (!isPlayer ||
                    state.opponentLastShopRoundStatus == ShopPurchaseStatus.PURCHASE_COMPLETED
                ) {
                    state.opponentLastShopRoundStatus
                } else {
                    ShopPurchaseStatus.NONE
                },

            playerPassedShop = state.playerPassedShop,
            opponentPassedShop = state.opponentPassedShop,

            // =============================================
            // 14. CHOIX INTERACTIFS
            // =============================================

            pendingChoice = state.pendingChoice?.takeIf {
                it.owner == owner
            },

            activeScryState = mapScryState(
                state.activeScryState,
                owner
            ),

            pendingChoiceOwner = state.pendingChoice?.owner,
            activeScryResolver = state.activeScryState?.resolver,

            playerAbilitiesBlocked = state.playerAbilitiesBlocked,
            opponentAbilitiesBlocked = state.opponentAbilitiesBlocked,

            playerPostCombatSacrificeHandled =
                state.playerPostCombatSacrificeHandled,

            opponentPostCombatSacrificeHandled =
                state.opponentPostCombatSacrificeHandled,

            // =============================================
            // 15. ENRAGÉ
            // =============================================

            playerEnragePurchasedOptions = state.playerEnragePurchasedOptions,
            opponentEnragePurchasedOptions = state.opponentEnragePurchasedOptions,

            playerEnrageCombatDamage = state.playerEnrageCombatDamage,
            opponentEnrageCombatDamage = state.opponentEnrageCombatDamage,

            // =============================================
            // 16. JOURNAL DE PARTIE
            // =============================================

            logEntries = state.logEntries,
            infoMessage = null,
            gameplayEventBatch = eventCursor?.let {
                GameplayEventTransport.toBatch(state, it)
            }
        )
    }

    // =====================================================
    // TAVERNE INDIVIDUELLE
    // =====================================================

    private fun mapTavern(
        tavern: IndividualTavern?
    ): IndividualTavernResponse? {

        if (tavern == null) return null

        return IndividualTavernResponse(
            slots = tavern.slots,
            drawPileCount = tavern.drawPile.size,
            discardPileCount = tavern.discardPile.size,
            discardPile = tavern.discardPile
        )
    }

    // =====================================================
    // SCRUTAGE
    // =====================================================

    private fun mapScryState(
        scryState: ScryState?,
        owner: ChoiceOwner
    ): ScryStateResponse? {

        if (scryState == null) return null
        if (scryState.resolver != owner) return null

        return ScryStateResponse(
            sourceCardId = scryState.sourceCardId,
            resolver = scryState.resolver,
            target = scryState.target,
            amount = scryState.amount,
            canDiscardViewedCards = scryState.canDiscardViewedCards,
            revealedCards = scryState.revealedCards,
            cardsToReturnOnTop = scryState.cardsToReturnOnTop,
            cardsToDiscard = scryState.cardsToDiscard,
            selectedCardIndex = scryState.selectedCardIndex
        )
    }

    // =====================================================
    // RÉCOMPENSES PERSONNELLES
    // =====================================================

    private fun mapRewards(
        game: GameState,
        owner: ChoiceOwner
    ): GameRewardsResponse? {

        if (!game.isFinished) return null

        if (game.resultStatus != GameResultStatus.PROCESSED) {
            return null
        }

        val isPlayer = owner == ChoiceOwner.PLAYER

        val xp = if (isPlayer) {
            game.playerXpReward
        } else {
            game.opponentXpReward
        }

        val elo = if (isPlayer) {
            game.playerEloChange
        } else {
            game.opponentEloChange
        }

        val opponentElo = if (isPlayer) {
            game.opponentEloChange
        } else {
            game.playerEloChange
        }

        val soloReward = if (
            isPlayer &&
            game.mode == "SOLO" &&
            game.soloRewardGranted
        ) {
            SoloGameRewardsResponse(
                rewardGranted = game.soloRewardGranted,
                gems = game.soloRewardGems,
                dust = game.soloRewardDust,
                runeIds = game.soloRewardRuneIds,
                cardIds = game.soloRewardCardIds,
                titleIds = game.soloRewardTitleIds,
                avatarIds = game.soloRewardAvatarIds,
                skinIds = game.soloRewardSkinIds
            )
        } else {
            null
        }

        if (
            xp == null &&
            elo == null &&
            opponentElo == null &&
            soloReward == null
        ) {
            return null
        }

        return GameRewardsResponse(
            xp = xp,
            elo = elo,
            soloReward = soloReward,
            opponentElo = opponentElo
        )
    }
}