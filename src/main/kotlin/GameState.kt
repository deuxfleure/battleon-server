package com.battleon

import kotlinx.serialization.Serializable

@Serializable
enum class TurnPhase {
    PRE_START,

    AMBUSH_BEFORE_REVEAL,
    REVEAL,

    AMBUSH_BEFORE_EFFECTS,
    EFFECTS,

    AMBUSH_BEFORE_COMBAT,
    COMBAT,

    AMBUSH_BEFORE_POST_COMBAT,
    POST_COMBAT,
    COMBAT_CLEANUP,

    AMBUSH_BEFORE_SHOP,
    SHOP_RESOLUTION,

    END_TURN
}

@Serializable
enum class ScryCompletionContext {
    CARD_EFFECT,
    AMBUSH,
    POST_COMBAT
}

@Serializable
data class TokenStack(
    val tokenId: String,
    val amount: Int
)

@Serializable
data class GameLogEntry(
    val turnNumber: Int,
    val key: String,
    val params: Map<String, String> = emptyMap()
)

@Serializable
data class PendingChoice(
    val type: String,
    val cardId: String,
    val options: List<String>,
    val message: String,
    val owner: ChoiceOwner,

    val ownerGold: Int? = null,
    val ownerCurrentPower: Int? = null,
    val opponentCurrentPower: Int? = null,

    // Utilisé par certains choix spéciaux, comme le Chaman,
    // pour afficher les cartes regardées sans les déplacer immédiatement.
    val previewOwnTopCard: Card? = null,
    val previewOpponentTopCard: Card? = null,
    val deckCount: Int? = null,
    val beastCount: Int? = null,
    val opponentCardId: String? = null
)

@Serializable
data class NextRevealPredictionEffect(
    // Carte qui a créé cet effet (utile pour le futur)
    val sourceCardId: CardId,

    // Nom de la carte pariée par le joueur
    val predictedCardName: String,

    // Bonus de force à donner si la prédiction est correcte
    val powerBonusOnMatch: Int = 0
)

@Serializable
data class ChainedScry(
    val target: ChoiceOwner,
    val amount: Int,
    val canDiscardViewedCards: Boolean = true
)

@Serializable
data class ScryState(
    // Carte source de l'effet
    val sourceCardId: String,

    // Qui résout l'effet
    val resolver: ChoiceOwner,

    // Quelle pile est ciblée
    // PLAYER = sa propre pile
    // OPPONENT = pile adverse
    val target: ChoiceOwner,

    // Nombre de cartes que l'on voulait regarder à l'origine
    val amount: Int,

    val completionContext: ScryCompletionContext = ScryCompletionContext.CARD_EFFECT,

    // Scrutage à lancer immédiatement après celui-ci.
    // null = le scrutage actuel termine normalement son contexte.
    val chainedScry: ChainedScry? = null,

    // Est-ce que les cartes scrutées peuvent être défaussées ?
    // true = Scruter / Scruter sombre
    // false = regarder et remettre uniquement
    val canDiscardViewedCards: Boolean = true,

    // Cartes encore en attente de traitement
    val revealedCards: List<Card>,

    // Cartes que le joueur a choisi de remettre sur le deck
    // IMPORTANT :
    // l'ordre de cette liste correspond à l'ordre des clics sur "Reposer"
    val cardsToReturnOnTop: List<Card> = emptyList(),

    // Cartes que le joueur a choisi de défausser
    val cardsToDiscard: List<Card> = emptyList(),

    // Carte actuellement sélectionnée par le joueur dans le scrutage
    val selectedCardIndex: Int? = null
)

@Serializable
data class PostCombatEffectProgress(
    val cardId: CardId,
    val owner: ChoiceOwner,
    val nextEffectIndex: Int = 0,
    val completed: Boolean = false
)


@Serializable
enum class TacticalWindowStatus {
    CLOSED,
    OPEN,
    PAUSED
}

@Serializable
enum class PhaseExecutionStatus {
    NOT_STARTED,
    RESOLVING,
    WAITING_FOR_CHOICE,
    RESOLVED
}

@Serializable
enum class GameEndReason {
    NATURAL,
    FORFEIT,
    DISCONNECTION
}

@Serializable
enum class GameResultStatus {
    NOT_STARTED,
    PENDING,
    PROCESSED,
    FAILED,
    UNCERTAIN
}


