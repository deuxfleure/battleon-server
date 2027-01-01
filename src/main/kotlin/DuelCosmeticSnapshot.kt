package com.battleon

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction

/** Profil public figé à la création du duel : cosmétiques et présentation VS. */
@Serializable
data class DuelCosmeticSnapshot(
    val factionId: String = "FACTION_HUMAN",
    val avatarId: String = ProfileCosmeticCatalog.DEFAULT_AVATAR_ID,
    val battleThemeId: String = ProfileCosmeticCatalog.DEFAULT_BATTLE_THEME_ID,
    val cardBackId: String = ProfileCosmeticCatalog.DEFAULT_CARD_BACK_ID,
    val titleId: String = "TITLE_NOVICE",
    val languageCode: String = "FR",
    val pveRank: Int? = null,
    // Identifiant stable, jamais un libellé traduit. Le futur moteur de ligues
    // renseignera ce champ ; null signifie que le joueur n'est pas classé.
    val pvpLeagueId: String? = null,
    // Uniquement les choix équipés, pas l’inventaire cosmétique du joueur.
    val cardSkinIds: Map<String, String> = emptyMap(),
    val emoteIds: List<String?> = ProfileCosmeticCatalog.emptyEmoteWheel()
)

object DuelCosmeticSnapshotService {

    /**
     * Appelé une seule fois à la création de la partie. Aucun accès à la
     * base dans GameStateMapper ni lors des callbacks/polling.
     */
    fun capture(
        playerUserId: Int?,
        opponentUserId: Int?
    ): Pair<DuelCosmeticSnapshot, DuelCosmeticSnapshot> {
        if (playerUserId == null && opponentUserId == null) {
            return DuelCosmeticSnapshot() to DuelCosmeticSnapshot()
        }

        return try {
            transaction {
                fun load(userId: Int?): DuelCosmeticSnapshot {
                    // Les IA gardent les cosmétiques de départ pour l'instant.
                    if (userId == null) return DuelCosmeticSnapshot()

                    val row = UserProfile.selectAll()
                        .where { UserProfile.userAuthId eq userId }
                        .singleOrNull() ?: return DuelCosmeticSnapshot()

                    return DuelCosmeticSnapshot(
                        factionId = validId(
                            row[UserProfile.chosenFaction],
                            ProfileCosmeticType.FACTION,
                            "FACTION_HUMAN"
                        ),
                        avatarId = validId(
                            row[UserProfile.avatar],
                            ProfileCosmeticType.AVATAR,
                            ProfileCosmeticCatalog.DEFAULT_AVATAR_ID
                        ),
                        battleThemeId = validId(
                            row[UserProfile.battleThemeId],
                            ProfileCosmeticType.BATTLE_THEME,
                            ProfileCosmeticCatalog.DEFAULT_BATTLE_THEME_ID
                        ),
                        cardBackId = validId(
                            row[UserProfile.cardBackId],
                            ProfileCosmeticType.CARD_BACK,
                            ProfileCosmeticCatalog.DEFAULT_CARD_BACK_ID
                        ),
                        titleId = row[UserProfile.title]
                            ?.takeIf { it.isNotBlank() } ?: "TITLE_NOVICE",
                        languageCode = row[UserProfile.language],
                        pveRank = PlayerProgressionRules.getRank(
                            PlayerProgressionRules.getLevel(row[UserProfile.xp])
                        ),
                        // À raccorder au moteur de ligues lorsqu'il sera défini.
                        pvpLeagueId = null,
                        cardSkinIds = loadEquippedSkins(userId),
                        emoteIds = loadEquippedEmotes(userId, row[UserProfile.emoteWheel])
                    )
                }

                load(playerUserId) to load(opponentUserId)
            }
        } catch (e: Exception) {
            // Les cosmétiques ne doivent jamais empêcher le lancement d'un duel.
            System.err.println("[WARNING][DUEL_COSMETICS] Snapshot unavailable: ${e.javaClass.simpleName}")
            DuelCosmeticSnapshot() to DuelCosmeticSnapshot()
        }
    }

    /** Dans la transaction de capture ; aucune lecture supplémentaire pendant le duel. */
    private fun loadEquippedSkins(userId: Int): Map<String, String> {
        val owned = UserProfileCosmetics.selectAll().where {
            (UserProfileCosmetics.userAuthId eq userId) and
                    (UserProfileCosmetics.cosmeticType eq ProfileCosmeticType.SKIN.name)
        }.map { it[UserProfileCosmetics.cosmeticId] }.toSet()

        if (owned.isEmpty()) return emptyMap()

        return UserCardCollection.selectAll().where {
            UserCardCollection.userAuthId eq userId
        }.mapNotNull { row ->
            val cardId = row[UserCardCollection.cardId]
            val skinId = row[UserCardCollection.selectedSkinId] ?: return@mapNotNull null
            if (skinId in owned &&
                ProfileCosmeticCatalog.findById(skinId)?.type == ProfileCosmeticType.SKIN &&
                CollectionPresentationService.supportsCard(skinId, cardId)
            ) {
                // Collecteur et Recycleur : deux choix indépendants.
                cardId to skinId
            } else null
        }.toMap()
    }

    private fun loadEquippedEmotes(userId: Int, raw: String): List<String?> {
        val slots = runCatching { Json.decodeFromString<List<String?>>(raw) }.getOrNull()
            ?.takeIf { it.size == ProfileCosmeticCatalog.EMOTE_SLOT_COUNT }
            ?: return ProfileCosmeticCatalog.emptyEmoteWheel()
        if (slots.none { it != null }) return slots
        val owned = UserProfileCosmetics.selectAll().where {
            (UserProfileCosmetics.userAuthId eq userId) and
                    (UserProfileCosmetics.cosmeticType eq ProfileCosmeticType.EMOTE.name)
        }.map { it[UserProfileCosmetics.cosmeticId] }.toSet()
        val seen = mutableSetOf<String>()
        return slots.map { id ->
            id?.takeIf {
                it in owned &&
                        ProfileCosmeticCatalog.findById(it)?.type == ProfileCosmeticType.EMOTE &&
                        seen.add(it)
            }
        }
    }

    private fun validId(id: String?, type: ProfileCosmeticType, fallback: String): String {
        return if (id != null && ProfileCosmeticCatalog.findById(id)?.type == type) {
            id
        } else {
            fallback
        }
    }
}
