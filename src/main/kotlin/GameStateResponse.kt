package com.battleon

import kotlinx.serialization.Serializable

// =========================================================
// RÉCOMPENSES PERSONNELLES DE FIN DE PARTIE
// =========================================================

@Serializable
data class GameRewardsResponse(
    val xp: PlayerProgressionService.XpGrantResult? = null,
    val elo: EloRules.EloChange? = null,
    val soloReward: SoloGameRewardsResponse? = null,
    val opponentElo: EloRules.EloChange? = null
)

@Serializable
data class SoloGameRewardsResponse(
    val rewardGranted: Boolean = false,
    val gems: Int = 0,
    val dust: Int = 0,
    val runeIds: List<String> = emptyList(),
    val cardIds: List<String> = emptyList(),
    val titleIds: List<String> = emptyList(),
    val avatarIds: List<String> = emptyList(),
    val skinIds: List<String> = emptyList()
)

// =========================================================
// TAVERNE INDIVIDUELLE
// =========================================================

@Serializable
data class IndividualTavernResponse(
    val slots: List<TavernSlot>,
    val drawPileCount: Int,
    val discardPileCount: Int,
    val discardPile: List<Card>
)

// =========================================================
// SCRUTAGE
// =========================================================

@Serializable
data class ScryStateResponse(
    val sourceCardId: String,
    val resolver: ChoiceOwner,
    val target: ChoiceOwner,
    val amount: Int,
    val canDiscardViewedCards: Boolean,
    val revealedCards: List<Card>,
    val cardsToReturnOnTop: List<Card>,
    val cardsToDiscard: List<Card>,
    val selectedCardIndex: Int? = null
)

// =========================================================
// ÉTAT DE PARTIE TRANSMISSIBLE AU CLIENT
// =========================================================

