package com.battleon

import kotlinx.serialization.Serializable

@Serializable
data class MatchmakingStatusResponse(
    val status: String,
    val gameId: String? = null,
    val message: String
)

@Serializable
data class MatchmakingJoinRequest(
    val mode: String = "QUICK"
)

enum class MatchmakingMode {
    QUICK,
    RANKED,
    SEASON,
    DECKBUILDING
}

fun parseMatchmakingMode(mode: String?): MatchmakingMode {
    return when (mode?.uppercase()) {
        "RANKED" -> MatchmakingMode.RANKED
        "SEASON" -> MatchmakingMode.SEASON
        else -> MatchmakingMode.QUICK
    }
}


private data class WaitingPlayer(
    val userId: Int,
    val displayName: String,
    val ownedCardIds: List<String>,
    val collectionSize: Int,
    val joinedAtMillis: Long,
    val mode: MatchmakingMode
)

object MatchmakingManager {

    private val waitingPlayers = mutableMapOf<Int, WaitingPlayer>()

    private val matchedGames = mutableMapOf<Int, String>()

    private fun getActiveMatchedGameIdOrClear(userId: Int): String? {
        val gameId = matchedGames[userId] ?: return null

        val game = GameManager.getGame(gameId)

        if (game == null || game.isFinished) {
            matchedGames.remove(userId)
            return null
        }

        return gameId
    }

    @Synchronized
    fun joinQueue(
        userId: Int,
        displayName: String,
        ownedCardIds: List<String>,
        mode: MatchmakingMode
    ): MatchmakingStatusResponse {

        getActiveMatchedGameIdOrClear(userId)?.let { gameId ->
            return MatchmakingStatusResponse(
                status = "MATCH_FOUND",
                gameId = gameId,
                message = "Adversaire trouvé"
            )
        }
        val existingSearch = waitingPlayers[userId]

        if (existingSearch != null) {

            if (existingSearch.mode == mode) {
                return getStatus(userId, mode)
            }

            System.err.println(
                "[WARNING][MATCHMAKING] " +
                        "User $userId attempted to join $mode " +
                        "while already searching in ${existingSearch.mode}"
            )

            return MatchmakingStatusResponse(
                status = "ALREADY_SEARCHING",
                gameId = null,
                message = "Une recherche est déjà en cours dans un autre mode"
            )
        }

        val newPlayer = WaitingPlayer(
            userId = userId,
            displayName = displayName,
            ownedCardIds = ownedCardIds,
            collectionSize = ownedCardIds.size,
            joinedAtMillis = System.currentTimeMillis(),
            mode = mode
        )

        val opponent = findCompatibleOpponent(newPlayer, waitingPlayers)

        if (opponent != null) {
            waitingPlayers.remove(opponent.userId)

            val game = when (newPlayer.mode) {
                MatchmakingMode.SEASON -> GameManager.createSeasonGame(
                    playerUserId = newPlayer.userId,
                    playerName = newPlayer.displayName,
                    playerOwnedCardIds = newPlayer.ownedCardIds,

                    opponentUserId = opponent.userId,
                    opponentName = opponent.displayName,
                    opponentOwnedCardIds = opponent.ownedCardIds
                )

                else -> GameManager.createDuelGame(
                    playerUserId = newPlayer.userId,
                    playerName = newPlayer.displayName,
                    playerOwnedCardIds = newPlayer.ownedCardIds,

                    opponentUserId = opponent.userId,
                    opponentName = opponent.displayName,
                    opponentOwnedCardIds = opponent.ownedCardIds
                )
            }

            matchedGames[newPlayer.userId] = game.gameId
            matchedGames[opponent.userId] = game.gameId

            return MatchmakingStatusResponse(
                status = "MATCH_FOUND",
                gameId = game.gameId,
                message = "Adversaire trouvé"
            )
        }

        waitingPlayers[userId] = newPlayer

        return MatchmakingStatusResponse(
            status = "SEARCHING",
            gameId = null,
            message = "Recherche d'adversaire en cours"
        )
    }

