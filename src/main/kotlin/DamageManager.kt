package com.battleon

import kotlinx.serialization.Serializable

/**
 * Pertes effectives de PV du tour identifié par turnNumber.
 * Les soins n'affectent jamais ces compteurs.
 * Une restitution du Paladin annule les pertes correspondantes.
 */
@Serializable
data class TurnHpLossState(
    val turnNumber: Int = -1,
    val playerLoss: Int = 0,
    val opponentLoss: Int = 0
)

@Serializable
enum class HpLossProtection {
    AMBASSADRICE,
    PALADIN
}

/**
 * Résultat d'une demande de dégâts ou d'un paiement en PV.
 * Un dégât bloqué par une protection n'est pas une perte effective.
 * Les dégâts excédant les PV disponibles (overkill) ne sont pas
 * des dégâts bloqués par une protection.
 */
data class DamageApplicationResult(
    val game: GameState,
    val request: DamageRequest,
    val applied: Boolean,
    val isHpPayment: Boolean,
    val hpBefore: Int,
    val hpAfter: Int,
    val blockedDamage: Int = 0,
    val overkillDamage: Int = 0,
    val blockingProtections: List<HpLossProtection> = emptyList()
) {
    val actualDamage: Int
        get() = hpBefore - hpAfter
}

/**
 * Résultat de l'activation de la protection du Paladin.
 * Le déplacement de la carte est géré par son résolveur tactique.
 */
data class PaladinProtectionResult(
    val game: GameState,
    val activated: Boolean,
    val hpRestored: Int = 0
)

/**
 * Point d'entrée des pertes de PV et de la limite de pertes par tour.
 *
 * La source de chaque dégât est conservée dans DamageRequest.
 * Les calculs offensifs de combat sont déjà effectués par
 * CombatDamageCalculator avant cet appel.
 */
object DamageManager {

    private const val PROTECTED_TURN_HP_LOSS_LIMIT = 1

    private fun currentLossState(game: GameState): TurnHpLossState {
        return if (game.hpLossThisTurn.turnNumber == game.turnNumber) {
            game.hpLossThisTurn
        } else {
            // Un nouveau tour commence avant REVEAL. On ne dépend
            // donc pas de la révélation ni du chemin de COMBAT_CLEANUP.
            TurnHpLossState(turnNumber = game.turnNumber)
        }
    }

    fun hpLostThisTurn(game: GameState, owner: ChoiceOwner): Int {
        val losses = currentLossState(game)
        return when (owner) {
            ChoiceOwner.PLAYER -> losses.playerLoss
            ChoiceOwner.OPPONENT -> losses.opponentLoss
        }
    }

    private fun withHpLoss(
        game: GameState,
        owner: ChoiceOwner,
        amount: Int
    ): GameState {
        val losses = currentLossState(game)

        val updatedLosses = when (owner) {
            ChoiceOwner.PLAYER -> losses.copy(playerLoss = amount)
            ChoiceOwner.OPPONENT -> losses.copy(opponentLoss = amount)
        }

        return game.copy(hpLossThisTurn = updatedLosses)
    }

    private fun isPaladinActive(game: GameState, owner: ChoiceOwner): Boolean {
        return when (owner) {
            ChoiceOwner.PLAYER -> game.playerPaladinProtectionActive
            ChoiceOwner.OPPONENT -> game.opponentPaladinProtectionActive
        }
    }

    private fun activeProtections(
        game: GameState,
        owner: ChoiceOwner
    ): List<HpLossProtection> {
        val discard = when (owner) {
            ChoiceOwner.PLAYER -> game.playerDiscard
            ChoiceOwner.OPPONENT -> game.opponentDiscard
        }

        return buildList {
            if (discard.any { it.id == CardId.AMBASSADRICE }) {
                add(HpLossProtection.AMBASSADRICE)
            }

            if (isPaladinActive(game, owner)) {
                add(HpLossProtection.PALADIN)
            }
        }
    }

    /**
     * Dégâts obligatoires ou directs, y compris auto-infligés.
     * Peut entraîner une défaite par perte de PV.
     */
    fun applyDamage(
        game: GameState,
        request: DamageRequest
    ): DamageApplicationResult {
        return resolveHpLoss(game, request, isHpPayment = false)
    }

    /**
     * Validation du montant CHOISI pour un paiement volontaire en PV.
     *
     * La protection pourra réduire la perte réelle, mais elle ne
     * permet pas de choisir un coût autrement interdit.
     * Pour le Vampire, allowLethal doit être false.
     */
    fun canPayHp(
        game: GameState,
        owner: ChoiceOwner,
        amount: Int,
        allowLethal: Boolean
    ): Boolean {
        if (game.isFinished || amount < 0) return false

        val availableHp = ResourceManager.hp(game, owner)

        if (availableHp <= 0) return false

        return if (allowLethal) {
            amount <= availableHp
        } else {
            amount < availableHp
        }
    }

