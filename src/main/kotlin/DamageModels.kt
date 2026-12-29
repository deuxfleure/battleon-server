package com.battleon

import kotlinx.serialization.Serializable

/**
 * Nature d'une perte de PV.
 *
 * Les modificateurs de combat ne sont pas des dégâts indépendants :
 * ils contribuent à une seule application de dégâts de combat.
 */
@Serializable
enum class DamageType {
    COMBAT,
    EXPLOSIVE,
    CARD_EFFECT,
    BURN,
    POISON,
    CURSE,
    SELF_DAMAGE,
    RUNE
}

/**
 * Origine connue de l'action. Ne pas inventer une carte source
 * lorsque les dégâts proviennent, par exemple, de Poison accumulé.
 */
@Serializable
data class DamageOrigin(
    val owner: ChoiceOwner? = null,
    val cardId: CardId? = null,
    val runeId: String? = null
)

/**
 * Une modification de la valeur des dégâts d'un combat.
 *
 * BASE est représentée par baseDamage dans CombatDamageCalculation.
 * REDUCTION est réservée à la résolution des protections.
 */
@Serializable
enum class CombatDamageModifierKind {
    REPLACEMENT,
    FORCED_REPLACEMENT,
    ADDITIVE,
    REDUCTION
}

@Serializable
enum class CombatDamageModifierSource {
    BRUTE,
    SHARP_BLADE,
    COMBAT_BONUS,
    TRAUMA,
    ARMOR,
    ENRAGE,
    SAUVAGE,
    TRAPPEUR,
    CARD_EFFECT,
    RUNE
}

@Serializable
data class CombatDamageModifier(
    val source: CombatDamageModifierSource,
    val kind: CombatDamageModifierKind,
    val amount: Int,
    val origin: DamageOrigin? = null
) {
    init {
        require(amount >= 0) { "NEGATIVE_DAMAGE_MODIFIER" }
    }
}

/**
 * Résultat du calcul offensif, avant les protections de la cible.
 *
 * victoryReason distingue notamment une victoire par VOL.
 * appliedModifiers contient uniquement les modificateurs retenus,
 * pas les remplacements concurrents qui ont été ignorés.
 */
@Serializable
data class CombatDamageCalculation(
    val victoryReason: CombatVictoryReason,
    val baseDamage: Int,
    val appliedModifiers: List<CombatDamageModifier>,
    val amount: Int
)

/**
 * Demande d'application d'une perte de PV.
 *
 * amount représente la quantité demandée avant les protections.
 * SELF_DAMAGE identifie une perte de PV auto-infligée.
 * Les paiements volontaires de PV auront une opération dédiée :
 * ils ne doivent pas être confondus avec les dégâts adverses.
 */
@Serializable
data class DamageRequest(
    val target: ChoiceOwner,
    val type: DamageType,
    val amount: Int,
    val origin: DamageOrigin = DamageOrigin(),
    val combatCalculation: CombatDamageCalculation? = null
) {
    init {
        require(amount >= 0) { "NEGATIVE_DAMAGE_AMOUNT" }
        require(
            combatCalculation == null ||
                    (type == DamageType.COMBAT && amount == combatCalculation.amount)
        ) { "INVALID_COMBAT_DAMAGE_CALCULATION" }
    }
}
