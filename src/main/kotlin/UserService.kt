package com.battleon

import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.mindrot.jbcrypt.BCrypt
import org.jetbrains.exposed.sql.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

data class RankedPlayerSnapshot(
    val elo: Int,
    val rank: Int
)
enum class ProfileUpdateResult {
    UPDATED,
    NOT_FOUND,
    COSMETIC_NOT_OWNED,
    INVALID_EMOTE_WHEEL
}

object UserService {

    private fun decodeEmoteWheel(raw: String): List<String?> {
        val decoded = runCatching { Json.decodeFromString<List<String?>>(raw) }.getOrNull()
        return decoded?.takeIf { it.size == ProfileCosmeticCatalog.EMOTE_SLOT_COUNT }
            ?: ProfileCosmeticCatalog.emptyEmoteWheel()
    }

    fun createUser(user: User) {
        val hashedPassword = BCrypt.hashpw(user.password, BCrypt.gensalt())

        transaction {
            val authId = UserAuth.insert {
                it[username] = user.username
                it[passwordHash] = hashedPassword
            } get UserAuth.id

            UserProfile.insert {
                it[userAuthId] = authId
                it[displayName] = user.displayName
                it[language] = user.language
                it[avatar] = ProfileCosmeticCatalog.DEFAULT_AVATAR_ID
                it[battleThemeId] = ProfileCosmeticCatalog.DEFAULT_BATTLE_THEME_ID
                it[cardBackId] = ProfileCosmeticCatalog.DEFAULT_CARD_BACK_ID
                it[emoteWheel] = ProfileCosmeticCatalog.EMPTY_EMOTE_WHEEL_JSON
                it[title] = null
                it[soundEnabled] = true
                it[musicEnabled] = true
                it[elo] = 1000
                it[wins] = 0
                it[losses] = 0
                it[gems] = 0
                it[dust] = 0
                it[email] = null
                it[hasBattlePass] = false
                it[battlePassCoupons] = 0
            }

            ProfileCosmeticCatalog.defaultUnlocked.forEach { cosmetic ->
                UserProfileCosmetics.insert {
                    it[userAuthId] = authId
                    it[cosmeticId] = cosmetic.id
                    it[cosmeticType] = cosmetic.type.name
                    it[unlockedAtMillis] = System.currentTimeMillis()
                }
            }
        }
        PlayerProgressInitializer.initializePlayer(
            getAuthUserByUsername(user.username)!!.id
        )
    }

    fun initializePlayerCollection(userId: Int) {
        val baseCollection = StarterCollection.cards

        transaction {
            baseCollection.forEach { cardId ->
                UserCardCollection.insert {
                    it[userAuthId] = userId
                    it[UserCardCollection.cardId] = cardId.name
                    it[isOwned] = true
                    it[ownedCopies] = 3
                    it[selectedSkinId] = null
                }
            }
        }
    }

    fun userExists(username: String): Boolean {
        return transaction {
            UserAuth.selectAll()
                .where { UserAuth.username eq username }
                .count() > 0
        }
    }

    fun validateUser(username: String, password: String): AuthUser? {
        val authUser = getAuthUserByUsername(username) ?: return null

        return if (BCrypt.checkpw(password, authUser.passwordHash)) {
            authUser
        } else {
            null
        }
    }

    fun getAuthUserByUsername(username: String): AuthUser? {
        return transaction {
            UserAuth.selectAll()
                .where { UserAuth.username eq username }
                .singleOrNull()
                ?.let {
                    AuthUser(
                        id = it[UserAuth.id],
                        username = it[UserAuth.username],
                        passwordHash = it[UserAuth.passwordHash]
                    )
                }
        }
    }

