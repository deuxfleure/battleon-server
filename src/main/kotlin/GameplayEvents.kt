package com.battleon

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Enveloppe commune de tous les événements de gameplay résolus.
 *
 * eventId est strictement croissant au sein d'une partie. Il ne dépend
 * ni de l'heure ni du nombre de requêtes / changements de phase.
 * Le couple (gameId, eventId) identifie un événement côté consommateur.
 */
@Serializable
data class GameplayEvent(
    val eventId: Long,
    val turnNumber: Int,
    val phase: TurnPhase,
    val payload: GameplayEventPayload
)

@Serializable
enum class GoldEventKind {
    GAIN,
    LOSS,
    SPEND,
    TRANSFER
}

@Serializable
enum class ResourceEventSourceKind {
    CARD,
    RUNE,
    RESHUFFLE,
    SHOP
}

/**
 * Facultatif : ne pas attribuer une origine non connue à un événement.
 * Les dégâts ont déjà leur propre DamageOrigin dans DamageRequest.
 */
@Serializable
data class ResourceEventOrigin(
    val kind: ResourceEventSourceKind,
    val owner: ChoiceOwner? = null,
    val cardId: CardId? = null,
    val runeId: String? = null
)

@Serializable
data class GoldChange(
    val owner: ChoiceOwner,
    val goldBefore: Int,
    val goldAfter: Int
)

@Serializable
enum class VictoryCondition {
    HP_DEPLETED,
    GOLD_TARGET,
    HP_TARGET,
    ALTERNATIVE
}

/** Origine publique d'une carte réellement ajoutée à la défausse. */
@Serializable
enum class DiscardArrivalSource {
    DECK,
    SCRY,
    TAVERN
}

@Serializable
data class RevealedCardChange(
    val owner: ChoiceOwner,
    val card: Card,
    val deckCountBefore: Int,
    val deckCountAfter: Int
)

@Serializable
data class RevealedDiscardChange(
    val owner: ChoiceOwner,
    val previousCard: Card,
    val discardedCard: Card,
    val discardCountBefore: Int,
    val discardCountAfter: Int
)

@Serializable
enum class RevealedMoveDestination { TACTICAL_ZONE, DECK }

@Serializable
data class TacticalDiscardChange(
    val owner: ChoiceOwner,
    val cards: List<TacticalCard>,
    val tacticalCountBefore: Int,
    val tacticalCountAfter: Int,
    val tacticalTopBefore: Card?,
    val tacticalTopAfter: Card?,
    val discardCountBefore: Int,
    val discardCountAfter: Int,
    val discardTopBefore: Card?,
    val discardTopAfter: Card?
)

/**
 * Les événements décrivent le résultat réel d'une action, pas une demande
 * d'animation. Ajouter un nouveau type ne change pas les types existants.
 */
@Serializable
sealed class GameplayEventPayload {

    @Serializable
    @SerialName("DAMAGE_RESOLVED")
    data class DamageResolved(
        val request: DamageRequest,
        val isHpPayment: Boolean,
        val hpBefore: Int,
        val hpAfter: Int,
        val actualDamage: Int,
        val blockedDamage: Int,
        val overkillDamage: Int,
        val blockingProtections: List<HpLossProtection>
    ) : GameplayEventPayload()

    @Serializable
    @SerialName("HEAL_RESOLVED")
    data class HealResolved(
        val target: ChoiceOwner,
        val requestedAmount: Int,
        val hpBefore: Int,
        val hpAfter: Int,
        val actualHealing: Int,
        val blockedByTokenId: String? = null,
        val origin: ResourceEventOrigin? = null
    ) : GameplayEventPayload()

    /**
     * Activation du Paladin, y compris lorsqu'il n'y a rien à restituer.
     * La restitution n'est pas un soin et n'est pas bloquée par Maladie.
     */
    @Serializable
    @SerialName("PALADIN_PROTECTION_ACTIVATED")
    data class PaladinProtectionActivated(
        val owner: ChoiceOwner,
        val hpBefore: Int,
        val hpAfter: Int,
        val hpRestored: Int,
        val turnLossBefore: Int,
        val turnLossAfter: Int
    ) : GameplayEventPayload()

    /**
     * Un transfert est UN événement contenant les deux variations.
     * Il n'existe jamais d'état intermédiaire débité mais non crédité.
     */
    @Serializable
    @SerialName("GOLD_RESOLVED")
    data class GoldResolved(
        val kind: GoldEventKind,
        val requestedAmount: Int,
        val actualAmount: Int,
        val changes: List<GoldChange>,
        val origin: ResourceEventOrigin? = null
    ) : GameplayEventPayload()

