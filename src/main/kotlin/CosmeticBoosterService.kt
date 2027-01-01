package com.battleon

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq

enum class CosmeticBoosterPayment(val purchaseType: String) {
    DUST("COSMETIC_DUST"),
    TOKEN("COSMETIC_TOKEN")
}

@Serializable
data class CosmeticBoosterBuyRequest(
    val payment: String,
    val requestId: String
)

@Serializable
data class CosmeticBoosterRewardResponse(
    val kind: String,
    val category: String,
    val rolledRarity: String,
    val cosmeticId: String? = null,
    val displayName: String? = null,
    val isRare: Boolean = false,
    val dustEarned: Int = 0
)

@Serializable
data class CosmeticBoosterOpenResult(
    val success: Boolean,
    val error: String? = null,
    val rewards: List<CosmeticBoosterRewardResponse> = emptyList(),
    val dustRemaining: Int = 0,
    val cosmeticTokensRemaining: Int = 0,
    val dustEarned: Int = 0,
    val starterCosmeticBoosterClaimed: Boolean = false
)

object CosmeticBoosterService {
    private val purchaseJson = Json

    /**
     * Réception d'une requête idempotente : même utilisateur / même UUID / même
     * mode de paiement = même réponse, sans nouveau débit ni nouveau tirage.
     *
     * La table historique est réutilisée, mais COSMETIC_DUST et COSMETIC_TOKEN
     * ne sont pas des BoosterType de cartes. Ainsi, une ancienne requête de
     * cartes ne pourra pas être utilisée pour acheter un cosmétique.
     */
    fun buyAndOpenOnce(
        userId: Int,
        payment: CosmeticBoosterPayment,
        requestId: String
    ): CosmeticBoosterOpenResult = transaction {
        val profile = UserProfile.selectAll()
            .where { UserProfile.userAuthId eq userId }
            .forUpdate()
            .singleOrNull()
            ?: return@transaction CosmeticBoosterOpenResult(false, "Profil introuvable")

        val previous = UserBoosterPurchases.selectAll()
            .where {
                (UserBoosterPurchases.userAuthId eq userId) and
                        (UserBoosterPurchases.requestId eq requestId)
            }
            .singleOrNull()

        if (previous != null) {
            if (previous[UserBoosterPurchases.boosterType] != payment.purchaseType) {
                return@transaction CosmeticBoosterOpenResult(
                    false, "Identifiant d'achat déjà utilisé pour un autre booster ou paiement"
                )
            }

            val savedResult = previous[UserBoosterPurchases.resultJson]
                ?: error("Achat cosmétique enregistré sans résultat")
            return@transaction purchaseJson.decodeFromString<CosmeticBoosterOpenResult>(savedResult)
        }

        val dust = profile[UserProfile.dust]
        val tokens = profile[UserProfile.cosmeticTokens]
        val dustPrice = if (payment == CosmeticBoosterPayment.DUST) {
            CosmeticBoosterRules.DUST_PRICE
        } else 0
        val tokenPrice = if (payment == CosmeticBoosterPayment.TOKEN) {
            CosmeticBoosterRules.COSMETIC_TOKEN_PRICE
        } else 0

        if (dust < dustPrice) {
            return@transaction CosmeticBoosterOpenResult(false, "Poussières insuffisantes")
        }
        if (tokens < tokenPrice) {
            return@transaction CosmeticBoosterOpenResult(false, "Jetons cosmétiques insuffisants")
        }
        if (ProfileCosmeticCatalog.boosterPool.isEmpty()) {
            return@transaction CosmeticBoosterOpenResult(false, "Booster cosmétique indisponible")
        }

        val owned = UserProfileCosmetics.selectAll()
            .where { UserProfileCosmetics.userAuthId eq userId }
            .map { it[UserProfileCosmetics.cosmeticId] }
            .toSet()

        val isTutorialBooster = !profile[UserProfile.starterCosmeticBoosterClaimed]
        val rolls = if (isTutorialBooster) {
            ProfileCosmeticCatalog.tutorialBoosterIds.map { id ->
                val cosmetic = checkNotNull(ProfileCosmeticCatalog.findById(id))
                if (id in owned) {
                    // Pour les anciens comptes qui possèdent déjà Coucou (ou un
                    // skin d'initiation), garder trois récompenses sans doublon.
                    CosmeticBoosterRoll(
                        category = cosmetic.type,
                        rolledRarity = cosmetic.rarity,
                        kind = CosmeticBoosterRewardKind.DUST,
                        dust = CosmeticBoosterRules.COMMON_DUST_COMPENSATION
                    )
                } else {
                    CosmeticBoosterRoll(
                        category = cosmetic.type,
                        rolledRarity = cosmetic.rarity,
                        kind = CosmeticBoosterRewardKind.COSMETIC,
                        cosmetic = cosmetic
                    )
                }
            }
        } else {
            CosmeticBoosterRules.draw(owned)
        }
        val totalDust = rolls.sumOf { it.dust }
        val netDust = dust.toLong() - dustPrice + totalDust
        if (netDust !in 0L..Int.MAX_VALUE.toLong()) {
            return@transaction CosmeticBoosterOpenResult(false, "Solde de poussières invalide")
        }
        val remainingTokens = tokens - tokenPrice

        // Toutes les écritures, le débit, les 3 gains et la réponse idempotente
        // appartiennent à la même transaction PostgreSQL. Une exception annule tout.
        UserBoosterPurchases.insert {
            it[UserBoosterPurchases.userAuthId] = userId
            it[UserBoosterPurchases.requestId] = requestId
            it[UserBoosterPurchases.boosterType] = payment.purchaseType
            it[UserBoosterPurchases.resultJson] = null
        }

        val now = System.currentTimeMillis()
        rolls.mapNotNull { it.cosmetic }.forEach { cosmetic ->
            UserProfileCosmetics.insert {
                it[UserProfileCosmetics.userAuthId] = userId
                it[UserProfileCosmetics.cosmeticId] = cosmetic.id
                it[UserProfileCosmetics.cosmeticType] = cosmetic.type.name
                it[UserProfileCosmetics.unlockedAtMillis] = now
            }
        }

        UserProfile.update({ UserProfile.userAuthId eq userId }) {
            it[UserProfile.dust] = netDust.toInt()
            it[UserProfile.cosmeticTokens] = remainingTokens
            if (isTutorialBooster) {
                it[UserProfile.starterCosmeticBoosterClaimed] = true
            }
        }

        val result = CosmeticBoosterOpenResult(
            success = true,
            rewards = rolls.map { roll ->
                CosmeticBoosterRewardResponse(
                    kind = roll.kind.name,
                    category = roll.category.name,
                    rolledRarity = roll.rolledRarity.name,
                    cosmeticId = roll.cosmetic?.id,
                    displayName = roll.cosmetic?.displayName,
                    isRare = roll.cosmetic?.rarity == ProfileCosmeticRarity.RARE,
                    dustEarned = roll.dust
                )
            },
            dustRemaining = netDust.toInt(),
            cosmeticTokensRemaining = remainingTokens,
            dustEarned = totalDust,
            starterCosmeticBoosterClaimed = true
        )

        UserBoosterPurchases.update({
            (UserBoosterPurchases.userAuthId eq userId) and
                    (UserBoosterPurchases.requestId eq requestId)
        }) {
            it[resultJson] = purchaseJson.encodeToString(result)
        }

        result
    }
}