    /**
     * Paiement volontaire validé ; null signifie coût interdit.
     *
     * La quantité choisie est request.amount, même si une protection
     * réduit actualDamage. C'est essentiel pour le Seigneur Vampire.
     */
    fun payHp(
        game: GameState,
        owner: ChoiceOwner,
        amount: Int,
        allowLethal: Boolean,
        origin: DamageOrigin = DamageOrigin(owner = owner)
    ): DamageApplicationResult? {
        if (!canPayHp(game, owner, amount, allowLethal)) return null

        return resolveHpLoss(
            game = game,
            request = DamageRequest(
                target = owner,
                type = DamageType.SELF_DAMAGE,
                amount = amount,
                origin = origin
            ),
            isHpPayment = true
        )
    }

    private fun resolveHpLoss(
        game: GameState,
        request: DamageRequest,
        isHpPayment: Boolean
    ): DamageApplicationResult {
        val target = request.target
        val hpBefore = ResourceManager.hp(game, target)

        if (game.isFinished) {
            return DamageApplicationResult(
                game = game,
                request = request,
                applied = false,
                isHpPayment = isHpPayment,
                hpBefore = hpBefore,
                hpAfter = hpBefore
            )
        }

        val lostPreviously = hpLostThisTurn(game, target)
        val protections = activeProtections(game, target)

        val afterProtection = if (protections.isEmpty()) {
            request.amount
        } else {
            val remainingAllowance =
                (PROTECTED_TURN_HP_LOSS_LIMIT - lostPreviously).coerceAtLeast(0)

            minOf(request.amount, remainingAllowance)
        }

        val blocked = request.amount - afterProtection
        val actualLoss = minOf(afterProtection, hpBefore)
        val overkill = afterProtection - actualLoss
        val hpAfter = hpBefore - actualLoss

        // Une protection ou une demande de 0 PV peut ne provoquer
        // aucune variation de PV. Le résultat décrit quand même
        // les dégâts bloqués afin de préparer les futures animations.
        val updatedGame = if (actualLoss == 0) {
            game
        } else {
            val trackedGame = withHpLoss(
                game = game,
                owner = target,
                amount = Math.addExact(lostPreviously, actualLoss)
            )

            when (target) {
                ChoiceOwner.PLAYER -> ResourceManager.commitResolvedResources(
                    game = trackedGame,
                    playerHp = hpAfter
                )

                ChoiceOwner.OPPONENT -> ResourceManager.commitResolvedResources(
                    game = trackedGame,
                    opponentHp = hpAfter
                )
            }
        }

        return DamageApplicationResult(
            game = updatedGame,
            request = request,
            applied = true,
            isHpPayment = isHpPayment,
            hpBefore = hpBefore,
            hpAfter = hpAfter,
            blockedDamage = blocked,
            overkillDamage = overkill,
            blockingProtections = if (blocked > 0) protections else emptyList()
        )
    }

    /**
     * À appeler uniquement après validation de l'action du Paladin.
     *
     * Restitue les pertes effectives au-delà de 1 PV depuis le début
     * de ce tour et active la protection pour le reste du tour.
     * Il s'agit d'une restitution, pas d'un soin ordinaire.
     *
     * Un résultat terminal ne peut jamais être annulé.
     */
    fun activatePaladinProtection(
        game: GameState,
        owner: ChoiceOwner
    ): PaladinProtectionResult {
        if (game.isFinished || isPaladinActive(game, owner)) {
            return PaladinProtectionResult(game = game, activated = false)
        }

        val lost = hpLostThisTurn(game, owner)
        val restored = (lost - PROTECTED_TURN_HP_LOSS_LIMIT).coerceAtLeast(0)

        val protectedGame = when (owner) {
            ChoiceOwner.PLAYER -> game.copy(playerPaladinProtectionActive = true)
            ChoiceOwner.OPPONENT -> game.copy(opponentPaladinProtectionActive = true)
        }

        val trackedGame = withHpLoss(
            game = protectedGame,
            owner = owner,
            amount = lost - restored
        )

        // Restituer les PV déjà perdus indépendamment de Maladie.
        // La modification effective des PV passe néanmoins par le même
        // contrôle des conditions de victoire que toutes les ressources.
        val restoredGame = if (restored == 0) {
            trackedGame
        } else {
            val newHp = Math.addExact(ResourceManager.hp(trackedGame, owner), restored)

            when (owner) {
                ChoiceOwner.PLAYER -> ResourceManager.commitResolvedResources(
                    game = trackedGame,
                    playerHp = newHp
                )

                ChoiceOwner.OPPONENT -> ResourceManager.commitResolvedResources(
                    game = trackedGame,
                    opponentHp = newHp
                )
            }
        }

        return PaladinProtectionResult(
            game = restoredGame,
            activated = true,
            hpRestored = restored
        )
    }
}
