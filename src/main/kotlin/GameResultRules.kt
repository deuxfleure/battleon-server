
package com.battleon

object GameResultRules {

    // Durée de conservation des résultats traités.
    const val PROCESSED_RESULT_RETENTION_SECONDS = 3_600L

    // Délai maximal de traitement automatique
    // depuis la fin de la partie.
    const val MAX_PROCESSING_AGE_SECONDS = 3_600L

    // Fréquence du nettoyage des résultats traités.
    const val CLEANUP_INTERVAL_SECONDS = 60L

    // Délais successifs après chaque échec.
    // 4 nouvelles tentatives + 1 tentative initiale.
    val RETRY_DELAYS_SECONDS = listOf(
        5L,
        30L,
        120L,
        600L
    )

    val MAX_ATTEMPTS: Int
        get() = RETRY_DELAYS_SECONDS.size + 1
}