    fun getMe(userId: Int): MeResponse? {
        return transaction {
            val authRow = UserAuth.selectAll()
                .where { UserAuth.id eq userId }
                .singleOrNull()

            val profileRow = UserProfile.selectAll()
                .where { UserProfile.userAuthId eq userId }
                .singleOrNull()

            val pityByType = UserBoosterProgress.selectAll()
                .where { UserBoosterProgress.userAuthId eq userId }
                .associate { row ->
                    row[UserBoosterProgress.boosterType] to
                            row[UserBoosterProgress.boostersWithoutRare]
                }

            if (authRow != null && profileRow != null) {

                val xp = profileRow[UserProfile.xp]
                val level = PlayerProgressionRules.getLevel(xp)

                val progressionLevels = (
                        1..maxOf(
                            PlayerProgressionRules.MAX_REWARDED_LEVEL,
                            level + 1
                        )
                        ).map { progressionLevel ->
                        ProgressionLevelResponse(
                            level = progressionLevel,
                            requiredXp = PlayerProgressionRules.getRequiredXp(
                                progressionLevel
                            ),
                            rank = PlayerProgressionRules.getRank(
                                progressionLevel
                            ),
                            reward = PlayerProgressionRules.getLevelReward(
                                progressionLevel
                            )
                        )
                    }

                MeResponse(
                    id = authRow[UserAuth.id],
                    username = authRow[UserAuth.username],
                    displayName = profileRow[UserProfile.displayName],
                    language = profileRow[UserProfile.language],
                    avatar = profileRow[UserProfile.avatar],
                    title = profileRow[UserProfile.title],
                    chosenFaction = profileRow[UserProfile.chosenFaction],
                    tutorialEnabled = profileRow[UserProfile.tutorialEnabled],
                    shopPopupEnabled = profileRow[UserProfile.shopPopupEnabled],
                    soundEnabled = profileRow[UserProfile.soundEnabled],
                    musicEnabled = profileRow[UserProfile.musicEnabled],
                    gems = profileRow[UserProfile.gems],
                    dust = profileRow[UserProfile.dust],
                    wins = profileRow[UserProfile.wins],
                    losses = profileRow[UserProfile.losses],
                    email = profileRow[UserProfile.email],
                    hasBattlePass = profileRow[UserProfile.hasBattlePass],
                    battlePassCoupons = profileRow[UserProfile.battlePassCoupons],
                    permanentRarePity = pityByType[BoosterType.PERMANENT] ?: 0,
                    seasonalRarePity = pityByType[BoosterType.SEASONAL] ?: 0,
                    seasonalBoosterAvailable = SeasonConfig.isSeasonalBoosterAvailable(),
                    xp = xp,
                    discoveryXp = profileRow[UserProfile.discoveryXp],
                    level = level,
                    rank = PlayerProgressionRules.getRank(level),
                    elo = profileRow[UserProfile.elo],
                    cosmeticTokens = profileRow[UserProfile.cosmeticTokens],
                    craftTokens = profileRow[UserProfile.craftTokens],
                    freeBoosters = profileRow[UserProfile.freeBoosters],
                    progressionLevels = progressionLevels,
                    battleThemeId = profileRow[UserProfile.battleThemeId],
                    cardBackId = profileRow[UserProfile.cardBackId],
                    emoteIds = decodeEmoteWheel(profileRow[UserProfile.emoteWheel]),
                    shopTutorialStep = profileRow[UserProfile.shopTutorialStep],
                    starterCosmeticBoosterClaimed = profileRow[UserProfile.starterCosmeticBoosterClaimed],
                )
            } else {
                null
            }
        }
    }

    //==============================================
    //======== Battle Pass : coupon ================
    //==============================================

