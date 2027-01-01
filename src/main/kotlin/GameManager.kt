package com.battleon

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import com.battleon.solo.EmptyShopSlot
import com.battleon.solo.FixedShopCard
import com.battleon.solo.PlayerSelectedShopCard
import com.battleon.solo.SoloMissionCatalog
import com.battleon.solo.SoloMissionDifficulty
import com.battleon.solo.SoloMissionGameConfig
import com.battleon.solo.SoloAiRouter
import com.battleon.solo.AmbushWindow
import com.battleon.solo.SoloRuneCatalog
import com.battleon.solo.SoloRuneDefinition
import com.battleon.solo.SoloRuneEffectType
import kotlinx.coroutines.CoroutineScope


object GameManager {

    // =========================================================
    // 1. STOCKAGE DES PARTIES EN MÉMOIRE
    // =========================================================

    private val games = ConcurrentHashMap<String, GameState>()

    private val gameLocks = ConcurrentHashMap<String, Any>()

    private lateinit var resultProcessingScope: CoroutineScope

    fun initializeResultProcessing(scope: CoroutineScope) {
        check(!::resultProcessingScope.isInitialized) {
            "GAME_RESULT_PROCESSING_ALREADY_INITIALIZED"
        }

        resultProcessingScope = scope
    }

    private fun getGameLock(gameId: String): Any {
        return gameLocks.computeIfAbsent(gameId) { Any() }
    }

    private inline fun <T> withGameLock(
        gameId: String,
        block: () -> T
    ): T {
        return synchronized(getGameLock(gameId)) {
            block()
        }
    }

    //délai de timeout
    private const val FORFEIT_TIMEOUT_MILLIS = 120_000L

    // =========================================================
    // 2. CRÉATION DU SHOP
    // =========================================================

    fun createTrainingShop(ownedCardIds: List<String>): List<ShopEntry> {
        val eligibleCardIds = ownedCardIds
            .filterNot { cardId ->
                val enumCardId = try {
                    CardId.valueOf(cardId)
                } catch (_: Exception) {
                    null
                }

                enumCardId != null && CardCatalog.isExcludedFromShop(enumCardId)
            }
            .distinct()
            .shuffled()
            .take(10)

        return eligibleCardIds.mapNotNull { cardId ->
            val enumCardId = try {
                CardId.valueOf(cardId)
            } catch (_: IllegalArgumentException) {
                null
            }

            enumCardId?.let {
                ShopEntry(
                    card = CardCatalog.getCard(it),
                    copiesRemaining = 4
                )
            }
        }
    }

    fun createSeasonMercenaryDeck(): List<CardId> {
        return listOf(
            CardId.MERCENARY_TNT,
            CardId.MERCENARY_ASSASSIN,
            CardId.MERCENARY_COLOSSE,
            CardId.MERCENARY_DIPLOMATE,
            CardId.MERCENARY_FANATIQUE,
            CardId.MERCENARY_MAITRE_D_ARMES,
            CardId.MERCENARY_PORTEUR_DE_PESTE,
            CardId.MERCENARY_PSYCHOPATHE,
            CardId.MERCENARY_VOLEUR
        ).shuffled()
    }

    fun createTrainingShopWithForcedCard(
        ownedCardIds: List<String>,
        forcedCardId: String
    ): List<ShopEntry> {
        val forcedEnumCardId = try {
            CardId.valueOf(forcedCardId)
        } catch (_: IllegalArgumentException) {
            null
        }

        val forcedCardIsEligible = forcedEnumCardId != null &&
                !CardCatalog.isExcludedFromShop(forcedEnumCardId)

        if (!forcedCardIsEligible) {
            return createTrainingShop(ownedCardIds)
        }

        val otherEligibleCardIds = ownedCardIds
            .filterNot { it == forcedCardId }
            .filterNot { cardId ->
                val enumCardId = try {
                    CardId.valueOf(cardId)
                } catch (_: Exception) {
                    null
                }

                enumCardId != null && CardCatalog.isExcludedFromShop(enumCardId)
            }
            .distinct()
            .shuffled()
            .take(9)

        val finalCardIds = listOf(forcedCardId) + otherEligibleCardIds

        return finalCardIds.mapNotNull { cardId ->
            val enumCardId = try {
                CardId.valueOf(cardId)
            } catch (_: IllegalArgumentException) {
                null
            }

            enumCardId?.let {
                ShopEntry(
                    card = CardCatalog.getCard(it),
                    copiesRemaining = 4
                )
            }
        }
    }

    fun createDuelShop(
        playerOwnedCardIds: List<String>,
        opponentOwnedCardIds: List<String>
    ): List<ShopEntry> {
        val playerEligibleCards = playerOwnedCardIds.filterEligibleForShop()
        val opponentEligibleCards = opponentOwnedCardIds.filterEligibleForShop()

        val sharedCards = playerEligibleCards
            .intersect(opponentEligibleCards.toSet())
            .toList()

        val playerRandomCard = playerEligibleCards.randomOrNull()
        val opponentRandomCard = opponentEligibleCards.randomOrNull()

        val selectedCards = mutableListOf<String>()

        playerRandomCard?.let { selectedCards.add(it) }
        opponentRandomCard?.let { selectedCards.add(it) }

        val sharedCardsToAdd = sharedCards
            .filterNot { it in selectedCards }
            .shuffled()
            .take(10 - selectedCards.size)

        selectedCards.addAll(sharedCardsToAdd)

        val missingCardsCount = 10 - selectedCards.size

        if (missingCardsCount > 0) {
            val additionalSharedCards = sharedCards
                .filterNot { it in selectedCards }
                .shuffled()
                .take(missingCardsCount)

            selectedCards.addAll(additionalSharedCards)
        }

        val finalCardIds = selectedCards
            .distinct()
            .shuffled()

        return finalCardIds.mapNotNull { cardId ->
            val enumCardId = try {
                CardId.valueOf(cardId)
            } catch (_: IllegalArgumentException) {
                null
            }

            enumCardId?.let {
                ShopEntry(
                    card = CardCatalog.getCard(it),
                    copiesRemaining = 4
                )
            }
        }
    }
    fun createSeasonShop(
        playerOwnedCardIds: List<String>,
        opponentOwnedCardIds: List<String>,
        mercenaryDeck: List<CardId>
    ): List<ShopEntry> {
        val playerEligibleCards = playerOwnedCardIds.filterEligibleForShop()
        val opponentEligibleCards = opponentOwnedCardIds.filterEligibleForShop()

        val sharedCards = playerEligibleCards
            .intersect(opponentEligibleCards.toSet())
            .toList()
            .shuffled()
            .take(9)

        val normalEntries = sharedCards.mapNotNull { cardId ->
            val enumCardId = try {
                CardId.valueOf(cardId)
            } catch (_: IllegalArgumentException) {
                null
            }

            enumCardId?.let {
                ShopEntry(
                    card = CardCatalog.getCard(it),
                    copiesRemaining = 4
                )
            }
        }

        val mercenaryEntry = mercenaryDeck.firstOrNull()?.let { mercenaryId ->
            ShopEntry(
                card = CardCatalog.getCard(mercenaryId),
                copiesRemaining = 1
            )
        }

        return if (mercenaryEntry != null) {
            normalEntries + mercenaryEntry
        } else {
            normalEntries
        }
    }

    private fun List<String>.filterEligibleForShop(): List<String> {
        return this
            .filterNot { cardId ->
                val enumCardId = try {
                    CardId.valueOf(cardId)
                } catch (_: Exception) {
                    null
                }

                enumCardId != null && CardCatalog.isExcludedFromShop(enumCardId)
            }
            .distinct()
    }

    // =========================================================
    // 3. CRÉATION DE PARTIE
    // =========================================================

    /**
     * Point d'enregistrement commun des nouvelles parties : les choix visuels
     * sont figés côté serveur avant que la partie puisse être consultée.
     */
    private fun registerNewGame(game: GameState): GameState {
        val (playerCosmetics, opponentCosmetics) = DuelCosmeticSnapshotService.capture(
            playerUserId = game.playerUserId,
            opponentUserId = game.opponentUserId
        )
        val initializedGame = game.copy(
            playerCosmetics = playerCosmetics,
            opponentCosmetics = opponentCosmetics
        )
        games[initializedGame.gameId] = initializedGame
        return initializedGame
    }

    fun createTrainingGame(
        playerUserId: Int,
        playerName: String,
        ownedCardIds: List<String>
    ): GameState {
        val shopEntries = createTrainingShop(ownedCardIds)
        val initialOpponentTargetCardId = shopEntries
            .randomOrNull()
            ?.card
            ?.id
            ?.name

        val availableSpiderCardIds =
            createPersonalSpiderPool(ownedCardIds)

        val game = GameState(

            gameId = UUID.randomUUID().toString(),
            mode = "TRAINING",

            turnNumber = 0,
            phase = TurnPhase.PRE_START,
            isFinished = false,
            result = null,

            playerReady = false,
            opponentReady = true,

            playerUserId = playerUserId,
            playerName = playerName,
            opponentName = "Entraînement IA",

            playerHp = 20,
            opponentHp = 20,
            playerStartingHp = 20,
            opponentStartingHp = 20,
            playerGold = 1,
            opponentGold = 1,

            playerDeck = createStartingDeck(),
            opponentDeck = createStartingDeck(),
            playerDiscard = emptyList(),
            opponentDiscard = emptyList(),
            playerAmbush = emptyList(),
            opponentAmbush = emptyList(),

            playerTokens = emptyList(),
            opponentTokens = emptyList(),

            playerNextCardPowerBonus = 0,
            opponentNextCardPowerBonus = 0,
            playerNextCardDamageBonus = 0,
            opponentNextCardDamageBonus = 0,
            playerNextCardHasBrute = false,
            opponentNextCardHasBrute = false,

            lastPlayerCard = null,
            lastOpponentCard = null,

            delayedEffects = emptyList(),

            shopEntries = shopEntries,
            playerAvailableSpiderCardIds = availableSpiderCardIds,
            opponentAvailableSpiderCardIds = availableSpiderCardIds,

            playerPurchasedCardCounts = emptyMap(),
            opponentPurchasedCardCounts = emptyMap(),

            playerPendingShopPurchaseCardId = null,
            opponentPendingShopPurchaseCardId = initialOpponentTargetCardId,
            playerShopStatus = ShopPurchaseStatus.NONE,
            opponentShopStatus = ShopPurchaseStatus.NONE,
            shopPriorityPlayerFirst = null,
            currentShopBuyerIsPlayer = null,
            playerPassedShop = false,
            opponentPassedShop = false,

            pendingChoice = null,
            playerEffectResolved = false,
            opponentEffectResolved = false,
            infoMessage = null
        )

        return registerNewGame(game)
    }

    fun createTrainingGameWithForcedShopCard(
        playerUserId: Int,
        playerName: String,
        ownedCardIds: List<String>,
        forcedCardId: String
    ): GameState {
        val shopEntries = createTrainingShopWithForcedCard(
            ownedCardIds = ownedCardIds,
            forcedCardId = forcedCardId
        )
        val initialOpponentTargetCardId = shopEntries
            .randomOrNull()
            ?.card
            ?.id
            ?.name
        val availableSpiderCardIds =
            createPersonalSpiderPool(ownedCardIds)

        val game = GameState(
            gameId = UUID.randomUUID().toString(),
            mode = "TRAINING",
            isCardTrial = true,

            turnNumber = 0,
            phase = TurnPhase.PRE_START,
            isFinished = false,
            result = null,

            playerReady = false,
            opponentReady = true,

            playerUserId = playerUserId,
            playerName = playerName,
            opponentName = "Entraînement IA",

            playerHp = 20,
            opponentHp = 20,
            playerStartingHp = 20,
            opponentStartingHp = 20,
            playerGold = 1,
            opponentGold = 1,

            playerDeck = createStartingDeck(),
            opponentDeck = createStartingDeck(),
            playerDiscard = emptyList(),
            opponentDiscard = emptyList(),
            playerAmbush = emptyList(),
            opponentAmbush = emptyList(),

            playerTokens = emptyList(),
            opponentTokens = emptyList(),

            playerNextCardPowerBonus = 0,
            opponentNextCardPowerBonus = 0,
            playerNextCardDamageBonus = 0,
            opponentNextCardDamageBonus = 0,
            playerNextCardHasBrute = false,
            opponentNextCardHasBrute = false,

            lastPlayerCard = null,
            lastOpponentCard = null,

            delayedEffects = emptyList(),

            shopEntries = shopEntries,
            playerAvailableSpiderCardIds = availableSpiderCardIds,
            opponentAvailableSpiderCardIds = availableSpiderCardIds,
            playerPurchasedCardCounts = emptyMap(),
            opponentPurchasedCardCounts = emptyMap(),

            playerPendingShopPurchaseCardId = null,
            opponentPendingShopPurchaseCardId = initialOpponentTargetCardId,
            playerShopStatus = ShopPurchaseStatus.NONE,
            opponentShopStatus = ShopPurchaseStatus.NONE,
            shopPriorityPlayerFirst = null,
            currentShopBuyerIsPlayer = null,
            playerPassedShop = false,
            opponentPassedShop = false,

            pendingChoice = null,
            playerEffectResolved = false,
            opponentEffectResolved = false,
            infoMessage = null
        )

        return registerNewGame(game)
    }
    fun createDuelGame(
        playerUserId: Int,
        playerName: String,
        playerOwnedCardIds: List<String>,

        opponentUserId: Int,
        opponentName: String,
        opponentOwnedCardIds: List<String>

    ): GameState {
        val shopEntries = createDuelShop(
            playerOwnedCardIds = playerOwnedCardIds,
            opponentOwnedCardIds = opponentOwnedCardIds
        )

        val playerSpiderCardIds =
            createPersonalSpiderPool(playerOwnedCardIds)

        val opponentSpiderCardIds =
            createPersonalSpiderPool(opponentOwnedCardIds)

        val game = GameState(
            gameId = UUID.randomUUID().toString(),
            mode = "DUEL",

            turnNumber = 0,
            phase = TurnPhase.PRE_START,
            isFinished = false,
            result = null,

            playerReady = false,
            opponentReady = false,

            playerLastSeenAtMillis = System.currentTimeMillis(),
            opponentLastSeenAtMillis = System.currentTimeMillis(),

            playerName = playerName,
            opponentName = opponentName,

            playerUserId = playerUserId,
            opponentUserId = opponentUserId,

            playerHp = 20,
            opponentHp = 20,
            playerStartingHp = 20,
            opponentStartingHp = 20,
            playerGold = 1,
            opponentGold = 1,

            playerDeck = createStartingDeck(),
            opponentDeck = createStartingDeck(),
            playerDiscard = emptyList(),
            opponentDiscard = emptyList(),
            playerAmbush = emptyList(),
            opponentAmbush = emptyList(),

            playerTokens = emptyList(),
            opponentTokens = emptyList(),

            playerNextCardPowerBonus = 0,
            opponentNextCardPowerBonus = 0,
            playerNextCardDamageBonus = 0,
            opponentNextCardDamageBonus = 0,
            playerNextCardHasBrute = false,
            opponentNextCardHasBrute = false,

            lastPlayerCard = null,
            lastOpponentCard = null,

            delayedEffects = emptyList(),

            shopEntries = shopEntries,
            playerAvailableSpiderCardIds = playerSpiderCardIds,
            opponentAvailableSpiderCardIds = opponentSpiderCardIds,

            playerPurchasedCardCounts = emptyMap(),
            opponentPurchasedCardCounts = emptyMap(),

            playerPendingShopPurchaseCardId = null,
            opponentPendingShopPurchaseCardId = null,
            playerShopStatus = ShopPurchaseStatus.NONE,
            opponentShopStatus = ShopPurchaseStatus.NONE,
            shopPriorityPlayerFirst = null,
            currentShopBuyerIsPlayer = null,
            playerPassedShop = false,
            opponentPassedShop = false,

            pendingChoice = null,
            playerEffectResolved = false,
            opponentEffectResolved = false,
            infoMessage = null
        )

        return registerNewGame(game)
    }

    // =========================================================
    // CREATION D'UNE PARTIE DECKBUILDING / CLASSEE
    // =========================================================

    fun createDeckbuildingGame(
        playerUserId: Int,
        playerName: String,
        playerPaquetCards: List<Card>,
        playerOwnedCopies: Map<CardId, Int>,

        opponentUserId: Int,
        opponentName: String,
        opponentPaquetCards: List<Card>,
        opponentOwnedCopies: Map<CardId, Int>,

        ranked: Boolean

    ): GameState {

        val playerTavern = IndividualTavernManager.initialize(
            playerPaquetCards
        )

        val opponentTavern = IndividualTavernManager.initialize(
            opponentPaquetCards
        )

        val playerSpiderCardIds = createPersonalSpiderPool(
            playerOwnedCopies
        )

        val opponentSpiderCardIds = createPersonalSpiderPool(
            opponentOwnedCopies
        )

        val playerRankedSnapshot = if (ranked) {
            UserService.getRankedPlayerSnapshot(playerUserId)
        } else {
            null
        }

        val opponentRankedSnapshot = if (ranked) {
            UserService.getRankedPlayerSnapshot(opponentUserId)
        } else {
            null
        }

        val now = System.currentTimeMillis()

        val game = GameState(
            gameId = UUID.randomUUID().toString(),
            mode = if (ranked) "RANKED" else "DUEL",

            turnNumber = 0,
            phase = TurnPhase.PRE_START,

            playerLastSeenAtMillis = now,
            opponentLastSeenAtMillis = now,

            playerName = playerName,
            opponentName = opponentName,

            playerUserId = playerUserId,
            opponentUserId = opponentUserId,

            playerStartingElo = playerRankedSnapshot?.elo,
            opponentStartingElo = opponentRankedSnapshot?.elo,
            playerStartingRank = playerRankedSnapshot?.rank,
            opponentStartingRank = opponentRankedSnapshot?.rank,

            playerHp = 20,
            opponentHp = 20,
            playerStartingHp = 20,
            opponentStartingHp = 20,
            playerGold = 1,
            opponentGold = 1,

            playerDeck = createStartingDeck(
                useIndividualTavern = true
            ),

            opponentDeck = createStartingDeck(
                useIndividualTavern = true
            ),

            playerDiscard = emptyList(),
            opponentDiscard = emptyList(),

            shopEntries = emptyList(),

            tavernType = TavernType.INDIVIDUAL,
            playerTavern = playerTavern,
            opponentTavern = opponentTavern,

            playerAvailableSpiderCardIds = playerSpiderCardIds,
            opponentAvailableSpiderCardIds = opponentSpiderCardIds
        )

        return registerNewGame(game)
    }

    // =========================================================
    // CREATION D'UN POOL PERSONNEL D'ARAIGNEES
    // =========================================================

    private fun createPersonalSpiderPool(
        ownedCopies: Map<CardId, Int>
    ): List<CardId> {

        return ownedCopies
            .filter { (cardId, quantity) ->
                quantity > 0 &&
                        cardId != CardId.OEUFDARAIGNEE &&
                        CardCatalog.getCard(cardId).isSpider
            }
            .keys
            .toList()
    }

    private fun createPersonalSpiderPool(
        ownedCardIds: List<String>
    ): List<CardId> {

        return ownedCardIds
            .mapNotNull { cardId ->
                try {
                    CardId.valueOf(cardId)
                } catch (_: Exception) {
                    null
                }
            }
            .filter { cardId ->
                cardId != CardId.OEUFDARAIGNEE &&
                        CardCatalog.getCard(cardId).isSpider
            }
            .distinct()
    }

