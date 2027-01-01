package com.battleon

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Opt-in du client : un curseur numérique récupère les événements suivants ;
 * "latest" initialise une reprise de partie sans rejouer son historique.
 *
 * Un en-tête absent ou invalide conserve la réponse historique. Le curseur
 * ne modifie jamais l'état de la partie et ne constitue pas un acquittement
 * enregistré sur le serveur.
 */
data class GameplayEventCursor(val afterEventId: Long?)

@Serializable
data class GameplayEventResponse(
    val eventId: Long,
    val turnNumber: Int,
    val phase: TurnPhase,
    val type: String,
    val payload: JsonObject
)

/**
 * Les identifiants sont globaux à la partie, pas relatifs au joueur.
 * Le client avance son curseur jusqu'à nextEventId, jamais jusqu'à
 * latestEventId lorsqu'il reste des pages à récupérer. Si resyncRequired
 * est vrai, le client doit abandonner les animations en retard, afficher
 * le snapshot associé à cette réponse et reprendre à nextEventId.
 * Une réponse dont latestEventId est inférieur au curseur déjà reçu
 * est obsolète côté client ; elle ne doit pas faire reculer ce curseur.
 */
@Serializable
data class GameplayEventBatchResponse(
    val afterEventId: Long,
    val nextEventId: Long,
    val latestEventId: Long,
    val hasMore: Boolean,
    val events: List<GameplayEventResponse>,
    val resyncRequired: Boolean = false
)

object GameplayEventTransport {

    const val CURSOR_HEADER = "X-BattleOn-Events-After"
    private const val MAX_EVENTS_PER_RESPONSE = 128

    fun parseCursor(header: String?): GameplayEventCursor? {
        val value = header?.trim() ?: return null
        if (value == "latest") return GameplayEventCursor(afterEventId = null)

        val after = value.toLongOrNull()?.takeIf { it >= 0L } ?: return null
        return GameplayEventCursor(afterEventId = after)
    }

    fun toBatch(
        game: GameState,
        cursor: GameplayEventCursor
    ): GameplayEventBatchResponse {
        val history = game.gameplayEvents
        val latest = history.lastOrNull()?.eventId ?: 0L
        val after = cursor.afterEventId ?: latest
        val oldest = history.firstOrNull()?.eventId

        // Si le client demande un événement déjà évincé, la suite
        // n'est plus complète. Ne pas lui envoyer un historique troué :
        // il se resynchronise sur le snapshot actuel (PV, or, cartes...)
        // puis reprend normalement à partir du dernier eventId.
        if (oldest != null && after < oldest - 1L) {
            return GameplayEventBatchResponse(
                afterEventId = after,
                nextEventId = latest,
                latestEventId = latest,
                hasMore = false,
                events = emptyList(),
                resyncRequired = true
            )
        }

        // L'historique est ordonné par eventId croissant. La recherche
        // évite de parcourir les anciens événements à chaque polling.
        val index = history.binarySearchBy(after) { it.eventId }
        val start = if (index >= 0) index + 1 else -index - 1
        val end = start + minOf(MAX_EVENTS_PER_RESPONSE, history.size - start)
        val page = history.subList(start, end)
        val next = page.lastOrNull()?.eventId ?: after

        return GameplayEventBatchResponse(
            afterEventId = after,
            nextEventId = next,
            latestEventId = latest,
            hasMore = next < latest,
            events = page.map(::toResponse)
        )
    }

