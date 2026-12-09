package com.battleon

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.sql.SQLException
import java.sql.SQLTransientException
import java.sql.SQLRecoverableException

object GameResultFailureService {

    enum class FailureRecordingStatus {
        RECORDED,
        ALREADY_PROCESSED,
        ALREADY_RESOLVED
    }

    private val resultJsonFormat = Json {
        encodeDefaults = true
    }

    fun isRetryable(error: Throwable): Boolean {

        return generateSequence(error) { it.cause }
            .filterIsInstance<SQLException>()
            .any { sqlError ->

                val state = sqlError.sqlState.orEmpty()

                state.startsWith("08") ||
                        state == "40001" ||
                        state == "40P01" ||
                        state == "55P03" ||
                        state == "53300" ||
                        state == "57P01" ||
                        state == "57P02" ||
                        state == "57P03" ||
                        sqlError is SQLTransientException ||
                        sqlError is SQLRecoverableException
            }
    }

    fun isCommitUncertain(error: Throwable): Boolean {

        return generateSequence(error) { it.cause }
            .filterIsInstance<SQLException>()
            .any { sqlError ->

                val state = sqlError.sqlState.orEmpty()

                state.startsWith("08") ||
                        state == "40003" ||
                        state == "57P01" ||
                        state == "57P02" ||
                        sqlError is SQLRecoverableException
            }
    }

    fun recordFailure(
        game: GameState,
        error: Throwable,
        attemptCount: Int,
        firstFailureAtMillis: Long,
        terminalFailure: Boolean,
        commitUncertain: Boolean
    ): FailureRecordingStatus = transaction {

        maxAttempts = 1

        require(game.isFinished) {
            "GAME_NOT_FINISHED"
        }

        require(attemptCount > 0)

        val userId = requireNotNull(game.playerUserId)

        val now = System.currentTimeMillis()

        val alreadyProcessed = ProcessedGameResults
            .selectAll()
            .where {
                ProcessedGameResults.gameId eq game.gameId
            }
            .any()

        if (alreadyProcessed) {

            FailedGameResults.deleteWhere {
                gameId eq game.gameId
            }

            return@transaction FailureRecordingStatus.ALREADY_PROCESSED
        }

        val serializedResult =
            resultJsonFormat.encodeToString(game)

        val errorDetails = error.stackTraceToString()

        val status = if (terminalFailure) {
            "FAILED"
        } else {
            "PENDING"
        }

        val inserted = FailedGameResults.insertIgnore {

            it[gameId] = game.gameId
            it[mode] = game.mode
            it[playerUserId] = userId
            it[opponentUserId] = game.opponentUserId
            it[resultJson] = serializedResult
            it[FailedGameResults.firstFailureAtMillis] =
                firstFailureAtMillis
            it[lastFailureAtMillis] = now
            it[FailedGameResults.attemptCount] =
                attemptCount
            it[errorMessage] = errorDetails
            it[FailedGameResults.commitUncertain] =
                commitUncertain
            it[resolutionStatus] = status
        }

        if (inserted.insertedCount == 0) {

            val existing = FailedGameResults
                .selectAll()
                .where {
                    FailedGameResults.gameId eq game.gameId
                }
                .forUpdate()
                .singleOrNull()
                ?: error("FAILED_RESULT_NOT_FOUND")

            if (
                existing[FailedGameResults.resolutionStatus]
                in setOf("RESOLVED", "DISMISSED")
            ) {
                return@transaction FailureRecordingStatus.ALREADY_RESOLVED
            }

            val updated = FailedGameResults.update({
                FailedGameResults.gameId eq game.gameId
            }) {

                it[lastFailureAtMillis] = now

                it[FailedGameResults.attemptCount] =
                    maxOf(
                        existing[FailedGameResults.attemptCount],
                        attemptCount
                    )

                it[errorMessage] = errorDetails

                it[FailedGameResults.commitUncertain] =
                    existing[FailedGameResults.commitUncertain] ||
                            commitUncertain

                it[resolutionStatus] = if (
                    existing[FailedGameResults.resolutionStatus] ==
                    "FAILED"
                ) {
                    "FAILED"
                } else {
                    status
                }
            }

            check(updated == 1) {
                "FAILED_RESULT_UPDATE_FAILED"
            }
        }

        FailureRecordingStatus.RECORDED
    }
}