@Serializable
data class GameStateResponse(

    // =====================================================
    // 1. IDENTITÉ DE LA PARTIE
    // =====================================================

    val gameId: String,
    val mode: String,
    val isCardTrial: Boolean,
    val soloMissionId: String? = null,
    val soloDifficulty: String? = null,

    // =====================================================
    // 2. AVANCEMENT DE LA PARTIE
    // =====================================================

    val turnNumber: Int,
    val phase: TurnPhase,

    val phaseEnteredAtMillis: Long? = null,
    val phaseResolutionRequested: Boolean,

    val phaseExecutionStatus: PhaseExecutionStatus,
    val tacticalWindowStatus: TacticalWindowStatus,
    val tacticalWindowId: Long,

    val playerHasTacticalAction: Boolean,
    val opponentHasTacticalAction: Boolean,

    val playerTacticalExtensionUsed: Boolean,
    val opponentTacticalExtensionUsed: Boolean,

    val phaseDeadlineAtMillis: Long? = null,
    val serverNowAtMillis: Long,

    // =====================================================
    // 3. FIN DE PARTIE
    // =====================================================

    val isFinished: Boolean,
    val result: String? = null,
    val resultStatus: GameResultStatus,
    val endReason: GameEndReason? = null,

    val rewards: GameRewardsResponse? = null,

    // =====================================================
    // 4. ÉTAT DE PRÉPARATION DES JOUEURS
    // =====================================================

    val playerReady: Boolean,
    val opponentReady: Boolean,

    val playerAdvanceReady: Boolean,
    val opponentAdvanceReady: Boolean,

    // =====================================================
    // 5. IDENTITÉ DES JOUEURS
    // =====================================================

    val playerName: String,
    val opponentName: String,

    val playerUserId: Int? = null,
    val opponentUserId: Int? = null,

    // =====================================================
    // 6. RESSOURCES PRINCIPALES
    // =====================================================

    val playerHp: Int,
    val opponentHp: Int,

    val playerGold: Int,
    val opponentGold: Int,

    // =====================================================
    // 7. ZONES DE CARTES
    // =====================================================

    val playerDeckCount: Int,
    val opponentDeckCount: Int,

    val playerDiscard: List<Card>,
    val opponentDiscard: List<Card>,

    val playerAmbush: List<TacticalCard>,
    val opponentAmbush: List<TacticalCard>,

    val playerAvailableRuneIds: List<String>,
    val opponentAvailableRuneIds: List<String>,

    // =====================================================
    // 8. FENÊTRE TACTIQUE
    // =====================================================

    val ambushPriorityPlayerFirst: Boolean? = null,
    val currentAmbushActor: ChoiceOwner? = null,

    val ambushActionMenuOpen: Boolean,

    val playerHasAmbushAction: Boolean,
    val opponentHasAmbushAction: Boolean,

    val playerPassedCurrentAmbushWindow: Boolean,
    val opponentPassedCurrentAmbushWindow: Boolean,

    // =====================================================
    // 9. JETONS
    // =====================================================

    val playerTokens: List<TokenStack>,
    val opponentTokens: List<TokenStack>,

    // =====================================================
    // 10. BONUS TEMPORAIRES
    // =====================================================

    val playerNextCardPowerBonus: Int,
    val opponentNextCardPowerBonus: Int,

    val playerNextCardDamageBonus: Int,
    val opponentNextCardDamageBonus: Int,

    val playerNextCardHasBrute: Boolean,
    val opponentNextCardHasBrute: Boolean,

    // =====================================================
    // 11. CARTES RÉVÉLÉES
    // =====================================================

    val lastPlayerCard: Card? = null,
    val lastOpponentCard: Card? = null,

    val playerDisplayedTurnCard: Card? = null,
    val opponentDisplayedTurnCard: Card? = null,

    val playerEffectivePower: Int,
    val opponentEffectivePower: Int,

    // Force de présentation, indépendante du résultat de combat mémorisé.
    val playerLivePower: Int? = null,
    val opponentLivePower: Int? = null,

    // =====================================================
    // 12. ANIMATIONS DE COMBAT
    // =====================================================

    val combatDamageToPlayer: Int,
    val combatDamageToOpponent: Int,

    val effectAnimationOrder: List<String>,

    // =====================================================
    // 13. TAVERNE
    // =====================================================

    val tavernType: TavernType,

    val shopEntries: List<ShopEntry>,

    val playerTavern: IndividualTavernResponse? = null,
    val opponentTavern: IndividualTavernResponse? = null,

    val playerPurchasedCardCounts: Map<String, Int>,
    val opponentPurchasedCardCounts: Map<String, Int>,

    val playerPendingShopPurchaseCardId: String? = null,
    val opponentPendingShopPurchaseCardId: String? = null,

    val playerPendingShopPurchaseSlotIndex: Int? = null,
    val opponentPendingShopPurchaseSlotIndex: Int? = null,

    val playerShopStatus: ShopPurchaseStatus,
    val opponentShopStatus: ShopPurchaseStatus,

    val shopPriorityPlayerFirst: Boolean? = null,
    val currentShopBuyerIsPlayer: Boolean? = null,

    val shopRoundState: ShopRoundState,

    val coinFlipEvents: List<CoinFlipEvent> = emptyList(),

    val shopRoundResultId: Long = 0L,
    val playerLastShopRoundStatus: ShopPurchaseStatus = ShopPurchaseStatus.NONE,
    val opponentLastShopRoundStatus: ShopPurchaseStatus = ShopPurchaseStatus.NONE,

    val playerPassedShop: Boolean,
    val opponentPassedShop: Boolean,

    // =====================================================
    // 14. CHOIX INTERACTIFS
    // =====================================================

    val pendingChoice: PendingChoice? = null,
    val activeScryState: ScryStateResponse? = null,

    val pendingChoiceOwner: ChoiceOwner? = null,
    val activeScryResolver: ChoiceOwner? = null,

    val playerAbilitiesBlocked: Boolean,
    val opponentAbilitiesBlocked: Boolean,

    val playerPostCombatSacrificeHandled: Boolean,
    val opponentPostCombatSacrificeHandled: Boolean,

    // =====================================================
    // 15. ENRAGÉ
    // =====================================================

    val playerEnragePurchasedOptions: Set<String>,
    val opponentEnragePurchasedOptions: Set<String>,

    val playerEnrageCombatDamage: Int,
    val opponentEnrageCombatDamage: Int,

    // =====================================================
    // 16. JOURNAL DE PARTIE
    // =====================================================

    val logEntries: List<GameLogEntry>,
    val infoMessage: String? = null,

    // Transport optionnel des événements résolus (curseur du client).
    val gameplayEventBatch: GameplayEventBatchResponse? = null,

    // Disponibilités du seul joueur destinataire, dans son menu déclaré.
    val availableTokenActionIds: List<String> = emptyList(),
    val availableDiscardActionCardIds: List<String> = emptyList(),

    // Cosmétiques équipés à la création de la partie, ordre serveur.
    val playerCosmetics: DuelCosmeticSnapshot? = null,
    val opponentCosmetics: DuelCosmeticSnapshot? = null,
    // Délai du destinataire uniquement, exprimé en heure serveur.
    val emoteAvailableAtMillis: Long = 0L
)