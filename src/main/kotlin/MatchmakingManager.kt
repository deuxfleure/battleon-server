package com.battleon

import kotlinx.serialization.Serializable
import kotlin.math.abs
import java.util.UUID

@Serializable
data class MatchmakingRewardNotification(
    val id: String,
    val type: String,
    val amount: Long,
    val secretRewardType: String? = null
)

@Serializable
data class MatchmakingStatusResponse(
    val status: String,
    val gameId: String? = null,
    val message: String,
    val rewards: List<MatchmakingRewardNotification> = emptyList(),
    val elapsedSeconds: Long = 0L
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
    val slotNumber: Int?,

    val searchId: String = UUID.randomUUID().toString(),

    val patienceXpProcessed: Boolean = false,
    val patienceGemsProcessed: Boolean = false,
    val patienceDustProcessed: Boolean = false,
    val patienceSecretProcessed: Boolean = false
)

object MatchmakingManager {
    private val waitingPlayers = mutableMapOf<Int, WaitingPlayer>()
    private val matchedGames = mutableMapOf<Int, String>()
    private val rejectedSearches = mutableMapOf<Int, Pair<MatchmakingMode, MatchmakingStatusResponse>>()

    private val rewardNotifications =
        mutableMapOf<Int, MutableList<MatchmakingRewardNotification>>()

    private data class ClosedSearch(
        val mode: MatchmakingMode,
        val closedAtMillis: Long
    )

    private val closedSearches =
        mutableMapOf<Int, ClosedSearch>()

    private fun response(status: String, message: String, gameId: String? = null) =
        MatchmakingStatusResponse(status = status, gameId = gameId, message = message)

    private fun addRewardNotification(
        player: WaitingPlayer,
        type: String,
        amount: Long,
        secretRewardType: String? = null
    ) {
        val notifications =
            rewardNotifications.getOrPut(player.userId) {
                mutableListOf()
            }

        val notificationId = "${player.searchId}:$type"

        if (notifications.any { it.id == notificationId }) {
            return
        }

        notifications.add(
            MatchmakingRewardNotification(
                id = notificationId,
                type = type,
                amount = amount,
                secretRewardType = secretRewardType
            )
        )
    }

    private fun withRewardNotifications(
        userId: Int,
        result: MatchmakingStatusResponse
    ): MatchmakingStatusResponse {
        return result.copy(
            rewards = rewardNotifications[userId]
                ?.toList()
                ?: emptyList()
        )
    }

    private fun clearSearchNotifications(userId: Int) {
        rewardNotifications.remove(userId)
        rejectedSearches.remove(userId)
        closedSearches.remove(userId)
    }

    private fun retainClosedSearch(
        userId: Int,
        mode: MatchmakingMode,
        closedAtMillis: Long = System.currentTimeMillis()
    ) {
        closedSearches.putIfAbsent(
            userId,
            ClosedSearch(
                mode = mode,
                closedAtMillis = closedAtMillis
            )
        )
    }

    private fun clearExpiredSearches() {

        val now = System.currentTimeMillis()

        val timeoutMillis =
            MatchmakingRules.SEARCH_INACTIVITY_TIMEOUT_SECONDS * 1000L

        val retentionMillis =
            MatchmakingRules.NOTIFICATION_RETENTION_SECONDS * 1000L

        // Expiration des recherches abandonnées.
        val expiredPlayers = waitingPlayers.values.filter { player ->
            now - player.lastActivityAtMillis >= timeoutMillis
        }

        expiredPlayers.forEach { player ->

            waitingPlayers.remove(player.userId)

            retainClosedSearch(
                userId = player.userId,
                mode = player.mode,
                closedAtMillis =
                    player.lastActivityAtMillis + timeoutMillis
            )
        }

        // Nettoyage des anciennes recherches terminées.
        val expiredNotifications = closedSearches
            .filterValues { closedSearch ->
                now - closedSearch.closedAtMillis >= retentionMillis
            }
            .keys
            .toList()

        expiredNotifications.forEach { userId ->
            clearSearchNotifications(userId)
        }
    }

