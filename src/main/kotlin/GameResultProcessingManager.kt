package com.battleon

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

object GameResultProcessingManager {

    data class ProcessingOutcome(
        val status: GameResultStatus,
        val result: GameResultService.ProcessingResult? = null
    )

    private val activeProcessing =
        ConcurrentHashMap.newKeySet<String>()

    private val resultJsonFormat = Json {
        encodeDefaults = true
    }

    fun submit(
        scope: CoroutineScope,
        game: GameState,
        onCompleted: (ProcessingOutcome) -> Unit
    ): Boolean {

        require(game.isFinished) {
            "GAME_NOT_FINISHED"
        }

        requireNotNull(game.finishedAtMillis) {
            "MISSING_FINISHED_AT"
        }

        if (!activeProcessing.add(game.gameId)) {
            return false
        }

        val job = scope.launch(Dispatchers.IO) {

            val outcome = processWithRetries(game)

            try {
                onCompleted(outcome)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {

                System.err.println(
                    "[GAME_RESULT_CALLBACK_FAILED] " +
                            "gameId=${game.gameId}"
                )

                e.printStackTrace()
            }
        }

        job.invokeOnCompletion {
            activeProcessing.remove(game.gameId)
        }

        return true
    }

    private suspend fun processWithRetries(
        game: GameState
    ): ProcessingOutcome {

        val finishedAtMillis =
            requireNotNull(game.finishedAtMillis)

        val deadlineMillis = finishedAtMillis +
                GameResultRules.MAX_PROCESSING_AGE_SECONDS * 1_000L

        var attemptCount = 0
        var firstFailureAtMillis: Long? = null
        var lastError: Exception? = null
        var commitUncertain = false

        while (
            attemptCount < GameResultRules.MAX_ATTEMPTS &&
            System.currentTimeMillis() < deadlineMillis
        ) {

            attemptCount++

            try {

                val result =
                    GameResultService.processResult(game)

                if (
                    result.status ==
                    GameResultService.ProcessingStatus.EXPIRED
                ) {
                    lastError = IllegalStateException(
                        "GAME_RESULT_EXPIRED"
                    )
                    break
                }

                return ProcessingOutcome(
                    status = GameResultStatus.PROCESSED,
                    result = result
                )

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                lastError = e

                val now = System.currentTimeMillis()

                val firstFailure =
                    firstFailureAtMillis ?: now

                firstFailureAtMillis = firstFailure

                commitUncertain =
                    commitUncertain ||
                            GameResultFailureService.isCommitUncertain(e)

                val retryable =
                    GameResultFailureService.isRetryable(e) ||
                            GameResultFailureService.isCommitUncertain(e)

                val retryDelaySeconds =
                    GameResultRules.RETRY_DELAYS_SECONDS
                        .getOrNull(attemptCount - 1)

                val canRetry =
                    retryable &&
                            attemptCount < GameResultRules.MAX_ATTEMPTS &&
                            retryDelaySeconds != null &&
                            now + retryDelaySeconds * 1_000L <
                            deadlineMillis

                val failureStatus = recordFailureSafely(
                    game = game,
                    error = e,
                    attemptCount = attemptCount,
                    firstFailureAtMillis = firstFailure,
                    terminalFailure = !canRetry,
                    commitUncertain = commitUncertain
                )

                when (failureStatus) {

                    GameResultFailureService.FailureRecordingStatus
                        .ALREADY_PROCESSED -> {

                        return ProcessingOutcome(
                            status = GameResultStatus.PROCESSED
                        )
                    }

                    GameResultFailureService.FailureRecordingStatus
                        .ALREADY_RESOLVED -> {

                        return ProcessingOutcome(
                            status = GameResultStatus.UNCERTAIN
                        )
                    }

                    else -> Unit
                }

                if (!canRetry) {
                    return ProcessingOutcome(
                        status = if (commitUncertain) {
                            GameResultStatus.UNCERTAIN
                        } else {
                            GameResultStatus.FAILED
                        }
                    )
                }

                delay(
                    requireNotNull(retryDelaySeconds) * 1_000L
                )
            }
        }

        val failureStatus = recordFailureSafely(
            game = game,
            error = lastError ?: IllegalStateException(
                "GAME_RESULT_EXPIRED"
            ),
            attemptCount = maxOf(1, attemptCount),
            firstFailureAtMillis =
                firstFailureAtMillis ?: System.currentTimeMillis(),
            terminalFailure = true,
            commitUncertain = commitUncertain
        )

        return ProcessingOutcome(
            status = when {

                failureStatus ==
                        GameResultFailureService.FailureRecordingStatus
                            .ALREADY_PROCESSED ->
                    GameResultStatus.PROCESSED

                failureStatus ==
                        GameResultFailureService.FailureRecordingStatus
                            .ALREADY_RESOLVED ->
                    GameResultStatus.UNCERTAIN

                commitUncertain ->
                    GameResultStatus.UNCERTAIN

                else ->
                    GameResultStatus.FAILED
            }
        )
    }

    private fun recordFailureSafely(
        game: GameState,
        error: Throwable,
        attemptCount: Int,
        firstFailureAtMillis: Long,
        terminalFailure: Boolean,
        commitUncertain: Boolean
    ): GameResultFailureService.FailureRecordingStatus? {

        System.err.println(
            "[GAME_RESULT_FAILURE] " +
                    "gameId=${game.gameId} " +
                    "mode=${game.mode} " +
                    "attempt=$attemptCount " +
                    "terminal=$terminalFailure " +
                    "commitUncertain=$commitUncertain"
        )

        error.printStackTrace()

        try {

            return GameResultFailureService.recordFailure(
                game = game,
                error = error,
                attemptCount = attemptCount,
                firstFailureAtMillis = firstFailureAtMillis,
                terminalFailure = terminalFailure,
                commitUncertain = commitUncertain
            )

        } catch (e: CancellationException) {
            throw e

        } catch (e: Exception) {

            System.err.println(
                "[GAME_RESULT_FAILURE_PERSISTENCE_FAILED] " +
                        "gameId=${game.gameId}"
            )

            e.printStackTrace()

            try {

                System.err.println(
                    "[GAME_RESULT_RECOVERY_DATA] " +
                            "gameId=${game.gameId} " +
                            "attempt=$attemptCount " +
                            "firstFailureAtMillis=$firstFailureAtMillis " +
                            "terminal=$terminalFailure " +
                            "commitUncertain=$commitUncertain " +
                            "resultJson=" +
                            resultJsonFormat.encodeToString(game)
                )

            } catch (serializationError: Exception) {

                System.err.println(
                    "[GAME_RESULT_RECOVERY_SERIALIZATION_FAILED] " +
                            "gameId=${game.gameId}"
                )

                serializationError.printStackTrace()
            }
            return null
        }
    }
}