    fun activateBattlePassWithCoupon(userId: Int): Boolean {
        return transaction {
            // Verrouille le profil pendant l'activation pour éviter
            // que deux requêtes consomment le même coupon.
            val profile = UserProfile
                .selectAll()
                .where { UserProfile.userAuthId eq userId }
                .forUpdate()
                .singleOrNull()
                ?: return@transaction false

            if (profile[UserProfile.hasBattlePass]) {
                return@transaction false
            }

            val coupons = profile[UserProfile.battlePassCoupons]
            if (coupons < 1) {
                return@transaction false
            }

            // Vérifier que le cinquième emplacement existe AVANT
            // de consommer le coupon.
            val slotExists = UserPaquetSlots
                .selectAll()
                .where {
                    (UserPaquetSlots.userAuthId eq userId) and
                            (UserPaquetSlots.slotNumber eq 5)
                }
                .singleOrNull() != null

            if (!slotExists) {
                return@transaction false
            }

            // Débloquer l'emplacement.
            val updatedSlots = UserPaquetSlots.update({
                (UserPaquetSlots.userAuthId eq userId) and
                        (UserPaquetSlots.slotNumber eq 5)
            }) {
                it[isUnlocked] = true
            }

            // Une anomalie doit annuler toute la transaction.
            check(updatedSlots == 1) {
                "Battle Pass: impossible de débloquer le slot 5"
            }

            // Activer le Battle Pass et consommer un coupon.
            val updatedProfiles = UserProfile.update({
                UserProfile.userAuthId eq userId
            }) {
                it[hasBattlePass] = true
                it[battlePassCoupons] = coupons - 1
            }

            check(updatedProfiles == 1) {
                "Battle Pass: impossible de mettre à jour le profil"
            }

            true
        }
    }