    fun createSeasonGame(
        playerUserId: Int,
        playerName: String,
        playerOwnedCardIds: List<String>,

        opponentUserId: Int,
        opponentName: String,
        opponentOwnedCardIds: List<String>

    ): GameState {
        val mercenaryDeck = createSeasonMercenaryDeck()

        val shopEntries = createSeasonShop(
            playerOwnedCardIds = playerOwnedCardIds,
            opponentOwnedCardIds = opponentOwnedCardIds,
            mercenaryDeck = mercenaryDeck
        )

        val playerSpiderCardIds =
            createPersonalSpiderPool(playerOwnedCardIds)

        val opponentSpiderCardIds =
            createPersonalSpiderPool(opponentOwnedCardIds)

        val game = GameState(
            gameId = UUID.randomUUID().toString(),
            mode = "SEASON",
            shopEntries = shopEntries,
            seasonMercenaryDeck = mercenaryDeck,
            playerBoughtSeasonMercenary = false,
            opponentBoughtSeasonMercenary = false,

            turnNumber = 0,
            phase = TurnPhase.PRE_START,
            isFinished = false,
            result = null,

            playerReady = false,
            opponentReady = false,

            playerLastSeenAtMillis = System.currentTimeMillis(),
            opponentLastSeenAtMillis = System.currentTimeMillis(),

            playerName = playerName,
            opponentName = opponentName,

            playerUserId = playerUserId,
            opponentUserId = opponentUserId,

            playerHp = 20,
            opponentHp = 20,
            playerStartingHp = 20,
            opponentStartingHp = 20,
            playerGold = 1,
            opponentGold = 1,

            playerDeck = createStartingDeck(),
            opponentDeck = createStartingDeck(),
            playerDiscard = emptyList(),
            opponentDiscard = emptyList(),
            playerAmbush = emptyList(),
            opponentAmbush = emptyList(),

            playerTokens = emptyList(),
            opponentTokens = emptyList(),

            playerNextCardPowerBonus = 0,
            opponentNextCardPowerBonus = 0,
            playerNextCardDamageBonus = 0,
            opponentNextCardDamageBonus = 0,
            playerNextCardHasBrute = false,
            opponentNextCardHasBrute = false,

            lastPlayerCard = null,
            lastOpponentCard = null,

            delayedEffects = emptyList(),

            playerAvailableSpiderCardIds = playerSpiderCardIds,
            opponentAvailableSpiderCardIds = opponentSpiderCardIds,

            playerPurchasedCardCounts = emptyMap(),
            opponentPurchasedCardCounts = emptyMap(),

            playerPendingShopPurchaseCardId = null,
            opponentPendingShopPurchaseCardId = null,
            playerShopStatus = ShopPurchaseStatus.NONE,
            opponentShopStatus = ShopPurchaseStatus.NONE,
            shopPriorityPlayerFirst = null,
            currentShopBuyerIsPlayer = null,
            playerPassedShop = false,
            opponentPassedShop = false,

            pendingChoice = null,
            playerEffectResolved = false,
            opponentEffectResolved = false,
            infoMessage = null
        )

        return registerNewGame(game)
    }

    private fun createSoloDeck(
        cardIds: List<CardId>
    ): MutableList<Card> {
        return cardIds
            .map { cardId -> CardCatalog.getCard(cardId) }
            .toMutableList()
            .also { it.shuffle() }
    }

    private fun createSoloShop(
        config: SoloMissionGameConfig
    ): List<ShopEntry> {
        return config.shopDefinition.slots.mapNotNull { slot ->
            when (slot) {
                is FixedShopCard -> ShopEntry(
                    card = CardCatalog.getCard(slot.cardId),
                    copiesRemaining = config.shopDefinition.copiesRemainingPerCard
                )

                is PlayerSelectedShopCard -> {
                    val selectedCardId = config.selectedCardIds.getOrNull(slot.selectionIndex)

                    val enumCardId = selectedCardId?.let {
                        try {
                            CardId.valueOf(it)
                        } catch (_: Exception) {
                            null
                        }
                    }

                    enumCardId?.let {
                        ShopEntry(
                            card = CardCatalog.getCard(it),
                            copiesRemaining = config.shopDefinition.copiesRemainingPerCard
                        )
                    }
                }

                EmptyShopSlot -> null
            }
        }
    }

    fun createSoloMissionGame(
        playerUserId: Int,
        playerName: String,
        missionId: String,
        difficulty: SoloMissionDifficulty,
        selectedRuneIds: List<String>,
        selectedCardIds: List<String>,
        ownedCardIds: List<String>
    ): GameState? {
        val mission = SoloMissionCatalog.findMission(missionId)
            ?: return null

        val config = when (difficulty) {
            SoloMissionDifficulty.CAMPAIGN -> mission.buildCampaignConfig(
                selectedRuneIds = selectedRuneIds,
                selectedCardIds = selectedCardIds
            )

            SoloMissionDifficulty.HARD -> mission.buildHardConfig(
                selectedRuneIds = selectedRuneIds,
                selectedCardIds = selectedCardIds
            )
        }

        val requiredSelectedCardCount = config.shopDefinition.slots.count { slot ->
            slot is PlayerSelectedShopCard
        }

        if (selectedCardIds.size != requiredSelectedCardCount) {
            return null
        }

        val shopEntries = createSoloShop(config)

        val playerSpiderCardIds =
            createPersonalSpiderPool(ownedCardIds)

        val opponentSpiderCardIds =
            config.aiSpiderCardIds ?: playerSpiderCardIds

        val game = GameState(
            gameId = UUID.randomUUID().toString(),
            mode = "SOLO",
            soloMissionId = config.missionId,
            soloDifficulty = config.difficulty.name,
            soloAiType = config.aiType.name,

            turnNumber = 0,
            phase = TurnPhase.PRE_START,
            isFinished = false,
            result = null,

            playerReady = false,
            opponentReady = true,

            playerName = playerName,
            opponentName = config.opponentNameKey,

            playerUserId = playerUserId,
            opponentUserId = null,

            playerHp = config.playerHp,
            opponentHp = config.opponentHp,
            playerStartingHp = config.playerHp,
            opponentStartingHp = config.opponentHp,
            playerGold = config.playerGold,
            opponentGold = config.opponentGold,

            playerDeck = createSoloDeck(config.playerStartingDeck),
            opponentDeck = createSoloDeck(config.opponentStartingDeck),
            playerDiscard = emptyList(),
            opponentDiscard = emptyList(),
            playerAmbush = emptyList(),
            opponentAmbush = emptyList(),

            playerAvailableRuneIds = config.selectedRuneIds,
            opponentAvailableRuneIds = emptyList(),

            playerTokens = config.playerStartingTokens,
            opponentTokens = config.opponentStartingTokens,

            playerNextCardPowerBonus = 0,
            opponentNextCardPowerBonus = 0,
            playerNextCardDamageBonus = 0,
            opponentNextCardDamageBonus = 0,
            playerNextCardHasBrute = false,
            opponentNextCardHasBrute = false,

            lastPlayerCard = null,
            lastOpponentCard = null,

            delayedEffects = emptyList(),

            shopEntries = shopEntries,

            playerAvailableSpiderCardIds = playerSpiderCardIds,
            opponentAvailableSpiderCardIds = opponentSpiderCardIds,

            playerPurchasedCardCounts = emptyMap(),
            opponentPurchasedCardCounts = emptyMap(),

            playerPendingShopPurchaseCardId = null,
            opponentPendingShopPurchaseCardId = shopEntries.randomOrNull()?.card?.id?.name,

            playerShopStatus = ShopPurchaseStatus.NONE,
            opponentShopStatus = ShopPurchaseStatus.NONE,
            shopPriorityPlayerFirst = null,
            currentShopBuyerIsPlayer = null,
            playerPassedShop = false,
            opponentPassedShop = false,

            pendingChoice = null,
            playerEffectResolved = false,
            opponentEffectResolved = false,
            infoMessage = null
        )

        return registerNewGame(game)
    }

    fun createStartingDeck(
        useIndividualTavern: Boolean = false
    ): MutableList<Card> {
        val deck = mutableListOf(
            CardCatalog.getCard(CardId.COLLECTOR),
            CardCatalog.getCard(
                if (useIndividualTavern) {
                    CardId.COLLECTOR_RECYCLE
                } else {
                    CardId.COLLECTOR
                }
            ),
            CardCatalog.getCard(CardId.WARRIOR),
            CardCatalog.getCard(CardId.CURSED),
            CardCatalog.getCard(CardId.HEALER)
        )

        deck.shuffle()
        return deck
    }

    // =========================================================
    // 4. ACCÈS AUX PARTIES
    // =========================================================

    fun hasActiveGame(userId: Int): Boolean {
        return games.values.any { game ->
            !game.isFinished &&
                    (
                            game.playerUserId == userId ||
                                    game.opponentUserId == userId
                            )
        }
    }

    fun abandonActivePveGames(userId: Int) {
        val activePveGameIds = games.values
            .filter { game ->
                !game.isFinished &&
                        game.playerUserId == userId &&
                        isAiControlledOpponent(game)
            }
            .map { it.gameId }

        activePveGameIds.forEach { gameId ->
            forfeitGame(
                gameId = gameId,
                forfeitingUserId = userId
            )
        }
    }

    fun sendEmote(gameId: String, userId: Int, emoteId: String): DuelEmoteSendResult =
        withGameLock(gameId) {
            val game = games[gameId]
                ?: return@withGameLock DuelEmoteSendResult.Rejected(DuelEmoteRejection.GAME_NOT_FOUND)
            val result = DuelEmoteService.send(game, userId, emoteId, System.currentTimeMillis())
            if (result is DuelEmoteSendResult.Accepted) storeGameState(gameId, result.game)
            result
        }

    fun getGame(gameId: String): GameState? {
        val game = games[gameId] ?: return null
        return withAmbushAvailability(game)
    }

    fun withAmbushAvailability(game: GameState): GameState {
        val isTacticalWindow =
            !game.isFinished &&
                    isAmbushPhase(game.phase)

        return game.copy(
            playerHasAmbushAction =
                isTacticalWindow &&
                        hasAvailableAmbushAction(
                            game,
                            ChoiceOwner.PLAYER
                        ),

            opponentHasAmbushAction =
                isTacticalWindow &&
                        hasAvailableAmbushAction(
                            game,
                            ChoiceOwner.OPPONENT
                        )
        )
    }

    // =========================================================
    // 5. HELPERS GÉNÉRAUX
    // =========================================================

    private const val MIN_PHASE_DISPLAY_MILLIS = 2_000L
    private const val EMPTY_AMBUSH_DISPLAY_MILLIS = 500L
    // Temps pour déclarer une action tactique.
    private const val AMBUSH_DECISION_TIMEOUT_MILLIS = 2_000L

    // Après une réactivation, le délai de déclaration est réduit.
    private const val AMBUSH_REACTIVATED_DECISION_TIMEOUT_MILLIS = 1_000L

    // Temps pour terminer une action déjà déclarée.
    // Ces deux constantes seront raccordées à l'étape suivante.
    private const val AMBUSH_ACTION_TIMEOUT_MILLIS = 10_000L
    private const val AMBUSH_REACTIVATED_ACTION_TIMEOUT_MILLIS = 5_000L


    private fun enterPhase(
        game: GameState,
        phase: TurnPhase
    ): GameState {
        if (game.isFinished) return game
        val now = System.currentTimeMillis()

        val deadlineAtMillis = PhaseManager.initialPhaseDeadline(
            game = game,
            phase = phase,
            nowMillis = now
        )


        val enteredGame = game.copy(
            phase = phase,

            phaseEnteredAtMillis = now,
            phaseResolutionRequested = false,
            phaseExecutionStatus = PhaseExecutionStatus.NOT_STARTED,
            phaseDeadlineAtMillis = deadlineAtMillis,

            playerAdvanceReady = false,
            opponentAdvanceReady = false,

            infoMessage = null
        )

        return if (isAmbushPhase(phase)) {
            startAmbushWindow(enteredGame)
        } else {
            enteredGame
        }
    }


    private fun canResolveCurrentPhase(game: GameState): Boolean {
        return PhaseManager.canResolveCurrentPhase(game)
    }



    private fun isWaitingForPhaseDeadline(game: GameState): Boolean {
        return PhaseManager.isWaitingForPhaseDeadline(game)
    }


    fun openAmbushActionMenu(
        gameId: String,
        owner: ChoiceOwner
    ): GameState? = withGameLock(gameId) {
        val game = games[gameId] ?: return@withGameLock null
        if (game.isFinished) return@withGameLock game

        // Le menu Action n'existe que pendant une fenêtre tactique.
        if (!isAmbushPhase(game.phase)) {
            return@withGameLock game
        }

        // Seul le joueur prioritaire peut ouvrir son menu.
        if (game.currentAmbushActor != owner) {
            return@withGameLock game
        }

        // Une action déjà en cours doit être terminée.
        if (game.pendingChoice != null) {
            return@withGameLock game
        }

        // Ne pas rouvrir un menu déjà ouvert.
        if (game.ambushActionMenuOpen) {
            return@withGameLock game
        }

        // Le joueur doit encore disposer d'une action.
        if (!hasAvailableAmbushAction(game, owner)) {
            return@withGameLock game
        }

        // L'appui sur Action doit arriver avant la fin
        // de la fenêtre de déclaration de 2/1 seconde.
        val now = System.currentTimeMillis()
        val deadline = game.phaseDeadlineAtMillis

        if (deadline == null || now >= deadline) {
            return@withGameLock game
        }

        val reactivated = when (owner) {
            ChoiceOwner.PLAYER ->
                game.playerReactivatedCurrentAmbushWindow

            ChoiceOwner.OPPONENT ->
                game.opponentReactivatedCurrentAmbushWindow
        }

        val duration = if (reactivated) {
            AMBUSH_REACTIVATED_ACTION_TIMEOUT_MILLIS
        } else {
            AMBUSH_ACTION_TIMEOUT_MILLIS
        }

        val updatedGame = game.copy(
            ambushActionMenuOpen = true,
            phaseDeadlineAtMillis = if (isAiControlledOpponent(game)) {
                null
            } else {
                now + duration
            },
            infoMessage = null
        )

        storeGameState(gameId, updatedGame)
        updatedGame
    }


    private fun startAmbushActionResolutionTimer(
        game: GameState,
        owner: ChoiceOwner
    ): GameState {
        if (game.isFinished) return game
        if (!isAmbushPhase(game.phase)) return game
        if (game.currentAmbushActor != owner) return game
        if (game.pendingChoice == null) return game

        // Le chronomètre a déjà démarré à l'ouverture du menu Action.
        // Ne jamais le réinitialiser lorsqu'un effet crée un pendingChoice.
        if (game.ambushActionMenuOpen) return game

        val hasBeenReactivated = when (owner) {
            ChoiceOwner.PLAYER ->
                game.playerReactivatedCurrentAmbushWindow

            ChoiceOwner.OPPONENT ->
                game.opponentReactivatedCurrentAmbushWindow
        }

        val duration = if (hasBeenReactivated) {
            AMBUSH_REACTIVATED_ACTION_TIMEOUT_MILLIS
        } else {
            AMBUSH_ACTION_TIMEOUT_MILLIS
        }

        return game.copy(
            phaseDeadlineAtMillis = if (isAiControlledOpponent(game)) {
                null
            } else {
                System.currentTimeMillis() + duration
            },
            infoMessage = null
        )
    }


    private fun giveAmbushPriorityTo(
        game: GameState,
        owner: ChoiceOwner
    ): GameState {
        if (game.isFinished) return game
        val now = System.currentTimeMillis()

        val hasBeenReactivated = when (owner) {
            ChoiceOwner.PLAYER ->
                game.playerReactivatedCurrentAmbushWindow

            ChoiceOwner.OPPONENT ->
                game.opponentReactivatedCurrentAmbushWindow
        }

        val decisionTimeout = if (hasBeenReactivated) {
            AMBUSH_REACTIVATED_DECISION_TIMEOUT_MILLIS
        } else {
            AMBUSH_DECISION_TIMEOUT_MILLIS
        }

        return game.copy(
            currentAmbushActor = owner,
            phaseDeadlineAtMillis = now + decisionTimeout,
            infoMessage = null,
            ambushActionMenuOpen = false
        )
    }

    private fun getAmbushWindowForPhase(
        phase: TurnPhase
    ): AmbushWindow? {
        return when (phase) {
            TurnPhase.AMBUSH_BEFORE_REVEAL ->
                AmbushWindow.BEFORE_REVEAL

            TurnPhase.AMBUSH_BEFORE_EFFECTS ->
                AmbushWindow.BEFORE_EFFECTS

            TurnPhase.AMBUSH_BEFORE_COMBAT ->
                AmbushWindow.BEFORE_COMBAT

            TurnPhase.AMBUSH_BEFORE_POST_COMBAT ->
                AmbushWindow.BEFORE_POST_COMBAT

            TurnPhase.AMBUSH_BEFORE_SHOP ->
                AmbushWindow.BEFORE_SHOP

            else -> null
        }
    }

    private fun resolveDiscardCardEffect(
        game: GameState,
        owner: ChoiceOwner,
        cardId: CardId
    ): GameState? {

        return when (cardId) {
            CardId.TIQUE -> resolveTiqueDiscardEffect(game, owner)
            else -> null
        }
    }

    private fun resolveTiqueDiscardEffect(
        game: GameState,
        owner: ChoiceOwner
    ): GameState? {

        val bloodAmount = TokenManager.getTokenAmount(
            game = game,
            target = owner,
            tokenId = TokenManager.TokenIds.BLOOD
        )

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

        val tiqueIndex = CardDestroyManager.eligibleIndices(
            game = game,
            owner = ownerSide,
            zone = CardDestroyManager.Zone.DISCARD,
            cause = CardDestroyManager.Cause.SACRIFICE
        ).firstOrNull { index ->
            discard[index].id == CardId.TIQUE
        } ?: return null

        val destruction = CardDestroyManager.destroyAt(
            game = game,
            owner = ownerSide,
            zone = CardDestroyManager.Zone.DISCARD,
            index = tiqueIndex,
            cause = CardDestroyManager.Cause.SACRIFICE
        )

        if (!destruction.destroyed) {
            return null
        }

        val updatedGame = if (owner == ChoiceOwner.PLAYER) {
            destruction.game.copy(
                playerCurrentCardPowerBonus =
                    destruction.game.playerCurrentCardPowerBonus + bloodAmount,
                playerTiqueHealPending = true,
                infoMessage = null
            )
        } else {
            destruction.game.copy(
                opponentCurrentCardPowerBonus =
                    destruction.game.opponentCurrentCardPowerBonus + bloodAmount,
                opponentTiqueHealPending = true,
                infoMessage = null
            )
        }

        return TokenManager.removeAllToken(
            game = updatedGame,
            target = owner,
            tokenId = TokenManager.TokenIds.BLOOD
        )
    }

    fun activateDiscardCard(
        gameId: String,
        owner: ChoiceOwner,
        cardId: CardId
    ): GameState? = withGameLock(gameId) {

        val game = games[gameId] ?: return@withGameLock null
        // La route depuis Sang et celle depuis Défausse sont identiques.
        // Les deux exigent une déclaration par le joueur prioritaire.
        if (!TacticalActionManager.canUseDeclaredAction(game, owner)) {
            return@withGameLock game
        }

        if (
            cardId !in TacticalActionManager.getAvailableDiscardCardIds(
                game = game,
                owner = owner
            )
        ) {
            return@withGameLock game
        }

        if (!TacticalActionManager.hasAvailableDiscardCardAction(game, owner)) {
            return@withGameLock game
        }

        val updatedGame = resolveDiscardCardEffect(
            game = game,
            owner = owner,
            cardId = cardId
        ) ?: return@withGameLock game

        val resumedGame = resumeAmbushAfterPendingChoice(
            game = updatedGame,
            owner = owner
        )

        storeGameState(gameId, resumedGame)
        resumedGame
    }

    private fun startAmbushWindow(game: GameState): GameState {
        if (game.isFinished) return game
        val playerFirst = determineAmbushPriorityPlayerFirst(game)

        val firstOwner = if (playerFirst) {
            ChoiceOwner.PLAYER
        } else {
            ChoiceOwner.OPPONENT
        }

        val secondOwner = oppositeOwner(firstOwner)

        val initializedGame = game.copy(
            ambushPriorityPlayerFirst = playerFirst,
            currentAmbushActor = null,

            playerPassedCurrentAmbushWindow = false,
            opponentPassedCurrentAmbushWindow = false,

            playerReactivatedCurrentAmbushWindow = false,
            opponentReactivatedCurrentAmbushWindow = false,

            infoMessage = null
        )

        val startedGame = when {
            hasAvailableAmbushAction(initializedGame, firstOwner) -> {
                giveAmbushPriorityTo(
                    game = initializedGame,
                    owner = firstOwner
                )
            }

            hasAvailableAmbushAction(initializedGame, secondOwner) -> {
                giveAmbushPriorityTo(
                    game = initializedGame,
                    owner = secondOwner
                )
            }

            else -> {
                // Aucune action réelle disponible.
                // On reste dans la fenêtre Ambush jusqu'à la deadline
                // minimale de 500 ms définie par enterPhase().
                initializedGame
            }
        }

        return resolveAiAmbushActionsIfNeeded(startedGame)
    }


    private fun resumeAmbushAfterPendingChoice(
        game: GameState,
        owner: ChoiceOwner
    ): GameState {
        if (game.isFinished) return game

        // Ne jamais transférer la priorité tant qu'un choix
        // interactif est encore en attente.
        if (game.pendingChoice != null) {
            return game
        }

        // L'action est terminée : fermeture du menu Action.
        val updatedGame = game.copy(
            ambushActionMenuOpen = false
        )

        return resolveAiAmbushActionsIfNeeded(
            moveToNextAmbushActorOrFinish(
                game = updatedGame,
                currentActor = owner
            )
        )
    }


