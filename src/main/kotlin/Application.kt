package com.battleon

import io.ktor.server.application.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

fun main(args: Array<String>) {
    io.ktor.server.netty.EngineMain.main(args)
}

fun Application.module() {
    DatabaseFactory.init()

    GameManager.initializeResultProcessing(this)

    configureMonitoring()
    configureSecurity()
    configureSockets()
    configureSerialization()
    configureRouting()

    launch(Dispatchers.IO) {

        while (isActive) {

            val nextDelaySeconds = try {

                val deletedRows =
                    GameResultCleanupService.cleanupExpiredResults()

                if (deletedRows > 0) {
                    log.info(
                        "[GAME_RESULT_CLEANUP] Deleted $deletedRows results"
                    )
                }

                GameResultRules.getNextCleanupDelaySeconds(deletedRows)

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {

                log.error(
                    "[GAME_RESULT_CLEANUP] Cleanup failed",
                    e
                )

                GameResultRules.CLEANUP_NORMAL_INTERVAL_SECONDS
            }

            delay(nextDelaySeconds * 1_000L)
        }
    }
}