    fun redeemPromoCode(
        userId: Int,
        rawCode: String
    ): RedeemPromoCodeResponse {
        val normalizedCode = rawCode.trim().uppercase().replace(" ", "")
        fun failure(message: String, error: String) =
            RedeemPromoCodeResponse(success = false, message = message, error = error)

        if (normalizedCode.isBlank()) return failure("Code vide", "EMPTY_CODE")

        return transaction {
            // Même ordre de verrouillage que les achats : profil, puis code.
            // Le verrou du profil protège aussi les soldes contre les requêtes simultanées.
            val profile = UserProfile.selectAll()
                .where { UserProfile.userAuthId eq userId }
                .forUpdate()
                .singleOrNull()
                ?: return@transaction failure("Profil introuvable", "PROFILE_NOT_FOUND")

            val codeRow = PromoCodes.selectAll()
                .where { PromoCodes.code eq normalizedCode }
                .forUpdate()
                .singleOrNull()
                ?: return@transaction failure("Code invalide", "INVALID_CODE")

            val mode = codeRow[PromoCodes.usageMode]
            if (mode != "SINGLE_USE" && mode != "ONCE_PER_ACCOUNT") {
                return@transaction failure("Code mal configuré", "INVALID_REWARD_CONFIGURATION")
            }
            val codeId = codeRow[PromoCodes.id]
            val now = System.currentTimeMillis()
            // Pour un code partagé, isUsed reste false ; true permet néanmoins de le désactiver.
            if (codeRow[PromoCodes.isUsed] ||
                (mode == "ONCE_PER_ACCOUNT" && PromoCodeRedemptions.selectAll().where {
                    (PromoCodeRedemptions.promoCodeId eq codeId) and
                            (PromoCodeRedemptions.userAuthId eq userId)
                }.count() > 0)
            ) {
                return@transaction failure("Ce code a déjà été utilisé", "CODE_ALREADY_USED")
            }

            val expires = codeRow[PromoCodes.expiresAtMillis]
            if (expires != null && expires <= now) {
                return@transaction failure("Ce code a expiré", "CODE_EXPIRED")
            }

            val rewardType = codeRow[PromoCodes.rewardType].uppercase()
            val rewardValue = codeRow[PromoCodes.rewardValue]
            val rewardAmount = codeRow[PromoCodes.rewardAmount]

            // Les validations retournent avant toute écriture ; chaque branche qui
            // écrit poursuit ensuite jusqu'à l'enregistrement de l'utilisation.
            val rewardText = when (rewardType) {
                "GEMS", "DUST", "COSMETIC_TOKEN" -> {
                    val amount = rewardAmount?.takeIf { it > 0 }
                        ?: return@transaction failure("Code mal configuré", "INVALID_REWARD_CONFIGURATION")
                    val column = when (rewardType) {
                        "GEMS" -> UserProfile.gems
                        "DUST" -> UserProfile.dust
                        else -> UserProfile.cosmeticTokens
                    }
                    val balance = profile[column].toLong() + amount
                    if (balance !in 0L..Int.MAX_VALUE.toLong()) {
                        return@transaction failure("Solde invalide", "INVALID_REWARD_CONFIGURATION")
                    }
                    check(UserProfile.update({ UserProfile.userAuthId eq userId }) {
                        it[column] = balance.toInt()
                    } == 1)
                    when (rewardType) {
                        "GEMS" -> "$amount gemmes"
                        "DUST" -> "$amount poussières"
                        else -> if (amount == 1) "1 jeton cosmétique" else "$amount jetons cosmétiques"
                    }
                }
                "AVATAR", "TITLE" -> {
                    val cosmeticId = rewardValue?.takeIf { it.isNotBlank() }
                        ?: return@transaction failure("Code mal configuré", "INVALID_REWARD_CONFIGURATION")
                    val type = if (rewardType == "AVATAR") ProfileCosmeticType.AVATAR
                    else ProfileCosmeticType.TITLE
                    if (type == ProfileCosmeticType.AVATAR &&
                        ProfileCosmeticCatalog.findById(cosmeticId)?.type != type) {
                        return@transaction failure("Cosmétique inconnu ou retiré", "INVALID_REWARD_CONFIGURATION")
                    }
                    val alreadyOwned = UserProfileCosmetics.selectAll().where {
                        (UserProfileCosmetics.userAuthId eq userId) and
                                (UserProfileCosmetics.cosmeticId eq cosmeticId)
                    }.count() > 0
                    if (alreadyOwned) {
                        return@transaction failure("Cosmétique déjà possédé", "COSMETIC_ALREADY_OWNED")
                    }
                    UserProfileCosmetics.insert {
                        it[UserProfileCosmetics.userAuthId] = userId
                        it[UserProfileCosmetics.cosmeticId] = cosmeticId
                        it[UserProfileCosmetics.cosmeticType] = type.name
                        it[UserProfileCosmetics.unlockedAtMillis] = now
                    }
                    if (type == ProfileCosmeticType.AVATAR) "Avatar débloqué : $cosmeticId"
                    else "Titre débloqué : $cosmeticId"
                }
                else -> return@transaction failure("Type de récompense inconnu", "UNKNOWN_REWARD_TYPE")
            }

            // Une exception après le crédit annule la transaction entière.
            // Ne jamais retourner un échec métier après avoir écrit la récompense.
            if (mode == "SINGLE_USE") {
                check(PromoCodes.update({
                    (PromoCodes.id eq codeId) and (PromoCodes.isUsed eq false)
                }) {
                    it[isUsed] = true
                    it[usedByUserAuthId] = userId
                    it[usedAtMillis] = now
                } == 1) { "PROMO_CODE_REDEMPTION_CONFLICT" }
            } else {
                PromoCodeRedemptions.insert {
                    it[PromoCodeRedemptions.promoCodeId] = codeId
                    it[PromoCodeRedemptions.userAuthId] = userId
                    it[PromoCodeRedemptions.redeemedAtMillis] = now
                }
            }

            RedeemPromoCodeResponse(
                success = true,
                message = "Code validé",
                rewardText = rewardText
            )
        }
    }

    fun getPlayerCollection(userId: Int): List<PlayerCollectionCard> {
        return transaction {
            val ownedRowsByCardId = UserCardCollection
                .selectAll()
                .where { UserCardCollection.userAuthId eq userId }
                .associateBy { row ->
                    row[UserCardCollection.cardId]
                }

            CardCatalog.getAllCards().map { card ->
                val cardIdString = card.id.name
                val ownedRow = ownedRowsByCardId[cardIdString]

                val canBeTried = !CardCatalog.isExcludedFromShop(card.id)

                val maxCopies = if (canBeTried) {
                    card.purchaseLimit ?: 3
                } else {
                    1
                }

                val ownedCopies = (ownedRow
                    ?.get(UserCardCollection.ownedCopies)
                    ?: 0).coerceIn(0, 3)


                PlayerCollectionCard(
                    cardId = cardIdString,
                    isOwned = ownedRow?.get(UserCardCollection.isOwned) ?: false,
                    selectedSkinId = ownedRow
                        ?.get(UserCardCollection.selectedSkinId),
                    canBeTried = canBeTried,
                    ownedCopies = ownedCopies,
                    maxCopies = maxCopies,
                    cost = card.cost,
                    power = card.power,
                    faction = card.faction.name
                )
            }
        }
    }