@Serializable
data class GameState(

    // =========================================================
    // 1. IDENTITÉ DE LA PARTIE
    // =========================================================
    val gameId: String,
    val mode: String,
    val isCardTrial: Boolean = false,
    val soloMissionId: String? = null,
    val soloDifficulty: String? = null,
    val soloAiType: String? = null,

    // =========================================================
    // 2. AVANCEMENT GLOBAL DE LA PARTIE
    // =========================================================
    val turnNumber: Int = 0,
    val phase: TurnPhase = TurnPhase.PRE_START,
    // Cycle générique des phases.
    //
    // phaseEnteredAtMillis indique quand le moteur est entré dans la phase actuelle.
    // phaseResolutionRequested indique que la fenêtre d'observation / interruption
    // est terminée et que la phase peut maintenant être résolue.
    val phaseEnteredAtMillis: Long? = null,
    val phaseResolutionRequested: Boolean = false,


    // =========================================================
    // MOTEUR 0.2.1 — RÉSOLUTION DES PHASES
    // =========================================================

    val phaseExecutionStatus: PhaseExecutionStatus =
        PhaseExecutionStatus.NOT_STARTED,

    // Fenêtre tactique associée à la phase courante.
    val tacticalWindowStatus: TacticalWindowStatus =
        TacticalWindowStatus.CLOSED,

    // Identifiant de la fenêtre tactique actuelle.
    // Permet de distinguer deux ouvertures successives.
    val tacticalWindowId: Long = 0L,

    // Disponibilité calculée par le serveur.
    val playerHasTacticalAction: Boolean = false,
    val opponentHasTacticalAction: Boolean = false,

    // Indique si ACTION a déjà été utilisé dans cette fenêtre.
    val playerTacticalExtensionUsed: Boolean = false,
    val opponentTacticalExtensionUsed: Boolean = false,


    // Deadline serveur de la phase / action temporisée actuelle.
    // null = aucune limite de temps active.
    val phaseDeadlineAtMillis: Long? = null,

    // Heure serveur au moment où cet état est envoyé au client.
    // Utilisée uniquement pour calculer localement le temps restant
    // sans supposer que l'horloge Android est synchronisée avec le serveur.
    val serverNowAtMillis: Long? = null,

    val isFinished: Boolean = false,
    val result: String? = null,
    val resultStatus: GameResultStatus = GameResultStatus.NOT_STARTED,

    val playerXpReward: PlayerProgressionService.XpGrantResult? = null,
    val opponentXpReward: PlayerProgressionService.XpGrantResult? = null,

    val playerEloChange: EloRules.EloChange? = null,
    val opponentEloChange: EloRules.EloChange? = null,

    val endReason: GameEndReason? = null,
    val loserHpBeforeForcedDefeat: Int? = null,
    val finishedAtMillis: Long? = null,

    val playerStartingHp: Int = 20,
    val opponentStartingHp: Int = 20,

    val playerStartingElo: Int? = null,
    val opponentStartingElo: Int? = null,
    val playerStartingRank: Int? = null,
    val opponentStartingRank: Int? = null,

    val soloRewardGranted: Boolean = false,

    val soloRewardGems: Int = 0,
    val soloRewardDust: Int = 0,

    val soloRewardRuneIds: List<String> = emptyList(),
    val soloRewardCardIds: List<String> = emptyList(),
    val soloRewardTitleIds: List<String> = emptyList(),
    val soloRewardAvatarIds: List<String> = emptyList(),
    val soloRewardSkinIds: List<String> = emptyList(),

    // =========================================================
    // 3. ÉTAT DE PRÉPARATION DES JOUEURS
    // =========================================================
    val playerReady: Boolean = false,
    val opponentReady: Boolean = false,

    // Utilisé en multijoueur pour savoir qui a cliqué sur "Phase suivante"
    val playerAdvanceReady: Boolean = false,
    val opponentAdvanceReady: Boolean = false,

    // variable de hearthbeat
    val playerLastSeenAtMillis: Long? = null,
    val opponentLastSeenAtMillis: Long? = null,

    // =========================================================
    // 4. IDENTITÉ DES JOUEURS
    // =========================================================
    val playerName: String,
    val opponentName: String,

    // Identifiants des vrais utilisateurs.
    // En mode TRAINING, opponentUserId reste null car l'adversaire est l'IA.
    val playerUserId: Int? = null,
    val opponentUserId: Int? = null,

    // =========================================================
    // 5. RESSOURCES PRINCIPALES
    // =========================================================
    val playerHp: Int,
    val opponentHp: Int,

    val playerGold: Int,
    val opponentGold: Int,

    val playerPaladinProtectionActive: Boolean = false,
    val opponentPaladinProtectionActive: Boolean = false,

    val hpLossThisTurn: TurnHpLossState = TurnHpLossState(),

    // =========================================================
    // 6. ZONES DE CARTES
    // =========================================================
    val playerDeck: List<Card>,
    val opponentDeck: List<Card>,

    val playerDiscard: List<Card>,
    val opponentDiscard: List<Card>,

    val playerAmbush: List<TacticalCard> = emptyList(),
    val opponentAmbush: List<TacticalCard> = emptyList(),

    // =========================================================
    // 6.b RUNES ENCORE DISPONIBLES DANS CETTE PARTIE
    // Une rune utilisée sera retirée définitivement de cette liste.
    // =========================================================
    val playerAvailableRuneIds: List<String> = emptyList(),
    val opponentAvailableRuneIds: List<String> = emptyList(),

    // =========================================================
    // 6.c RÉSOLUTION DE LA FENÊTRE D'EMBUSCADE
    //
    // ambushPriorityPlayerFirst :
    //   camp qui avait la priorité à l'ouverture de cette fenêtre.
    //
    // currentAmbushActor :
    //   camp qui doit actuellement choisir d'activer quelque chose
    //   ou de passer.
    //
    // playerPassedCurrentAmbushWindow / opponentPassedCurrentAmbushWindow :
    //   indique qu'un camp a définitivement passé pour cette fenêtre.
    // =========================================================
    val ambushPriorityPlayerFirst: Boolean? = null,
    val currentAmbushActor: ChoiceOwner? = null,

    // Indique que le joueur prioritaire a ouvert le menu Action.
    // Le délai de résolution de 10/5 secondes commence à cet instant.
    // false = le joueur est encore dans sa fenêtre de décision.
    val ambushActionMenuOpen: Boolean = false,

    // Disponibilité réelle des actions tactiques,
    // calculée côté serveur pour chaque joueur.
    val playerHasAmbushAction: Boolean = false,
    val opponentHasAmbushAction: Boolean = false,

    val playerPassedCurrentAmbushWindow: Boolean = false,
    val opponentPassedCurrentAmbushWindow: Boolean = false,

    // Le joueur a déjà été réactivé après un passage
    // pendant cette fenêtre tactique.
    // Ses prochains délais seront réduits.
    val playerReactivatedCurrentAmbushWindow: Boolean = false,
    val opponentReactivatedCurrentAmbushWindow: Boolean = false,

    // =========================================================
    // 7. JETONS
    // =========================================================
    val playerTokens: List<TokenStack> = emptyList(),
    val opponentTokens: List<TokenStack> = emptyList(),

    // =========================================================
    // 8. BONUS TEMPORAIRES "PROCHAINE CARTE"
    // =========================================================
    val playerNextCardPowerBonus: Int = 0,
    val opponentNextCardPowerBonus: Int = 0,

    val playerNextCardDamageBonus: Int = 0,
    val opponentNextCardDamageBonus: Int = 0,

    val playerNextCardHasBrute: Boolean = false,
    val opponentNextCardHasBrute: Boolean = false,

    // Bonus transférés depuis "prochaine carte" vers la carte actuellement révélée.
    // Ils sont consommés pendant ce tour, puis remis à zéro en POST_COMBAT.
    val playerCurrentCardPowerBonus: Int = 0,
    val opponentCurrentCardPowerBonus: Int = 0,

    val playerCurrentCardDamageBonus: Int = 0,
    val opponentCurrentCardDamageBonus: Int = 0,

    val playerCurrentCardHasBruteBonus: Boolean = false,
    val opponentCurrentCardHasBruteBonus: Boolean = false,


    // BRETTEUR — bonus temporaire accordé à la carte révélée.
    // Chaque Emblème dépensé pour Bretteur ajoute +1.
    // Conservé jusqu'à la résolution du post-combat.
    val playerCurrentCardBretteurBonus: Int = 0,
    val opponentCurrentCardBretteurBonus: Int = 0,


    // VENIMEUX — bonus accordé à la prochaine carte révélée.
    val playerNextCardVenomousBonus: Int = 0,
    val opponentNextCardVenomousBonus: Int = 0,

    // VENIMEUX — bonus transféré à la carte actuellement révélée.
    // À consommer et réinitialiser selon le cycle des bonus temporaires.
    val playerCurrentCardVenomousBonus: Int = 0,
    val opponentCurrentCardVenomousBonus: Int = 0,

    // ENRAGÉ — options achetées pour la carte révélée.
    // Chaque option ne peut être achetée qu'une fois par sortie.
    val playerEnragePurchasedOptions: Set<String> = emptySet(),
    val opponentEnragePurchasedOptions: Set<String> = emptySet(),

    // Dégâts de combat de base de l'Enragé.
    // 1 par défaut ; le dernier achat à 2 ou 3 dégâts fait foi.
    val playerEnrageCombatDamage: Int = 1,
    val opponentEnrageCombatDamage: Int = 1,

    // Effet de Tique activé pour la carte actuellement révélée.
    // Si true, après le combat le propriétaire est soigné de la différence
    // positive entre sa Force finale et celle de l'adversaire.
    val playerTiqueHealPending: Boolean = false,
    val opponentTiqueHealPending: Boolean = false,

// =========================================================
// 8.b EFFETS DE PRÉDICTION SUR LA PROCHAINE RÉVÉLATION
// Exemple : Le Maître des Carnages parie sur le nom de la
// prochaine carte révélée. Si la prédiction est correcte,
// un bonus est appliqué.
// =========================================================
    val playerNextRevealPredictionEffect: NextRevealPredictionEffect? = null,
    val opponentNextRevealPredictionEffect: NextRevealPredictionEffect? = null,

    // =========================================================
    // 9. CARTES ACTUELLEMENT RÉVÉLÉES
    // =========================================================
    val lastPlayerCard: Card? = null,
    val lastOpponentCard: Card? = null,

    val playerDisplayedTurnCard: Card? = null,
    val opponentDisplayedTurnCard: Card? = null,

    // =========================================================
    // 9b. effet visuel
    // =========================================================

    // Résultat réel du combat, indépendant des dégâts infligés.
    val combatResult: CombatResult = CombatResult(),

    val combatDamageToPlayer: Int = 0,
    val combatDamageToOpponent: Int = 0,

    val effectAnimationOrder: List<String> = emptyList(),

    // =========================================================
    // 10. EFFETS DIFFÉRÉS
    // =========================================================
    val delayedEffects: List<DelayedEffect> = emptyList(),

    // =========================================================
    // 11. SHOP : CONTENU DU MARCHÉ
    // =========================================================
    val shopEntries: List<ShopEntry> = emptyList(),

    // 11b. araignée disponible
    val playerAvailableSpiderCardIds: List<CardId> = emptyList(),
    val opponentAvailableSpiderCardIds: List<CardId> = emptyList(),

    // =========================================================
    // 12. SHOP : HISTORIQUE D’ACHATS
    // Sert pour les règles de type LIMITATION 1 / LIMITATION 2
    // On compte combien d’exemplaires ont été achetés dans la partie
    // même si les cartes ont ensuite été détruites.
    // =========================================================
    val playerPurchasedCardCounts: Map<String, Int> = emptyMap(),
    val opponentPurchasedCardCounts: Map<String, Int> = emptyMap(),

    // =========================================================
    // 12.b : mercenaires
    // =========================================================
    val seasonMercenaryDeck: List<CardId> = emptyList(),
    val playerBoughtSeasonMercenary: Boolean = false,
    val opponentBoughtSeasonMercenary: Boolean = false,

    // =========================================================
    // 13. SHOP : ACHATS EN ATTENTE
    // Carte actuellement demandée pour le prochain passage en shop
    // =========================================================
    val playerPendingShopPurchaseCardId: String? = null,
    val opponentPendingShopPurchaseCardId: String? = null,

    // Emplacement ciblé dans une taverne individuelle.
    // null lorsque la taverne est commune.
    val playerPendingShopPurchaseSlotIndex: Int? = null,
    val opponentPendingShopPurchaseSlotIndex: Int? = null,

    // =========================================================
    // 14. SHOP : STATUT DE LA DEMANDE D’ACHAT
    // Utilisé pour afficher au joueur si sa demande est :
    // - en attente
    // - invalide
    // - acceptée
    // - effectuée
    // =========================================================
    val playerShopStatus: ShopPurchaseStatus = ShopPurchaseStatus.NONE,
    val opponentShopStatus: ShopPurchaseStatus = ShopPurchaseStatus.NONE,

    // Nombre de demandes d'achat refusées à l'IA durant la phase d'achat.
    val trainingAiShopFailureCount: Int = 0,

    // =========================================================
    // 15. SHOP : ORDRE ET ALTERNANCE D’ACHAT
    // shopPriorityPlayerFirst :
    //   indique qui commence la phase shop ce tour
    //
    // currentShopBuyerIsPlayer :
    //   indique à qui c’est le tour de faire son choix maintenant
    //
    // playerPassedShop / opponentPassedShop :
    //   indique si le joueur a décidé de ne plus acheter ce tour
    // =========================================================
    val shopPriorityPlayerFirst: Boolean? = null,
    val currentShopBuyerIsPlayer: Boolean? = null,

    val shopRoundState: ShopRoundState = ShopRoundState.IDLE,

    // Historique des lancers de pièce de la partie.
    val coinFlipEvents: List<CoinFlipEvent> = emptyList(),

    // Dernier résultat complet d'un cycle d'achat PvP.
    val shopRoundResultId: Long = 0L,
    val playerLastShopRoundStatus: ShopPurchaseStatus = ShopPurchaseStatus.NONE,
    val opponentLastShopRoundStatus: ShopPurchaseStatus = ShopPurchaseStatus.NONE,

    val playerPassedShop: Boolean = false,
    val opponentPassedShop: Boolean = false,

    // =========================================================
    // 16. CHOIX INTERACTIFS
    // Sert pour les cartes à choix : Mauvais Génie, Mage, etc.
    // =========================================================
    val pendingChoice: PendingChoice? = null,
    val activeScryState: ScryState? = null,
    val playerEffectResolved: Boolean = false,
    val opponentEffectResolved: Boolean = false,

    // Blocage générique des capacités de la carte révélée.
    // Peut être déclenché par Sentinelle, Trappeur, Diplomate, etc.
    val playerAbilitiesBlocked: Boolean = false,
    val opponentAbilitiesBlocked: Boolean = false,

    // Sacrifice déjà proposé / résolu pendant le post-combat en cours
    val playerPostCombatSacrificeHandled: Boolean = false,
    val opponentPostCombatSacrificeHandled: Boolean = false,

    // VENIMEUX — évite de déclencher deux fois la compétence
    // lorsque le post-combat reprend après un choix.
    val playerPostCombatVenomousHandled: Boolean = false,
    val opponentPostCombatVenomousHandled: Boolean = false,

    // Effets automatiques propres à la carte, résolus une seule fois
    // par combat, même si le post-combat reprend après un choix.
    val playerPostCombatCardEffectResolved: Boolean = false,
    val opponentPostCombatCardEffectResolved: Boolean = false,

    // Ordre du post-combat, calculé une seule fois par combat.
    // Conservé pendant les interruptions et reprises après un choix.
    val postCombatResolutionOrder: ResolutionOrder? = null,

    // Progression des effets successifs, indépendante pour chaque camp.
    // Chaque séquence conserve son état jusqu'au nettoyage du combat.
    val playerPostCombatEffectProgress: PostCombatEffectProgress? = null,
    val opponentPostCombatEffectProgress: PostCombatEffectProgress? = null,

    val playerDiscardReplacementCardId: CardId? = null,
    val opponentDiscardReplacementCardId: CardId? = null,

    // boolean d'esquive activée
    val combatCancelledByDodge: Boolean = false,

    // =========================================================
    // 17. JOURNAL DE PARTIE
    // =========================================================
    val logEntries: List<GameLogEntry> = emptyList(),
    @kotlinx.serialization.Transient
    val gameplayEvents: List<GameplayEvent> = emptyList(),
    val playerEffectivePower: Int = 0,
    val opponentEffectivePower: Int = 0,

    // =========================================================
    // 18. MESSAGE D’INFO / DEBUG / ERREUR
    // Sert à renvoyer un message lisible au client
    // =========================================================
    val infoMessage: String? = null,

    // =========================================================
    // 19. Ambush effects
    // =========================================================
    val playerCardEffectsBlockedByAmbush: Boolean = false,
    val opponentCardEffectsBlockedByAmbush: Boolean = false,

    // =========================================================
    // 20. TAVERN TYPE AND INDIVIDUAL TAVERNS
    // =========================================================
    val tavernType: TavernType = TavernType.SHARED,
    val playerTavern: IndividualTavern? = null,
    val opponentTavern: IndividualTavern? = null,

    // =========================================================
    // 21. Cosmetics
    // =========================================================

    val playerCosmetics: DuelCosmeticSnapshot? = null,
    val opponentCosmetics: DuelCosmeticSnapshot? = null,

    val playerEmoteAvailableAtMillis: Long = 0L,
    val opponentEmoteAvailableAtMillis: Long = 0L,

)

@Serializable
enum class ShopRoundState {
    IDLE,
    FIRST_PURCHASE,
    SECOND_PURCHASE,
    FINISHING
}