    /**
     * Projection explicite : ne jamais sérialiser automatiquement le journal
     * interne. Les types exposés ici sont des résultats publics déjà résolus.
     * Les événements futurs contenant des cartes cachées devront être projetés
     * selon le destinataire avant transmission, sans casser les eventId.
     *
     * Le type est une chaîne stable et le payload un objet JSON : un ancien
     * client pourra ignorer un nouveau type d'événement sans perdre l'état.
     */
    private fun toResponse(event: GameplayEvent): GameplayEventResponse {
        val type: String
        val payload: JsonObject

        when (val resolved = event.payload) {
            is GameplayEventPayload.DamageResolved -> {
                type = "DAMAGE_RESOLVED"
                payload = buildJsonObject {
                    val request = resolved.request
                    put("target", request.target.name)
                    put("damageType", request.type.name)
                    put("requestedAmount", request.amount)
                    put("isHpPayment", resolved.isHpPayment)
                    put("hpBefore", resolved.hpBefore)
                    put("hpAfter", resolved.hpAfter)
                    put("actualDamage", resolved.actualDamage)
                    put("blockedDamage", resolved.blockedDamage)
                    put("overkillDamage", resolved.overkillDamage)
                    putOrigin(request.origin.owner, request.origin.cardId, request.origin.runeId)
                    put("blockingProtections", buildJsonArray {
                        resolved.blockingProtections.forEach { add(JsonPrimitive(it.name)) }
                    })
                    request.combatCalculation?.let { calculation ->
                        put("combatVictoryReason", calculation.victoryReason.name)
                        put("combatBaseDamage", calculation.baseDamage)
                        put("combatModifiers", buildJsonArray {
                            calculation.appliedModifiers.forEach { modifier ->
                                add(buildJsonObject {
                                    put("source", modifier.source.name)
                                    put("kind", modifier.kind.name)
                                    put("amount", modifier.amount)
                                })
                            }
                        })
                    }
                }
            }
            is GameplayEventPayload.HealResolved -> {
                type = "HEAL_RESOLVED"
                payload = buildJsonObject {
                    put("target", resolved.target.name)
                    put("requestedAmount", resolved.requestedAmount)
                    put("hpBefore", resolved.hpBefore)
                    put("hpAfter", resolved.hpAfter)
                    put("actualHealing", resolved.actualHealing)
                    resolved.blockedByTokenId?.let { put("blockedByTokenId", it) }
                    putResourceOrigin(resolved.origin)
                }
            }
            is GameplayEventPayload.PaladinProtectionActivated -> {
                type = "PALADIN_PROTECTION_ACTIVATED"
                payload = buildJsonObject {
                    put("owner", resolved.owner.name)
                    put("hpBefore", resolved.hpBefore)
                    put("hpAfter", resolved.hpAfter)
                    put("hpRestored", resolved.hpRestored)
                    put("turnLossBefore", resolved.turnLossBefore)
                    put("turnLossAfter", resolved.turnLossAfter)
                }
            }
            is GameplayEventPayload.GoldResolved -> {
                type = "GOLD_RESOLVED"
                payload = buildJsonObject {
                    put("kind", resolved.kind.name)
                    put("requestedAmount", resolved.requestedAmount)
                    put("actualAmount", resolved.actualAmount)
                    putResourceOrigin(resolved.origin)
                    put("changes", buildJsonArray {
                        resolved.changes.forEach { change ->
                            add(buildJsonObject {
                                put("owner", change.owner.name)
                                put("goldBefore", change.goldBefore)
                                put("goldAfter", change.goldAfter)
                            })
                        }
                    })
                }
            }
            is GameplayEventPayload.TokensChanged -> {
                type = "TOKENS_CHANGED"
                payload = buildJsonObject {
                    put("owner", resolved.owner.name)
                    put("tokenId", resolved.tokenId)
                    put("before", buildJsonArray {
                        resolved.tokensBefore.forEach { token ->
                            add(buildJsonObject {
                                put("tokenId", token.tokenId)
                                put("amount", token.amount)
                            })
                        }
                    })
                    put("after", buildJsonArray {
                        resolved.tokensAfter.forEach { token ->
                            add(buildJsonObject {
                                put("tokenId", token.tokenId)
                                put("amount", token.amount)
                            })
                        }
                    })
                    putResourceOrigin(resolved.origin)
                }
            }
            is GameplayEventPayload.CardsRevealed -> {
                type = "CARDS_REVEALED"
                payload = buildJsonObject {
                    put("cards", buildJsonArray {
                        resolved.cards.forEach { change ->
                            add(buildJsonObject {
                                put("owner", change.owner.name)
                                putPublicCard("card", change.card)
                                put("deckCountBefore", change.deckCountBefore)
                                put("deckCountAfter", change.deckCountAfter)
                            })
                        }
                    })
                }
            }
            is GameplayEventPayload.CardsDiscarded -> {
                type = "CARDS_DISCARDED"
                payload = buildJsonObject {
                    put("cards", buildJsonArray {
                        resolved.cards.forEach { change ->
                            add(buildJsonObject {
                                put("owner", change.owner.name)
                                putPublicCard("previousCard", change.previousCard)
                                putPublicCard("discardedCard", change.discardedCard)
                                put("discardCountBefore", change.discardCountBefore)
                                put("discardCountAfter", change.discardCountAfter)
                            })
                        }
                    })
                }
            }
            is GameplayEventPayload.CardsAddedToDiscard -> {
                type = "CARDS_ADDED_TO_DISCARD"
                payload = buildJsonObject {
                    put("owner", resolved.owner.name)
                    put("source", resolved.source.name)
                    put("cards", buildJsonArray {
                        resolved.cards.forEach { card ->
                            add(buildJsonObject {
                                put("id", card.id.name)
                                put("power", card.power)
                                put("cost", card.cost)
                            })
                        }
                    })
                    put("deckCountBefore", resolved.deckCountBefore)
                    put("deckCountAfter", resolved.deckCountAfter)
                    put("discardCountBefore", resolved.discardCountBefore)
                    put("discardCountAfter", resolved.discardCountAfter)
                    resolved.previousDiscardTop?.let { putPublicCard("previousDiscardTop", it) }
                    put("isRecruitment", resolved.isRecruitment)
                }
            }
            is GameplayEventPayload.RevealedCardMoved -> {
                type = "REVEALED_CARD_MOVED"
                payload = buildJsonObject {
                    put("owner", resolved.owner.name)
                    putPublicCard("card", resolved.card)
                    put("destination", resolved.destination.name)
                    put("destinationCountBefore", resolved.destinationCountBefore)
                    put("destinationCountAfter", resolved.destinationCountAfter)
                    if (resolved.destination == RevealedMoveDestination.TACTICAL_ZONE) {
                        resolved.previousDestinationTop?.let { putPublicCard("previousDestinationTop", it) }
                        resolved.entryType?.let { put("entryType", it.name) }
                    }
                }
            }
            is GameplayEventPayload.TacticalCardsDiscarded -> {
                type = "TACTICAL_CARDS_DISCARDED"
                payload = buildJsonObject {
                    put("changes", buildJsonArray {
                        resolved.changes.forEach { change ->
                            add(buildJsonObject {
                                put("owner", change.owner.name)
                                put("cards", buildJsonArray {
                                    change.cards.forEach { tactical ->
                                        add(buildJsonObject {
                                            putPublicCard("card", tactical.card)
                                            put("entryType", tactical.entryType.name)
                                        })
                                    }
                                })
                                put("tacticalCountBefore", change.tacticalCountBefore)
                                put("tacticalCountAfter", change.tacticalCountAfter)
                                change.tacticalTopBefore?.let { putPublicCard("tacticalTopBefore", it) }
                                change.tacticalTopAfter?.let { putPublicCard("tacticalTopAfter", it) }
                                put("discardCountBefore", change.discardCountBefore)
                                put("discardCountAfter", change.discardCountAfter)
                                change.discardTopBefore?.let { putPublicCard("discardTopBefore", it) }
                                change.discardTopAfter?.let { putPublicCard("discardTopAfter", it) }
                            })
                        }
                    })
                }
            }
            is GameplayEventPayload.CardDestroyed -> {
                type = "CARD_DESTROYED"
                payload = buildJsonObject {
                    put("owner", resolved.owner.name)
                    put("zone", resolved.zone.name)
                    put("cause", resolved.cause.name)
                    // La carte retirée du jeu est publique.
                    putPublicCard("card", resolved.card)
                    put("countBefore", resolved.countBefore)
                    put("countAfter", resolved.countAfter)
                    if (resolved.zone != CardDestroyManager.Zone.DECK) {
                        resolved.topBefore?.let { putPublicCard("topBefore", it) }
                        resolved.topAfter?.let { putPublicCard("topAfter", it) }
                    }
                }
            }
            is GameplayEventPayload.DeckReshuffled -> {
                type = "DECK_RESHUFFLED"
                payload = buildJsonObject {
                    put("owner", resolved.owner.name)
                    put("movedCardCount", resolved.movedCardCount)
                    put("deckCountBefore", resolved.deckCountBefore)
                    put("deckCountAfter", resolved.deckCountAfter)
                    put("discardCountBefore", resolved.discardCountBefore)
                    put("discardCountAfter", resolved.discardCountAfter)
                    resolved.previousDiscardTop?.let { putPublicCard("previousDiscardTop", it) }
                }
            }
            is GameplayEventPayload.CoinFlipResolved -> {
                type = "COIN_FLIP_RESOLVED"
                payload = buildJsonObject {
                    put("owner", resolved.owner.name)
                    put("sourceCardId", resolved.sourceCardId.name)
                    put("chosenFace", resolved.chosenFace.name)
                    put("naturalResult", resolved.naturalResult.name)
                    put("finalFace", resolved.finalFace.name)
                    put("isSuccess", resolved.isSuccess)
                }
            }
            is GameplayEventPayload.EmoteSent -> {
                type = "EMOTE_SENT"
                payload = buildJsonObject {
                    put("owner", resolved.owner.name)
                    put("emoteId", resolved.emoteId)
                }
            }
            is GameplayEventPayload.GameFinished -> {
                type = "GAME_FINISHED"
                payload = buildJsonObject {
                    put("result", resolved.result)
                    resolved.winner?.let { put("winner", it.name) }
                    resolved.endReason?.let { put("endReason", it.name) }
                    resolved.victoryCondition?.let { put("victoryCondition", it.name) }
                    // Ne pas exposer les identifiants internes des conditions de
                    // mission alternatives (non nécessaires à la présentation).
                    put("playerHp", resolved.playerHp)
                    put("opponentHp", resolved.opponentHp)
                    put("playerGold", resolved.playerGold)
                    put("opponentGold", resolved.opponentGold)
                }
            }
        }

        return GameplayEventResponse(
            eventId = event.eventId,
            turnNumber = event.turnNumber,
            phase = event.phase,
            type = type,
            payload = payload
        )
    }

    /** Seulement les champs de présentation déjà publics d'une carte. */
    private fun JsonObjectBuilder.putPublicCard(key: String, card: Card) {
        put(key, buildJsonObject {
            put("id", card.id.name)
            put("power", card.power)
            put("cost", card.cost)
        })
    }

    private fun JsonObjectBuilder.putResourceOrigin(origin: ResourceEventOrigin?) {
        if (origin == null) return
        put("sourceKind", origin.kind.name)
        putOrigin(origin.owner, origin.cardId, origin.runeId)
    }

    private fun JsonObjectBuilder.putOrigin(
        owner: ChoiceOwner?,
        cardId: CardId?,
        runeId: String?
    ) {
        owner?.let { put("sourceOwner", it.name) }
        cardId?.let { put("sourceCardId", it.name) }
        runeId?.let { put("sourceRuneId", it) }
    }
}
