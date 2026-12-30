package com.battleon

import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction

/** Seuls les cosmétiques équipés et visibles en duel sont transmis. */
@Serializable
data class DuelCosmeticSnapshot(
    val factionId: String = "FACTION_HUMAN",
    val avatarId: String = ProfileCosmeticCatalog.DEFAULT_AVATAR_ID,
    val battleThemeId: String = ProfileCosmeticCatalog.DEFAULT_BATTLE_THEME_ID,
    val cardBackId: String = ProfileCosmeticCatalog.DEFAULT_CARD_BACK_ID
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
                        )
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

    private fun validId(id: String?, type: ProfileCosmeticType, fallback: String): String {
        return if (id != null && ProfileCosmeticCatalog.findById(id)?.type == type) {
            id
        } else {
            fallback
        }
    }
}
