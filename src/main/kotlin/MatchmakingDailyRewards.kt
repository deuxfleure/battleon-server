package com.battleon

import org.jetbrains.exposed.sql.Table

object MatchmakingDailyRewards : Table("matchmaking_daily_rewards") {

    val userAuthId = integer("user_auth_id")
        .references(UserAuth.id)

    val rewardDate = long("reward_date")

    val gemsGranted = bool("gems_granted")
        .default(false)

    val dustGranted = bool("dust_granted")
        .default(false)

    override val primaryKey = PrimaryKey(userAuthId)
}