    private fun moveToNextAmbushActorOrFinish(
        game: GameState,
        currentActor: ChoiceOwner
    ): GameState {
        if (game.isFinished) return game

        val currentActorPassed = hasPassedCurrentAmbushWindow(
            game = game,
            owner = currentActor
        )

        val otherActor = oppositeOwner(currentActor)

        // Après une action réellement terminée,
        // l'adversaire ayant passé peut être réactivé,
        // uniquement s'il possède une action disponible.
        //
        // Un simple passage ne réactive personne.
        val updatedGame = if (
            !currentActorPassed &&
            hasAvailableAmbushAction(game, otherActor)
        ) {
            TacticalActionManager.reopenForNewOpportunity(
                game = game,
                owner = otherActor
            )
        } else {
            game
        }

        val nextOwner = TacticalActionManager.nextActor(
            game = updatedGame,
            currentActor = currentActor,
            currentActorPassed = currentActorPassed,
            playerHasAction = hasAvailableAmbushAction(
                updatedGame,
                ChoiceOwner.PLAYER
            ),
            opponentHasAction = hasAvailableAmbushAction(
                updatedGame,
                ChoiceOwner.OPPONENT
            )
        )

        return if (nextOwner != null) {
            giveAmbushPriorityTo(
                game = updatedGame,
                owner = nextOwner
            )
        } else {
            advancePastAmbushWindow(updatedGame)
        }
    }

    private fun passAmbushWindowInternal(
        game: GameState,
        owner: ChoiceOwner
    ): GameState {
        if (game.isFinished) return game
        if (!isAmbushPhase(game.phase)) {
            return game
        }

        if (game.currentAmbushActor != owner) {
            return game
        }

        val afterPass = TacticalActionManager.markPassed(
            game = game,
            owner = owner
        ).copy(
            // Fermeture du menu Action lors du passage.
            ambushActionMenuOpen = false,

            // Nettoyage des choix abandonnés, notamment
            // lors d'une expiration du délai serveur.
            pendingChoice = null,

            currentAmbushActor = null,
            infoMessage = null
        )


        return moveToNextAmbushActorOrFinish(
            game = afterPass,
            currentActor = owner
        )
    }
    private fun resolveAiAmbushActionsIfNeeded(
        game: GameState
    ): GameState {
        if (game.isFinished) return game
        var workingGame = game

        while (
            !workingGame.isFinished &&
            isAiControlledOpponent(workingGame) &&
            workingGame.currentAmbushActor == ChoiceOwner.OPPONENT
        ) {
            workingGame = passAmbushWindowInternal(
                game = workingGame,
                owner = ChoiceOwner.OPPONENT
            )
        }

        return workingGame
    }

    fun passAmbushWindow(
        gameId: String,
        owner: ChoiceOwner
    ): GameState? = withGameLock(gameId) {
        val game = games[gameId] ?: return@withGameLock null
        if (game.isFinished) return@withGameLock game

        // Un Pass volontaire ne peut pas interrompre
        // une action tactique déjà déclarée.
        if (
            isAmbushPhase(game.phase) &&
            game.currentAmbushActor == owner &&
            game.pendingChoice != null
        ) {
            return@withGameLock game
        }

        val updatedGame = resolveAiAmbushActionsIfNeeded(
            passAmbushWindowInternal(
                game = game,
                owner = owner
            )
        )

        storeGameState(gameId, updatedGame)
        updatedGame
    }

    private fun clearAmbushWindowState(game: GameState): GameState {
        return game.copy(
            ambushPriorityPlayerFirst = null,
            currentAmbushActor = null,

            playerPassedCurrentAmbushWindow = false,
            opponentPassedCurrentAmbushWindow = false,

            ambushActionMenuOpen = false,

            playerReactivatedCurrentAmbushWindow = false,
            opponentReactivatedCurrentAmbushWindow = false
        )
    }

    private fun getAvailableRuneIdsForCurrentWindow(
        game: GameState,
        owner: ChoiceOwner
    ): List<String> {
        val currentWindow = getAmbushWindowForPhase(game.phase)
            ?: return emptyList()

        val availableRuneIds = when (owner) {
            ChoiceOwner.PLAYER -> game.playerAvailableRuneIds
            ChoiceOwner.OPPONENT -> game.opponentAvailableRuneIds
        }

        return availableRuneIds.filter { runeId ->
            val rune = SoloRuneCatalog.findById(runeId)
                ?: return@filter false

            currentWindow in rune.activationWindows
        }
    }

    private fun oppositeOwner(owner: ChoiceOwner): ChoiceOwner {
        return when (owner) {
            ChoiceOwner.PLAYER -> ChoiceOwner.OPPONENT
            ChoiceOwner.OPPONENT -> ChoiceOwner.PLAYER
        }
    }

    private fun hasPassedCurrentAmbushWindow(
        game: GameState,
        owner: ChoiceOwner
    ): Boolean {
        return when (owner) {
            ChoiceOwner.PLAYER -> game.playerPassedCurrentAmbushWindow
            ChoiceOwner.OPPONENT -> game.opponentPassedCurrentAmbushWindow
        }
    }

    private fun getAvailableTacticalCardIndices(
        game: GameState,
        owner: ChoiceOwner
    ): List<Int> {
        if (!isAmbushPhase(game.phase)) {
            return emptyList()
        }

        val tacticalCards = when (owner) {
            ChoiceOwner.PLAYER -> game.playerAmbush
            ChoiceOwner.OPPONENT -> game.opponentAmbush
        }

        return tacticalCards.indices.filter { index ->
            val tacticalCard = tacticalCards[index]

            when (tacticalCard.card.id) {

                CardId.MUSICIEN -> {
                    tacticalCard.entryType == TacticalEntryType.AMBUSH
                }

                CardId.MOUCHERON -> {
                    tacticalCard.entryType == TacticalEntryType.AMBUSH
                }

                CardId.CANONNIER -> {
                    tacticalCard.entryType == TacticalEntryType.AMBUSH &&
                            CardEffectManager.getCanonnierAvailableOptions(
                                game = game,
                                owner = owner
                            ).isNotEmpty()
                }

                CardId.REINEARAIGNEE -> {
                    tacticalCard.entryType == TacticalEntryType.PREPARATION
                }

                CardId.PALADIN -> {
                    tacticalCard.entryType == TacticalEntryType.PREPARATION &&
                            (
                                    game.phase == TurnPhase.AMBUSH_BEFORE_EFFECTS ||
                                            game.phase == TurnPhase.AMBUSH_BEFORE_COMBAT
                                    )
                }

                CardId.FORCETRANQUILLE -> {
                    tacticalCard.entryType == TacticalEntryType.AMBUSH &&
                            (
                                    game.phase == TurnPhase.AMBUSH_BEFORE_EFFECTS ||
                                            game.phase == TurnPhase.AMBUSH_BEFORE_COMBAT
                                    )
                }

                CardId.PERFIDE -> {
                    tacticalCard.entryType == TacticalEntryType.AMBUSH &&
                            (
                                    game.phase == TurnPhase.AMBUSH_BEFORE_EFFECTS ||
                                            game.phase == TurnPhase.AMBUSH_BEFORE_COMBAT
                                    )
                }

                CardId.TRAPPEUR -> {
                    tacticalCard.entryType == TacticalEntryType.PREPARATION
                }

                else -> false
            }
        }
    }

    private fun getPromptableTacticalCardIndices(
        game: GameState,
        owner: ChoiceOwner
    ): List<Int> {
        return getAvailableTacticalCardIndices(
            game = game,
            owner = owner
        )
    }


    private fun hasAvailableAmbushAction(
        game: GameState,
        owner: ChoiceOwner
    ): Boolean {

        val hasRuneAction =
            getAvailableRuneIdsForCurrentWindow(
                game = game,
                owner = owner
            ).isNotEmpty()

        val hasTacticalCardAction =
            getPromptableTacticalCardIndices(
                game = game,
                owner = owner
            ).isNotEmpty()

        val hasDiscardCardAction =
            TacticalActionManager.hasAvailableDiscardCardAction(
                game = game,
                owner = owner
            )

        val hasTokenAction =
            TacticalActionManager.hasAvailableTokenAction(
                game = game,
                owner = owner
            )


        return TacticalActionManager.hasAvailableAction(
            hasRuneAction = hasRuneAction,
            hasTacticalCardAction = hasTacticalCardAction,
            hasTokenAction = hasTokenAction,
            hasDiscardCardAction = hasDiscardCardAction
        )

    }


    private fun canActivateRune(
        game: GameState,
        owner: ChoiceOwner,
        runeId: String
    ): Boolean {
        // Une décision en attente doit être terminée
        // avant toute nouvelle activation tactique.
        if (game.pendingChoice != null) {
            return false
        }
        if (game.mode != "SOLO" && game.mode != "TRAINING") {
            return false
        }

        if (!isAmbushPhase(game.phase)) {
            return false
        }

        if (game.currentAmbushActor != owner) {
            return false
        }

        val availableRuneIds = when (owner) {
            ChoiceOwner.PLAYER -> game.playerAvailableRuneIds
            ChoiceOwner.OPPONENT -> game.opponentAvailableRuneIds
        }

        if (runeId !in availableRuneIds) {
            return false
        }

        val rune = SoloRuneCatalog.findById(runeId)
            ?: return false

        val currentWindow = getAmbushWindowForPhase(game.phase)
            ?: return false

        if (currentWindow !in rune.activationWindows) {
            return false
        }

        // Rune majeure IV : destruction d'une carte Embuscade / Préparation adverse.
        //
        // Règle des 5 cartes :
        // l'adversaire doit posséder au moins 6 cartes avant la destruction.
        //
        // Les fragments de rune ne sont PAS des cartes :
        // ils ne sont ni comptés dans cette règle, ni considérés comme des cibles.
        if (rune.effectType == SoloRuneEffectType.DESTROY_OPPONENT_AMBUSH_OR_PREPARATION) {
            val targetSide = if (owner == ChoiceOwner.PLAYER) {
                CardDestroyManager.Side.OPPONENT
            } else {
                CardDestroyManager.Side.PLAYER
            }

            if (CardDestroyManager.eligibleIndices(
                    game = game,
                    owner = targetSide,
                    zone = CardDestroyManager.Zone.AMBUSH,
                    cause = CardDestroyManager.Cause.OPPONENT_EFFECT
                ).isEmpty()
            ) {
                return false
            }
        }

        return true
    }

    private fun canActivateTacticalCard(
        game: GameState,
        owner: ChoiceOwner,
        tacticalCardIndex: Int
    ): Boolean {

        // Une décision en attente doit être terminée
        // avant toute nouvelle activation tactique.
        if (game.pendingChoice != null) {
            return false
        }
        if (!isAmbushPhase(game.phase)) {
            return false
        }

        if (game.currentAmbushActor != owner) {
            return false
        }

        val tacticalCards = when (owner) {
            ChoiceOwner.PLAYER -> game.playerAmbush
            ChoiceOwner.OPPONENT -> game.opponentAmbush
        }

        if (tacticalCardIndex !in tacticalCards.indices) {
            return false
        }

        return tacticalCardIndex in getAvailableTacticalCardIndices(
            game = game,
            owner = owner
        )
    }

    private fun consumeRune(
        game: GameState,
        owner: ChoiceOwner,
        runeId: String
    ): GameState {
        return when (owner) {
            ChoiceOwner.PLAYER -> game.copy(
                playerAvailableRuneIds =
                    game.playerAvailableRuneIds - runeId
            )

            ChoiceOwner.OPPONENT -> game.copy(
                opponentAvailableRuneIds =
                    game.opponentAvailableRuneIds - runeId
            )
        }
    }

    fun activateToken(
        gameId: String,
        owner: ChoiceOwner,
        tokenId: String,
        option: String? = null
    ): GameState? = withGameLock(gameId) {

        val game = games[gameId] ?: return@withGameLock null
        if (!TacticalActionManager.canUseDeclaredAction(game, owner)) {
            return@withGameLock game
        }

        // Vérifie que ce jeton est activable dans l'état actuel.
        val canActivate = when (tokenId) {
            TokenManager.TokenIds.EMBLEM ->
                TacticalActionManager.canActivateEmblem(
                    game = game,
                    owner = owner
                )

            else -> false
        }

        if (!canActivate) {
            return@withGameLock game
        }

        val updatedGame = TokenManager.activateToken(
            game = game,
            owner = owner,
            tokenId = tokenId,
            option = option
        )

        // Une activation valide consomme une occasion d'agir.
        // Si l'état est inchangé (option invalide, par exemple),
        // on ne transfère pas la priorité.
        if (updatedGame == game) {
            return@withGameLock game
        }

        val finalGame = if (updatedGame.isFinished) {
            updatedGame
        } else if (updatedGame.pendingChoice != null) {
            startAmbushActionResolutionTimer(
                game = updatedGame,
                owner = owner
            )
        } else {
            resumeAmbushAfterPendingChoice(
                game = updatedGame,
                owner = owner
            )
        }

        storeGameState(gameId, finalGame)
        finalGame
    }

    fun activateRune(
        gameId: String,
        owner: ChoiceOwner,
        runeId: String
    ): GameState? = withGameLock(gameId) {
        val game = games[gameId] ?: return@withGameLock null
        if (game.isFinished) return@withGameLock game


        // Le joueur doit avoir ouvert son menu Action
        // avant de pouvoir activer une rune tactique.
        if (!game.ambushActionMenuOpen) {
            return@withGameLock game
        }


        // Une rune ne peut pas être activée
        // après expiration du délai de résolution.
        val actionDeadline = game.phaseDeadlineAtMillis

        if (
            actionDeadline != null &&
            System.currentTimeMillis() >= actionDeadline
        ) {
            return@withGameLock game
        }



        if (!canActivateRune(
                game = game,
                owner = owner,
                runeId = runeId
            )
        ) {
            return@withGameLock game
        }

        val rune = SoloRuneCatalog.findById(runeId)
            ?: return@withGameLock game

        val consumedGame = consumeRune(
            game = game,
            owner = owner,
            runeId = runeId
        )

        var updatedGame = applyRuneEffect(
            game = consumedGame,
            owner = owner,
            rune = rune
        )

        updatedGame = if (updatedGame.isFinished) {
            updatedGame
        } else if (updatedGame.pendingChoice != null) {
            startAmbushActionResolutionTimer(
                game = updatedGame,
                owner = owner
            )
        } else {
            resumeAmbushAfterPendingChoice(
                game = updatedGame,
                owner = owner
            )
        }

        storeGameState(gameId, updatedGame)
        updatedGame
    }