    /** Variation réelle. Les listes ordonnées préservent la priorité visuelle,
     * notamment lorsque le troisième Poison est consommé immédiatement. */
    @Serializable
    @SerialName("TOKENS_CHANGED")
    data class TokensChanged(
        val owner: ChoiceOwner,
        val tokenId: String,
        val tokensBefore: List<TokenStack>,
        val tokensAfter: List<TokenStack>,
        val origin: ResourceEventOrigin? = null
    ) : GameplayEventPayload()

    /** Une révélation normale est simultanée pour les deux camps. */
    @Serializable
    @SerialName("CARDS_REVEALED")
    data class CardsRevealed(
        val cards: List<RevealedCardChange>
    ) : GameplayEventPayload()

    /** Défausse effective des cartes qui étaient au centre. */
    @Serializable
    @SerialName("CARDS_DISCARDED")
    data class CardsDiscarded(
        val cards: List<RevealedDiscardChange>
    ) : GameplayEventPayload()

    /**
     * Cartes déjà publiques parce qu'elles ont rejoint la défausse.
     * Ne jamais inclure les autres cartes vues par Scruter, ni le reste
     * de la pioche. Le coût d'achat reste un événement de ressource séparé.
     */
    @Serializable
    @SerialName("CARDS_ADDED_TO_DISCARD")
    data class CardsAddedToDiscard(
        val owner: ChoiceOwner,
        val source: DiscardArrivalSource,
        val cards: List<Card>,
        val deckCountBefore: Int,
        val deckCountAfter: Int,
        val discardCountBefore: Int,
        val discardCountAfter: Int,
        val previousDiscardTop: Card? = null,
        val isRecruitment: Boolean = false
    ) : GameplayEventPayload()

    /** Sortie effective du centre vers la zone tactique ou le dessus de pioche. */
    @Serializable
    @SerialName("REVEALED_CARD_MOVED")
    data class RevealedCardMoved(
        val owner: ChoiceOwner,
        val card: Card,
        val destination: RevealedMoveDestination,
        val destinationCountBefore: Int,
        val destinationCountAfter: Int,
        val previousDestinationTop: Card? = null,
        val entryType: TacticalEntryType? = null
    ) : GameplayEventPayload()

    /** Retours effectifs de cartes tactiques, pour un ou deux camps. */
    @Serializable
    @SerialName("TACTICAL_CARDS_DISCARDED")
    data class TacticalCardsDiscarded(
        val changes: List<TacticalDiscardChange>
    ) : GameplayEventPayload()

    /**
     * Une seule occurrence réellement détruite, jamais une tentative.
     * L'identité de la carte détruite devient publique, même depuis la
     * pioche ; ses autres cartes et leur ordre restent secrets.
     */
    @Serializable
    @SerialName("CARD_DESTROYED")
    data class CardDestroyed(
        val owner: ChoiceOwner,
        val zone: CardDestroyManager.Zone,
        val cause: CardDestroyManager.Cause,
        val card: Card,
        val countBefore: Int,
        val countAfter: Int,
        val topBefore: Card? = null,
        val topAfter: Card? = null
    ) : GameplayEventPayload()

    /** Aucun ordre de la nouvelle pioche n'est enregistré ni transmis. */
    @Serializable
    @SerialName("DECK_RESHUFFLED")
    data class DeckReshuffled(
        val owner: ChoiceOwner,
        val movedCardCount: Int,
        val deckCountBefore: Int,
        val deckCountAfter: Int,
        val discardCountBefore: Int,
        val discardCountAfter: Int,
        val previousDiscardTop: Card? = null
    ) : GameplayEventPayload()

    /** Résultat du tirage déjà résolu, avant toute conséquence du choix. */
    @Serializable
    @SerialName("COIN_FLIP_RESOLVED")
    data class CoinFlipResolved(
        val owner: ChoiceOwner,
        val sourceCardId: CardId,
        val chosenFace: CoinFace,
        val naturalResult: CoinFlipResult,
        val finalFace: CoinFace,
        val isSuccess: Boolean
    ) : GameplayEventPayload()

    /** Événement cosmétique uniquement : aucune règle ou ressource n'est modifiée. */
    @Serializable
    @SerialName("EMOTE_SENT")
    data class EmoteSent(
        val owner: ChoiceOwner,
        val emoteId: String
    ) : GameplayEventPayload()

    @Serializable
    @SerialName("GAME_FINISHED")
    data class GameFinished(
        val result: String,
        val winner: ChoiceOwner?,
        val endReason: GameEndReason?,
        val victoryCondition: VictoryCondition? = null,
        val alternativeConditionId: String? = null,
        val playerHp: Int,
        val opponentHp: Int,
        val playerGold: Int,
        val opponentGold: Int
    ) : GameplayEventPayload()
}
