package com.battleon

enum class DuelEmoteRejection {
    GAME_NOT_FOUND, NOT_PART_OF_GAME, NOT_AVAILABLE, NOT_EQUIPPED, COOLDOWN
}

sealed class DuelEmoteSendResult {
    data class Accepted(val game: GameState) : DuelEmoteSendResult()
    data class Rejected(val reason: DuelEmoteRejection) : DuelEmoteSendResult()
}

/** Pur et sans I/O : GameManager appelle ce résolveur sous le verrou du duel. */
object DuelEmoteService {
    const val COOLDOWN_MILLIS = 10_000L

    fun send(game: GameState, userId: Int, emoteId: String, now: Long): DuelEmoteSendResult {
        val owner = when (userId) {
            game.playerUserId -> ChoiceOwner.PLAYER
            game.opponentUserId -> ChoiceOwner.OPPONENT
            else -> return DuelEmoteSendResult.Rejected(DuelEmoteRejection.NOT_PART_OF_GAME)
        }
        if (game.isFinished || game.phase == TurnPhase.PRE_START) {
            return DuelEmoteSendResult.Rejected(DuelEmoteRejection.NOT_AVAILABLE)
        }

        val isPlayer = owner == ChoiceOwner.PLAYER
        val profile = if (isPlayer) game.playerCosmetics else game.opponentCosmetics
        if (emoteId !in profile?.emoteIds.orEmpty() ||
            ProfileCosmeticCatalog.findById(emoteId)?.type != ProfileCosmeticType.EMOTE
        ) {
            return DuelEmoteSendResult.Rejected(DuelEmoteRejection.NOT_EQUIPPED)
        }

        val availableAt = if (isPlayer) game.playerEmoteAvailableAtMillis
        else game.opponentEmoteAvailableAtMillis
        if (now < availableAt) {
            return DuelEmoteSendResult.Rejected(DuelEmoteRejection.COOLDOWN)
        }

        // Un événement public et un délai, enregistrés atomiquement.
        // Ne change ni phase, ni chrono, ni PV/or, ni priorité, ni journal de règles.
        val updated = if (isPlayer) {
            game.copy(playerEmoteAvailableAtMillis = now + COOLDOWN_MILLIS)
        } else {
            game.copy(opponentEmoteAvailableAtMillis = now + COOLDOWN_MILLIS)
        }
        return DuelEmoteSendResult.Accepted(
            GameplayEventManager.record(updated, GameplayEventPayload.EmoteSent(owner, emoteId))
        )
    }
}
