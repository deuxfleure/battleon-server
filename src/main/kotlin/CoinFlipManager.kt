package com.battleon

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class CoinFlipResult {
    HEADS,
    TAILS,
    EDGE
}

@Serializable
enum class CoinFace {
    HEADS,
    TAILS
}

@Serializable
data class CoinFlipEvent(
    val eventId: Long,
    val turnNumber: Int,
    val sourceCardId: CardId,
    val owner: ChoiceOwner,
    val chosenFace: CoinFace,
    val naturalResult: CoinFlipResult,
    val finalFace: CoinFace,
    val isSuccess: Boolean
)

object CoinFlipManager {

    fun flip(): CoinFlipResult {
        return when (Random.nextInt(1_000_000)) {
            0, 1 -> CoinFlipResult.EDGE
            in 2..500_000 -> CoinFlipResult.HEADS
            else -> CoinFlipResult.TAILS
        }
    }

    fun resolve(
        game: GameState,
        owner: ChoiceOwner,
        sourceCardId: CardId,
        chosenFace: CoinFace
    ): GameState {

        val naturalResult = flip()

        val finalFace = when (naturalResult) {
            CoinFlipResult.HEADS -> CoinFace.HEADS
            CoinFlipResult.TAILS -> CoinFace.TAILS
            CoinFlipResult.EDGE -> chosenFace
        }

        val event = CoinFlipEvent(
            eventId =
                (game.coinFlipEvents.lastOrNull()?.eventId ?: 0L) + 1L,
            turnNumber = game.turnNumber,
            sourceCardId = sourceCardId,
            owner = owner,
            chosenFace = chosenFace,
            naturalResult = naturalResult,
            finalFace = finalFace,
            isSuccess = finalFace == chosenFace
        )

        // Conserver l'historique dédié pour les appelants (Moucheron,
        // IA, futur haut fait). Un seul tirage, aucun changement de probabilité.
        val updatedGame = game.copy(
            coinFlipEvents = game.coinFlipEvents + event
        )
        // Dans le journal commun AVANT que l'appelant applique ses effets.
        return GameplayEventManager.record(
            game = updatedGame,
            payload = GameplayEventPayload.CoinFlipResolved(
                owner = event.owner,
                sourceCardId = event.sourceCardId,
                chosenFace = event.chosenFace,
                naturalResult = event.naturalResult,
                finalFace = event.finalFace,
                isSuccess = event.isSuccess
            )
        )
    }
}
