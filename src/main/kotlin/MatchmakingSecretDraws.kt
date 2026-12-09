package com.battleon

import org.jetbrains.exposed.sql.Table

object MatchmakingSecretDraws : Table("matchmaking_secret_draws") {

    val id = long("id").autoIncrement()

    val userAuthId = integer("user_auth_id")
        .references(UserAuth.id)
        .index()

    val searchId = varchar("search_id", 36)
        .uniqueIndex()

    val mode = varchar("mode", 20)

    val searchStartedAtMillis =
        long("search_started_at_millis")

    val drawnAtMillis =
        long("drawn_at_millis")

    val elapsedSeconds =
        long("elapsed_seconds")

    val randomValue =
        integer("random_value")

    val rewardType =
        varchar("reward_type", 30)

    override val primaryKey = PrimaryKey(id)
}