package com.battleon

import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.statements.StatementType

object GameResultCleanupService {

    fun cleanupExpiredResults(): Int = transaction {

        maxAttempts = 1

        val cutoffMillis = System.currentTimeMillis() -
                GameResultRules.PROCESSED_RESULT_RETENTION_SECONDS * 1_000L

        val batchSize = GameResultRules.CLEANUP_BATCH_SIZE

        exec(
            """
            WITH expired_results AS (
                SELECT game_id
                FROM processed_game_results
                WHERE processed_at_millis <= $cutoffMillis
                ORDER BY processed_at_millis
                LIMIT $batchSize
            ),
            deleted_results AS (
                DELETE FROM processed_game_results
                WHERE game_id IN (
                    SELECT game_id FROM expired_results
                )
                RETURNING game_id
            )
            SELECT COUNT(*) FROM deleted_results
            """.trimIndent(),
            explicitStatementType = StatementType.SELECT
        ) { resultSet ->
            check(resultSet.next()) {
                "MISSING_CLEANUP_RESULT"
            }

            resultSet.getInt(1)
        } ?: error("MISSING_CLEANUP_RESULT")
    }
}