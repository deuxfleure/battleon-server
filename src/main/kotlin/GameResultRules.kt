
package com.battleon

object GameResultRules {

    // Durée de conservation des résultats traités.
    const val PROCESSED_RESULT_RETENTION_SECONDS = 3_600L

    // Délai maximal de traitement automatique
    // depuis la fin de la partie.
    const val MAX_PROCESSING_AGE_SECONDS = 3_600L


    // Nettoyage adaptatif des résultats expirés.
    const val CLEANUP_BATCH_SIZE = 5_000

    const val CLEANUP_ACCELERATION_THRESHOLD = 1_000

    const val CLEANUP_NORMAL_INTERVAL_SECONDS = 900L
    const val CLEANUP_ACCELERATED_INTERVAL_SECONDS = 300L
    const val CLEANUP_HIGH_LOAD_INTERVAL_SECONDS = 120L

    fun getNextCleanupDelaySeconds(
        deletedRows: Int
    ): Long {
        return when {
            deletedRows >= CLEANUP_BATCH_SIZE ->
                CLEANUP_HIGH_LOAD_INTERVAL_SECONDS

            deletedRows > CLEANUP_ACCELERATION_THRESHOLD ->
                CLEANUP_ACCELERATED_INTERVAL_SECONDS

            else ->
                CLEANUP_NORMAL_INTERVAL_SECONDS
        }
    }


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
