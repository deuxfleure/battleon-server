
package com.battleon

import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// TODO TEMP_BOOSTER_TEST : Supprimer ce fichier avant la sortie publique.

object BoosterTestService {

    private val allowedUserIds = setOf(3, 5)

    fun isAllowed(userId: Int): Boolean {
        return userId in allowedUserIds
    }

    fun reset(userId: Int): Boolean {

        // Sécurité : seuls Maxime et aaa sont autorisés.
        require(isAllowed(userId))

        return transaction {

            // Même verrou que celui utilisé pour les achats de boosters.
            val profile = UserProfile
                .selectAll()
                .where { UserProfile.userAuthId eq userId }
                .forUpdate()
                .singleOrNull()
                ?: return@transaction false

            // Complète les éventuelles données manquantes.
            PlayerProgressInitializer.initializePlayer(userId)

            // 1. Vider tous les paquets sauvegardés.
            UserPaquetSlots.update({
                UserPaquetSlots.userAuthId eq userId
            }) {
                it[paquetName] = null
                it[paquetCards] = "[]"
                it[standardReady] = false
                it[rankedReady] = false
                it[validatedBanVersion] = 0
                it[updatedAtMillis] = 0L
            }

            // 2a. Restaurer le paquet tutoriel.
            UserPaquetSlots.update({
                (UserPaquetSlots.userAuthId eq userId) and
                        (UserPaquetSlots.slotNumber eq 1)
            }) {
                it[isUnlocked] = true
                it[paquetName] = StarterPaquet.NAME
                it[paquetCards] = Json.encodeToString(StarterPaquet.CARDS)
                it[updatedAtMillis] = System.currentTimeMillis()
            }

            // 2b. Garantir la disponibilité du deuxième emplacement.
            UserPaquetSlots.update({
                (UserPaquetSlots.userAuthId eq userId) and
                        (UserPaquetSlots.slotNumber eq 2)
            }) {
                it[isUnlocked] = true
            }

            // 2c. Reverrouiller le septième emplacement.
            UserPaquetSlots.update({
                (UserPaquetSlots.userAuthId eq userId) and
                        (UserPaquetSlots.slotNumber eq 7)
            }) {
                it[isUnlocked] = false
            }

            // 3. Supprimer toute la collection.
            UserCardCollection.deleteWhere {
                UserCardCollection.userAuthId eq userId
            }

            // 4. Restaurer les cartes de départ.
            UserService.initializePlayerCollection(userId)

            // 5. Réinitialiser les garanties des boosters.
            UserBoosterProgress.update({
                UserBoosterProgress.userAuthId eq userId
            }) {
                it[boostersWithoutRare] = 0
                it[boostersWithoutNewCommon] = 0
            }

            // 6. Réinitialiser les ressources.
            UserProfile.update({
                UserProfile.userAuthId eq userId
            }) {
                it[UserProfile.gems] = 0
                it[UserProfile.dust] = 0
            }

            true
        }
    }

    fun grantGems(userId: Int): Boolean = grantResources(userId, gems = 10_000, dust = 0)

    fun grantDust(userId: Int): Boolean = grantResources(userId, gems = 0, dust = 1_000)

    private fun grantResources(userId: Int, gems: Int, dust: Int): Boolean {
        require(isAllowed(userId))
        // Montants fixes côté serveur ; aucun montant ne vient du client.
        return transaction {
            val profile = UserProfile.selectAll()
                .where { UserProfile.userAuthId eq userId }
                .forUpdate()
                .singleOrNull()
                ?: return@transaction false

            val currentGems = profile[UserProfile.gems]
            val currentDust = profile[UserProfile.dust]
            if (currentGems > Int.MAX_VALUE - gems || currentDust > Int.MAX_VALUE - dust) {
                return@transaction false
            }

            UserProfile.update({ UserProfile.userAuthId eq userId }) {
                if (gems > 0) it[UserProfile.gems] = currentGems + gems
                if (dust > 0) it[UserProfile.dust] = currentDust + dust
            } > 0
        }
    }
}
