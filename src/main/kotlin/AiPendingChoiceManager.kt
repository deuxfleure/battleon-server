package com.battleon

object AiPendingChoiceManager {

    /**
     * Retire uniquement des options proposées à l'IA les paiements
     * qui lui feraient perdre son dernier PV (protections comprises).
     * Les options enregistrées dans la partie restent inchangées.
     */
    private fun safeOptions(
        game: GameState,
        pendingChoice: PendingChoice
    ): List<String> {
        return pendingChoice.options.filter { option ->
            val hpCost = when (pendingChoice.type) {
                "LAME_ERRANTE_DODGE" -> if (option == "DODGE") 1 else 0
                "VAMPIRE_DAMAGE_CHOICE" -> {
                    if (!option.startsWith("HP:")) return@filter false
                    option.removePrefix("HP:").toIntOrNull()
                        ?: return@filter false
                }
                else -> return@filter true
            }

            DamageManager.canPayHpAndSurvive(
                game = game,
                owner = pendingChoice.owner,
                amount = hpCost
            )
        }
    }

    fun chooseOption(game: GameState): String? {
        if (game.isFinished) return null
        val originalChoice = game.pendingChoice ?: return null
        val options = safeOptions(game, originalChoice)
        if (options.isEmpty()) return null

        // Fournit les mêmes options sûres aux deux résolveurs,
        // y compris si l'un d'eux consulte game.pendingChoice.
        val pendingChoice = originalChoice.copy(options = options)
        val gameForAi = if (options == originalChoice.options) {
            game
        } else {
            game.copy(pendingChoice = pendingChoice)
        }

        val selectedOption = when (game.mode) {
            "TRAINING" -> {
                TrainingAiPendingChoiceResolver.chooseOption(
                    game = gameForAi,
                    pendingChoice = pendingChoice
                )
            }

            "SOLO" -> {
                ScenarioAiPendingChoiceResolver.chooseOption(
                    game = gameForAi,
                    pendingChoice = pendingChoice
                )
            }

            else -> return null
        }

        if (selectedOption !in pendingChoice.options) {
            // Un futur scénario peut proposer une option de son propre
            // chef. Si elle a été retirée parce que son coût est fatal,
            // ne pas la transmettre au moteur ni bloquer la partie.
            if (selectedOption in originalChoice.options) {
                val fallback = when (pendingChoice.type) {
                    "LAME_ERRANTE_DODGE" -> "PASS"
                    "VAMPIRE_DAMAGE_CHOICE" -> "HP:0"
                    else -> null
                }
                if (fallback != null && fallback in options) return fallback
            }

            System.err.println(
                "ERREUR IA : option non autorisée. " +
                        "Mode=${game.mode}, " +
                        "Type=${pendingChoice.type}, " +
                        "Carte=${pendingChoice.cardId}, " +
                        "Option=$selectedOption, " +
                        "Options=${pendingChoice.options}"
            )

            return null
        }

        return selectedOption
    }
}
