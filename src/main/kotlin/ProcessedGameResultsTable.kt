
package com.battleon

import org.jetbrains.exposed.sql.Table

object ProcessedGameResults : Table("processed_game_results") {

    val gameId = varchar("game_id", 100)

    val processedAtMillis = long("processed_at_millis")
        .index()

    override val primaryKey = PrimaryKey(gameId)
}
