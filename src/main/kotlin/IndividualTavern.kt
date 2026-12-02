package com.battleon

import kotlinx.serialization.Serializable

@Serializable
enum class TavernType {
    SHARED,
    INDIVIDUAL
}

@Serializable
data class TavernSlot(
    val card: Card? = null,
    val isAvailable: Boolean = false
)

@Serializable
data class IndividualTavern(
    val slots: List<TavernSlot> = List(5) { TavernSlot() },
    val drawPile: List<Card> = emptyList(),
    val discardPile: List<Card> = emptyList()
)