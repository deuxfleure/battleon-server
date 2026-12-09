
package com.battleon

import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.random.Random

object MatchmakingRewardService {

    enum class DailyRewardType {
        GEMS,
        DUST
    }

    enum class SecretRewardType {
        NONE,
        CRAFT_TOKEN,
        FREE_BOOSTER,
        COSMETIC_TOKEN
    }

    data class SecretDrawResult(
        val randomValue: Int,
        val rewardType: SecretRewardType
    )

    // ==================================================
    // XP DE PATIENCE
    // ==================================================

    fun grantPatienceXp(userId: Int): Long {

        val result = PlayerProgressionService.grantXp(
            userId = userId,
            requestedXp = MatchmakingRules.PATIENCE_XP_REWARD,
            xpType = PlayerProgressionService.XpType.STANDARD
        )

        return result.grantedXp
    }

    // ==================================================
    // RÉCOMPENSES QUOTIDIENNES
    // ==================================================

    fun grantDailyReward(
        userId: Int,
        rewardType: DailyRewardType
    ): Int = transaction {

        // Le profil sert également de verrou commun
        // pour toutes les attributions de ressources.
        val profile = UserProfile
            .selectAll()
            .where { UserProfile.userAuthId eq userId }
            .forUpdate()
            .singleOrNull()
            ?: error("PROFILE_NOT_FOUND")

        val today = LocalDate
            .now(ZoneOffset.UTC)
            .toEpochDay()

        val dailyRewards = MatchmakingDailyRewards
            .selectAll()
            .where {
                MatchmakingDailyRewards.userAuthId eq userId
            }
            .singleOrNull()

        val sameDay =
            dailyRewards != null &&
                    dailyRewards[MatchmakingDailyRewards.rewardDate] == today

        val gemsGranted =
            sameDay &&
                    dailyRewards!![MatchmakingDailyRewards.gemsGranted]

        val dustGranted =
            sameDay &&
                    dailyRewards!![MatchmakingDailyRewards.dustGranted]

        val amount = when (rewardType) {

            DailyRewardType.GEMS -> {
                if (gemsGranted) {
                    return@transaction 0
                }

                MatchmakingRules.PATIENCE_GEMS_REWARD
            }

            DailyRewardType.DUST -> {
                if (dustGranted) {
                    return@transaction 0
                }

                MatchmakingRules.PATIENCE_DUST_REWARD
            }
        }

        // Attribution de la ressource.
        UserProfile.update({
            UserProfile.userAuthId eq userId
        }) {

            when (rewardType) {

                DailyRewardType.GEMS -> {
                    it[UserProfile.gems] =
                        profile[UserProfile.gems] + amount
                }

                DailyRewardType.DUST -> {
                    it[UserProfile.dust] =
                        profile[UserProfile.dust] + amount
                }
            }
        }

        val newGemsGranted =
            gemsGranted || rewardType == DailyRewardType.GEMS

        val newDustGranted =
            dustGranted || rewardType == DailyRewardType.DUST

        // Création ou remplacement des droits quotidiens.
        if (dailyRewards == null) {

            MatchmakingDailyRewards.insert {
                it[MatchmakingDailyRewards.userAuthId] = userId
                it[MatchmakingDailyRewards.rewardDate] = today
                it[MatchmakingDailyRewards.gemsGranted] = newGemsGranted
                it[MatchmakingDailyRewards.dustGranted] = newDustGranted
            }

        } else {

            MatchmakingDailyRewards.update({
                MatchmakingDailyRewards.userAuthId eq userId
            }) {
                it[MatchmakingDailyRewards.rewardDate] = today
                it[MatchmakingDailyRewards.gemsGranted] = newGemsGranted
                it[MatchmakingDailyRewards.dustGranted] = newDustGranted
            }
        }

        amount
    }

    // ==================================================
    // TIRAGE SECRET
    // ==================================================

