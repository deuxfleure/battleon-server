package com.battleon

object IndividualTavernManager {

    private const val VISIBLE_SLOT_COUNT = 5

    // =========================================================
    // INITIALIZATION
    // =========================================================

    fun initialize(cards: List<Card>): IndividualTavern {
        val shuffledCards = cards.shuffled()

        return IndividualTavern(
            slots = List(VISIBLE_SLOT_COUNT) { index ->
                val card = shuffledCards.getOrNull(index)

                TavernSlot(
                    card = card,
                    isAvailable = card != null
                )
            },
            drawPile = shuffledCards.drop(VISIBLE_SLOT_COUNT),
            discardPile = emptyList()
        )
    }

    // =========================================================
    // AVAILABLE CARD
    // =========================================================

    fun getAvailableCard(
        tavern: IndividualTavern,
        slotIndex: Int
    ): Card? {
        val slot = tavern.slots.getOrNull(slotIndex)
            ?: return null

        return if (slot.isAvailable) {
            slot.card
        } else {
            null
        }
    }

    // =========================================================
    // STANDARD PURCHASE
    // =========================================================

    fun removePurchasedCard(
        tavern: IndividualTavern,
        slotIndex: Int
    ): IndividualTavern {
        getAvailableCard(tavern, slotIndex)
            ?: return tavern

        return refillSlot(tavern, slotIndex)
    }

    // =========================================================
    // EPHEMERAL PURCHASE
    // =========================================================

    fun lockEphemeralCard(
        tavern: IndividualTavern,
        slotIndex: Int
    ): IndividualTavern {
        val card = getAvailableCard(tavern, slotIndex)
            ?: return tavern

        return updateSlot(
            tavern = tavern,
            slotIndex = slotIndex,
            slot = TavernSlot(
                card = card,
                isAvailable = false
            )
        )
    }

    // =========================================================
    // EPHEMERAL RETURN
    // =========================================================

    fun returnEphemeralCard(
        tavern: IndividualTavern,
        cardId: CardId
    ): IndividualTavern {
        val slotIndex = findLockedSlot(tavern, cardId)

        if (slotIndex == -1) {
            return tavern
        }

        return updateSlot(
            tavern = tavern,
            slotIndex = slotIndex,
            slot = tavern.slots[slotIndex].copy(
                isAvailable = true
            )
        )
    }

    // =========================================================
    // EPHEMERAL DESTRUCTION
    // =========================================================

    fun destroyEphemeralCard(
        tavern: IndividualTavern,
        cardId: CardId
    ): IndividualTavern {
        val slotIndex = findLockedSlot(tavern, cardId)

        if (slotIndex == -1) {
            return tavern
        }

        return refillSlot(tavern, slotIndex)
    }

    // =========================================================
    // RECYCLE
    // =========================================================

    fun recycleCard(
        tavern: IndividualTavern,
        slotIndex: Int
    ): IndividualTavern {
        val recycledCard = getAvailableCard(
            tavern = tavern,
            slotIndex = slotIndex
        ) ?: return tavern

        val updatedTavern = tavern.copy(
            discardPile = tavern.discardPile + recycledCard
        )

        return refillSlot(updatedTavern, slotIndex)
    }

    // =========================================================
    // FIND LOCKED SLOT
    // =========================================================

    private fun findLockedSlot(
        tavern: IndividualTavern,
        cardId: CardId
    ): Int {
        return tavern.slots.indexOfFirst { slot ->
            slot.card?.id == cardId &&
                    !slot.isAvailable
        }
    }

    // =========================================================
    // UPDATE SLOT
    // =========================================================

    private fun updateSlot(
        tavern: IndividualTavern,
        slotIndex: Int,
        slot: TavernSlot
    ): IndividualTavern {
        val updatedSlots = tavern.slots.toMutableList()

        updatedSlots[slotIndex] = slot

        return tavern.copy(
            slots = updatedSlots.toList()
        )
    }

    // =========================================================
    // SLOT REFILL
    // =========================================================

    private fun refillSlot(
        tavern: IndividualTavern,
        slotIndex: Int
    ): IndividualTavern {
        var drawPile = tavern.drawPile
        var discardPile = tavern.discardPile

        if (drawPile.isEmpty() && discardPile.isNotEmpty()) {
            drawPile = discardPile.shuffled()
            discardPile = emptyList()
        }

        val replacementCard = drawPile.firstOrNull()

        val updatedTavern = tavern.copy(
            drawPile = drawPile.drop(1),
            discardPile = discardPile
        )

        return updateSlot(
            tavern = updatedTavern,
            slotIndex = slotIndex,
            slot = TavernSlot(
                card = replacementCard,
                isAvailable = replacementCard != null
            )
        )
    }
}