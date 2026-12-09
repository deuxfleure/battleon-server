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

    private val activeProcessing =
        ConcurrentHashMap.newKeySet<String>()

    private val resultJsonFormat = Json {
        encodeDefaults = true
    }

    fun submit(
        scope: CoroutineScope,
        game: GameState,
        onCompleted: (GameResultService.ProcessingResult) -> Unit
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

            val result = processWithRetries(game)

            if (result != null) {
                try {
                    onCompleted(result)
                } catch (e: Exception) {

                    System.err.println(
                        "[GAME_RESULT_CALLBACK_FAILED] " +
                                "gameId=${game.gameId}"
                    )

                    e.printStackTrace()
                }
            }
        }

        job.invokeOnCompletion {
            activeProcessing.remove(game.gameId)
        }

        return true
    }

    private suspend fun processWithRetries(
        game: GameState
    ): GameResultService.ProcessingResult? {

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

                return result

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

                recordFailureSafely(
                    game = game,
                    error = e,
                    attemptCount = attemptCount,
                    firstFailureAtMillis = firstFailure,
                    terminalFailure = !canRetry,
                    commitUncertain = commitUncertain
                )

                if (!canRetry) {
                    return null
                }

                delay(
                    requireNotNull(retryDelaySeconds) * 1_000L
                )
            }
        }

        recordFailureSafely(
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

        return null
    }

    private fun recordFailureSafely(
        game: GameState,
        error: Throwable,
        attemptCount: Int,
        firstFailureAtMillis: Long,
        terminalFailure: Boolean,
        commitUncertain: Boolean
    ) {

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

            GameResultFailureService.recordFailure(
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
        }
    }
}