    fun activateTacticalCard(
        gameId: String,
        owner: ChoiceOwner,
        tacticalCardIndex: Int
    ): GameState? = withGameLock(gameId) {
        val game = games[gameId] ?: return@withGameLock null
        if (game.isFinished) return@withGameLock game


        // Une carte tactique ne peut être activée
        // qu'après ouverture du menu Action.
        if (!game.ambushActionMenuOpen) {
            return@withGameLock game
        }


        // Refuser une activation arrivée après la fin
        // du délai de résolution de l'action.
        // En Solo / Training, une deadline null est autorisée.
        val actionDeadline = game.phaseDeadlineAtMillis

        if (
            actionDeadline != null &&
            System.currentTimeMillis() >= actionDeadline
        ) {
            return@withGameLock game
        }



        if (!canActivateTacticalCard(
                game = game,
                owner = owner,
                tacticalCardIndex = tacticalCardIndex
            )
        ) {
            return@withGameLock game
        }

        val tacticalCards = when (owner) {
            ChoiceOwner.PLAYER -> game.playerAmbush
            ChoiceOwner.OPPONENT -> game.opponentAmbush
        }

        val tacticalCard = tacticalCards[tacticalCardIndex]

        fun recordReturn(discardedGame: GameState, additionalDiscard: List<Card> = emptyList()): GameState =
            CardMovementEventManager.recordTacticalReturn(
                before = game,
                after = discardedGame,
                owner = owner,
                indices = listOf(tacticalCardIndex),
                additionalDiscard = additionalDiscard
            )

        var updatedGame = when (tacticalCard.card.id) {

            CardId.MOUCHERON -> {

                val discardedGame = when (owner) {
                    ChoiceOwner.PLAYER -> game.copy(
                        playerAmbush = game.playerAmbush.filterIndexed { index, _ ->
                            index != tacticalCardIndex
                        },
                        playerDiscard = game.playerDiscard + tacticalCard.card
                    )

                    ChoiceOwner.OPPONENT -> game.copy(
                        opponentAmbush = game.opponentAmbush.filterIndexed { index, _ ->
                            index != tacticalCardIndex
                        },
                        opponentDiscard = game.opponentDiscard + tacticalCard.card
                    )
                }

                recordReturn(discardedGame).copy(
                    pendingChoice = PendingChoice(
                        type = "MOUCHERON_ACTION_CHOICE",
                        cardId = CardId.MOUCHERON.name,
                        options = listOf(
                            "SCRY",
                            "HEADS",
                            "TAILS"
                        ),
                        message = "Moucheron : choisissez une action",
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.CANONNIER -> {
                game.copy(
                    pendingChoice = PendingChoice(
                        type = "CANONNIER_ACTION_CHOICE",
                        cardId = CardId.CANONNIER.name,
                        options = CardEffectManager.getCanonnierAvailableOptions(
                            game = game,
                            owner = owner
                        ) + "PASS",
                        message = "Canonnier : choisissez une action",
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.MUSICIEN -> {
                val discardedGame = when (owner) {
                    ChoiceOwner.PLAYER -> {
                        game.copy(
                            playerAmbush = game.playerAmbush.filterIndexed { index, _ ->
                                index != tacticalCardIndex
                            },
                            playerDiscard = game.playerDiscard + tacticalCard.card,
                            infoMessage = null
                        )
                    }

                    ChoiceOwner.OPPONENT -> {
                        game.copy(
                            opponentAmbush = game.opponentAmbush.filterIndexed { index, _ ->
                                index != tacticalCardIndex
                            },
                            opponentDiscard = game.opponentDiscard + tacticalCard.card,
                            infoMessage = null
                        )
                    }
                }

                ResourceManager.gainGold(
                    game = recordReturn(discardedGame),
                    target = owner,
                    amount = 1,
                    origin = ResourceEventOrigin(
                        kind = ResourceEventSourceKind.CARD,
                        owner = owner,
                        cardId = CardId.MUSICIEN
                    )
                )
            }

            CardId.REINEARAIGNEE -> {
                val spiderEgg = CardCatalog.getCard(CardId.OEUFDARAIGNEE)

                val discardedGame = when (owner) {
                    ChoiceOwner.PLAYER -> {
                        game.copy(
                            playerAmbush =
                                game.playerAmbush.filterIndexed { index, _ ->
                                    index != tacticalCardIndex
                                },

                            playerDiscard =
                                game.playerDiscard + tacticalCard.card + spiderEgg,

                            infoMessage = null
                        )
                    }

                    ChoiceOwner.OPPONENT -> {
                        game.copy(
                            opponentAmbush =
                                game.opponentAmbush.filterIndexed { index, _ ->
                                    index != tacticalCardIndex
                                },

                            opponentDiscard =
                                game.opponentDiscard + tacticalCard.card + spiderEgg,

                            infoMessage = null
                        )
                    }
                }
                recordReturn(discardedGame, listOf(spiderEgg))
            }

            CardId.PALADIN -> {
                val discardedGame = when (owner) {
                    ChoiceOwner.PLAYER -> game.copy(
                        playerAmbush = game.playerAmbush.filterIndexed { index, _ ->
                            index != tacticalCardIndex
                        },
                        playerDiscard = game.playerDiscard + tacticalCard.card,
                        infoMessage = null
                    )

                    ChoiceOwner.OPPONENT -> game.copy(
                        opponentAmbush = game.opponentAmbush.filterIndexed { index, _ ->
                            index != tacticalCardIndex
                        },
                        opponentDiscard = game.opponentDiscard + tacticalCard.card,
                        infoMessage = null
                    )
                }

                DamageManager.activatePaladinProtection(
                    game = recordReturn(discardedGame),
                    owner = owner
                ).game
            }

            CardId.PERFIDE -> {
                val discardedGame = when (owner) {
                    ChoiceOwner.PLAYER -> {
                        game.copy(
                            opponentCurrentCardPowerBonus =
                                game.opponentCurrentCardPowerBonus - 2,

                            playerAmbush =
                                game.playerAmbush.filterIndexed { index, _ ->
                                    index != tacticalCardIndex
                                },

                            playerDiscard =
                                game.playerDiscard + tacticalCard.card,

                            infoMessage = null
                        )
                    }

                    ChoiceOwner.OPPONENT -> {
                        game.copy(
                            playerCurrentCardPowerBonus =
                                game.playerCurrentCardPowerBonus - 2,

                            opponentAmbush =
                                game.opponentAmbush.filterIndexed { index, _ ->
                                    index != tacticalCardIndex
                                },

                            opponentDiscard =
                                game.opponentDiscard + tacticalCard.card,

                            infoMessage = null
                        )
                    }
                }
                recordReturn(discardedGame)
            }

            CardId.FORCETRANQUILLE -> {
                val discardedGame = when (owner) {
                    ChoiceOwner.PLAYER -> {
                        game.copy(
                            playerCurrentCardPowerBonus =
                                game.playerCurrentCardPowerBonus + 2,

                            playerAmbush =
                                game.playerAmbush.filterIndexed { index, _ ->
                                    index != tacticalCardIndex
                                },

                            playerDiscard =
                                game.playerDiscard + tacticalCard.card,

                            infoMessage = null
                        )
                    }

                    ChoiceOwner.OPPONENT -> {
                        game.copy(
                            opponentCurrentCardPowerBonus =
                                game.opponentCurrentCardPowerBonus + 2,

                            opponentAmbush =
                                game.opponentAmbush.filterIndexed { index, _ ->
                                    index != tacticalCardIndex
                                },

                            opponentDiscard =
                                game.opponentDiscard + tacticalCard.card,

                            infoMessage = null
                        )
                    }
                }
                recordReturn(discardedGame)
            }

            CardId.TRAPPEUR -> {
                game.copy(
                    pendingChoice = PendingChoice(
                        type = "TRAPPEUR_ACTION_CHOICE",
                        cardId = CardId.TRAPPEUR.name,
                        options = listOf(
                            "COUNTER",
                            "DEBUSQUER",
                            "PASS"
                        ),
                        message = "Trappeur : choisissez une action",
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            else -> game
        }

        if (updatedGame.isFinished) {
            storeGameState(gameId, updatedGame)
            return@withGameLock updatedGame
        }

        if (updatedGame.pendingChoice != null) {
            // L'action a été déclarée et attend un choix.
            // On démarre le délai de résolution de 10 ou 5 secondes.
            updatedGame = startAmbushActionResolutionTimer(
                game = updatedGame,
                owner = owner
            )
        } else {
            // Action instantanée : on poursuit la fenêtre tactique.
            updatedGame = resumeAmbushAfterPendingChoice(
                game = updatedGame,
                owner = owner
            )
        }

        storeGameState(gameId, updatedGame)
        updatedGame
    }

    private fun applyRuneEffect(
        game: GameState,
        owner: ChoiceOwner,
        rune: SoloRuneDefinition
    ): GameState {
        val origin = ResourceEventOrigin(
            kind = ResourceEventSourceKind.RUNE,
            owner = owner,
            runeId = rune.id
        )
        return when (rune.effectType) {

            SoloRuneEffectType.CURRENT_CARD_POWER_BONUS -> {
                when (owner) {
                    ChoiceOwner.PLAYER -> game.copy(
                        playerCurrentCardPowerBonus =
                            game.playerCurrentCardPowerBonus + rune.value
                    )

                    ChoiceOwner.OPPONENT -> game.copy(
                        opponentCurrentCardPowerBonus =
                            game.opponentCurrentCardPowerBonus + rune.value
                    )
                }
            }

            SoloRuneEffectType.GAIN_GOLD_AND_SCRY -> {
                val gameWithGold = ResourceManager.gainGold(
                    game = game,
                    target = owner,
                    amount = 1,
                    origin = origin
                )
                if (gameWithGold.isFinished) return gameWithGold

                CardEffectManager.startScry(
                    game = gameWithGold,
                    sourceId = rune.id,
                    resolver = owner,
                    target = owner,
                    amount = rune.value,
                    completionContext = ScryCompletionContext.AMBUSH,
                    canDiscardViewedCards = true
                )
            }

            SoloRuneEffectType.GAIN_GOLD -> {
                ResourceManager.gainGold(
                    game = game,
                    target = owner,
                    amount = rune.value,
                    origin = origin
                )
            }

            SoloRuneEffectType.BLOCK_OPPONENT_CARD_EFFECT -> {
                when (owner) {
                    ChoiceOwner.PLAYER -> game.copy(
                        opponentCardEffectsBlockedByAmbush = true
                    )

                    ChoiceOwner.OPPONENT -> game.copy(
                        playerCardEffectsBlockedByAmbush = true
                    )
                }
            }

            SoloRuneEffectType.HEAL -> {
                ResourceManager.heal(
                    game = game,
                    target = owner,
                    amount = rune.value,
                    origin = origin
                )
            }

            SoloRuneEffectType.GIVE_BURN_AND_DISEASE -> {
                val target = oppositeOwner(owner)

                var updatedGame = CardEffectManager.addBurnToken(
                    game = game,
                    target = target,
                    origin = origin
                )

                updatedGame = CardEffectManager.addDiseaseToken(
                    game = updatedGame,
                    target = target,
                    origin = origin
                )

                updatedGame
            }

            SoloRuneEffectType.OPPONENT_LOSE_GOLD_AND_DARK_SCRY -> {
                val target = oppositeOwner(owner)

                // L'adversaire perd 1 Or.
                // On ne descend jamais sous 0.
                val gameAfterGoldLoss = ResourceManager.loseGold(
                    game = game,
                    target = target,
                    amount = 1,
                    origin = origin
                )
                if (gameAfterGoldLoss.isFinished) return gameAfterGoldLoss

                // Scrutage sombre :
                // le propriétaire de la rune prend les décisions,
                // mais regarde/manipule les cartes du deck adverse.
                CardEffectManager.startScry(
                    game = gameAfterGoldLoss,
                    sourceId = rune.id,
                    resolver = owner,
                    target = target,
                    amount = rune.value,
                    completionContext = ScryCompletionContext.AMBUSH,
                    canDiscardViewedCards = true
                )
            }

            SoloRuneEffectType.DESTROY_OPPONENT_AMBUSH_OR_PREPARATION -> {
                val targetSide = if (owner == ChoiceOwner.PLAYER) {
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

                if (eligibleIndices.isEmpty()) {
                    game
                } else {
                    game.copy(
                        pendingChoice = PendingChoice(
                            type = "RUNE_DESTROY_OPPONENT_AMBUSH",
                            cardId = rune.id,
                            options = eligibleIndices.map { index -> "AMBUSH:$index" },
                            message = "Choisissez une carte Embuscade ou Préparation adverse à détruire.",
                            owner = owner
                        ),
                        infoMessage = null
                    )
                }
            }
        }
    }


    private fun isPvpMode(game: GameState): Boolean {
        return PhaseManager.isPvpMode(game)
    }

    private fun isSeasonMercenary(card: Card): Boolean {
        return card.faction == CardFaction.MERCENARY
    }


    private fun isAmbushPhase(phase: TurnPhase): Boolean {
        return PhaseManager.isTacticalWindow(phase)
    }


    /**
     * Entrée de la phase REVEAL : résoudre les pioches une seule fois,
     * puis laisser un temps de lecture. La deadline ne déclenche que la
     * SORTIE de la phase une fois que sa résolution est acquise.
     * Le résultat est publié sous le verrou de l'action appelante.
     */
    private fun resolveRevealPhase(enteringGame: GameState): GameState {
        if (enteringGame.isFinished ||
            enteringGame.phase != TurnPhase.REVEAL ||
            enteringGame.phaseExecutionStatus == PhaseExecutionStatus.RESOLVED
        ) return enteringGame

        val game = addLog(
            game = enteringGame,
            key = "TURN_START",
            params = mapOf("turn" to enteringGame.turnNumber.toString())
        )

        var playerDeck = game.playerDeck
        var opponentDeck = game.opponentDeck
        var playerDiscard = game.playerDiscard
        var opponentDiscard = game.opponentDiscard

        // sécurité : si d’anciennes cartes révélées traînent, on les range
        game.lastPlayerCard?.let { playerDiscard = playerDiscard + it }
        game.lastOpponentCard?.let { opponentDiscard = opponentDiscard + it }

        var recycleGame = game.copy(
            playerDeck = playerDeck,
            opponentDeck = opponentDeck,
            playerDiscard = playerDiscard,
            opponentDiscard = opponentDiscard,
            lastPlayerCard = null,
            lastOpponentCard = null
        )

        recycleGame = CardMovementEventManager.recordRevealedDiscards(
            before = game,
            after = recycleGame,
            playerDiscarded = game.lastPlayerCard,
            opponentDiscarded = game.lastOpponentCard
        )

        recycleGame = DeckManager.reshuffleBothDiscardsIntoDecksIfNeeded(
            game = recycleGame
        )
        if (recycleGame.isFinished) {
            // L'appelant enregistre l'état terminal sous son verrou.
            return recycleGame
        }

        playerDeck = recycleGame.playerDeck
        opponentDeck = recycleGame.opponentDeck
        playerDiscard = recycleGame.playerDiscard
        opponentDiscard = recycleGame.opponentDiscard

        val playerCard = playerDeck.firstOrNull()
        val opponentCard = opponentDeck.firstOrNull()

        val beforeUnique = recycleGame
        var uniqueResolution: UniqueRevealResolution? = null
        if (playerCard != null || opponentCard != null) {
            val resolvedUnique = resolveUniqueOnReveal(
                game = recycleGame,
                revealedCards = listOfNotNull(
                    playerCard,
                    opponentCard
                )
            )
            uniqueResolution = resolvedUnique
            recycleGame = resolvedUnique.game

            playerDiscard = recycleGame.playerDiscard
            opponentDiscard = recycleGame.opponentDiscard
        }

        // -------------------------------------------------
        // EFFETS DE PRÉDICTION SUR LA PROCHAINE RÉVÉLATION
        // Exemple : Le Maître des Carnages
        // -------------------------------------------------
        val playerPredictionEffect = game.playerNextRevealPredictionEffect
        val opponentPredictionEffect = game.opponentNextRevealPredictionEffect

        val playerGetsPredictionBonus =
            playerCard != null &&
                    playerPredictionEffect != null &&
                    playerPredictionEffect.predictedCardName ==
                    CardEffectManager.normalizePredictionCardId(playerCard.id).name

        val opponentGetsPredictionBonus =
            opponentCard != null &&
                    opponentPredictionEffect != null &&
                    opponentPredictionEffect.predictedCardName ==
                    CardEffectManager.normalizePredictionCardId(opponentCard.id).name

        val playerPredictionPowerBonus =
            if (playerGetsPredictionBonus) playerPredictionEffect?.powerBonusOnMatch ?: 0 else 0

        val opponentPredictionPowerBonus =
            if (opponentGetsPredictionBonus) opponentPredictionEffect?.powerBonusOnMatch ?: 0 else 0


        val resolvedGame = if (playerCard == null || opponentCard == null) {
            recycleGame.copy(
                playerDeck = playerDeck,
                opponentDeck = opponentDeck,
                playerDiscard = playerDiscard,
                opponentDiscard = opponentDiscard,
                lastPlayerCard = null,
                lastOpponentCard = null,
                playerEffectResolved = false,
                opponentEffectResolved = false,
                infoMessage = "Impossible de révéler les cartes"
            )
        } else {
            val revealedGame = recycleGame.copy(
                playerDeck = playerDeck.drop(1),
                opponentDeck = opponentDeck.drop(1),
                playerDiscard = playerDiscard,
                opponentDiscard = opponentDiscard,
                lastPlayerCard = playerCard,
                lastOpponentCard = opponentCard,

                playerEnragePurchasedOptions = emptySet(),
                opponentEnragePurchasedOptions = emptySet(),

                playerEnrageCombatDamage = 1,
                opponentEnrageCombatDamage = 1,

                playerDisplayedTurnCard = playerCard,
                opponentDisplayedTurnCard = opponentCard,

                playerCurrentCardPowerBonus = game.playerNextCardPowerBonus + playerPredictionPowerBonus,
                opponentCurrentCardPowerBonus = game.opponentNextCardPowerBonus + opponentPredictionPowerBonus,

                playerCurrentCardDamageBonus = game.playerNextCardDamageBonus,
                opponentCurrentCardDamageBonus = game.opponentNextCardDamageBonus,

                // VENIMEUX — transfert des bonus à la carte révélée
                playerCurrentCardVenomousBonus = game.playerNextCardVenomousBonus,
                opponentCurrentCardVenomousBonus = game.opponentNextCardVenomousBonus,

                playerCurrentCardHasBruteBonus = game.playerNextCardHasBrute,
                opponentCurrentCardHasBruteBonus = game.opponentNextCardHasBrute,

                playerNextCardPowerBonus = 0,
                opponentNextCardPowerBonus = 0,

                playerNextCardDamageBonus = 0,
                opponentNextCardDamageBonus = 0,

                // VENIMEUX — bonus consommés lors de la révélation
                playerNextCardVenomousBonus = 0,
                opponentNextCardVenomousBonus = 0,

                playerNextCardHasBrute = false,
                opponentNextCardHasBrute = false,

                // L'effet de prédiction ne dure qu'une seule révélation.
                // Bonne ou mauvaise prédiction : il disparaît après cette révélation.
                playerNextRevealPredictionEffect = null,
                opponentNextRevealPredictionEffect = null,

                playerEffectResolved = false,
                opponentEffectResolved = false,

                playerAbilitiesBlocked = false,
                opponentAbilitiesBlocked = false,

                playerCardEffectsBlockedByAmbush = false,
                opponentCardEffectsBlockedByAmbush = false,

                playerPostCombatSacrificeHandled = false,
                opponentPostCombatSacrificeHandled = false,

                // VENIMEUX — nouveau combat, nouveaux déclenchements possibles
                playerPostCombatVenomousHandled = false,
                opponentPostCombatVenomousHandled = false,

                // POST-COMBAT — nouveaux effets automatiques à résoudre
                playerPostCombatCardEffectResolved = false,
                opponentPostCombatCardEffectResolved = false,

                playerPostCombatEffectProgress = null,
                opponentPostCombatEffectProgress = null,

                postCombatResolutionOrder = null,

                playerDiscardReplacementCardId = null,
                opponentDiscardReplacementCardId = null,

                combatResult = CombatResult(),
                combatCancelledByDodge = false
            )

            CardMovementEventManager.recordReveal(
                before = recycleGame,
                after = revealedGame
            )
        }

        // UNIQUE reste résolu exactement au même moment côté moteur.
        // Pour la présentation, montrer d'abord la carte qui déclenche
        // le retour tactique, puis le déplacement qu'elle provoque.
        val withUniqueEvents = uniqueResolution?.let { unique ->
            CardMovementEventManager.recordTacticalReturns(
                before = beforeUnique,
                after = resolvedGame,
                playerIndices = unique.playerIndices,
                opponentIndices = unique.opponentIndices
            )
        } ?: resolvedGame

        // Le délai de lecture commence APRÈS la pioche/mélange.
        // En cas de pioche impossible, ne pas avancer vers les effets ;
        // l'ancien comportement de tentative est conservé, sans boucle rapide.
        val presentedGame = withUniqueEvents.copy(
            phaseExecutionStatus = if (playerCard != null && opponentCard != null) {
                PhaseExecutionStatus.RESOLVED
            } else PhaseExecutionStatus.NOT_STARTED,
            phaseDeadlineAtMillis = PhaseManager.deadlineFrom(
                nowMillis = System.currentTimeMillis(),
                durationMillis = PhaseManager.displayDurationMillis(TurnPhase.REVEAL)
            )
        )

        debugPower(presentedGame, "REVEAL")
        return presentedGame
    }

    private fun advancePastAmbushWindow(game: GameState): GameState {
        if (game.isFinished) return game
        val clearedGame = clearAmbushWindowState(game)

        return when (game.phase) {
            TurnPhase.AMBUSH_BEFORE_REVEAL -> {
                resolveRevealPhase(
                    enterPhase(
                        game = clearedGame,
                        phase = TurnPhase.REVEAL
                    )
                )
            }

            TurnPhase.AMBUSH_BEFORE_EFFECTS -> {
                enterPhase(
                    game = clearedGame,
                    phase = TurnPhase.EFFECTS
                )
            }

            TurnPhase.AMBUSH_BEFORE_COMBAT -> {
                enterPhase(
                    game = clearedGame,
                    phase = TurnPhase.COMBAT
                )
            }

            TurnPhase.AMBUSH_BEFORE_POST_COMBAT -> {
                enterPhase(
                    game = clearedGame,
                    phase = TurnPhase.POST_COMBAT
                )
            }

            TurnPhase.AMBUSH_BEFORE_SHOP -> {
                startShopResolution(
                    clearedGame.copy(
                        infoMessage = null
                    )
                )
            }

            else -> clearedGame
        }
    }

    fun heartbeat(
        gameId: String,
        userId: Int
    ): GameState? = withGameLock(gameId) {

        val game = games[gameId] ?: return@withGameLock null

        if (game.isFinished) {
            return@withGameLock game
        }

        val now = System.currentTimeMillis()

        val updatedGame = when (userId) {
            game.playerUserId -> game.copy(
                playerLastSeenAtMillis = now
            )

            game.opponentUserId -> game.copy(
                opponentLastSeenAtMillis = now
            )

            else -> game.copy(
                infoMessage = "Joueur non autorisé pour cette partie"
            )
        }

        storeGameState(gameId, updatedGame)
        updatedGame
    }

    private fun addLog(
        game: GameState,
        key: String,
        params: Map<String, String> = emptyMap()
    ): GameState {
        val newEntry = GameLogEntry(
            turnNumber = game.turnNumber,
            key = key,
            params = params
        )

        return game.copy(
            logEntries = game.logEntries + newEntry
        )
    }

    fun applyConnectionTimeoutIfNeeded(
        gameId: String,
        checkingUserId: Int
    ): GameState? = withGameLock(gameId) {
        val game = games[gameId] ?: return@withGameLock null

        if (game.isFinished) return@withGameLock game
        if (!shouldRecordCompetitiveResult(game)) return@withGameLock game

        val now = System.currentTimeMillis()

        val isCheckingPlayer = checkingUserId == game.playerUserId
        val isCheckingOpponent = checkingUserId == game.opponentUserId

        if (!isCheckingPlayer && !isCheckingOpponent) {
            return@withGameLock game.copy(
                infoMessage = "Joueur non autorisé pour cette partie"
            )
        }

        val expiredGame = applyShopDeadlineIfNeeded(game)

        if (expiredGame != game) {
            storeGameState(gameId, expiredGame)

            return@withGameLock advanceUntilDecision(
                gameId = gameId,
                isPlayer = isCheckingPlayer
            )
        }

        val opponentLastSeen = if (isCheckingPlayer) {
            game.opponentLastSeenAtMillis
        } else {
            game.playerLastSeenAtMillis
        }

        if (opponentLastSeen == null) {
            return@withGameLock game
        }

        val elapsed = now - opponentLastSeen

        if (elapsed < FORFEIT_TIMEOUT_MILLIS) {
            return@withGameLock game
        }

        val result = if (isCheckingPlayer) {
            "WIN" // l'adversaire a disparu, player gagne
        } else {
            "LOSS" // l'adversaire est le player, donc player perd
        }

        val finishedGame = game.copy(
            isFinished = true,
            resultStatus = GameResultStatus.PENDING,
            result = result,
            endReason = GameEndReason.DISCONNECTION,
            finishedAtMillis = now,
            loserHpBeforeForcedDefeat = if (isCheckingPlayer) {
                game.opponentHp
            } else {
                game.playerHp
            },
            phase = TurnPhase.POST_COMBAT,
            pendingChoice = null,
            activeScryState = null,
            infoMessage = "Victoire par forfait : adversaire déconnecté."
        )

        val eventGame = GameplayEventManager.recordFinished(
            game = finishedGame,
            phase = game.phase
        )

        storeGameState(gameId, eventGame)

        eventGame
    }

    private fun isAiControlledOpponent(game: GameState): Boolean {
        return when (game.mode) {
            "TRAINING" -> true
            "SOLO" -> true
            else -> false
        }
    }

    private fun shouldRecordCompetitiveResult(game: GameState): Boolean {
        return game.mode in listOf(
            "DUEL",
            "RANKED",
            "SEASON"
        )
    }

    /**
     * Enregistre un état sous le verrou de la partie.
     * Toute première transition vers un résultat terminal déclenche le
     * traitement existant des récompenses, quelle que soit l'action d'origine.
     * La création et la mise à jour asynchrone des récompenses restent distinctes.
     */
    private fun storeGameState(gameId: String, game: GameState) {
        val previousGame = games.put(gameId, game)
        if (previousGame?.isFinished == false && game.isFinished) {
            submitGameResult(game)
        }
    }

    private fun submitGameResult(game: GameState) {

        if (!game.isFinished) return

        if (game.resultStatus != GameResultStatus.PENDING) return

        GameResultProcessingManager.submit(
            scope = resultProcessingScope,
            game = game,
            onCompleted = { outcome ->

                withGameLock(game.gameId) {

                    val currentGame = games[game.gameId]

                    if (
                        currentGame != null &&
                        currentGame.isFinished &&
                        currentGame.resultStatus ==
                        GameResultStatus.PENDING
                    ) {

                        val processingResult = outcome.result

                        val pvpResult = processingResult?.pvpResult
                        val pveResult = processingResult?.pveResult
                        val soloReward = pveResult?.soloReward

                        val recordedGame = currentGame.copy(
                            resultStatus = outcome.status,

                            playerXpReward =
                                pvpResult?.playerReward?.xp ?: pveResult?.xp,

                            opponentXpReward =
                                pvpResult?.opponentReward?.xp,

                            playerEloChange =
                                pvpResult?.playerReward?.elo,

                            opponentEloChange =
                                pvpResult?.opponentReward?.elo,

                            soloRewardGranted =
                                soloReward?.rewardGranted ?: false,

                            soloRewardGems = soloReward?.gems ?: 0,
                            soloRewardDust = soloReward?.dust ?: 0,

                            soloRewardRuneIds =
                                soloReward?.runeIds.orEmpty(),

                            soloRewardCardIds =
                                soloReward?.cardIds.orEmpty(),

                            soloRewardTitleIds =
                                soloReward?.titleIds.orEmpty(),

                            soloRewardAvatarIds =
                                soloReward?.avatarIds.orEmpty(),

                            soloRewardSkinIds =
                                soloReward?.skinIds.orEmpty()
                        )

                        games[game.gameId] = recordedGame
                    }
                }
            }
        )
    }

    private fun chooseRandomShopTargetCardId(
        game: GameState,
        excludeCardId: String? = null
    ): String? {
        return game.shopEntries
            .filter { entry ->
                entry.copiesRemaining > 0 &&
                        entry.card.id.name != excludeCardId
            }
            .randomOrNull()
            ?.card
            ?.id
            ?.name
    }


    private fun resolveAiPendingChoiceIfNeeded(game: GameState): GameState {
        if (game.isFinished) return game
        var workingGame = game
        var resolutionCount = 0
        val maxResolutions = 50

        while (true) {
            if (workingGame.isFinished) return workingGame
            val pendingChoice = workingGame.pendingChoice ?: return workingGame

            if (pendingChoice.owner != ChoiceOwner.OPPONENT) {
                return workingGame
            }

            if (!isAiControlledOpponent(workingGame)) {
                return workingGame
            }

            if (resolutionCount >= maxResolutions) {
                System.err.println(
                    "ERREUR IA : limite de résolutions atteinte. " +
                            "Type=${pendingChoice.type}, " +
                            "Carte=${pendingChoice.cardId}"
                )

                return workingGame.copy(
                    infoMessage = "Erreur IA : limite de résolutions atteinte"
                )
            }

            val aiChoice = AiPendingChoiceManager.chooseOption(workingGame)
                ?: return workingGame.copy(
                    infoMessage = "Aucun choix IA disponible"
                )

            val resolvedGame = CardEffectManager.resolvePendingChoice(
                workingGame,
                aiChoice
            )

            // Un message d'erreur seul ne constitue pas une progression.
            if (
                resolvedGame.copy(infoMessage = null) ==
                workingGame.copy(infoMessage = null)
            ) {
                System.err.println(
                    "ERREUR IA : choix sans progression. " +
                            "Type=${pendingChoice.type}, " +
                            "Carte=${pendingChoice.cardId}, " +
                            "Option=$aiChoice, " +
                            "Message=${resolvedGame.infoMessage}"
                )

                return resolvedGame.copy(
                    infoMessage = "Erreur IA : choix bloqué ($aiChoice)"
                )
            }

            workingGame = resolvedGame
            resolutionCount++
        }
    }

    private fun hasReachedPurchaseLimit(
        game: GameState,
        card: Card,
        isPlayer: Boolean
    ): Boolean {
        if (game.tavernType == TavernType.INDIVIDUAL) {
            // TODO (LÉGENDAIRE) : interdire le recrutement
            // d'une carte légendaire si le joueur en possède
            // déjà une dans son circuit de combat.
            return false
        }

        val limit = card.purchaseLimit ?: return false

        val purchasedMap = if (isPlayer) {
            game.playerPurchasedCardCounts
        } else {
            game.opponentPurchasedCardCounts
        }

        val alreadyBought = purchasedMap[card.id.name] ?: 0

        return alreadyBought >= limit
    }

    private fun incrementPurchaseCount(
        game: GameState,
        cardId: String,
        isPlayer: Boolean
    ): GameState {
        val currentMap = if (isPlayer) {
            game.playerPurchasedCardCounts
        } else {
            game.opponentPurchasedCardCounts
        }

        val currentCount = currentMap[cardId] ?: 0
        val updatedMap = currentMap + (cardId to (currentCount + 1))

        return if (isPlayer) {
            game.copy(playerPurchasedCardCounts = updatedMap)
        } else {
            game.copy(opponentPurchasedCardCounts = updatedMap)
        }
    }

    private fun getShopEntryByCardId(
        game: GameState,
        cardId: String
    ): ShopEntry? {
        return game.shopEntries.find { it.card.id.name == cardId }
    }

    private fun determineShopPriorityPlayerFirst(game: GameState): Boolean {
        return when {
            game.playerHp < game.opponentHp -> true
            game.opponentHp < game.playerHp -> false

            game.playerGold < game.opponentGold -> true
            game.opponentGold < game.playerGold -> false

            else -> (0..1).random() == 0
        }
    }

    private fun determineAmbushPriorityPlayerFirst(game: GameState): Boolean {
        return when {
            game.playerHp < game.opponentHp -> true
            game.opponentHp < game.playerHp -> false

            game.playerGold < game.opponentGold -> true
            game.opponentGold < game.playerGold -> false

            else -> (0..1).random() == 0
        }
    }

    fun getEffectiveShopPurchaseCost(
        game: GameState,
        baseCost: Int,
        isPlayer: Boolean
    ): Int {
        val buyerAmbush = if (isPlayer) {
            game.playerAmbush
        } else {
            game.opponentAmbush
        }

        val opponentAmbush = if (isPlayer) {
            game.opponentAmbush
        } else {
            game.playerAmbush
        }

        val sultanCount = buyerAmbush.count {
            it.card.id == CardId.SULTAN
        }

        val batardCount = opponentAmbush.count {
            it.card.id == CardId.BATARD
        }

        return (baseCost - 2 * sultanCount + 2 * batardCount)
            .coerceAtLeast(0)
    }

    private fun consumeShopCostAmbushCards(
        game: GameState,
        isPlayer: Boolean
    ): GameState {
        val playerConsumedCardId = if (isPlayer) {
            CardId.SULTAN
        } else {
            CardId.BATARD
        }

        val opponentConsumedCardId = if (isPlayer) {
            CardId.BATARD
        } else {
            CardId.SULTAN
        }

        val playerConsumedCards = game.playerAmbush.filter {
            it.card.id == playerConsumedCardId
        }

        val opponentConsumedCards = game.opponentAmbush.filter {
            it.card.id == opponentConsumedCardId
        }

        val discardedGame = game.copy(
            playerAmbush = game.playerAmbush.filterNot {
                it.card.id == playerConsumedCardId
            },
            opponentAmbush = game.opponentAmbush.filterNot {
                it.card.id == opponentConsumedCardId
            },
            playerDiscard = game.playerDiscard + playerConsumedCards.map { it.card },
            opponentDiscard = game.opponentDiscard + opponentConsumedCards.map { it.card }
        )
        return CardMovementEventManager.recordTacticalReturns(
            before = game,
            after = discardedGame,
            playerIndices = game.playerAmbush.indices.filter { game.playerAmbush[it].card.id == playerConsumedCardId },
            opponentIndices = game.opponentAmbush.indices.filter { game.opponentAmbush[it].card.id == opponentConsumedCardId }
        )
    }

    private fun getShopPurchaseEntry(
        game: GameState,
        cardId: String,
        isPlayer: Boolean,
        slotIndex: Int?
    ): ShopEntry? {

        if (game.tavernType == TavernType.SHARED) {
            return getShopEntryByCardId(game, cardId)
        }

        val tavern = if (isPlayer) {
            game.playerTavern
        } else {
            game.opponentTavern
        }

        if (tavern == null || slotIndex == null) {
            return null
        }

        val card = IndividualTavernManager.getAvailableCard(
            tavern = tavern,
            slotIndex = slotIndex
        ) ?: return null

        if (card.id.name != cardId) {
            return null
        }

        return ShopEntry(
            card = card,
            copiesRemaining = 1
        )
    }

    private fun evaluatePendingShopPurchaseStatus(
        game: GameState,
        cardId: String?,
        isPlayer: Boolean,
        slotIndex: Int? = if (isPlayer) {
            game.playerPendingShopPurchaseSlotIndex
        } else {
            game.opponentPendingShopPurchaseSlotIndex
        }
    ): ShopPurchaseStatus {

        if (cardId == null) {
            return ShopPurchaseStatus.NONE
        }

        val entry = getShopPurchaseEntry(
            game = game,
            cardId = cardId,
            isPlayer = isPlayer,
            slotIndex = slotIndex
        ) ?: return ShopPurchaseStatus.INVALID_OUT_OF_STOCK

        val ownerGold = if (isPlayer) {
            game.playerGold
        } else {
            game.opponentGold
        }

        val effectiveCost = getEffectiveShopPurchaseCost(
            game = game,
            baseCost = entry.card.cost,
            isPlayer = isPlayer
        )

        return when {
            entry.copiesRemaining <= 0 ->
                ShopPurchaseStatus.INVALID_OUT_OF_STOCK

            hasReachedPurchaseLimit(game, entry.card, isPlayer) ->
                ShopPurchaseStatus.INVALID_LIMIT_REACHED

            ownerGold < effectiveCost ->
                ShopPurchaseStatus.WAITING_FOR_GOLD

            else ->
                ShopPurchaseStatus.ACCEPTED_WAITING_OPPONENT
        }
    }

    private fun clearShopStateForNewRound(game: GameState): GameState {
        return game.copy(
            playerShopStatus = ShopPurchaseStatus.NONE,
            opponentShopStatus = ShopPurchaseStatus.NONE,
            shopPriorityPlayerFirst = null,
            currentShopBuyerIsPlayer = null,
            shopRoundState = ShopRoundState.IDLE,
            playerPassedShop = false,
            opponentPassedShop = false
        )
    }

    private data class UniqueRevealResolution(
        val game: GameState,
        val playerIndices: List<Int> = emptyList(),
        val opponentIndices: List<Int> = emptyList()
    )

    private fun resolveUniqueOnReveal(
        game: GameState,
        revealedCards: List<Card>
    ): UniqueRevealResolution {
        val uniqueRevealedCardIds = revealedCards
            .filter { it.isUnique }
            .map { it.id }
            .toSet()

        if (uniqueRevealedCardIds.isEmpty()) {
            return UniqueRevealResolution(game)
        }

        val playerCardsToDiscard = game.playerAmbush
            .filter { tacticalCard ->
                tacticalCard.card.id in uniqueRevealedCardIds
            }
            .map { tacticalCard ->
                tacticalCard.card
            }

        val opponentCardsToDiscard = game.opponentAmbush
            .filter { tacticalCard ->
                tacticalCard.card.id in uniqueRevealedCardIds
            }
            .map { tacticalCard ->
                tacticalCard.card
            }

        val discardedGame = game.copy(
            playerAmbush = game.playerAmbush.filterNot { tacticalCard ->
                tacticalCard.card.id in uniqueRevealedCardIds
            },

            opponentAmbush = game.opponentAmbush.filterNot { tacticalCard ->
                tacticalCard.card.id in uniqueRevealedCardIds
            },

            playerDiscard = game.playerDiscard + playerCardsToDiscard,
            opponentDiscard = game.opponentDiscard + opponentCardsToDiscard
        )
        return UniqueRevealResolution(
            game = discardedGame,
            playerIndices = game.playerAmbush.indices.filter { game.playerAmbush[it].card.id in uniqueRevealedCardIds },
            opponentIndices = game.opponentAmbush.indices.filter { game.opponentAmbush[it].card.id in uniqueRevealedCardIds }
        )
    }

    /**
     * Construit les modificateurs d'un combat à partir des capacités réellement
     * disponibles et des bonus déjà appliqués à la carte.
     * Le même calcul est utilisé par le moteur et les diagnostics.
     */
    private fun calculateCombatDamage(
        game: GameState,
        combatResult: CombatResult,
        attacker: ChoiceOwner,
        card: Card,
        attackerPower: Int,
        defenderPower: Int
    ): CombatDamageCalculation {
        val isPlayer = attacker == ChoiceOwner.PLAYER
        val abilitiesBlocked = if (isPlayer) game.playerAbilitiesBlocked
        else game.opponentAbilitiesBlocked
        val cardEffectsBlockedByAmbush = if (isPlayer) game.playerCardEffectsBlockedByAmbush
        else game.opponentCardEffectsBlockedByAmbush
        val bruteBonus = if (isPlayer) game.playerCurrentCardHasBruteBonus
        else game.opponentCurrentCardHasBruteBonus
        val flatBonus = if (isPlayer) game.playerCurrentCardDamageBonus
        else game.opponentCurrentCardDamageBonus
        val enrageDamage = if (isPlayer) game.playerEnrageCombatDamage
        else game.opponentEnrageCombatDamage

        val origin = DamageOrigin(owner = attacker, cardId = card.id)

        val modifiers = buildList {
            if (combatResult.hasWon(attacker)) {
                // Les remplacements forcés annulent les autres modificateurs.
                if (card.id == CardId.TRAPPEUR) {
                    add(CombatDamageModifier(
                        source = CombatDamageModifierSource.TRAPPEUR,
                        kind = CombatDamageModifierKind.FORCED_REPLACEMENT,
                        amount = 0,
                        origin = origin
                    ))
                } else if (
                    card.id == CardId.SAUVAGE &&
                    !abilitiesBlocked &&
                    !cardEffectsBlockedByAmbush
                ) {
                    val beastLink = CardEffectManager.countBeastLink(game, attacker)
                    if (beastLink >= 6) {
                        add(CombatDamageModifier(
                            source = CombatDamageModifierSource.SAUVAGE,
                            kind = CombatDamageModifierKind.FORCED_REPLACEMENT,
                            amount = beastLink / 2,
                            origin = origin
                        ))
                    }
                }

                // BRUTE, Lame acérée et Enragé sont des remplacements
                // concurrents : le meilleur seul est retenu.
                if (!abilitiesBlocked && CardEffectManager.hasBrute(card, bruteBonus)) {
                    add(CombatDamageModifier(
                        source = CombatDamageModifierSource.BRUTE,
                        kind = CombatDamageModifierKind.REPLACEMENT,
                        amount = maxOf(1, attackerPower - defenderPower),
                        origin = if (CardEffectManager.hasBrute(card, false)) origin else null
                    ))
                }

                val sharpBlade = CardEffectManager.getSharpBlade(game, card, isPlayer)
                if (sharpBlade > 0) {
                    add(CombatDamageModifier(
                        source = CombatDamageModifierSource.SHARP_BLADE,
                        kind = CombatDamageModifierKind.REPLACEMENT,
                        amount = sharpBlade,
                        origin = origin
                    ))
                }

                // Les dégâts achetés par Enragé sont déjà acquis.
                if (card.id == CardId.ENRAGE && enrageDamage > 1) {
                    add(CombatDamageModifier(
                        source = CombatDamageModifierSource.ENRAGE,
                        kind = CombatDamageModifierKind.REPLACEMENT,
                        amount = enrageDamage,
                        origin = origin
                    ))
                }

                if (flatBonus > 0) {
                    add(CombatDamageModifier(
                        source = CombatDamageModifierSource.COMBAT_BONUS,
                        kind = CombatDamageModifierKind.ADDITIVE,
                        amount = flatBonus
                    ))
                }
            }
        }

        return CombatDamageCalculator.calculate(
            combatResult = combatResult,
            attacker = attacker,
            modifiers = modifiers
        )
    }

    private fun debugPower(game: GameState, label: String) {
        val playerCard = game.lastPlayerCard
        val opponentCard = game.lastOpponentCard

        if (playerCard == null || opponentCard == null) {
            println("[$label] Pas de cartes révélées")
            return
        }

        val playerPower = CardEffectManager.getEffectivePower(
            game = game,
            card = playerCard,
            ownerGold = game.playerGold,
            nextCardPowerBonus = game.playerCurrentCardPowerBonus,
            isPlayer = true
        )

        val opponentPower = CardEffectManager.getEffectivePower(
            game = game,
            card = opponentCard,
            ownerGold = game.opponentGold,
            nextCardPowerBonus = game.opponentCurrentCardPowerBonus,
            isPlayer = false
        )

        val combatResult = CombatResultResolver.resolve(
            game = game,
            playerCard = playerCard,
            opponentCard = opponentCard,
            playerPower = playerPower,
            opponentPower = opponentPower
        )

        val playerDamage = calculateCombatDamage(
            game = game,
            combatResult = combatResult,
            attacker = ChoiceOwner.PLAYER,
            card = playerCard,
            attackerPower = playerPower,
            defenderPower = opponentPower
        ).amount

        val opponentDamage = calculateCombatDamage(
            game = game,
            combatResult = combatResult,
            attacker = ChoiceOwner.OPPONENT,
            card = opponentCard,
            attackerPower = opponentPower,
            defenderPower = playerPower
        ).amount

        println(
            "[$label] " +
                    "Player: ${playerCard.id} (PP=$playerPower) | " +
                    "Opponent: ${opponentCard.id} (OP=$opponentPower) | " +
                    "DMG: Player->$playerDamage / Opponent->$opponentDamage"
                    + " | Winner: ${combatResult.winner}" +
                    " | Reason: ${combatResult.victoryReason}"
        )
    }

    // =========================================================
    // 6. SHOP — DEMANDES / PASS / ACHAT IMMÉDIAT TEMPORAIRE
    // =========================================================

    private fun assignSoloAiShopIntent(game: GameState): GameState {
        return SoloAiRouter.assignShopIntent(
            game = game,
            standardShopIntent = { currentGame ->
                assignTrainingAiShopIntent(currentGame)
            }
        )
    }

    private fun assignAiShopIntentIfNeeded(game: GameState): GameState {
        return when (game.mode) {
            "TRAINING" -> assignTrainingAiShopIntent(game)
            "SOLO" -> assignSoloAiShopIntent(game)
            else -> game
        }
    }

    private fun assignTrainingAiShopIntent(game: GameState): GameState {
        return when (val decision = TrainingAiShopManager.chooseTrainingAiShopDecision(game)) {

            TrainingAiShopDecision.PassTurn -> {
                println("IA SHOP passe son tour")
                game.copy(
                    opponentPassedShop = true,
                    opponentShopStatus = ShopPurchaseStatus.NONE
                )
            }

            TrainingAiShopDecision.NoTargetAvailable -> {
                println("IA SHOP n'a aucune cible valide")
                game.copy(
                    opponentPassedShop = true,
                    opponentPendingShopPurchaseCardId = null,
                    opponentShopStatus = ShopPurchaseStatus.NONE
                )
            }

            is TrainingAiShopDecision.BuyTarget -> {
                val targetCardId = decision.cardId
                println("IA SHOP cible choisie: $targetCardId")
                println("IA SHOP or adverse: ${game.opponentGold}")

                game.copy(
                    opponentPendingShopPurchaseCardId = targetCardId,
                    opponentShopStatus = evaluatePendingShopPurchaseStatus(
                        game = game,
                        cardId = targetCardId,
                        isPlayer = false
                    )
                )
            }
        }
    }

    private fun applyAutomaticPurchaseEffects(
        game: GameState,
        purchasedCard: Card,
        owner: ChoiceOwner
    ): GameState {
        return when (purchasedCard.id) {

            CardId.JONGLEURDEJANTE -> {
                val cannonball = CardCatalog.getCard(CardId.BOULETDECANON)

                when (owner) {
                    ChoiceOwner.PLAYER -> {
                        game.copy(
                            playerDiscard = game.playerDiscard + cannonball
                        )
                    }

                    ChoiceOwner.OPPONENT -> {
                        game.copy(
                            opponentDiscard = game.opponentDiscard + cannonball
                        )
                    }
                }
            }

            CardId.ARAIGNEEJUVENILE -> {
                val spiderEgg = CardCatalog.getCard(CardId.OEUFDARAIGNEE)

                when (owner) {
                    ChoiceOwner.PLAYER -> {
                        game.copy(
                            playerDiscard = game.playerDiscard + spiderEgg
                        )
                    }

                    ChoiceOwner.OPPONENT -> {
                        game.copy(
                            opponentDiscard = game.opponentDiscard + spiderEgg
                        )
                    }
                }
            }

            CardId.GARDIENSACRE -> {
                val golemdocre = CardCatalog.getCard(CardId.GOLEMDOCRE)
                val squeletton = CardEffectManager.createRandomSkeletonCard()

                when (owner) {
                    ChoiceOwner.PLAYER -> {
                        game.copy(
                            playerDiscard = game.playerDiscard + golemdocre + squeletton
                        )
                    }

                    ChoiceOwner.OPPONENT -> {
                        game.copy(
                            opponentDiscard = game.opponentDiscard + golemdocre + squeletton
                        )
                    }
                }
            }

            else -> game
        }
    }

    private fun tryResolvePendingPurchase(
        game: GameState,
        isPlayer: Boolean,
        snipedByPriority: Boolean = false
    ): GameState {
        if (game.isFinished) return game
        val pendingCardId = if (isPlayer) {
            game.playerPendingShopPurchaseCardId
        } else {
            game.opponentPendingShopPurchaseCardId
        }

        if (pendingCardId == null) {
            return if (isPlayer) {
                game.copy(playerShopStatus = ShopPurchaseStatus.NONE)
            } else {
                game.copy(opponentShopStatus = ShopPurchaseStatus.NONE)
            }
        }

        val pendingSlotIndex = if (isPlayer) {
            game.playerPendingShopPurchaseSlotIndex
        } else {
            game.opponentPendingShopPurchaseSlotIndex
        }

        val entry = getShopPurchaseEntry(
            game = game,
            cardId = pendingCardId,
            isPlayer = isPlayer,
            slotIndex = pendingSlotIndex
        )

        if (entry == null || entry.copiesRemaining <= 0) {

            val failedStatus =
                if (
                    game.tavernType == TavernType.SHARED &&
                    snipedByPriority
                ) {
                    ShopPurchaseStatus.PURCHASE_SNIPED_BY_PRIORITY
                } else {
                    ShopPurchaseStatus.INVALID_OUT_OF_STOCK
                }

            return if (isPlayer) {
                game.copy(
                    playerShopStatus = failedStatus
                )
            } else {
                game.copy(
                    opponentShopStatus = failedStatus
                )
            }
        }

        if (hasReachedPurchaseLimit(game, entry.card, isPlayer)) {
            return if (isPlayer) {
                game.copy(playerShopStatus = ShopPurchaseStatus.INVALID_LIMIT_REACHED)
            } else {
                game.copy(opponentShopStatus = ShopPurchaseStatus.INVALID_LIMIT_REACHED)
            }
        }

        if (
            game.mode == "SEASON" &&
            isSeasonMercenary(entry.card) &&
            (
                    isPlayer && game.playerBoughtSeasonMercenary ||
                            !isPlayer && game.opponentBoughtSeasonMercenary
                    )
        ) {
            return if (isPlayer) {
                game.copy(
                    playerShopStatus = ShopPurchaseStatus.INVALID_LIMIT_REACHED,
                    infoMessage = "Vous avez déjà recruté un mercenaire cette saison."
                )
            } else {
                game.copy(
                    opponentShopStatus = ShopPurchaseStatus.INVALID_LIMIT_REACHED,
                    infoMessage = "L'adversaire a déjà recruté un mercenaire cette saison."
                )
            }
        }

        val ownerGold = if (isPlayer) game.playerGold else game.opponentGold

        val effectiveCost = getEffectiveShopPurchaseCost(
            game = game,
            baseCost = entry.card.cost,
            isPlayer = isPlayer
        )

        if (ownerGold < effectiveCost) {
            return if (isPlayer) {
                game.copy(playerShopStatus = ShopPurchaseStatus.WAITING_FOR_GOLD)
            } else {
                game.copy(opponentShopStatus = ShopPurchaseStatus.WAITING_FOR_GOLD)
            }
        }

        val boughtCardIsSeasonMercenary =
            game.mode == "SEASON" && isSeasonMercenary(entry.card)

        val remainingMercenaryDeck =
            if (boughtCardIsSeasonMercenary) {
                game.seasonMercenaryDeck.drop(1)
            } else {
                game.seasonMercenaryDeck
            }

        val nextMercenaryCard =
            remainingMercenaryDeck.firstOrNull()?.let { nextMercenaryId ->
                CardCatalog.getCard(nextMercenaryId)
            }

        val updatedShopEntries = game.shopEntries.mapNotNull { shopEntry ->
            if (shopEntry.card.id.name == pendingCardId) {
                if (boughtCardIsSeasonMercenary) {
                    if (nextMercenaryCard != null) {
                        shopEntry.copy(
                            card = nextMercenaryCard,
                            copiesRemaining = 1
                        )
                    } else {
                        null
                    }
                } else {
                    val remainingCopies = shopEntry.copiesRemaining - 1

                    if (remainingCopies > 0) {
                        shopEntry.copy(copiesRemaining = remainingCopies)
                    } else {
                        shopEntry.copy(copiesRemaining = 0)
                    }
                }
            } else {
                shopEntry
            }
        }

        val afterTavernPurchase =
            if (game.tavernType == TavernType.INDIVIDUAL) {

                val slotIndex = pendingSlotIndex ?: return game

                if (isPlayer) {

                    val tavern = game.playerTavern ?: return game

                    game.copy(
                        playerTavern =
                            IndividualTavernManager.removePurchasedCard(
                                tavern = tavern,
                                slotIndex = slotIndex
                            )
                    )

                } else {

                    val tavern = game.opponentTavern ?: return game

                    game.copy(
                        opponentTavern =
                            IndividualTavernManager.removePurchasedCard(
                                tavern = tavern,
                                slotIndex = slotIndex
                            )
                    )
                }

            } else {
                game
            }

        val afterCountIncrement = incrementPurchaseCount(
            afterTavernPurchase,
            pendingCardId,
            isPlayer
        )

        val owner = if (isPlayer) {
            ChoiceOwner.PLAYER
        } else {
            ChoiceOwner.OPPONENT
        }

        val purchaseGame = if (isPlayer) {
            afterCountIncrement.copy(
                playerDiscard = game.playerDiscard + entry.card,
                shopEntries = updatedShopEntries,
                seasonMercenaryDeck = remainingMercenaryDeck,
                playerBoughtSeasonMercenary =
                    if (boughtCardIsSeasonMercenary) true else game.playerBoughtSeasonMercenary,
                playerShopStatus = ShopPurchaseStatus.PURCHASE_COMPLETED,
                playerPendingShopPurchaseCardId = null,
                playerPendingShopPurchaseSlotIndex = null
            )
        } else {
            afterCountIncrement.copy(
                opponentDiscard = game.opponentDiscard + entry.card,
                shopEntries = updatedShopEntries,
                seasonMercenaryDeck = remainingMercenaryDeck,
                opponentBoughtSeasonMercenary =
                    if (boughtCardIsSeasonMercenary) true else game.opponentBoughtSeasonMercenary,
                opponentShopStatus = ShopPurchaseStatus.PURCHASE_COMPLETED,
                opponentPendingShopPurchaseSlotIndex = null,
                opponentPendingShopPurchaseCardId = null
            )
        }

        val purchaseWithCardEvent = CardMovementEventManager.recordDiscardArrival(
            before = game,
            after = purchaseGame,
            owner = owner,
            source = DiscardArrivalSource.TAVERN,
            cards = listOf(entry.card),
            isRecruitment = boughtCardIsSeasonMercenary
        )

        val loggedPurchase = GameLogManager.purchase(
            game = purchaseWithCardEvent,
            buyer = owner.name,
            cardId = entry.card.id.name
        )

        // Le déplacement des cartes de réduction/majoration du prix
        // fait partie de l'achat, au même titre que la carte acquise.
        val purchaseWithConsumedAmbush = consumeShopCostAmbushCards(
            game = loggedPurchase,
            isPlayer = isPlayer
        )

        val paidPurchase = ResourceManager.spendGold(
            game = purchaseWithConsumedAmbush,
            owner = owner,
            amount = effectiveCost,
            origin = ResourceEventOrigin(
                kind = ResourceEventSourceKind.SHOP,
                owner = owner,
                cardId = entry.card.id
            )
        ) ?: return game

        if (paidPurchase.isFinished) return paidPurchase

        val shouldKeepAiTarget =
            !isPlayer &&
                    game.tavernType == TavernType.SHARED &&
                    (game.mode == "TRAINING" || game.mode == "SOLO")

        val afterPurchaseWithConsumedAmbush = if (shouldKeepAiTarget) {
            paidPurchase.copy(
                opponentPendingShopPurchaseCardId = chooseRandomShopTargetCardId(
                    game = paidPurchase,
                    excludeCardId = pendingCardId
                )
            )
        } else {
            paidPurchase
        }

        val afterAutomaticPurchaseEffects = applyAutomaticPurchaseEffects(
            game = afterPurchaseWithConsumedAmbush,
            purchasedCard = entry.card,
            owner = owner
        )


        val discardAfterPurchase = if (isPlayer) {
            afterAutomaticPurchaseEffects.playerDiscard
        } else {
            afterAutomaticPurchaseEffects.opponentDiscard
        }

        return if (entry.card.id == CardId.SENTINELLE) {

            val ownerSide = if (isPlayer) {
                CardDestroyManager.Side.PLAYER
            } else {
                CardDestroyManager.Side.OPPONENT
            }

            // Seules les cartes réellement destructibles sont proposées.
            // La Sentinelle nouvellement achetée est exclue.
            val targetIndices = CardDestroyManager.eligibleIndices(
                game = afterAutomaticPurchaseEffects,
                owner = ownerSide,
                zone = CardDestroyManager.Zone.DISCARD,
                cause = CardDestroyManager.Cause.REPLACEMENT,
                bypassFiveCardRule = true
            ).filter { it != discardAfterPurchase.lastIndex }

            if (targetIndices.isEmpty()) {
                afterAutomaticPurchaseEffects
            } else {
                afterAutomaticPurchaseEffects.copy(
                    pendingChoice = PendingChoice(
                        type = "SENTINELLE_BUY_DESTROY",
                        cardId = CardId.SENTINELLE.name,
                        options = targetIndices.map { "DISCARD:$it" } + "PASS",
                        message = "La Sentinelle : choisissez une carte de votre défausse à détruire.",
                        owner = owner
                    ),
                    infoMessage = null
                )
            }
        } else {
            afterAutomaticPurchaseEffects
        }

    }

    private fun haveBothPlayersPassedShop(game: GameState): Boolean {
        return game.playerPassedShop && game.opponentPassedShop
    }

    private fun isShopRoundReadyToResolve(game: GameState): Boolean {
        val playerReadyForShopRound =
            game.playerPassedShop || game.playerPendingShopPurchaseCardId != null

        val opponentReadyForShopRound =
            game.opponentPassedShop || game.opponentPendingShopPurchaseCardId != null

        return playerReadyForShopRound && opponentReadyForShopRound
    }

    private fun resolveShopRound(game: GameState): GameState {
        if (game.isFinished) return game

        if (game.pendingChoice != null) {
            return game
        }

        val firstIsPlayer = game.shopPriorityPlayerFirst ?: true

        val usesSharedTavern =
            game.tavernType == TavernType.SHARED

        var workingGame = game.copy(
            phaseDeadlineAtMillis = null
        )

        if (workingGame.shopRoundState == ShopRoundState.IDLE) {
            workingGame = workingGame.copy(
                shopRoundState = ShopRoundState.FIRST_PURCHASE
            )
        }

        if (workingGame.shopRoundState == ShopRoundState.FIRST_PURCHASE) {

            val firstPlayerPassed = if (firstIsPlayer) {
                workingGame.playerPassedShop
            } else {
                workingGame.opponentPassedShop
            }

            if (!firstPlayerPassed) {
                workingGame = tryResolvePendingPurchase(
                    workingGame,
                    isPlayer = firstIsPlayer
                )
            }

            if (workingGame.isFinished) return workingGame

            workingGame = workingGame.copy(
                shopRoundState = ShopRoundState.SECOND_PURCHASE
            )

            if (workingGame.pendingChoice != null) {
                return workingGame
            }
        }

        if (workingGame.shopRoundState == ShopRoundState.SECOND_PURCHASE) {

            val secondPlayerPassed = if (firstIsPlayer) {
                workingGame.opponentPassedShop
            } else {
                workingGame.playerPassedShop
            }

            if (!secondPlayerPassed) {
                workingGame = tryResolvePendingPurchase(
                    workingGame,
                    isPlayer = !firstIsPlayer,
                    snipedByPriority = usesSharedTavern
                )
            }

            if (workingGame.isFinished) return workingGame

            workingGame = workingGame.copy(
                shopRoundState = ShopRoundState.FINISHING
            )
        }

        if (
            workingGame.shopRoundState == ShopRoundState.FINISHING &&
            workingGame.pendingChoice == null
        ) {
            workingGame = if (isPvpMode(workingGame)) {

                workingGame.copy(
                    shopRoundState = ShopRoundState.IDLE,

                    shopRoundResultId =
                        workingGame.shopRoundResultId + 1L,

                    playerLastShopRoundStatus =
                        if (workingGame.playerPassedShop) {
                            ShopPurchaseStatus.NONE
                        } else {
                            workingGame.playerShopStatus
                        },

                    opponentLastShopRoundStatus =
                        if (workingGame.opponentPassedShop) {
                            ShopPurchaseStatus.NONE
                        } else {
                            workingGame.opponentShopStatus
                        }
                )

            } else {

                workingGame.copy(
                    shopRoundState = ShopRoundState.IDLE
                )
            }
        }

        return workingGame
    }

    private fun continueShopRound(game: GameState): GameState {
        if (game.isFinished) return game

        var workingGame = game

        while (!workingGame.isFinished && workingGame.shopRoundState != ShopRoundState.IDLE) {

            if (workingGame.pendingChoice != null) {

                workingGame = resolveAiPendingChoiceIfNeeded(
                    workingGame
                )

                if (workingGame.isFinished || workingGame.pendingChoice != null) {
                    return workingGame
                }
            }

            workingGame = resolveShopRound(workingGame)
        }

        if (workingGame.isFinished) return workingGame

        workingGame = handleAiShopPurchaseFailure(workingGame)

        return if (haveBothPlayersPassedShop(workingGame)) {

            enterPhase(
                game = workingGame,
                phase = TurnPhase.END_TURN
            ).copy(
                infoMessage = "Fin de la phase d'achat"
            )

        } else {

            workingGame.copy(
                phase = TurnPhase.SHOP_RESOLUTION,

                phaseDeadlineAtMillis =
                    PhaseManager.initialPhaseDeadline(
                        game = workingGame,
                        phase = TurnPhase.SHOP_RESOLUTION,
                        nowMillis = System.currentTimeMillis()
                    ),

                infoMessage = "Phase d'achat en cours"
            )
        }
    }

    private fun handleAiShopPurchaseFailure(game: GameState): GameState {
        if (!isAiControlledOpponent(game)) return game

        val isFailure = when (game.opponentShopStatus) {
            ShopPurchaseStatus.INVALID_LIMIT_REACHED,
            ShopPurchaseStatus.INVALID_OUT_OF_STOCK,
            ShopPurchaseStatus.PURCHASE_SNIPED_BY_PRIORITY -> true

            else -> false
        }

        if (!isFailure) return game

        val failureCount = game.trainingAiShopFailureCount + 1

        println("IA SHOP : refus $failureCount/5")

        return game.copy(
            trainingAiShopFailureCount = failureCount,
            opponentPendingShopPurchaseCardId = null,
            opponentPendingShopPurchaseSlotIndex = null,
            opponentShopStatus = ShopPurchaseStatus.NONE,
            opponentPassedShop = failureCount >= 5
        )
    }

    private fun applyShopDeadlineIfNeeded(game: GameState): GameState {

        if (
            !isPvpMode(game) ||
            game.isFinished ||
            game.phase != TurnPhase.SHOP_RESOLUTION ||
            game.shopRoundState != ShopRoundState.IDLE ||
            game.pendingChoice != null
        ) {
            return game
        }

        val deadline = game.phaseDeadlineAtMillis ?: return game

        if (System.currentTimeMillis() < deadline) {
            return game
        }

        val playerMustPass =
            !game.playerPassedShop &&
                    game.playerPendingShopPurchaseCardId == null

        val opponentMustPass =
            !game.opponentPassedShop &&
                    game.opponentPendingShopPurchaseCardId == null

        return game.copy(
            playerPassedShop =
                game.playerPassedShop || playerMustPass,

            opponentPassedShop =
                game.opponentPassedShop || opponentMustPass,

            playerShopStatus =
                if (playerMustPass) ShopPurchaseStatus.NONE
                else game.playerShopStatus,

            opponentShopStatus =
                if (opponentMustPass) ShopPurchaseStatus.NONE
                else game.opponentShopStatus,

            phaseDeadlineAtMillis = null
        )
    }

    fun requestShopPurchase(
        gameId: String,
        cardId: String,
        isPlayer: Boolean = true,
        slotIndex: Int? = null
    ): GameState? = withGameLock(gameId) {

        val game = games[gameId] ?: return@withGameLock null

        val expiredGame = applyShopDeadlineIfNeeded(game)

        if (expiredGame != game) {
            storeGameState(gameId, expiredGame)

            advanceUntilDecision(
                gameId = gameId,
                isPlayer = isPlayer
            )

            throw IllegalStateException("SHOP_PURCHASE_NOT_ALLOWED")
        }

        if (
            game.isFinished ||
            game.phase != TurnPhase.SHOP_RESOLUTION ||
            game.pendingChoice != null ||
            game.shopRoundState != ShopRoundState.IDLE
        ) {
            throw IllegalStateException("SHOP_PURCHASE_NOT_ALLOWED")
        }

        val hasPassedShop = if (isPlayer) {
            game.playerPassedShop
        } else {
            game.opponentPassedShop
        }

        if (hasPassedShop) {
            throw IllegalStateException("SHOP_ALREADY_PASSED")
        }

        val hasPendingPurchase = if (isPlayer) {
            game.playerPendingShopPurchaseCardId != null
        } else {
            game.opponentPendingShopPurchaseCardId != null
        }

        if (hasPendingPurchase) {
            throw IllegalStateException("SHOP_PURCHASE_NOT_ALLOWED")
        }

        val purchaseSlotIndex =
            if (game.tavernType == TavernType.INDIVIDUAL) {
                val tavern = if (isPlayer) {
                    game.playerTavern
                } else {
                    game.opponentTavern
                }

                if (
                    tavern == null ||
                    slotIndex == null ||
                    slotIndex !in tavern.slots.indices
                ) {
                    throw IllegalStateException("INVALID_SLOT_INDEX")
                }

                slotIndex
            } else {
                null
            }

        val shopEntry = getShopPurchaseEntry(
            game = game,
            cardId = cardId,
            isPlayer = isPlayer,
            slotIndex = purchaseSlotIndex
        ) ?: throw IllegalStateException("SHOP_CARD_NOT_AVAILABLE")

        val card = shopEntry.card

        if (hasReachedPurchaseLimit(game, card, isPlayer)) {
            throw IllegalStateException("SHOP_LIMIT_REACHED")
        }

        if (
            game.mode == "SEASON" &&
            card.faction == CardFaction.MERCENARY &&
            (
                    isPlayer && game.playerBoughtSeasonMercenary ||
                            !isPlayer && game.opponentBoughtSeasonMercenary
                    )
        ) {
            throw IllegalStateException("SHOP_LIMIT_REACHED")
        }

        val shopStatus = evaluatePendingShopPurchaseStatus(
            game = game,
            cardId = cardId,
            isPlayer = isPlayer,
            slotIndex = purchaseSlotIndex
        )

        when (shopStatus) {
            ShopPurchaseStatus.INVALID_OUT_OF_STOCK ->
                throw IllegalStateException("SHOP_CARD_NOT_AVAILABLE")

            ShopPurchaseStatus.INVALID_LIMIT_REACHED ->
                throw IllegalStateException("SHOP_LIMIT_REACHED")

            ShopPurchaseStatus.WAITING_FOR_GOLD ->
                throw IllegalStateException("SHOP_NOT_ENOUGH_GOLD")

            else -> Unit
        }

        val updatedGame = if (isPlayer) {
            game.copy(
                playerPendingShopPurchaseCardId = cardId,
                playerPendingShopPurchaseSlotIndex = purchaseSlotIndex,
                playerPassedShop = false,
                playerShopStatus = shopStatus,
                infoMessage = "Demande d'achat mise à jour"
            )
        } else {
            game.copy(
                opponentPendingShopPurchaseCardId = cardId,
                opponentPendingShopPurchaseSlotIndex = purchaseSlotIndex,
                opponentPassedShop = false,
                opponentShopStatus = shopStatus,
                infoMessage = "Demande d'achat adverse mise à jour"
            )
        }

        storeGameState(gameId, updatedGame)

        advanceUntilDecision(
            gameId = gameId,
            isPlayer = isPlayer
        )
    }

    fun passShop(
        gameId: String,
        isPlayer: Boolean
    ): GameState? = withGameLock(gameId) {

        val game = games[gameId] ?: return@withGameLock null

        val expiredGame = applyShopDeadlineIfNeeded(game)

        if (expiredGame != game) {
            storeGameState(gameId, expiredGame)

            return@withGameLock advanceUntilDecision(
                gameId = gameId,
                isPlayer = isPlayer
            )
        }

        if (
            game.isFinished ||
            game.phase != TurnPhase.SHOP_RESOLUTION ||
            game.pendingChoice != null ||
            game.shopRoundState != ShopRoundState.IDLE
        ) {
            throw IllegalStateException("SHOP_PASS_NOT_ALLOWED")
        }

        val hasPassedShop = if (isPlayer) {
            game.playerPassedShop
        } else {
            game.opponentPassedShop
        }

        if (hasPassedShop) {
            return@withGameLock game
        }

        val hasPendingPurchase = if (isPlayer) {
            game.playerPendingShopPurchaseCardId != null
        } else {
            game.opponentPendingShopPurchaseCardId != null
        }

        if (hasPendingPurchase) {
            throw IllegalStateException("SHOP_PASS_NOT_ALLOWED")
        }

        val updatedGame = if (isPlayer) {
            game.copy(
                playerPassedShop = true,
                playerPendingShopPurchaseCardId = null,
                playerPendingShopPurchaseSlotIndex = null,
                playerShopStatus = ShopPurchaseStatus.NONE,
                infoMessage = "Vous passez pour cette phase d'achat"
            )
        } else {
            game.copy(
                opponentPassedShop = true,
                opponentPendingShopPurchaseCardId = null,
                opponentPendingShopPurchaseSlotIndex = null,
                opponentShopStatus = ShopPurchaseStatus.NONE,
                infoMessage = "L'adversaire passe"
            )
        }

        storeGameState(gameId, updatedGame)

        advanceUntilDecision(
            gameId = gameId,
            isPlayer = isPlayer
        )
    }


    // =========================================================
    // 7. RÉSOLUTION D’UNE PHASE DE SHOP
    // =========================================================
    // Pour l’instant :
    // - on initialise bien la phase
    // - on calcule qui commence
    // - on met à jour les statuts affichables
    // - puis on laisse la main au client
    //
    // =========================================================

    private fun startShopResolution(game: GameState): GameState {
        val playerFirst = determineShopPriorityPlayerFirst(game)

        return enterPhase(
            game = game,
            phase = TurnPhase.SHOP_RESOLUTION
        ).copy(
            shopPriorityPlayerFirst = playerFirst,
            currentShopBuyerIsPlayer = playerFirst,
            shopRoundState = ShopRoundState.IDLE,
            playerPassedShop = false,
            opponentPassedShop = false,
            trainingAiShopFailureCount = 0,
            playerShopStatus = evaluatePendingShopPurchaseStatus(
                game = game,
                cardId = game.playerPendingShopPurchaseCardId,
                isPlayer = true
            ),
            opponentShopStatus = evaluatePendingShopPurchaseStatus(
                game = game,
                cardId = game.opponentPendingShopPurchaseCardId,
                isPlayer = false
            ),
            infoMessage = "Phase d'achat"
        )
    }

    // =========================================================
    // 8. AVANCE DE PARTIE — FLOW PRINCIPAL
    // =========================================================

    fun advanceTrainingGame(
        gameId: String,
        isPlayer: Boolean = true
    ): GameState? = withGameLock(gameId) {
        var game = games[gameId] ?: return@withGameLock null

        if (game.isFinished) {
            return@withGameLock game
        }

        var updatedGame = game.copy(infoMessage = null)

        val phaseRequiresTimedResolution = when (game.phase) {
            TurnPhase.REVEAL,
            TurnPhase.EFFECTS,
            TurnPhase.COMBAT,
            TurnPhase.POST_COMBAT -> true

            else -> false
        }

        if (
            phaseRequiresTimedResolution &&
            !canResolveCurrentPhase(game)
        ) {
            return@withGameLock game
        }

        when (game.phase) {

            // -------------------------------------------------
            // PRE_START
            // -------------------------------------------------
            TurnPhase.PRE_START -> {
                val readyGame = if (isPlayer) {
                    game.copy(playerReady = true)
                } else {
                    game.copy(opponentReady = true)
                }

                updatedGame = if (readyGame.playerReady && readyGame.opponentReady) {
                    enterPhase(
                        game = readyGame.copy(
                            turnNumber = 1
                        ),
                        phase = TurnPhase.AMBUSH_BEFORE_REVEAL
                    )
                } else {
                    readyGame.copy(
                        infoMessage = "En attente de l'autre joueur"
                    )
                }
            }

            // -------------------------------------------------
            // REVEAL
            // -------------------------------------------------
            TurnPhase.REVEAL -> {
                updatedGame = if (game.phaseExecutionStatus == PhaseExecutionStatus.RESOLVED) {
                    // Les cartes sont déjà visibles : fin de leur temps de lecture.
                    enterPhase(
                        game = game,
                        phase = TurnPhase.AMBUSH_BEFORE_EFFECTS
                    )
                } else {
                    // Reprise défensive d'une révélation non encore résolue.
                    resolveRevealPhase(game)
                }
            }

            // -------------------------------------------------
            // EFFECTS
            // -------------------------------------------------
            TurnPhase.EFFECTS -> {
                val playerCard = game.lastPlayerCard
                val opponentCard = game.lastOpponentCard

                if (playerCard == null || opponentCard == null) {
                    updatedGame = game.copy(
                        infoMessage = "Aucune carte révélée pour les effets"
                    )
                } else if (game.pendingChoice != null) {
                    updatedGame = game
                } else {
                    val playerEffectivePower = CardEffectManager.getEffectivePower(
                        game = game,
                        card = playerCard,
                        ownerGold = game.playerGold,
                        nextCardPowerBonus = game.playerCurrentCardPowerBonus,
                        isPlayer = true
                    )

                    val opponentEffectivePower = CardEffectManager.getEffectivePower(
                        game = game,
                        card = opponentCard,
                        ownerGold = game.opponentGold,
                        nextCardPowerBonus = game.opponentCurrentCardPowerBonus,
                        isPlayer = false
                    )

                    val resolutionOrder = determineResolutionOrder(
                        playerHasPrems = hasPrems(playerCard),
                        opponentHasPrems = hasPrems(opponentCard),
                        playerPower = playerEffectivePower,
                        opponentPower = opponentEffectivePower,
                        playerHp = game.playerHp,
                        opponentHp = game.opponentHp,
                        playerGold = game.playerGold,
                        opponentGold = game.opponentGold
                    )

                    val effectAnimationOrder = when (resolutionOrder) {
                        ResolutionOrder.PLAYER_FIRST -> listOf("PLAYER", "OPPONENT")
                        ResolutionOrder.OPPONENT_FIRST -> listOf("OPPONENT", "PLAYER")
                    }

                    fun applyPlayerEffect(currentGame: GameState): GameState {
                        return EffectPhaseCardResolver.applyEffect(
                            game = currentGame,
                            owner = ChoiceOwner.PLAYER
                        )
                    }

                    fun applyOpponentEffect(currentGame: GameState): GameState {
                        return EffectPhaseCardResolver.applyEffect(
                            game = currentGame,
                            owner = ChoiceOwner.OPPONENT
                        )
                    }

                    var workingGame = game.copy(
                        effectAnimationOrder = effectAnimationOrder
                    )


                    fun activateSentinelle(
                        currentGame: GameState,
                        owner: ChoiceOwner
                    ): GameState {
                        val isPlayer = owner == ChoiceOwner.PLAYER

                        val sentinelleCard = if (isPlayer) playerCard else opponentCard
                        if (sentinelleCard.id != CardId.SENTINELLE) return currentGame

                        // Une Sentinelle dont les capacités sont bloquées
                        // ne peut pas bloquer celles de son adversaire.
                        val ownerBlocked = if (isPlayer) {
                            currentGame.playerAbilitiesBlocked ||
                                    currentGame.playerCardEffectsBlockedByAmbush
                        } else {
                            currentGame.opponentAbilitiesBlocked ||
                                    currentGame.opponentCardEffectsBlockedByAmbush
                        }

                        if (ownerBlocked) return currentGame

                        val sentinellePower = if (isPlayer) {
                            CardEffectManager.getEffectivePower(
                                game = currentGame,
                                card = sentinelleCard,
                                ownerGold = currentGame.playerGold,
                                nextCardPowerBonus = currentGame.playerCurrentCardPowerBonus,
                                isPlayer = true
                            )
                        } else {
                            CardEffectManager.getEffectivePower(
                                game = currentGame,
                                card = sentinelleCard,
                                ownerGold = currentGame.opponentGold,
                                nextCardPowerBonus = currentGame.opponentCurrentCardPowerBonus,
                                isPlayer = false
                            )
                        }

                        val targetCard = if (isPlayer) opponentCard else playerCard

                        val targetPower = CardEffectManager.getEffectivePower(
                            game = currentGame,
                            card = targetCard,
                            ownerGold = if (isPlayer) currentGame.opponentGold else currentGame.playerGold,
                            nextCardPowerBonus = if (isPlayer) {
                                currentGame.opponentCurrentCardPowerBonus
                            } else {
                                currentGame.playerCurrentCardPowerBonus
                            },
                            isPlayer = !isPlayer
                        )

                        if (targetPower < sentinellePower) return currentGame

                        return if (isPlayer) {
                            currentGame.copy(opponentAbilitiesBlocked = true)
                        } else {
                            currentGame.copy(playerAbilitiesBlocked = true)
                        }
                    }


                    when (resolutionOrder) {
                        ResolutionOrder.PLAYER_FIRST -> {
                            if (!workingGame.playerEffectResolved) {
                                val blockedBySentinelle =
                                    workingGame.playerAbilitiesBlocked

                                val blockedByAmbush =
                                    workingGame.playerCardEffectsBlockedByAmbush

                                if (blockedBySentinelle || blockedByAmbush) {
                                    workingGame = workingGame.copy(
                                        playerEffectResolved = true,
                                        infoMessage = null
                                    )
                                } else {
                                    workingGame = applyPlayerEffect(workingGame)
                                    if (workingGame.isFinished) {
                                        storeGameState(gameId, workingGame)
                                        return@withGameLock workingGame
                                    }

                                    if (workingGame.pendingChoice != null) {
                                        workingGame = resolveAiPendingChoiceIfNeeded(workingGame)
                                        if (workingGame.isFinished) {
                                            storeGameState(gameId, workingGame)
                                            return@withGameLock workingGame
                                        }

                                        if (workingGame.pendingChoice != null) {
                                            updatedGame = workingGame
                                            storeGameState(gameId, updatedGame)
                                            return@withGameLock updatedGame
                                        }
                                    }

                                    workingGame = workingGame.copy(
                                        playerEffectResolved = true
                                    )

                                    workingGame = activateSentinelle(
                                        currentGame = workingGame,
                                        owner = ChoiceOwner.PLAYER
                                    )
                                }
                            }

                            if (!workingGame.opponentEffectResolved) {
                                val blockedBySentinelle =
                                    workingGame.opponentAbilitiesBlocked

                                val blockedByAmbush =
                                    workingGame.opponentCardEffectsBlockedByAmbush

                                if (blockedBySentinelle || blockedByAmbush) {
                                    workingGame = workingGame.copy(
                                        opponentEffectResolved = true,
                                        infoMessage = null
                                    )
                                } else {
                                    workingGame = applyOpponentEffect(workingGame)
                                    if (workingGame.isFinished) {
                                        storeGameState(gameId, workingGame)
                                        return@withGameLock workingGame
                                    }

                                    if (workingGame.pendingChoice != null) {
                                        workingGame = resolveAiPendingChoiceIfNeeded(workingGame)
                                        if (workingGame.isFinished) {
                                            storeGameState(gameId, workingGame)
                                            return@withGameLock workingGame
                                        }

                                        if (workingGame.pendingChoice != null) {
                                            updatedGame = workingGame
                                            storeGameState(gameId, updatedGame)
                                            return@withGameLock updatedGame
                                        }
                                    }

                                    workingGame = workingGame.copy(
                                        opponentEffectResolved = true
                                    )
                                    workingGame = activateSentinelle(
                                        currentGame = workingGame,
                                        owner = ChoiceOwner.OPPONENT
                                    )
                                }
                            }
                        }

                        ResolutionOrder.OPPONENT_FIRST -> {
                            if (!workingGame.opponentEffectResolved) {
                                val blockedBySentinelle =
                                    workingGame.opponentAbilitiesBlocked

                                val blockedByAmbush =
                                    workingGame.opponentCardEffectsBlockedByAmbush

                                if (blockedBySentinelle || blockedByAmbush) {
                                    workingGame = workingGame.copy(
                                        opponentEffectResolved = true,
                                        infoMessage = null
                                    )
                                } else {
                                    workingGame = applyOpponentEffect(workingGame)
                                    if (workingGame.isFinished) {
                                        storeGameState(gameId, workingGame)
                                        return@withGameLock workingGame
                                    }

                                    if (workingGame.pendingChoice != null) {
                                        workingGame = resolveAiPendingChoiceIfNeeded(workingGame)
                                        if (workingGame.isFinished) {
                                            storeGameState(gameId, workingGame)
                                            return@withGameLock workingGame
                                        }

                                        if (workingGame.pendingChoice != null) {
                                            updatedGame = workingGame
                                            storeGameState(gameId, updatedGame)
                                            return@withGameLock updatedGame
                                        }
                                    }

                                    workingGame = workingGame.copy(opponentEffectResolved = true)

                                    workingGame = activateSentinelle(
                                        currentGame = workingGame,
                                        owner = ChoiceOwner.OPPONENT
                                    )
                                }
                            }

                            if (!workingGame.playerEffectResolved) {
                                val blockedBySentinelle =
                                    workingGame.playerAbilitiesBlocked

                                val blockedByAmbush =
                                    workingGame.playerCardEffectsBlockedByAmbush

                                if (blockedBySentinelle || blockedByAmbush) {
                                    workingGame = workingGame.copy(
                                        playerEffectResolved = true,
                                        infoMessage = null
                                    )
                                } else {
                                    workingGame = applyPlayerEffect(workingGame)
                                    if (workingGame.isFinished) {
                                        storeGameState(gameId, workingGame)
                                        return@withGameLock workingGame
                                    }

                                    if (workingGame.pendingChoice != null) {
                                        workingGame = resolveAiPendingChoiceIfNeeded(workingGame)
                                        if (workingGame.isFinished) {
                                            storeGameState(gameId, workingGame)
                                            return@withGameLock workingGame
                                        }

                                        if (workingGame.pendingChoice != null) {
                                            updatedGame = workingGame
                                            storeGameState(gameId, updatedGame)
                                            return@withGameLock updatedGame
                                        }
                                    }

                                    workingGame = workingGame.copy(playerEffectResolved = true)

                                    workingGame = activateSentinelle(
                                        currentGame = workingGame,
                                        owner = ChoiceOwner.PLAYER
                                    )
                                }
                            }
                        }
                    }

                    updatedGame = if (
                        workingGame.playerEffectResolved &&
                        workingGame.opponentEffectResolved &&
                        workingGame.pendingChoice == null
                    ) {
                        enterPhase(
                            game = workingGame,
                            phase = TurnPhase.AMBUSH_BEFORE_COMBAT
                        )
                    } else {
                        workingGame
                    }
                }
            }

            // -------------------------------------------------
            // COMBAT
            // -------------------------------------------------
            TurnPhase.COMBAT -> {
                val playerCard = game.lastPlayerCard
                val opponentCard = game.lastOpponentCard

                if (playerCard == null || opponentCard == null) {
                    updatedGame = game.copy(
                        infoMessage = "Aucune carte révélée pour le combat"
                    )
                } else if (game.combatCancelledByDodge) {
                    updatedGame = enterPhase(
                        game = game.copy(
                            combatDamageToPlayer = 0,
                            combatDamageToOpponent = 0,

                            playerEffectivePower = 0,
                            opponentEffectivePower = 0,

                            playerCurrentCardPowerBonus = 0,
                            opponentCurrentCardPowerBonus = 0,

                            playerCurrentCardDamageBonus = 0,
                            opponentCurrentCardDamageBonus = 0,

                            playerCurrentCardBretteurBonus = 0,
                            opponentCurrentCardBretteurBonus = 0,

                            playerCurrentCardVenomousBonus = 0,
                            opponentCurrentCardVenomousBonus = 0,

                            playerCurrentCardHasBruteBonus = false,
                            opponentCurrentCardHasBruteBonus = false,

                            infoMessage = null
                        ),
                        phase = TurnPhase.COMBAT_CLEANUP
                    )
                } else {
                    val playerEffectivePower = CardEffectManager.getEffectivePower(
                        game = game,
                        card = playerCard,
                        ownerGold = game.playerGold,
                        nextCardPowerBonus = game.playerCurrentCardPowerBonus,
                        isPlayer = true
                    )

                    val opponentEffectivePower = CardEffectManager.getEffectivePower(
                        game = game,
                        card = opponentCard,
                        ownerGold = game.opponentGold,
                        nextCardPowerBonus = game.opponentCurrentCardPowerBonus,
                        isPlayer = false
                    )

                    val combatResult = CombatResultResolver.resolve(
                        game = game,
                        playerCard = playerCard,
                        opponentCard = opponentCard,
                        playerPower = playerEffectivePower,
                        opponentPower = opponentEffectivePower
                    )

                    val playerHasBurn = TokenManager.hasToken(
                        game = game,
                        target = ChoiceOwner.PLAYER,
                        tokenId = TokenManager.TokenIds.BURN
                    )

                    val opponentHasBurn = TokenManager.hasToken(
                        game = game,
                        target = ChoiceOwner.OPPONENT,
                        tokenId = TokenManager.TokenIds.BURN
                    )

                    var resolvedGame = game.copy(
                        combatResult = combatResult,
                        combatDamageToPlayer = 0,
                        combatDamageToOpponent = 0,
                        playerEffectivePower = playerEffectivePower,
                        opponentEffectivePower = opponentEffectivePower
                    )

                    val winner = combatResult.winner

                    if (winner != null) {
                        val loser = oppositeOwner(winner)
                        val winnerIsPlayer = winner == ChoiceOwner.PLAYER
                        val winnerCard = if (winnerIsPlayer) playerCard else opponentCard
                        val winnerPower = if (winnerIsPlayer) playerEffectivePower else opponentEffectivePower
                        val loserPower = if (winnerIsPlayer) opponentEffectivePower else playerEffectivePower

                        val calculation = calculateCombatDamage(
                            game = game,
                            combatResult = combatResult,
                            attacker = winner,
                            card = winnerCard,
                            attackerPower = winnerPower,
                            defenderPower = loserPower
                        )

                        // 1. Dégâts de combat, protections incluses.
                        // Une victoire par VOL conserve sa cause dans calculation.
                        val damage = DamageManager.applyDamage(
                            game = resolvedGame,
                            request = DamageRequest(
                                target = loser,
                                type = DamageType.COMBAT,
                                amount = calculation.amount,
                                origin = DamageOrigin(owner = winner, cardId = winnerCard.id),
                                combatCalculation = calculation
                            )
                        )

                        val actualCombatDamage = damage.actualDamage
                        resolvedGame = when (loser) {
                            ChoiceOwner.PLAYER -> damage.game.copy(
                                combatDamageToPlayer = actualCombatDamage
                            )
                            ChoiceOwner.OPPONENT -> damage.game.copy(
                                combatDamageToOpponent = actualCombatDamage
                            )
                        }

                        if (actualCombatDamage > 0) {
                            resolvedGame = GameLogManager.combatDamage(
                                game = resolvedGame,
                                attacker = winner.name,
                                defender = loser.name,
                                damage = actualCombatDamage,
                                attackerPower = winnerPower,
                                defenderPower = loserPower
                            )
                        }

                        if (resolvedGame.isFinished) {
                            storeGameState(gameId, resolvedGame)
                            return@withGameLock resolvedGame
                        }

                        // 2. BRÛLURE : une action distincte du combat.
                        // Elle se déclenche si le porteur a perdu, même contre
                        // un Trappeur dont les dégâts de combat valent zéro.
                        val loserHasBurn = if (loser == ChoiceOwner.PLAYER) playerHasBurn
                        else opponentHasBurn

                        if (loserHasBurn) {
                            val burn = DamageManager.applyDamage(
                                game = resolvedGame,
                                request = DamageRequest(
                                    target = loser,
                                    type = DamageType.BURN,
                                    amount = 1
                                )
                            )

                            resolvedGame = GameLogManager.tokenTriggered(
                                game = burn.game,
                                owner = loser,
                                tokenId = TokenManager.TokenIds.BURN,
                                value = burn.actualDamage
                            )

                            if (resolvedGame.isFinished) {
                                storeGameState(gameId, resolvedGame)
                                return@withGameLock resolvedGame
                            }
                        }

                        // 3. LAME ACÉRÉE : Bretteur se déclenche sur la victoire,
                        // indépendamment des dégâts bloqués.
                        val sharpBlade = CardEffectManager.getSharpBlade(
                            game = game,
                            card = winnerCard,
                            isPlayer = winnerIsPlayer
                        )

                        if (sharpBlade > 0) {
                            resolvedGame = CardEffectManager.applyBretteur(
                                game = resolvedGame,
                                owner = winner,
                                amount = sharpBlade
                            )

                            if (resolvedGame.isFinished) {
                                storeGameState(gameId, resolvedGame)
                                return@withGameLock resolvedGame
                            }
                        }

                        // 4. ROI : soin égal aux dégâts de combat réellement
                        // infligés. La Brûlure est exclue de ce calcul.
                        if (winnerCard.id == CardId.ROI && actualCombatDamage > 0) {
                            resolvedGame = ResourceManager.heal(
                                game = resolvedGame,
                                target = winner,
                                amount = actualCombatDamage,
                                origin = ResourceEventOrigin(
                                    kind = ResourceEventSourceKind.CARD,
                                    owner = winner,
                                    cardId = CardId.ROI
                                )
                            )

                            if (resolvedGame.isFinished) {
                                storeGameState(gameId, resolvedGame)
                                return@withGameLock resolvedGame
                            }
                        }
                    }

                    // Le porteur conserve Brûlure en cas de défaite.
                    // Victoire ou égalité : la Brûlure est retirée.
                    if (playerHasBurn && !combatResult.hasLost(ChoiceOwner.PLAYER)) {
                        resolvedGame = TokenManager.removeAllToken(
                            game = resolvedGame,
                            target = ChoiceOwner.PLAYER,
                            tokenId = TokenManager.TokenIds.BURN
                        )
                    }

                    if (opponentHasBurn && !combatResult.hasLost(ChoiceOwner.OPPONENT)) {
                        resolvedGame = TokenManager.removeAllToken(
                            game = resolvedGame,
                            target = ChoiceOwner.OPPONENT,
                            tokenId = TokenManager.TokenIds.BURN
                        )
                    }

                    // Ouvrir la fenêtre suivante seulement lorsque tous les
                    // sous-effets de combat non terminaux sont résolus.
                    updatedGame = enterPhase(
                        game = resolvedGame,
                        phase = TurnPhase.AMBUSH_BEFORE_POST_COMBAT
                    )

                    debugPower(updatedGame, "POST_COMBAT")
                }
            }

            // -------------------------------------------------
            // POST_COMBAT
            // -------------------------------------------------
            TurnPhase.POST_COMBAT -> {
                var workingGame = game

                if (workingGame.pendingChoice != null) {
                    updatedGame = workingGame
                } else {
                    // Une décision de l'IA peut se terminer immédiatement.
                    // Reprendre alors le post-combat pour résoudre le second camp
                    // avant de passer à la défausse de fin de tour.
                    for (attempt in 0 until 8) {
                        workingGame = PostCombatEffectResolver.apply(workingGame)
                        if (workingGame.isFinished) {
                            storeGameState(gameId, workingGame)
                            return@withGameLock workingGame
                        }
                        if (workingGame.pendingChoice == null && workingGame.activeScryState == null) {
                            break
                        }
                        if (workingGame.pendingChoice != null) {
                            workingGame = resolveAiPendingChoiceIfNeeded(workingGame)
                            if (workingGame.isFinished) {
                                storeGameState(gameId, workingGame)
                                return@withGameLock workingGame
                            }
                        }
                        if (workingGame.pendingChoice != null || workingGame.activeScryState != null) {
                            updatedGame = workingGame.copy(phase = TurnPhase.POST_COMBAT)
                            storeGameState(gameId, updatedGame)
                            return@withGameLock updatedGame
                        }
                    }

                    // Si un sacrifice vient d'être résolu, on relance POST_COMBAT
                    // pour laisser l'autre camp déclencher son éventuel sacrifice.
                    val stillHasMorePostCombatChoices = workingGame.pendingChoice != null

                    if (stillHasMorePostCombatChoices) {
                        updatedGame = workingGame.copy(
                            phase = TurnPhase.POST_COMBAT
                        )
                    } else {
                        // consommation des bonus "prochaine carte"
                        workingGame = workingGame.copy(
                            playerCurrentCardPowerBonus = 0,
                            opponentCurrentCardPowerBonus = 0,

                            playerCurrentCardDamageBonus = 0,
                            opponentCurrentCardDamageBonus = 0,

                            playerCurrentCardBretteurBonus = 0,
                            opponentCurrentCardBretteurBonus = 0,

                            playerCurrentCardVenomousBonus = 0,
                            opponentCurrentCardVenomousBonus = 0,

                            playerCurrentCardHasBruteBonus = false,
                            opponentCurrentCardHasBruteBonus = false
                        )
                        // Les protections et restitutions sont intégralement
                        // résolues par DamageManager lors des actions concernées.
                        // Ne jamais réappliquer ici un plancher de PV.

                        workingGame = WinConditionManager.finalizeIfNeeded(workingGame)

                        updatedGame = if (workingGame.isFinished) {
                            workingGame
                        } else {
                            enterPhase(
                                game = workingGame,
                                phase = TurnPhase.COMBAT_CLEANUP
                            )
                        }
                    }
                }
            }

            // -------------------------------------------------
            // COMBAT_CLEANUP
            // -------------------------------------------------
            TurnPhase.COMBAT_CLEANUP -> {

                if (game.combatCancelledByDodge) {

                    // ESQUIVE : aucun combat n'a eu lieu.
                    // Les deux cartes vont directement à la défausse.
                    val discardedGame = game.copy(
                        playerDiscard = game.playerDiscard +
                                listOfNotNull(game.lastPlayerCard),

                        opponentDiscard = game.opponentDiscard +
                                listOfNotNull(game.lastOpponentCard),

                        lastPlayerCard = null,
                        lastOpponentCard = null,

                        combatCancelledByDodge = false,

                        delayedEffects = game.delayedEffects.filter {
                            it.timing != DelayedEffectTiming.END_TURN
                        }
                    )

                    updatedGame = enterPhase(
                        game = CardMovementEventManager.recordRevealedDiscards(
                            before = game,
                            after = discardedGame,
                            playerDiscarded = game.lastPlayerCard,
                            opponentDiscarded = game.lastOpponentCard
                        ),
                        phase = TurnPhase.AMBUSH_BEFORE_SHOP
                    )

                } else {

                    // Les destructions et déplacements tactiques ont déjà
                    // été résolus pendant POST_COMBAT.

                    val playerCardToDiscard = game.lastPlayerCard?.let { card ->
                        game.playerDiscardReplacementCardId?.let { replacementId ->
                            CardCatalog.getCard(replacementId)
                        } ?: card
                    }

                    val opponentCardToDiscard = game.lastOpponentCard?.let { card ->
                        game.opponentDiscardReplacementCardId?.let { replacementId ->
                            CardCatalog.getCard(replacementId)
                        } ?: card
                    }

                    val discardedGame = game.copy(
                        playerDiscard = game.playerDiscard +
                                listOfNotNull(playerCardToDiscard),

                        opponentDiscard = game.opponentDiscard +
                                listOfNotNull(opponentCardToDiscard),

                        lastPlayerCard = null,
                        lastOpponentCard = null,

                        playerDiscardReplacementCardId = null,
                        opponentDiscardReplacementCardId = null,

                        delayedEffects = game.delayedEffects.filter {
                            it.timing != DelayedEffectTiming.END_TURN
                        }
                    )

                    updatedGame = enterPhase(
                        game = CardMovementEventManager.recordRevealedDiscards(
                            before = game,
                            after = discardedGame,
                            playerDiscarded = playerCardToDiscard,
                            opponentDiscarded = opponentCardToDiscard
                        ),
                        phase = TurnPhase.AMBUSH_BEFORE_SHOP
                    )
                }
            }

            // -------------------------------------------------
            // SHOP_RESOLUTION
            // -------------------------------------------------
            TurnPhase.SHOP_RESOLUTION -> {

                var workingGame = applyShopDeadlineIfNeeded(game)

                if (workingGame.shopRoundState != ShopRoundState.IDLE) {

                    // Un cycle est déjà engagé :
                    // reprise sans nouvelle validation des intentions.
                    updatedGame = continueShopRound(workingGame)

                } else if (workingGame.pendingChoice != null) {

                    updatedGame = workingGame

                } else {

                    if (
                        !haveBothPlayersPassedShop(workingGame) &&
                        isAiControlledOpponent(workingGame)
                    ) {
                        workingGame = assignAiShopIntentIfNeeded(
                            workingGame
                        )
                    }

                    updatedGame = when {

                        haveBothPlayersPassedShop(workingGame) -> {
                            enterPhase(
                                game = workingGame,
                                phase = TurnPhase.END_TURN
                            ).copy(
                                infoMessage = "Fin de la phase d'achat"
                            )
                        }

                        !isShopRoundReadyToResolve(workingGame) -> {
                            workingGame.copy(
                                phase = TurnPhase.SHOP_RESOLUTION,
                                infoMessage =
                                    "Phase d'achat : en attente des choix"
                            )
                        }

                        else -> {
                            continueShopRound(
                                workingGame.copy(
                                    shopRoundState =
                                        ShopRoundState.FIRST_PURCHASE
                                )
                            )
                        }
                    }
                }
            }

            // -------------------------------------------------
            // END_TURN
            // -------------------------------------------------
            TurnPhase.END_TURN -> {

                val cleanedGame = clearShopStateForNewRound(
                    game.copy(
                        turnNumber = game.turnNumber + 1,
                        playerReady = false,
                        opponentReady = true,

                        lastPlayerCard = null,
                        lastOpponentCard = null,
                        playerDisplayedTurnCard = null,
                        opponentDisplayedTurnCard = null,

                        delayedEffects = game.delayedEffects.filter {
                            it.timing != DelayedEffectTiming.END_TURN
                        },

                        pendingChoice = null,
                        playerPaladinProtectionActive = false,
                        opponentPaladinProtectionActive = false,
                        combatDamageToPlayer = 0,
                        combatDamageToOpponent = 0
                    )
                )

                updatedGame = enterPhase(
                    game = cleanedGame,
                    phase = TurnPhase.AMBUSH_BEFORE_REVEAL
                )
            }

            // -------------------------------------------------
            // AMBUSH WINDOWS
            // -------------------------------------------------
            TurnPhase.AMBUSH_BEFORE_REVEAL,
            TurnPhase.AMBUSH_BEFORE_EFFECTS,
            TurnPhase.AMBUSH_BEFORE_COMBAT,
            TurnPhase.AMBUSH_BEFORE_POST_COMBAT,
            TurnPhase.AMBUSH_BEFORE_SHOP -> {

                val deadlineExpired = game.phaseDeadlineAtMillis?.let {
                    System.currentTimeMillis() >= it
                } ?: false

                updatedGame = when {
                    // Tant que le délai n'est pas écoulé,
                    // on conserve la fenêtre tactique et ses choix.
                    !deadlineExpired -> {
                        game
                    }

                    // Le délai de déclaration ou de résolution a expiré.
                    // Le passage annule également un éventuel choix inachevé.
                    game.currentAmbushActor != null -> {
                        resolveAiAmbushActionsIfNeeded(
                            passAmbushWindowInternal(
                                game = game,
                                owner = game.currentAmbushActor
                            )
                        )
                    }

                    // Aucun joueur ne pouvait agir :
                    // les 0,5 seconde d'affichage sont écoulées.
                    else -> {
                        advancePastAmbushWindow(game)
                    }
                }
            }

        }

        storeGameState(gameId, updatedGame)

        updatedGame
    }


    // =========================================================
    // 9. CHOIX INTERACTIFS
    // =========================================================
    private fun resolveRunePendingChoice(
        game: GameState,
        choice: String
    ): GameState? {
        val pendingChoice = game.pendingChoice ?: return null

        if (pendingChoice.type != "RUNE_DESTROY_OPPONENT_AMBUSH") {
            return null
        }

        val owner = pendingChoice.owner

        val targetSide = if (owner == ChoiceOwner.PLAYER) {
            CardDestroyManager.Side.OPPONENT
        } else {
            CardDestroyManager.Side.PLAYER
        }

        if (!choice.startsWith("AMBUSH:")) {
            return game.copy(infoMessage = "Choix invalide")
        }

        val index = choice.removePrefix("AMBUSH:").toIntOrNull()
            ?: return game.copy(infoMessage = "Choix invalide")

// Sécurité : le choix doit faire partie des options proposées.
        if ("AMBUSH:$index" !in pendingChoice.options) {
            return game.copy(infoMessage = "Choix invalide")
        }

        val result = CardDestroyManager.destroyAt(
            game = game,
            owner = targetSide,
            zone = CardDestroyManager.Zone.AMBUSH,
            index = index,
            cause = CardDestroyManager.Cause.OPPONENT_EFFECT
        )

        if (!result.destroyed) {
            return resumeAmbushAfterPendingChoice(
                game = result.game.copy(
                    pendingChoice = null,
                    infoMessage = "Destruction impossible : ${result.failure}"
                ),
                owner = owner
            )
        }

        return resumeAmbushAfterPendingChoice(
            game = result.game.copy(
                pendingChoice = null,
                infoMessage = null
            ),
            owner = owner
        )
    }

    fun resolvePendingChoice(
        gameId: String,
        choice: String,
        isPlayer: Boolean
    ): GameState? = withGameLock(gameId) {

        val game = games[gameId] ?: return@withGameLock null

        if (game.isFinished) {
            return@withGameLock game
        }

        val pendingChoice = game.pendingChoice
            ?: return@withGameLock game

        val expectedOwner = if (isPlayer) {
            ChoiceOwner.PLAYER
        } else {
            ChoiceOwner.OPPONENT
        }

        if (pendingChoice.owner != expectedOwner) {
            System.err.println(
                "[WARNING] Unauthorized pending choice resolution: " +
                        "gameId=$gameId, requester=$expectedOwner, " +
                        "owner=${pendingChoice.owner}"
            )

            return@withGameLock game
        }


        // Sécurité des choix interactifs pendant une embuscade.
        // Le délai est celui démarré à l'ouverture du menu Action :
        // aucun nouveau délai n'est accordé pour un pendingChoice.
        if (
            isAmbushPhase(game.phase) &&
            game.ambushActionMenuOpen &&
            game.pendingChoice != null
        ) {
            val deadline = game.phaseDeadlineAtMillis

            if (
                deadline != null &&
                System.currentTimeMillis() >= deadline
            ) {
                // Le moteur traitera l'expiration et le passage
                // lors de sa prochaine résolution de phase.
                return@withGameLock game
            }
        }


        val runeResolvedGame = resolveRunePendingChoice(
            game = game,
            choice = choice
        )

        if (runeResolvedGame != null) {
            storeGameState(gameId, runeResolvedGame)
            return@withGameLock runeResolvedGame
        }

        val pendingChoiceBeforeResolution = game.pendingChoice

        var updatedGame = CardEffectManager.resolvePendingChoice(
            game = game,
            choice = choice
        )

        if (updatedGame.isFinished) {
            storeGameState(gameId, updatedGame)
            return@withGameLock updatedGame
        }

        // Reprise de la fenêtre tactique lorsque
        // tous les choix interactifs sont terminés.
        val tacticalChoiceJustFinished =
            isAmbushPhase(game.phase) &&
                    game.ambushActionMenuOpen &&
                    pendingChoiceBeforeResolution != null &&
                    updatedGame.pendingChoice == null &&
                    updatedGame.activeScryState == null

        if (tacticalChoiceJustFinished) {
            updatedGame = resumeAmbushAfterPendingChoice(
                game = updatedGame,
                owner = pendingChoiceBeforeResolution!!.owner
            )
        }

        // Reprise automatique d'un cycle d'achat interrompu
        // par un ou plusieurs choix interactifs.
        if (
            !updatedGame.isFinished &&
            updatedGame.phase == TurnPhase.SHOP_RESOLUTION &&
            updatedGame.shopRoundState != ShopRoundState.IDLE
        ) {
            updatedGame = continueShopRound(updatedGame)
        }

        storeGameState(gameId, updatedGame)
        updatedGame
    }

    // =========================================================
    // 10. AUTO-ADVANCE JUSQU’AU PROCHAIN POINT DE DÉCISION
    // =========================================================

    fun isPlayerDecisionPoint(game: GameState): Boolean {
        if (game.isFinished) return true
        if (game.pendingChoice != null) return true

        return when (game.phase) {
            TurnPhase.PRE_START -> true
            TurnPhase.SHOP_RESOLUTION ->
                !isAiControlledOpponent(game) || !game.playerPassedShop
            TurnPhase.END_TURN -> true

            TurnPhase.AMBUSH_BEFORE_REVEAL,
            TurnPhase.AMBUSH_BEFORE_EFFECTS,
            TurnPhase.AMBUSH_BEFORE_COMBAT,
            TurnPhase.AMBUSH_BEFORE_POST_COMBAT,
            TurnPhase.AMBUSH_BEFORE_SHOP ->
                game.currentAmbushActor != null

            TurnPhase.REVEAL,
            TurnPhase.EFFECTS,
            TurnPhase.COMBAT,
            TurnPhase.POST_COMBAT,
            TurnPhase.COMBAT_CLEANUP -> false
        }
    }

    fun advanceUntilDecision(
        gameId: String,
        isPlayer: Boolean = true,
        preStartOnly: Boolean = false
    ): GameState? = withGameLock(gameId) {
        var game = games[gameId] ?: return@withGameLock null
        if (game.isFinished) return@withGameLock game

        // Le signal automatique envoyé à la fin du VS est idempotent :
        // une requête retardée/rejouée ne doit jamais valider la phase suivante.
        // Ce contrôle doit rester SOUS le verrou de la partie.
        if (preStartOnly && (!isPvpMode(game) || game.phase != TurnPhase.PRE_START)) {
            return@withGameLock game
        }

        var safetyCounter = 0

        if (
            isAmbushPhase(game.phase) &&
            isPlayerDecisionPoint(game) &&
            !canResolveCurrentPhase(game)
        ) {
            return@withGameLock game
        }

        if (
            isPvpMode(game) &&
            isPlayerDecisionPoint(game) &&
            !isAmbushPhase(game.phase) &&
            game.phase != TurnPhase.SHOP_RESOLUTION
        ) {
            val markedGame = if (isPlayer) {
                game.copy(
                    playerAdvanceReady = true,
                    infoMessage = "En attente de l'autre joueur"
                )
            } else {
                game.copy(
                    opponentAdvanceReady = true,
                    infoMessage = "En attente de l'autre joueur"
                )
            }

            // Si un seul des deux joueurs a validé, on s'arrête ici.
            if (!markedGame.playerAdvanceReady || !markedGame.opponentAdvanceReady) {
                storeGameState(gameId, markedGame)
                return@withGameLock markedGame
            }

            // Les deux joueurs ont validé : on réinitialise l'attente
            // puis on laisse le moteur avancer réellement.
            game = markedGame.copy(
                playerAdvanceReady = false,
                opponentAdvanceReady = false,
                playerReady = true,
                opponentReady = true,
                infoMessage = null
            )

            storeGameState(gameId, game)
        }

        if (isPlayerDecisionPoint(game)) {
            val next = advanceTrainingGame(gameId) ?: return@withGameLock null
            game = next
        }

        while (!isPlayerDecisionPoint(game)) {

            // Une phase chronométrée est actuellement ouverte :
            // le serveur attend simplement sa deadline au lieu
            // d'appeler le moteur en boucle inutilement.
            if (isWaitingForPhaseDeadline(game)) {
                break
            }

            val next = advanceTrainingGame(gameId) ?: return@withGameLock null
            game = next

            safetyCounter++

            if (safetyCounter > 20) {
                break
            }
        }

        game
    }

    //===========================================================
    //======== Forfait ==========================================
    //===========================================================
    fun forfeitGame(
        gameId: String,
        forfeitingUserId: Int
    ): GameState? = withGameLock(gameId) {

        val game = games[gameId] ?: return@withGameLock null

        if (
            forfeitingUserId != game.playerUserId &&
            forfeitingUserId != game.opponentUserId
        ) {
            System.err.println(
                "[WARNING][SECURITY][UNAUTHORIZED_FORFEIT] " +
                        "userId=$forfeitingUserId gameId=$gameId"
            )

            return@withGameLock null
        }

        if (game.isFinished) {
            return@withGameLock game
        }

        val result = when (forfeitingUserId) {
            game.playerUserId -> "LOSS"
            game.opponentUserId -> "WIN"
            else -> return@withGameLock null
        }

        val finishedGame = game.copy(
            isFinished = true,
            resultStatus = GameResultStatus.PENDING,
            result = result,
            endReason = GameEndReason.FORFEIT,
            finishedAtMillis = System.currentTimeMillis(),
            loserHpBeforeForcedDefeat = if (result == "LOSS") {
                game.playerHp
            } else {
                game.opponentHp
            },
            phase = TurnPhase.POST_COMBAT,
            pendingChoice = null,
            activeScryState = null,
            infoMessage = "Partie terminée par abandon"
        )

        val eventGame = GameplayEventManager.recordFinished(
            game = finishedGame,
            phase = game.phase
        )

        storeGameState(gameId, eventGame)

        eventGame
    }
}