    private fun activeMatch(userId: Int): MatchmakingStatusResponse? {
        val gameId = matchedGames[userId] ?: return null
        val game = GameManager.getGame(gameId)
        if (game == null || game.isFinished) {
            matchedGames.remove(userId)
            clearSearchNotifications(userId)
            return null
        }
        return withRewardNotifications(
            userId,
            response("MATCH_FOUND", "Adversaire trouvé", gameId)
        )
    }

    private fun loadPaquet(player: WaitingPlayer): List<Card> =
        PaquetService.getPaquetCardsForCombat(
            userId = player.userId,
            slotNumber = requireNotNull(player.slotNumber),
            ranked = player.mode == MatchmakingMode.RANKED
        )

    private fun rejectSearch(
        player: WaitingPlayer,
        result: MatchmakingStatusResponse
    ): MatchmakingStatusResponse {

        waitingPlayers.remove(player.userId)

        rejectedSearches[player.userId] =
            player.mode to result

        retainClosedSearch(
            userId = player.userId,
            mode = player.mode
        )

        return withRewardNotifications(
            player.userId,
            result
        )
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

        GameManager.abandonActivePveGames(userId)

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
        clearSearchNotifications(userId)
        waitingPlayers[userId] = player
        return tryMatch(player)
    }

    @Synchronized
    fun getStatus(
        userId: Int,
        mode: MatchmakingMode
    ): MatchmakingStatusResponse {

        clearExpiredSearches()

        activeMatch(userId)?.let { return it }

        rejectedSearches[userId]?.let { (rejectedMode, result) ->
            if (rejectedMode == mode) {
                return withRewardNotifications(
                    userId,
                    result
                )
            }
        }

        val player = waitingPlayers[userId]

        if (player == null || player.mode != mode) {

            val result = response(
                "NOT_SEARCHING",
                "Aucune recherche en cours"
            )

            return if (closedSearches[userId]?.mode == mode) {
                withRewardNotifications(userId, result)
            } else {
                result
            }
        }

        val updatedPlayer = player.copy(
            lastActivityAtMillis = System.currentTimeMillis()
        )

        waitingPlayers[userId] = updatedPlayer

        return tryMatch(updatedPlayer)
    }