    @Synchronized
    fun getStatus(
        userId: Int,
        mode: MatchmakingMode
    ): MatchmakingStatusResponse {

        getActiveMatchedGameIdOrClear(userId)?.let { gameId ->
            return MatchmakingStatusResponse(
                status = "MATCH_FOUND",
                gameId = gameId,
                message = "Adversaire trouvé"
            )
        }

        val waitingPlayer = waitingPlayers[userId]

        if (waitingPlayer == null || waitingPlayer.mode != mode) {
            return MatchmakingStatusResponse(
                status = "NOT_SEARCHING",
                gameId = null,
                message = "Aucune recherche en cours"
            )
        }

        val opponent = findCompatibleOpponent(waitingPlayer, waitingPlayers)

        if (opponent != null) {
            waitingPlayers.remove(waitingPlayer.userId)
            waitingPlayers.remove(opponent.userId)

            val game = when (waitingPlayer.mode) {
                MatchmakingMode.SEASON -> GameManager.createSeasonGame(
                    playerUserId = waitingPlayer.userId,
                    playerName = waitingPlayer.displayName,
                    playerOwnedCardIds = waitingPlayer.ownedCardIds,

                    opponentUserId = opponent.userId,
                    opponentName = opponent.displayName,
                    opponentOwnedCardIds = opponent.ownedCardIds
                )

                else -> GameManager.createDuelGame(
                    playerUserId = waitingPlayer.userId,
                    playerName = waitingPlayer.displayName,
                    playerOwnedCardIds = waitingPlayer.ownedCardIds,

                    opponentUserId = opponent.userId,
                    opponentName = opponent.displayName,
                    opponentOwnedCardIds = opponent.ownedCardIds
                )
            }

            matchedGames[waitingPlayer.userId] = game.gameId
            matchedGames[opponent.userId] = game.gameId

            return MatchmakingStatusResponse(
                status = "MATCH_FOUND",
                gameId = game.gameId,
                message = "Adversaire trouvé"
            )
        }

        val elapsedSeconds = ((System.currentTimeMillis() - waitingPlayer.joinedAtMillis) / 1000).toInt()

        return MatchmakingStatusResponse(
            status = "SEARCHING",
            gameId = null,
            message = "Recherche en cours depuis $elapsedSeconds secondes"
        )
    }


    @Synchronized
    fun cancelSearch(
        userId: Int,
        mode: MatchmakingMode
    ): MatchmakingStatusResponse {

        getActiveMatchedGameIdOrClear(userId)?.let { gameId ->
            return MatchmakingStatusResponse(
                status = "MATCH_FOUND",
                gameId = gameId,
                message = "Adversaire trouvé"
            )
        }

        val waitingPlayer = waitingPlayers[userId]

        if (waitingPlayer?.mode == mode) {
            waitingPlayers.remove(userId)
        }

        return MatchmakingStatusResponse(
            status = "CANCELLED",
            gameId = null,
            message = "Recherche annulée"
        )
    }

    private fun findCompatibleOpponent(
        player: WaitingPlayer,
        waitingPlayers: Map<Int, WaitingPlayer>
    ): WaitingPlayer? {
        return waitingPlayers.values
            .filter { opponent -> opponent.userId != player.userId }
            .filter { opponent -> opponent.mode == player.mode }
            .filter { opponent -> areCompatible(player, opponent) }
            .minByOrNull { opponent ->
                kotlin.math.abs(opponent.collectionSize - player.collectionSize)
            }
    }

    private fun areCompatible(
        playerA: WaitingPlayer,
        playerB: WaitingPlayer
    ): Boolean {
        val difference = kotlin.math.abs(playerA.collectionSize - playerB.collectionSize)

        val toleranceA = getTolerance(playerA.joinedAtMillis)
        val toleranceB = getTolerance(playerB.joinedAtMillis)

        return difference <= toleranceA && difference <= toleranceB
    }

    private fun getTolerance(joinedAtMillis: Long): Int {

        val elapsedSeconds = (
                (System.currentTimeMillis() - joinedAtMillis) / 1000L
                ).coerceAtLeast(0L)

        return MatchmakingRules.getCollectionTolerance(
            elapsedSeconds
        )
    }

    @Synchronized
    fun clearMatchedGame(userId: Int) {
        matchedGames.remove(userId)
    }

    @Synchronized
    fun clearMatchedGameForGame(game: GameState) {

        game.playerUserId?.let { userId ->
            if (matchedGames[userId] == game.gameId) {
                matchedGames.remove(userId)
            }
        }

        game.opponentUserId?.let { userId ->
            if (matchedGames[userId] == game.gameId) {
                matchedGames.remove(userId)
            }
        }
    }
}