package com.battleon

import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

object PlayerProgressionConfig {

    // TODO V1.0 — RELEASE BLOCKER :
    // Renseigner la date officielle de lancement avant publication.
    // Tant que cette valeur est null, le plafond XP est désactivé.
    val launchDate: LocalDate? = null

    fun getDaysSinceLaunch(): Long? {
        val date = launchDate ?: return null

        val today = LocalDate.now(ZoneOffset.UTC)

        return (
                ChronoUnit.DAYS.between(date, today) + 1L
                ).coerceAtLeast(0L)
    }

    fun validateConfiguration() {
        if (launchDate == null) {
            System.err.println(
                "[WARNING][V1.0 RELEASE BLOCKER] " +
                        "BattleOn launch date is not configured. " +
                        "Standard XP cap is disabled."
            )
        }
    }
}