
package com.battleon

import org.jetbrains.exposed.sql.Table

object FailedGameResults : Table("failed_game_results") {

    val gameId = varchar("game_id", 100)

    val mode = varchar("mode", 30)

    val playerUserId = integer("player_user_id")
        .references(UserAuth.id)
        .index()

    val opponentUserId = integer("opponent_user_id")
        .references(UserAuth.id)
        .nullable()
        .index()

    // Données nécessaires à l'analyse
    // et à une éventuelle récupération manuelle.
    val resultJson = text("result_json")

    val firstFailureAtMillis = long("first_failure_at_millis")

    val lastFailureAtMillis = long("last_failure_at_millis")

    val attemptCount = integer("attempt_count")

    val errorMessage = text("error_message")

    // Indique si la transaction a potentiellement
    // réussi malgré l'erreur retournée.
    val commitUncertain = bool("commit_uncertain")
        .default(false)

    val resolutionStatus = varchar("resolution_status", 30)
        .default("PENDING")
        .index()

    val resolvedAtMillis = long("resolved_at_millis")
        .nullable()

    val resolutionNote = text("resolution_note")
        .nullable()

    override val primaryKey = PrimaryKey(gameId)
}