    fun performSecretDraw(
        userId: Int,
        searchId: String,
        mode: MatchmakingMode,
        searchStartedAtMillis: Long
    ): SecretDrawResult = transaction {

        require(MatchmakingRules.isPatienceRewardEligible(mode)) {
            "INVALID_SECRET_DRAW_MODE"
        }

        val profile = UserProfile
            .selectAll()
            .where { UserProfile.userAuthId eq userId }
            .forUpdate()
            .singleOrNull()
            ?: error("PROFILE_NOT_FOUND")

        val now = System.currentTimeMillis()

        val elapsedSeconds =
            ((now - searchStartedAtMillis) / 1000L)
                .coerceAtLeast(0L)

        require(
            elapsedSeconds >=
                    MatchmakingRules.PATIENCE_SECRET_DELAY_SECONDS
        ) {
            "SECRET_DRAW_TOO_EARLY"
        }

        // Une recherche ne peut donner lieu qu'à un seul
        // tirage, même si la requête est répétée.
        val existingDraw = MatchmakingSecretDraws
            .selectAll()
            .where {
                MatchmakingSecretDraws.searchId eq searchId
            }
            .singleOrNull()

        if (existingDraw != null) {

            require(
                existingDraw[MatchmakingSecretDraws.userAuthId] == userId
            ) {
                "INVALID_SECRET_DRAW_OWNER"
            }

            return@transaction SecretDrawResult(
                randomValue =
                    existingDraw[MatchmakingSecretDraws.randomValue],

                rewardType = SecretRewardType.valueOf(
                    existingDraw[MatchmakingSecretDraws.rewardType]
                )
            )
        }

        val randomValue = Random.nextInt(
            from = 1,
            until = MatchmakingRules.SECRET_DRAW_RANGE + 1
        )

        val craftThreshold =
            MatchmakingRules.SECRET_CRAFT_CHANCES

        val boosterThreshold =
            craftThreshold +
                    MatchmakingRules.SECRET_BOOSTER_CHANCES

        val cosmeticThreshold =
            boosterThreshold +
                    MatchmakingRules.SECRET_COSMETIC_CHANCES

        val rewardType = when {

            randomValue <= craftThreshold ->
                SecretRewardType.CRAFT_TOKEN

            randomValue <= boosterThreshold ->
                SecretRewardType.FREE_BOOSTER

            randomValue <= cosmeticThreshold ->
                SecretRewardType.COSMETIC_TOKEN

            else ->
                SecretRewardType.NONE
        }

        // Attribution éventuelle du jeton.
        if (rewardType != SecretRewardType.NONE) {

            UserProfile.update({
                UserProfile.userAuthId eq userId
            }) {

                when (rewardType) {

                    SecretRewardType.CRAFT_TOKEN -> {
                        it[UserProfile.craftTokens] =
                            profile[UserProfile.craftTokens] + 1
                    }

                    SecretRewardType.FREE_BOOSTER -> {
                        it[UserProfile.freeBoosters] =
                            profile[UserProfile.freeBoosters] + 1
                    }

                    SecretRewardType.COSMETIC_TOKEN -> {
                        it[UserProfile.cosmeticTokens] =
                            profile[UserProfile.cosmeticTokens] + 1
                    }

                    SecretRewardType.NONE -> Unit
                }
            }
        }

        // Journalisation obligatoire de tous les tirages,
        // y compris ceux ne donnant aucune récompense.
        MatchmakingSecretDraws.insert {

            it[MatchmakingSecretDraws.userAuthId] = userId

            it[MatchmakingSecretDraws.searchId] = searchId

            it[MatchmakingSecretDraws.mode] = mode.name

            it[MatchmakingSecretDraws.searchStartedAtMillis] =
                searchStartedAtMillis

            it[MatchmakingSecretDraws.drawnAtMillis] = now

            it[MatchmakingSecretDraws.elapsedSeconds] =
                elapsedSeconds

            it[MatchmakingSecretDraws.randomValue] =
                randomValue

            it[MatchmakingSecretDraws.rewardType] =
                rewardType.name
        }

        SecretDrawResult(
            randomValue = randomValue,
            rewardType = rewardType
        )
    }
}