    fun getUnlockedProfileCosmetics(userId: Int): ProfileCosmeticsResponse {
        return transaction {
            val cosmetics = UserProfileCosmetics
                .selectAll()
                .where { UserProfileCosmetics.userAuthId eq userId }
                .mapNotNull { row ->
                    val cosmeticId = row[UserProfileCosmetics.cosmeticId]
                    val definition = ProfileCosmeticCatalog.findById(cosmeticId)

                    definition?.takeIf {
                        it.type.name == row[UserProfileCosmetics.cosmeticType]
                    }?.let {
                        ProfileCosmeticResponse(
                            id = it.id,
                            type = it.type.name,
                            displayName = it.displayName
                        )
                    }
                }

            ProfileCosmeticsResponse(cosmetics = cosmetics)
        }
    }

    fun getOwnedCardIds(userId: Int): List<String> {
        return transaction {
            UserCardCollection
                .selectAll()
                .where {
                    (UserCardCollection.userAuthId eq userId) and
                            (UserCardCollection.isOwned eq true)
                }
                .map { it[UserCardCollection.cardId] }
        }
    }

    fun getElo(userId: Int): Int {
        return transaction {
            UserProfile.selectAll()
                .where { UserProfile.userAuthId eq userId }
                .singleOrNull()
                ?.get(UserProfile.elo)
                ?: error("PROFILE_NOT_FOUND")
        }
    }

    fun getRankedPlayerSnapshot(userId: Int): RankedPlayerSnapshot {
        return transaction {
            val profile = UserProfile.selectAll()
                .where { UserProfile.userAuthId eq userId }
                .singleOrNull()
                ?: error("PROFILE_NOT_FOUND")

            val level = PlayerProgressionRules.getLevel(
                profile[UserProfile.xp]
            )

            RankedPlayerSnapshot(
                elo = profile[UserProfile.elo],
                rank = PlayerProgressionRules.getRank(level)
            )
        }
    }

    fun getOwnedCopies(userId: Int): Map<CardId, Int> {
        return transaction {
            val ownedRows = UserCardCollection
                .selectAll()
                .where {
                    (UserCardCollection.userAuthId eq userId) and
                            (UserCardCollection.isOwned eq true)
                }
                .associate { row ->
                    row[UserCardCollection.cardId] to
                            row[UserCardCollection.ownedCopies]
                }

            CardCatalog.getAllCards().associate { card ->
                card.id to (ownedRows[card.id.name] ?: 0)
                    .coerceIn(0, PaquetRules.DEFAULT_COPY_LIMIT)
            }
        }
    }

