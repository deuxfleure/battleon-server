package com.battleon

/**
 * Calcul pur des dégâts offensifs de combat.
 *
 * Ne modifie ni GameState, ni les PV, ni les jetons.
 * L'éligibilité des compétences est établie par les résolveurs.
 * Les protections de la cible (dont Cuirasse) et le déclenchement
 * conditionnel de Trauma seront résolus séparément.
 */
object CombatDamageCalculator {

    fun calculate(
        combatResult: CombatResult,
        attacker: ChoiceOwner,
        modifiers: List<CombatDamageModifier> = emptyList(),
        baseDamage: Int = 1
    ): CombatDamageCalculation {
        require(baseDamage >= 0) { "NEGATIVE_BASE_DAMAGE" }

        require(modifiers.none {
            it.kind == CombatDamageModifierKind.REDUCTION ||
                    it.source == CombatDamageModifierSource.TRAUMA ||
                    it.source == CombatDamageModifierSource.ARMOR
        }) { "TARGET_DAMAGE_MODIFIER_MUST_BE_RESOLVED_SEPARATELY" }

        val forcedReplacements = modifiers.filter {
            it.kind == CombatDamageModifierKind.FORCED_REPLACEMENT
        }
        require(forcedReplacements.size <= 1) {
            "MULTIPLE_FORCED_COMBAT_DAMAGE_REPLACEMENTS"
        }

        // Une égalité sans VOL (ou aucun vainqueur) ne produit
        // aucun dégât, quels que soient les bonus disponibles.
        if (!combatResult.hasWon(attacker)) {
            return CombatDamageCalculation(
                victoryReason = CombatVictoryReason.NONE,
                baseDamage = 0,
                appliedModifiers = emptyList(),
                amount = 0
            )
        }

        val victoryReason = combatResult.victoryReason

        // Une valeur de remplacement forcée est prioritaire,
        // même lorsqu'elle vaut zéro (TRAPPEUR).
        // Elle remplace le montant offensif complet, bonus inclus,
        // comme le remplacement actuel de SAUVAGE.
        val forcedReplacement = forcedReplacements.singleOrNull()

        if (forcedReplacement != null) {
            return CombatDamageCalculation(
                victoryReason = victoryReason,
                baseDamage = baseDamage,
                appliedModifiers = listOf(forcedReplacement),
                amount = forcedReplacement.amount
            )
        }

        // BRUTE et LAME ACÉRÉE : seul le meilleur remplacement
        // de la valeur de base est retenu.
        // En cas d'égalité entre remplacements, le premier fourni
        // est conservé ; la valeur des dégâts reste identique.
        val replacement = modifiers
            .filter { it.kind == CombatDamageModifierKind.REPLACEMENT }
            .maxByOrNull { it.amount }
            ?.takeIf { it.amount >= baseDamage }

        val selectedBase = replacement?.amount ?: baseDamage

        // Les bonus fixes se cumulent.
        val additions = modifiers.filter {
            it.kind == CombatDamageModifierKind.ADDITIVE && it.amount > 0
        }

        return CombatDamageCalculation(
            victoryReason = victoryReason,
            baseDamage = baseDamage,
            appliedModifiers = listOfNotNull(replacement) + additions,
            amount = selectedBase + additions.sumOf { it.amount }
        )
    }
}
