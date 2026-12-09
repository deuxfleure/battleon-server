package com.battleon

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
data class MatchmakingStatusResponse(
    val status: String,
    val gameId: String? = null,
    val message: String
)

@Serializable
data class MatchmakingJoinRequest(
    val mode: String = "QUICK",
    val slotNumber: Int? = null
)

enum class MatchmakingMode {
    QUICK, RANKED, SEASON, DECKBUILDING;

    val requiresPaquet: Boolean
        get() = this == RANKED || this == DECKBUILDING
}

fun parseMatchmakingMode(mode: String?): MatchmakingMode {
    return when (mode?.uppercase()) {
        "RANKED" -> MatchmakingMode.RANKED
        "SEASON" -> MatchmakingMode.SEASON
        "DECKBUILDING" -> MatchmakingMode.DECKBUILDING
        else -> MatchmakingMode.QUICK
    }
}

private data class WaitingPlayer(
    val userId: Int,
    val displayName: String,
    val ownedCardIds: List<String>,
    val elo: Int,
    val joinedAtMillis: Long,
    val lastActivityAtMillis: Long = joinedAtMillis,
    val mode: MatchmakingMode,
    val slotNumber: Int?
)

object MatchmakingManager {
    private val waitingPlayers = mutableMapOf<Int, WaitingPlayer>()
    private val matchedGames = mutableMapOf<Int, String>()
    private val rejectedSearches = mutableMapOf<Int, Pair<MatchmakingMode, MatchmakingStatusResponse>>()

    private fun response(status: String, message: String, gameId: String? = null) =
        MatchmakingStatusResponse(status = status, gameId = gameId, message = message)

    private fun clearExpiredSearches() {
        val now = System.currentTimeMillis()

        val timeoutMillis =
            MatchmakingRules.SEARCH_INACTIVITY_TIMEOUT_SECONDS * 1000L

        waitingPlayers.entries.removeAll { entry ->
            now - entry.value.lastActivityAtMillis >= timeoutMillis
        }
    }
    private fun activeMatch(userId: Int): MatchmakingStatusResponse? {
        val gameId = matchedGames[userId] ?: return null
        val game = GameManager.getGame(gameId)
        if (game == null || game.isFinished) {
            matchedGames.remove(userId)
            return null
        }
        return response("MATCH_FOUND", "Adversaire trouvé", gameId)
    }

    private fun loadPaquet(player: WaitingPlayer): List<Card> =
        PaquetService.getPaquetCardsForCombat(
            userId = player.userId,
            slotNumber = requireNotNull(player.slotNumber),
            ranked = player.mode == MatchmakingMode.RANKED
        )

    private fun rejectSearch(player: WaitingPlayer, result: MatchmakingStatusResponse): MatchmakingStatusResponse {
        waitingPlayers.remove(player.userId)
        rejectedSearches[player.userId] = player.mode to result
        return result
    }

    private fun invalidPaquet() = response("INVALID_PAQUET", "Le paquet sélectionné n'est plus valide")

    @Synchronized
    fun joinQueue(
        userId: Int,
        displayName: String,
        ownedCardIds: List<String>,
        mode: MatchmakingMode,
        slotNumber: Int? = null
    ): MatchmakingStatusResponse {
        clearExpiredSearches()
        activeMatch(userId)?.let { return it }
        val existing = waitingPlayers[userId]
        if (existing != null) {
            if (existing.mode == mode && existing.slotNumber == slotNumber) {
                return getStatus(userId, mode)
            }
            System.err.println("[WARNING][MATCHMAKING] User $userId attempted to change an active search")
            return response("ALREADY_SEARCHING", "Une recherche est déjà en cours")
        }
        if (GameManager.hasActiveGame(userId)) {
            return response("ACTIVE_GAME", "Une partie est déjà en cours")
        }
        if (mode.requiresPaquet != (slotNumber != null)) {
            return response("INVALID_PAQUET", "Emplacement de paquet invalide pour ce mode")
        }
        val player = WaitingPlayer(
            userId = userId,
            displayName = displayName,
            ownedCardIds = ownedCardIds.toList(),
            elo = if (mode == MatchmakingMode.RANKED) UserService.getElo(userId) else 0,
            joinedAtMillis = System.currentTimeMillis(),
            mode = mode,
            slotNumber = slotNumber
        )
        if (mode.requiresPaquet && validatedPaquet(player) == null) {
            return invalidPaquet()
        }
        rejectedSearches.remove(userId)
        waitingPlayers[userId] = player
        return tryMatch(player)
    }

    @Synchronized
    fun getStatus(userId: Int, mode: MatchmakingMode): MatchmakingStatusResponse {
        clearExpiredSearches()
        activeMatch(userId)?.let { return it }
        rejectedSearches[userId]?.let { (rejectedMode, result) ->
            if (rejectedMode == mode) return result
        }
        val player = waitingPlayers[userId]
        if (player == null || player.mode != mode) {
            return response("NOT_SEARCHING", "Aucune recherche en cours")
        }

        val updatedPlayer = player.copy(
            lastActivityAtMillis = System.currentTimeMillis()
        )

        waitingPlayers[userId] = updatedPlayer

        return tryMatch(updatedPlayer)
    }

    @Synchronized
    fun cancelSearch(userId: Int, mode: MatchmakingMode): MatchmakingStatusResponse {
        clearExpiredSearches()
        activeMatch(userId)?.let { return it }
        if (waitingPlayers[userId]?.mode == mode) waitingPlayers.remove(userId)
        if (rejectedSearches[userId]?.first == mode) rejectedSearches.remove(userId)
        return response("CANCELLED", "Recherche annulée")
    }

