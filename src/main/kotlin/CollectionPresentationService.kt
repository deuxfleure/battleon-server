package com.battleon

import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update

@Serializable
data class CollectionSkinRequest(val cardId: String, val skinId: String? = null)

/** Métadonnées purement visuelles, sans modifier les règles de combat. */
object CollectionPresentationService {
    // Chaque skin cible une famille visuelle. Le Recycleur partage la famille du Collecteur.
    private val skinTargets = mapOf(
        "CARD_ALTER_CURSED_01" to CardId.CURSED,
        "CARD_ALTER_WARRIOR_01" to CardId.WARRIOR,
        "CARD_ALTER_HEALER_01" to CardId.HEALER,
        "CARD_ALTER_COLLECTOR_01" to CardId.COLLECTOR,
        "CARD_ALTER_COLLECTOR_02" to CardId.COLLECTOR,
        "CARD_ALTER_COLLECTOR_03" to CardId.COLLECTOR,
        "CARD_ALTER_COLLECTOR_04" to CardId.COLLECTOR,
        "CARD_BASE_COLLECTOR_HUMAN" to CardId.COLLECTOR,
        "CARD_BASE_COLLECTOR_DEMON" to CardId.COLLECTOR
    )

    internal fun supportsCard(skinId: String, cardId: String): Boolean {
        val target = skinTargets[skinId] ?: return false
        return target.name == cardId ||
                (target == CardId.COLLECTOR && cardId == CardId.COLLECTOR_RECYCLE.name)
    }

    fun getCollection(userId: Int): List<PlayerCollectionCard> {
        val cards = UserService.getPlayerCollection(userId)
        val ownedSkins = UserService.getUnlockedProfileCosmetics(userId).cosmetics
            .filter { it.type == ProfileCosmeticType.SKIN.name }
            .map { it.id }.toSet()
        // Les mêmes tables de rareté que les boosters ; aucune déduction à partir de isUnique.
        val sets = (SeasonConfig.getPermanentSets() + SeasonConfig.getSeasonalSets())
            .distinct().map(CardSetCatalog::getSet)
        val rareIds = sets.flatMap { it.rareCards }.map { it.name }.toSet()
        val commonIds = sets.flatMap { it.commonCards }.map { it.name }.toSet()
        val categoryById = CardCatalog.getAllCards().associate {
            it.id.name to CardCatalog.getCollectionCategory(it.id)
        }
        return cards.map { card ->
            val available = skinTargets.keys.filter { id ->
                id in ownedSkins && supportsCard(id, card.cardId)
            }.sorted()
            card.copy(
                category = categoryById[card.cardId].orEmpty(),
                rarity = when (card.cardId) {
                    in rareIds -> "RARE"
                    in commonIds -> "COMMON"
                    else -> "NONE"
                },
                availableSkinIds = available
            )
        }
    }

    /** null = succès, sinon motif du refus. Un skin nul rétablit l'illustration originale. */
    fun setSkin(userId: Int, request: CollectionSkinRequest): String? = transaction {
        val card = CardCatalog.getAllCards().firstOrNull { it.id.name == request.cardId }
            ?: return@transaction "UNKNOWN_CARD"
        val skinId = request.skinId
        if (skinId != null && (
                    !supportsCard(skinId, card.id.name) ||
                            ProfileCosmeticCatalog.findById(skinId)?.type != ProfileCosmeticType.SKIN
                    )) return@transaction "INVALID_SKIN_FOR_CARD"

        // Même verrou de profil que les boosters, pour éviter les écritures concurrentes.
        UserProfile.selectAll()
            .where { UserProfile.userAuthId eq userId }
            .forUpdate()
            .singleOrNull() ?: return@transaction "PROFILE_NOT_FOUND"

        if (skinId != null) {
            val owned = UserProfileCosmetics.selectAll().where {
                (UserProfileCosmetics.userAuthId eq userId) and
                        (UserProfileCosmetics.cosmeticId eq skinId) and
                        (UserProfileCosmetics.cosmeticType eq ProfileCosmeticType.SKIN.name)
            }.count() > 0
            if (!owned) return@transaction "SKIN_NOT_OWNED"
        }

        val row = UserCardCollection.selectAll().where {
            (UserCardCollection.userAuthId eq userId) and
                    (UserCardCollection.cardId eq request.cardId)
        }.singleOrNull()

        // Les cartes de base sont jouables indépendamment d'une éventuelle ligne de collection.
        val baseCard = CardCatalog.getCollectionCategory(card.id) == "BASE"
        if (!baseCard && row?.get(UserCardCollection.isOwned) != true) {
            return@transaction "CARD_NOT_OWNED"
        }
        if (row != null) {
            UserCardCollection.update({
                (UserCardCollection.userAuthId eq userId) and
                        (UserCardCollection.cardId eq request.cardId)
            }) {
                it[UserCardCollection.selectedSkinId] = skinId
            }
        } else if (skinId != null) {
            // Enregistrer le choix sans débloquer une carte ni ajouter des exemplaires.
            UserCardCollection.insert {
                it[UserCardCollection.userAuthId] = userId
                it[UserCardCollection.cardId] = request.cardId
                it[UserCardCollection.isOwned] = false
                it[UserCardCollection.ownedCopies] = 0
                it[UserCardCollection.selectedSkinId] = skinId
            }
        }
        null
    }
}
