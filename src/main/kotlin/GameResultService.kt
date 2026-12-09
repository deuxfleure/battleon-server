package com.battleon

import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.jetbrains.exposed.sql.selectAll
import com.battleon.solo.SoloMissionCatalog
import com.battleon.solo.SoloMissionDifficulty
import com.battleon.solo.SoloProgressService
import com.battleon.solo.SoloRewardClaimResult

object GameResultService {

    enum class ProcessingStatus {
        PROCESSED,
        ALREADY_PROCESSED,
        EXPIRED
    }

    data class PvpPlayerReward(
        val userId: Int,
        val won: Boolean,
        val xp: PlayerProgressionService.XpGrantResult,
        val elo: EloRules.EloChange?
    )

    data class PvpProcessingResult(
        val status: ProcessingStatus,
        val playerReward: PvpPlayerReward? = null,
        val opponentReward: PvpPlayerReward? = null
    )

    data class PveProcessingResult(
        val status: ProcessingStatus,
        val xp: PlayerProgressionService.XpGrantResult? = null,
        val soloReward: SoloRewardClaimResult? = null
    )

    data class ProcessingResult(
        val status: ProcessingStatus,
        val pvpResult: PvpProcessingResult? = null,
        val pveResult: PveProcessingResult? = null
    )

    private fun processOnce(
        game: GameState,
        processAction: () -> Unit
    ): ProcessingStatus = transaction {

        maxAttempts = 1

        require(game.isFinished) {
            "GAME_NOT_FINISHED"
        }

        val finishedAtMillis = requireNotNull(
            game.finishedAtMillis
        ) {
            "MISSING_FINISHED_AT"
        }

        val now = System.currentTimeMillis()

        val maxAgeMillis =
            GameResultRules.MAX_PROCESSING_AGE_SECONDS * 1_000L

        if (now - finishedAtMillis >= maxAgeMillis) {
            return@transaction ProcessingStatus.EXPIRED
        }

        val inserted = ProcessedGameResults.insertIgnore {
            it[gameId] = game.gameId
            it[processedAtMillis] = now
        }

        if (inserted.insertedCount == 0) {

            FailedGameResults.deleteWhere {
                gameId eq game.gameId
            }

            return@transaction ProcessingStatus.ALREADY_PROCESSED
        }

        if (
            System.currentTimeMillis() - finishedAtMillis >=
            maxAgeMillis
        ) {

            ProcessedGameResults.deleteWhere {
                gameId eq game.gameId
            }

            return@transaction ProcessingStatus.EXPIRED
        }

        processAction()

        val updated = ProcessedGameResults.update({
            ProcessedGameResults.gameId eq game.gameId
        }) {
            it[processedAtMillis] = System.currentTimeMillis()
        }

        check(updated == 1) {
            "PROCESSED_RESULT_UPDATE_FAILED"
        }

        FailedGameResults.deleteWhere {
            gameId eq game.gameId
        }

        ProcessingStatus.PROCESSED
    }

    fun processResult(
        game: GameState
    ): ProcessingResult {

        return when (game.mode) {

            "DUEL", "RANKED", "SEASON" -> {

                val result = processPvpResult(game)

                ProcessingResult(
                    status = result.status,
                    pvpResult = result
                )
            }

            "TRAINING", "SOLO" -> {

                val result = processPveResult(game)

                ProcessingResult(
                    status = result.status,
                    pveResult = result
                )
            }

            else -> error("INVALID_GAME_MODE")
        }
    }

    private fun processPvpResult(
        game: GameState
    ): PvpProcessingResult {

        require(game.mode in setOf("DUEL", "RANKED", "SEASON")) {
            "INVALID_PVP_MODE"
        }

        val playerUserId = requireNotNull(game.playerUserId)
        val opponentUserId = requireNotNull(game.opponentUserId)

        require(playerUserId != opponentUserId)

        val playerWon = when (game.result) {
            "WIN" -> true
            "LOSS" -> false
            else -> error("INVALID_PVP_RESULT")
        }

        val endReason = requireNotNull(game.endReason)

        val isRanked = game.mode == "RANKED"
        val isNaturalDefeat = endReason == GameEndReason.NATURAL

        val winnerXp = if (isRanked) {
            PlayerProgressionRules.RANKED_WIN_XP
        } else {
            PlayerProgressionRules.PVP_WIN_XP
        }

        val loserStartingHp = if (playerWon) {
            game.opponentStartingHp
        } else {
            game.playerStartingHp
        }

        val loserXp = if (
            isNaturalDefeat ||
            PlayerProgressionRules.isForcedDefeatXpEligible(
                remainingHp = requireNotNull(
                    game.loserHpBeforeForcedDefeat
                ),
                startingHp = loserStartingHp
            )
        ) {
            PlayerProgressionRules.PVP_LOSS_XP
        } else {
            0L
        }

        val playerEloChange = if (isRanked) {
            EloRules.calculateChange(
                ownElo = requireNotNull(game.playerStartingElo),
                opponentElo = requireNotNull(game.opponentStartingElo),
                ownRank = requireNotNull(game.playerStartingRank),
                opponentRank = requireNotNull(game.opponentStartingRank),
                won = playerWon,
                allowConsolation = isNaturalDefeat
            )
        } else {
            null
        }

        val opponentEloChange = if (isRanked) {
            EloRules.calculateChange(
                ownElo = requireNotNull(game.opponentStartingElo),
                opponentElo = requireNotNull(game.playerStartingElo),
                ownRank = requireNotNull(game.opponentStartingRank),
                opponentRank = requireNotNull(game.playerStartingRank),
                won = !playerWon,
                allowConsolation = isNaturalDefeat
            )
        } else {
            null
        }

        var playerReward: PvpPlayerReward? = null
        var opponentReward: PvpPlayerReward? = null

        val status = processOnce(game) {

            // Verrouillage des profils dans un ordre déterministe.
            for (userId in listOf(
                playerUserId,
                opponentUserId
            ).sorted()) {

                UserProfile
                    .selectAll()
                    .where { UserProfile.userAuthId eq userId }
                    .forUpdate()
                    .singleOrNull()
                    ?: error("PROFILE_NOT_FOUND")
            }

            val daysSinceLaunch =
                PlayerProgressionConfig.getDaysSinceLaunch()

            playerReward = grantPvpPlayerReward(
                userId = playerUserId,
                won = playerWon,
                requestedXp = if (playerWon) winnerXp else loserXp,
                eloChange = playerEloChange,
                daysSinceLaunch = daysSinceLaunch
            )

            opponentReward = grantPvpPlayerReward(
                userId = opponentUserId,
                won = !playerWon,
                requestedXp = if (playerWon) loserXp else winnerXp,
                eloChange = opponentEloChange,
                daysSinceLaunch = daysSinceLaunch
            )
        }

        return PvpProcessingResult(
            status = status,
            playerReward = playerReward,
            opponentReward = opponentReward
        )
    }