    private fun elapsed(player: WaitingPlayer, now: Long): Long =
        ((now - player.joinedAtMillis) / 1000L).coerceAtLeast(0L)

    private fun difference(a: WaitingPlayer, b: WaitingPlayer): Long = when (a.mode) {
        MatchmakingMode.RANKED -> abs(a.elo.toLong() - b.elo.toLong())
        MatchmakingMode.DECKBUILDING -> 0L
        else -> abs(a.ownedCardIds.size.toLong() - b.ownedCardIds.size.toLong())
    }

    private fun tolerance(player: WaitingPlayer, now: Long): Int = when (player.mode) {
        MatchmakingMode.RANKED -> MatchmakingRules.getEloTolerance(elapsed(player, now))
        MatchmakingMode.DECKBUILDING -> Int.MAX_VALUE
        else -> MatchmakingRules.getCollectionTolerance(elapsed(player, now))
    }

    private fun tryMatch(player: WaitingPlayer): MatchmakingStatusResponse {
        if (GameManager.hasActiveGame(player.userId)) {
            return rejectSearch(player, response("ACTIVE_GAME", "Une partie est déjà en cours"))
        }
        val now = System.currentTimeMillis()
        val candidates = waitingPlayers.values.filter { opponent ->
            opponent.userId != player.userId && opponent.mode == player.mode &&
                    difference(player, opponent) <= tolerance(player, now).toLong() &&
                    difference(player, opponent) <= tolerance(opponent, now).toLong()
        }.sortedWith(compareBy<WaitingPlayer> { difference(player, it) }.thenBy { it.joinedAtMillis })

        for (opponent in candidates) {
            if (GameManager.hasActiveGame(opponent.userId)) {
                rejectSearch(opponent, response("ACTIVE_GAME", "Une partie est déjà en cours"))
                continue
            }
            val playerCards = if (player.mode.requiresPaquet) validatedPaquet(player) else emptyList()
            if (playerCards == null) return rejectSearch(player, invalidPaquet())
            val opponentCards = if (opponent.mode.requiresPaquet) validatedPaquet(opponent) else emptyList()
            if (opponentCards == null) {
                rejectSearch(opponent, invalidPaquet())
                continue
            }
            val game = createGame(player, opponent, playerCards, opponentCards)
            waitingPlayers.remove(player.userId)
            waitingPlayers.remove(opponent.userId)
            matchedGames[player.userId] = game.gameId
            matchedGames[opponent.userId] = game.gameId
            return response("MATCH_FOUND", "Adversaire trouvé", game.gameId)
        }
        return response("SEARCHING", "Recherche en cours depuis ${elapsed(player, now)} secondes")
    }

    private fun validatedPaquet(player: WaitingPlayer): List<Card>? = try {
        loadPaquet(player)
    } catch (e: IllegalArgumentException) {
        null
    } catch (e: IllegalStateException) {
        if (e.message != "SLOT_NOT_FOUND") throw e
        null
    }

    private fun createGame(
        player: WaitingPlayer,
        opponent: WaitingPlayer,
        playerCards: List<Card>,
        opponentCards: List<Card>
    ): GameState = when (player.mode) {
        MatchmakingMode.QUICK -> GameManager.createDuelGame(
            playerUserId = player.userId,
            playerName = player.displayName,
            playerOwnedCardIds = player.ownedCardIds,
            opponentUserId = opponent.userId,
            opponentName = opponent.displayName,
            opponentOwnedCardIds = opponent.ownedCardIds
        )
        MatchmakingMode.SEASON -> GameManager.createSeasonGame(
            playerUserId = player.userId,
            playerName = player.displayName,
            playerOwnedCardIds = player.ownedCardIds,
            opponentUserId = opponent.userId,
            opponentName = opponent.displayName,
            opponentOwnedCardIds = opponent.ownedCardIds
        )
        MatchmakingMode.DECKBUILDING, MatchmakingMode.RANKED -> GameManager.createDeckbuildingGame(
            playerUserId = player.userId,
            playerName = player.displayName,
            playerPaquetCards = playerCards,
            playerOwnedCopies = UserService.getOwnedCopies(player.userId),
            opponentUserId = opponent.userId,
            opponentName = opponent.displayName,
            opponentPaquetCards = opponentCards,
            opponentOwnedCopies = UserService.getOwnedCopies(opponent.userId),
            ranked = player.mode == MatchmakingMode.RANKED
        )
    }

    @Synchronized
    fun savePaquetIfAllowed(
        userId: Int,
        slotNumber: Int,
        saveAction: () -> SavePaquetResponse
    ): SavePaquetResponse {
        clearExpiredSearches()

        val isSearching = waitingPlayers.containsKey(userId)
        val isPlaying = GameManager.hasActiveGame(userId)

        if (isSearching || isPlaying) {

            System.err.println(
                "[WARNING][SECURITY][PAQUET_MODIFICATION] " +
                        "userId=$userId " +
                        "slotNumber=$slotNumber " +
                        "isSearching=$isSearching " +
                        "isPlaying=$isPlaying"
            )

            return SavePaquetResponse(
                success = false,
                error = "PAQUET_MODIFICATION_FORBIDDEN"
            )
        }

        return saveAction()
    }

    @Synchronized
    fun clearMatchedGame(userId: Int) {
        matchedGames.remove(userId)
    }

    @Synchronized
    fun clearMatchedGameForGame(game: GameState) {
        listOfNotNull(game.playerUserId, game.opponentUserId).forEach { userId ->
            if (matchedGames[userId] == game.gameId) matchedGames.remove(userId)
        }
    }
}
