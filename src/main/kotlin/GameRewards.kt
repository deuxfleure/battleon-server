package com.battleon

import kotlinx.serialization.Serializable
import com.battleon.solo.SoloRewardClaimResult

@Serializable
enum class GameRewardStatus {
    NOT_STARTED,
    PENDING,
    COMPLETED,
    ALREADY_PROCESSED,
    FAILED
}

@Serializable
data class GamePlayerRewards(
    val xp: PlayerProgressionService.XpGrantResult? = null,
    val elo: EloRules.EloChange? = null,
    val soloReward: SoloRewardClaimResult? = null
)