    private fun grantPvpPlayerReward(
        userId: Int,
        won: Boolean,
        requestedXp: Long,
        eloChange: EloRules.EloChange?,
        daysSinceLaunch: Long?
    ): PvpPlayerReward {

        val profile = UserProfile
            .selectAll()
            .where { UserProfile.userAuthId eq userId }
            .forUpdate()
            .singleOrNull()
            ?: error("PROFILE_NOT_FOUND")

        val appliedEloChange = eloChange?.let { change ->

            val previousElo = profile[UserProfile.elo]

            val newElo = (
                    previousElo.toLong() +
                            change.baseChange +
                            change.rankBonus
                    ).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

            change.copy(
                previousElo = previousElo,
                finalChange = newElo - previousElo,
                newElo = newElo
            )
        }

        val updated = UserProfile.update({
            UserProfile.userAuthId eq userId
        }) {
            if (won) {
                it[UserProfile.wins] =
                    profile[UserProfile.wins] + 1
            } else {
                it[UserProfile.losses] =
                    profile[UserProfile.losses] + 1
            }

            if (appliedEloChange != null) {
                it[UserProfile.elo] = appliedEloChange.newElo
            }
        }

        check(updated == 1) {
            "PROFILE_UPDATE_FAILED"
        }

        val xpReward =
            PlayerProgressionService.grantXpInTransaction(
                userId = userId,
                requestedXp = requestedXp,
                xpType = PlayerProgressionService.XpType.STANDARD,
                daysSinceLaunch = daysSinceLaunch
            )

        return PvpPlayerReward(
            userId = userId,
            won = won,
            xp = xpReward,
            elo = appliedEloChange
        )
    }
    private fun processPveResult(
        game: GameState
    ): PveProcessingResult {

        require(game.mode in setOf("TRAINING", "SOLO")) {
            "INVALID_PVE_MODE"
        }

        val userId = requireNotNull(game.playerUserId)

        require(game.opponentUserId == null) {
            "INVALID_PVE_OPPONENT"
        }

        var xpReward: PlayerProgressionService.XpGrantResult? = null
        var soloReward: SoloRewardClaimResult? = null

        val status = processOnce(game) {

            if (
                game.result == "WIN" &&
                game.endReason == GameEndReason.NATURAL
            ) {

                when (game.mode) {

                    "TRAINING" -> {

                        if (!game.isCardTrial) {

                            xpReward =
                                PlayerProgressionService.grantXpInTransaction(
                                    userId = userId,
                                    requestedXp =
                                        PlayerProgressionRules.TRAINING_WIN_XP,
                                    xpType =
                                        PlayerProgressionService.XpType.STANDARD
                                )
                        }
                    }

                    "SOLO" -> {

                        val difficulty = SoloMissionDifficulty.valueOf(
                            requireNotNull(game.soloDifficulty)
                        )

                        when (difficulty) {

                            SoloMissionDifficulty.CAMPAIGN -> {

                                val missionId =
                                    requireNotNull(game.soloMissionId)

                                val mission =
                                    SoloMissionCatalog.findMission(missionId)
                                        ?: error("MISSION_NOT_FOUND")

                                val config = mission.buildCampaignConfig(
                                    selectedRuneIds = emptyList(),
                                    selectedCardIds = emptyList()
                                )

                                val claimResult =
                                    SoloProgressService
                                        .completeCampaignAndClaimRewardInTransaction(
                                            userId = userId,
                                            missionId = missionId,
                                            reward = config.reward
                                        )

                                check(claimResult.success) {
                                    "SOLO_REWARD_CLAIM_FAILED"
                                }

                                soloReward = claimResult

                                val requestedXp =
                                    if (claimResult.firstCompletion) {
                                        PlayerProgressionRules.SOLO_FIRST_WIN_XP
                                    } else {
                                        PlayerProgressionRules.SOLO_REPEAT_WIN_XP
                                    }

                                val xpType =
                                    if (claimResult.firstCompletion) {
                                        PlayerProgressionService.XpType.DISCOVERY
                                    } else {
                                        PlayerProgressionService.XpType.STANDARD
                                    }

                                xpReward =
                                    PlayerProgressionService.grantXpInTransaction(
                                        userId = userId,
                                        requestedXp = requestedXp,
                                        xpType = xpType
                                    )
                            }

                            SoloMissionDifficulty.HARD -> {
                                // Réservé au futur chantier Hard Mode.
                            }
                        }
                    }
                }
            }
        }

        return PveProcessingResult(
            status = status,
            xp = xpReward,
            soloReward = soloReward
        )
    }
}