    @Synchronized
    fun cancelSearch(
        userId: Int,
        mode: MatchmakingMode
    ): MatchmakingStatusResponse {

        clearExpiredSearches()

        activeMatch(userId)?.let { return it }

        val player = waitingPlayers[userId]

        if (player != null) {

            if (player.mode != mode) {
                return response(
                    "NOT_SEARCHING",
                    "Aucune recherche en cours pour ce mode"
                )
            }

            if (!GameManager.hasActiveGame(userId)) {
                processPatienceRewards(player)
            }

            waitingPlayers.remove(userId)

            retainClosedSearch(
                userId = userId,
                mode = mode
            )

        } else if (closedSearches[userId]?.mode != mode) {

            return response(
                "NOT_SEARCHING",
                "Aucune recherche en cours pour ce mode"
            )
        }

        if (rejectedSearches[userId]?.first == mode) {
            rejectedSearches.remove(userId)
        }

        return withRewardNotifications(
            userId,
            response("CANCELLED", "Recherche annulée")
        )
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


    private fun processPatienceRewards(
        player: WaitingPlayer
    ): WaitingPlayer {

        if (!MatchmakingRules.isPatienceRewardEligible(player.mode)) {
            return player
        }

        var updatedPlayer = player

        val elapsedSeconds = elapsed(
            player,
            System.currentTimeMillis()
        )

        // ==========================================
        // 5 MINUTES : XP
        // ==========================================

        if (!updatedPlayer.patienceXpProcessed &&
            elapsedSeconds >= MatchmakingRules.PATIENCE_XP_DELAY_SECONDS
        ) {

            val grantedXp =
                MatchmakingRewardService.grantPatienceXp(
                    userId = player.userId
                )

            updatedPlayer = updatedPlayer.copy(
                patienceXpProcessed = true
            )

            waitingPlayers[player.userId] = updatedPlayer

            if (grantedXp > 0L) {
                addRewardNotification(
                    player = updatedPlayer,
                    type = "XP",
                    amount = grantedXp
                )
            }
        }

        // ==========================================
        // 10 MINUTES : GEMMES
        // ==========================================

        if (!updatedPlayer.patienceGemsProcessed &&
            elapsedSeconds >= MatchmakingRules.PATIENCE_GEMS_DELAY_SECONDS
        ) {

            val grantedGems =
                MatchmakingRewardService.grantDailyReward(
                    userId = player.userId,
                    rewardType =
                        MatchmakingRewardService.DailyRewardType.GEMS
                )

            updatedPlayer = updatedPlayer.copy(
                patienceGemsProcessed = true
            )

            waitingPlayers[player.userId] = updatedPlayer

            if (grantedGems > 0) {
                addRewardNotification(
                    player = updatedPlayer,
                    type = "GEMS",
                    amount = grantedGems.toLong()
                )
            }
        }

        // ==========================================
        // 15 MINUTES : POUSSIÈRES
        // ==========================================

        if (!updatedPlayer.patienceDustProcessed &&
            elapsedSeconds >= MatchmakingRules.PATIENCE_DUST_DELAY_SECONDS
        ) {

            val grantedDust =
                MatchmakingRewardService.grantDailyReward(
                    userId = player.userId,
                    rewardType =
                        MatchmakingRewardService.DailyRewardType.DUST
                )

            updatedPlayer = updatedPlayer.copy(
                patienceDustProcessed = true
            )

            waitingPlayers[player.userId] = updatedPlayer

            if (grantedDust > 0) {
                addRewardNotification(
                    player = updatedPlayer,
                    type = "DUST",
                    amount = grantedDust.toLong()
                )
            }
        }

        // ==========================================
        // 60 MINUTES : TIRAGE SECRET
        // ==========================================

        if (!updatedPlayer.patienceSecretProcessed &&
            elapsedSeconds >= MatchmakingRules.PATIENCE_SECRET_DELAY_SECONDS
        ) {

            val draw =
                MatchmakingRewardService.performSecretDraw(
                    userId = player.userId,
                    searchId = player.searchId,
                    mode = player.mode,
                    searchStartedAtMillis = player.joinedAtMillis
                )

            updatedPlayer = updatedPlayer.copy(
                patienceSecretProcessed = true
            )

            waitingPlayers[player.userId] = updatedPlayer

            addRewardNotification(
                player = updatedPlayer,
                type = "SECRET_DRAW",
                amount = if (
                    draw.rewardType ==
                    MatchmakingRewardService.SecretRewardType.NONE
                ) {
                    0L
                } else {
                    1L
                },
                secretRewardType = draw.rewardType.name
            )
        }

        return updatedPlayer
    }


    private fun tryMatch(
        waitingPlayer: WaitingPlayer
    ): MatchmakingStatusResponse {

        val player = waitingPlayer
        if (GameManager.hasActiveGame(player.userId)) {
            return rejectSearch(player, response("ACTIVE_GAME", "Une partie est déjà en cours"))
        }
        processPatienceRewards(player)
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
            processPatienceRewards(opponent)
            val game = createGame(player, opponent, playerCards, opponentCards)
            waitingPlayers.remove(player.userId)
            waitingPlayers.remove(opponent.userId)
            matchedGames[player.userId] = game.gameId
            matchedGames[opponent.userId] = game.gameId
            return withRewardNotifications(
                player.userId,
                response("MATCH_FOUND", "Adversaire trouvé", game.gameId)
            )
        }
        return withRewardNotifications(
            player.userId,
            response(
                "SEARCHING",
                "Recherche en cours"
            ).copy(
                elapsedSeconds = elapsed(player, now)
            )
        )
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
    fun <T> createGameIfAllowed(
        userId: Int,
        createAction: () -> T
    ): T {
        clearExpiredSearches()

        check(!waitingPlayers.containsKey(userId)) {
            "ALREADY_SEARCHING"
        }

        GameManager.abandonActivePveGames(userId)

        check(!GameManager.hasActiveGame(userId)) {
            "ACTIVE_GAME"
        }

        return createAction()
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
        if (matchedGames.remove(userId) != null) {
            clearSearchNotifications(userId)
        }
    }

    @Synchronized
    fun clearMatchedGameForGame(game: GameState) {

        listOfNotNull(
            game.playerUserId,
            game.opponentUserId
        ).forEach { userId ->

            if (matchedGames[userId] == game.gameId) {
                clearMatchedGame(userId)
            }
        }
    }
}
