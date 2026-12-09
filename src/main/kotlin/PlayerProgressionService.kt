package com.battleon

import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.transactions.TransactionManager
import kotlinx.serialization.Serializable

object PlayerProgressionService {

    enum class XpType {
        STANDARD,
        DISCOVERY
    }

    @Serializable
    data class XpGrantResult(
        val requestedXp: Long,
        val grantedXp: Long,
        val totalXp: Long,
        val discoveryXp: Long,
        val previousLevel: Int,
        val currentLevel: Int,
        val previousRank: Int,
        val currentRank: Int,
        val rewards: PlayerProgressionRules.LevelReward
    )

    fun grantXp(
        userId: Int,
        requestedXp: Long,
        xpType: XpType,
        daysSinceLaunch: Long? =
            PlayerProgressionConfig.getDaysSinceLaunch()
    ): XpGrantResult = transaction {
        grantXpInTransaction(
            userId = userId,
            requestedXp = requestedXp,
            xpType = xpType,
            daysSinceLaunch = daysSinceLaunch
        )
    }

    internal fun grantXpInTransaction(
        userId: Int,
        requestedXp: Long,
        xpType: XpType,
        daysSinceLaunch: Long? =
            PlayerProgressionConfig.getDaysSinceLaunch()
    ): XpGrantResult {

        check(TransactionManager.currentOrNull() != null) {
            "TRANSACTION_REQUIRED"
        }

        require(requestedXp >= 0L)

        // Verrouillage du profil pendant toute l'attribution.
        val profile = UserProfile
            .selectAll()
            .where { UserProfile.userAuthId eq userId }
            .forUpdate()
            .singleOrNull()
            ?: error("PROFILE_NOT_FOUND")

        val previousXp = profile[UserProfile.xp]
        val previousDiscoveryXp = profile[UserProfile.discoveryXp]

        val previousLevel =
            PlayerProgressionRules.getLevel(previousXp)

        val previousRank =
            PlayerProgressionRules.getRank(previousLevel)

        // Application du plafond uniquement à l'XP standard.
        val grantedXp = when (xpType) {

            XpType.STANDARD -> minOf(
                requestedXp,
                PlayerProgressionRules.getRemainingStandardXp(
                    totalXp = previousXp,
                    discoveryXp = previousDiscoveryXp,
                    daysSinceLaunch = daysSinceLaunch
                )
            )

            XpType.DISCOVERY -> requestedXp
        }

        val currentXp = previousXp + grantedXp

        val currentDiscoveryXp =
            previousDiscoveryXp +
                    if (xpType == XpType.DISCOVERY) {
                        grantedXp
                    } else {
                        0L
                    }

        val currentLevel =
            PlayerProgressionRules.getLevel(currentXp)

        val currentRank =
            PlayerProgressionRules.getRank(currentLevel)

        // Cumul des récompenses de tous les niveaux franchis.
        var gems = 0
        var dust = 0
        var cosmeticTokens = 0
        var craftTokens = 0
        var freeBoosters = 0

        val unlockedPaquetSlots = mutableListOf<Int>()

        val lastRewardedLevel = minOf(
            currentLevel,
            PlayerProgressionRules.MAX_REWARDED_LEVEL
        )

        for (level in (previousLevel + 1)..lastRewardedLevel) {

            val reward =
                PlayerProgressionRules.getLevelReward(level)

            gems += reward.gems
            dust += reward.dust
            cosmeticTokens += reward.cosmeticTokens
            craftTokens += reward.craftTokens
            freeBoosters += reward.freeBoosters

            unlockedPaquetSlots.addAll(
                reward.unlockedPaquetSlots
            )
        }

        // Enregistrement de l'XP et des ressources obtenues.
        if (grantedXp > 0L) {

            UserProfile.update({
                UserProfile.userAuthId eq userId
            }) {
                it[UserProfile.xp] = currentXp

                it[UserProfile.discoveryXp] =
                    currentDiscoveryXp

                it[UserProfile.gems] =
                    profile[UserProfile.gems] + gems

                it[UserProfile.dust] =
                    profile[UserProfile.dust] + dust

                it[UserProfile.cosmeticTokens] =
                    profile[UserProfile.cosmeticTokens] +
                            cosmeticTokens

                it[UserProfile.craftTokens] =
                    profile[UserProfile.craftTokens] +
                            craftTokens

                it[UserProfile.freeBoosters] =
                    profile[UserProfile.freeBoosters] +
                            freeBoosters
            }

            // Déblocage définitif des emplacements de paquet.
            for (slotNumber in unlockedPaquetSlots) {

                val updated = UserPaquetSlots.update({
                    (UserPaquetSlots.userAuthId eq userId) and
                            (UserPaquetSlots.slotNumber eq slotNumber)
                }) {
                    it[UserPaquetSlots.isUnlocked] = true
                }

                check(updated == 1) {
                    "Emplacement $slotNumber manquant pour $userId"
                }
            }
        }

        return XpGrantResult(
            requestedXp = requestedXp,
            grantedXp = grantedXp,
            totalXp = currentXp,
            discoveryXp = currentDiscoveryXp,
            previousLevel = previousLevel,
            currentLevel = currentLevel,
            previousRank = previousRank,
            currentRank = currentRank,
            rewards = PlayerProgressionRules.LevelReward(
                gems = gems,
                dust = dust,
                cosmeticTokens = cosmeticTokens,
                craftTokens = craftTokens,
                freeBoosters = freeBoosters,
                unlockedPaquetSlots = unlockedPaquetSlots.toList()
            )
        )
    }
}