    fun updateProfile(
        userId: Int,
        request: UpdateProfileRequest
    ): ProfileUpdateResult {
        val allowedFactions = listOf(
            "FACTION_HUMAN",
            "FACTION_BEAST",
            "FACTION_DEMON"
        )

        val sanitizedFaction = request.chosenFaction
            ?.uppercase()
            ?.takeIf { it in allowedFactions }


        val sanitizedLanguage = request.language
            ?.uppercase()

        return transaction {
            // Vérifier toutes les demandes avant d'écrire le moindre champ.
            val profile = UserProfile.selectAll()
                .where { UserProfile.userAuthId eq userId }
                .forUpdate()
                .singleOrNull()
                ?: return@transaction ProfileUpdateResult.NOT_FOUND

            val owned = UserProfileCosmetics.selectAll()
                .where { UserProfileCosmetics.userAuthId eq userId }
                .associate {
                    it[UserProfileCosmetics.cosmeticId] to it[UserProfileCosmetics.cosmeticType]
                }

            fun owns(id: String, type: ProfileCosmeticType): Boolean =
                ProfileCosmeticCatalog.findById(id)?.type == type &&
                        owned[id] == type.name

            val requestedWheel = request.emoteIds
            if (requestedWheel != null) {
                val equippedEmotes = requestedWheel.filterNotNull()
                if (requestedWheel.size != ProfileCosmeticCatalog.EMOTE_SLOT_COUNT ||
                    equippedEmotes.size != equippedEmotes.distinct().size) {
                    return@transaction ProfileUpdateResult.INVALID_EMOTE_WHEEL
                }
                if (equippedEmotes.any { !owns(it, ProfileCosmeticType.EMOTE) }) {
                    return@transaction ProfileUpdateResult.COSMETIC_NOT_OWNED
                }
            }

            val requestedTitle = request.title
            val currentTitle = profile[UserProfile.title] ?: "TITLE_NOVICE"
            // Les titres gagnés dans les boosters doivent rester réservés à leurs propriétaires.
            // On ne retire pas un titre historique déjà équipé, ni le Novice implicite.
            if (requestedTitle != null && requestedTitle != currentTitle &&
                !owns(requestedTitle, ProfileCosmeticType.TITLE)) {
                return@transaction ProfileUpdateResult.COSMETIC_NOT_OWNED
            }

            if (request.avatar?.let { !owns(it, ProfileCosmeticType.AVATAR) } == true ||
                request.battleThemeId?.let { !owns(it, ProfileCosmeticType.BATTLE_THEME) } == true ||
                request.cardBackId?.let { !owns(it, ProfileCosmeticType.CARD_BACK) } == true) {
                return@transaction ProfileUpdateResult.COSMETIC_NOT_OWNED
            }

            UserProfile.update({ UserProfile.userAuthId eq userId }) {
                if (request.avatar != null) {
                    it[avatar] = request.avatar
                }

                if (request.battleThemeId != null) {
                    it[battleThemeId] = request.battleThemeId
                }

                if (request.cardBackId != null) {
                    it[cardBackId] = request.cardBackId
                }

                if (requestedWheel != null) {
                    it[emoteWheel] = Json.encodeToString(requestedWheel)
                }

                if (request.title != null) {
                    it[title] = request.title
                }

                if (sanitizedLanguage != null) {
                    it[language] = sanitizedLanguage
                }

                if (sanitizedFaction != null) {
                    it[chosenFaction] = sanitizedFaction
                }

                if (request.soundEnabled != null) {
                    it[soundEnabled] = request.soundEnabled
                }

                if (request.musicEnabled != null) {
                    it[musicEnabled] = request.musicEnabled
                }

                request.shopTutorialStep?.takeIf { it in 0..3 }?.let { step ->
                    // Aucun gain n'est associé à cette préférence. Le dernier écran
                    // ne peut être validé que si le joueur a déjà ouvert son pack.
                    if (step != 3 || profile[UserProfile.starterCosmeticBoosterClaimed]) {
                        it[shopTutorialStep] = step
                    }
                }

                if (request.tutorialEnabled != null) {
                    it[tutorialEnabled] = request.tutorialEnabled
                }

                if (request.shopPopupEnabled != null) {
                    it[shopPopupEnabled] = request.shopPopupEnabled
                }
            }
            ProfileUpdateResult.UPDATED
        }
    }

    fun addWin(userId: Int): Boolean {
        return transaction {
            UserProfile.update({ UserProfile.userAuthId eq userId }) {
                with(org.jetbrains.exposed.sql.SqlExpressionBuilder) {
                    it.update(wins, wins + 1)
                }
            } > 0
        }
    }

    fun addLoss(userId: Int): Boolean {
        return transaction {
            UserProfile.update({ UserProfile.userAuthId eq userId }) {
                with(org.jetbrains.exposed.sql.SqlExpressionBuilder) {
                    it.update(losses, losses + 1)
                }
            } > 0
        }
    }
}
