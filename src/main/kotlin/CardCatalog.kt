package com.battleon

object CardCatalog {

    // Les catégories sont uniquement des métadonnées de collection.
    private data class CollectionGroup(val id: String, val cards: List<Card>)
    private val collectionGroups = listOf(
        CollectionGroup("BASE", listOf(
            // =====================================================
            // cartes de base
            // =====================================================
            Card(CardId.COLLECTOR, 1, 0, CardFaction.MERCENARY, purchaseLimit = null,false,false,false,false),
            Card(CardId.COLLECTOR_RECYCLE, 1, 0, CardFaction.MERCENARY, purchaseLimit = null,false,false,false,false),
            Card(CardId.WARRIOR, 3, 0,CardFaction.BEAST, purchaseLimit = null,false,false,false,false),
            Card(CardId.CURSED, 2, 0,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.HEALER, 2, 0,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),

            )),
        // =====================================================
        // cartes liée de base
        // =====================================================
        CollectionGroup("BASE_LINKED", listOf(

            Card(CardId.SQUELETTE_HANTE, 1, 0,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.SQUELETTE_MALEDICTION, 1, 0,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.SQUELETTE_FAIBLESSE, 1, 0,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.ARAIGNEESOLDAT, 3, 0, CardFaction.BEAST, purchaseLimit = null, false, false, true,false),
            Card(CardId.NOURRICEARAIGNEE, 2, 0, CardFaction.BEAST, purchaseLimit = null, false, false, true,false),
            Card(CardId.OEUFDARAIGNEE, 0, 0, CardFaction.BEAST, purchaseLimit = null, false, false, true,false),

            )),
        // =====================================================
        // cartes starter
        // =====================================================
        CollectionGroup("STARTER_DECK", listOf(
            Card(CardId.AGILE, 4, 4,CardFaction.BEAST, purchaseLimit = null,false,false,false,false),
            Card(CardId.ARAIGNEEGEANTE, 4, 5,CardFaction.BEAST, purchaseLimit = null,false,false,true,false),
            Card(CardId.BULLDOZER, 6, 6,CardFaction.BEAST, purchaseLimit = null,false,false,false,false),
            Card(CardId.CHAMANE, 3, 3,CardFaction.BEAST, purchaseLimit = null,false,false,false,false),
            Card(CardId.DURACUIRE, 3, 2,CardFaction.BEAST, purchaseLimit = null,false,false,false,false),
            Card(CardId.EPINENOIRE, 5, 4,CardFaction.BEAST, purchaseLimit = null,false,false,false,false),
            Card(CardId.GRACIEUSEROBUSTE, 7, 5,CardFaction.BEAST, purchaseLimit = null,false,false,false,false),
            Card(CardId.ROIBAMBOU, 5, 5,CardFaction.BEAST, purchaseLimit = null,false,false,false,false),
            Card(CardId.SANGUINAIRE, 10, 6,CardFaction.BEAST, purchaseLimit = null,false,false,false,false),
            Card(CardId.VIOLENT, 6, 7,CardFaction.BEAST, purchaseLimit = 1,false,false,false,false),

            Card(CardId.DANSEUSEMACABRE, 3, 3,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.DEVINDESTENEBRES, 3, 2,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.GARDIENDESENFERS, 5, 5,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.MAITREDESCARNAGES, 3, 3,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.MAUVAISGENIE, 1, 2,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.NECROMANCIEN, 4, 6,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.PORTEURDEGIDEDECHU, 4, 4,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.PYROMANCIEN, 3, 5,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),
            Card(CardId.ROIDEMON, 2, 4,CardFaction.DEMON, purchaseLimit = 2,false,false,false,false),
            Card(CardId.SANGPACTE, 3, 3,CardFaction.DEMON, purchaseLimit = null,false,false,false,false),

            Card(CardId.AMBASSADRICE, 1, 2,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),
            Card(CardId.BARBAREVIKING, 1, 4,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),
            Card(CardId.DEVINDELUMIERE, 3, 2,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),
            Card(CardId.DUC, 1, 4,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),
            Card(CardId.ENVOUTEUSE, 4, 6,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),
            Card(CardId.MAGE, 2, 2,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),
            Card(CardId.REVENDEUR, 2, 2,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),
            Card(CardId.SENTINELLE, 3, 2,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),
            Card(CardId.TACTICIEN, 5, 5,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),
            Card(CardId.THERMOGUERRIER, 2, 4,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),

            )),
        // =====================================================
        // Cartes de booster de base (Saison 0)
        // =====================================================
        CollectionGroup("BOOSTER_00", listOf(

            Card(CardId.EMPOISONNEUSE, 2, 4, CardFaction.DEMON, purchaseLimit = null, true, false, false,true),
            Card(CardId.ONIFLEAUDEGIVRE, 3, 3, CardFaction.DEMON, purchaseLimit = null, false, false, false,false),
            Card(CardId.ARAIGNEEJUVENILE, 2, 3, CardFaction.BEAST, purchaseLimit = null, false, false, true,false),
            Card(CardId.ECUMEDESMERS, 3, 3, CardFaction.BEAST, purchaseLimit = null, false, false, false,false),
            Card(CardId.ENCHAINE, 3, 3, CardFaction.BEAST, purchaseLimit = null, false, false, false,false),
            Card(CardId.ENRAGE, 6, 6, CardFaction.DEMON, purchaseLimit = null, false, false, false,false),
            Card(CardId.ESPIEGLE, 5, 5, CardFaction.BEAST, purchaseLimit = null, false, false, false, false),
            Card(CardId.EVEQUE, 1, 3, CardFaction.HUMAN, purchaseLimit = 2, false, false, false,false),
            Card(CardId.EXPERIENCEDELABORATOIRE, 2, 5,CardFaction.HUMAN, purchaseLimit = null,false,false,false,false),
            Card(CardId.OEIL, 2, 3, CardFaction.DEMON, purchaseLimit = null, false, false, false,false),
            Card(CardId.FORCETRANQUILLE, 3, 3, CardFaction.BEAST, purchaseLimit = null, false, false, false,false),
            Card(CardId.REINEARAIGNEE, 4, 4, CardFaction.BEAST, purchaseLimit = null, false, true, true,true),
            Card(CardId.SOURNOISE, 3, 3, CardFaction.HUMAN, purchaseLimit = null, true, false, false,false),
            Card(CardId.TIQUE, 1, 3, CardFaction.BEAST, purchaseLimit = 2, false, false, false,false),
            Card(CardId.BATARD, 1, 3, CardFaction.DEMON, purchaseLimit = null, true, false, false, true),
            Card(CardId.CANONNIER, 3, 4, CardFaction.HUMAN,purchaseLimit = 2,true,false, false, true),
            Card(CardId.CONTAGIEUX, 3, 3, CardFaction.DEMON, purchaseLimit = null, false, false, false,false),
            Card(CardId.COSTAUD, 4, 3, CardFaction.BEAST, purchaseLimit = null, false, false, false,false),
            Card(CardId.DEVOREURDESPOIRS, 3, 3, CardFaction.DEMON, purchaseLimit = null, false, false, false,false),
            Card(CardId.DISCIPLEDELAFLAMME, 3, 4, CardFaction.HUMAN, purchaseLimit = null, false, false, false,false),
            Card(CardId.FIDELE, 3, 3, CardFaction.HUMAN, purchaseLimit = null, false, false, false,false),
            Card(CardId.GARDEVAUDOU, 3, 3, CardFaction.DEMON, purchaseLimit = null, false, false, false,false),
            Card(CardId.GARDIENSACRE, 1, 5, CardFaction.BEAST, purchaseLimit = null, false, false, false,false),
            Card(CardId.JONGLEURDEJANTE, 1, 3, CardFaction.DEMON, purchaseLimit = 2, false, false, false,false),
            Card(CardId.MALIN, 4, 4, CardFaction.BEAST, purchaseLimit = null, false, false, false,false),
            Card(CardId.MANIPULATEUR, 2, 4, CardFaction.DEMON, purchaseLimit = null, false, false, false, false),
            Card(CardId.MUSICIEN, 1, 2, CardFaction.HUMAN, purchaseLimit = 2, true, false, false,false),
            Card(CardId.PALADIN, 4, 4, CardFaction.HUMAN, purchaseLimit = null, false, true, false,false),
            Card(CardId.PERFIDE, 3, 3, CardFaction.DEMON, purchaseLimit = null, false, false, false,false),
            Card(CardId.PORTEPAROLE, 2, 2, CardFaction.HUMAN, purchaseLimit = null, false, false, false,false),
            Card(CardId.ROI, 4, 4, CardFaction.HUMAN, purchaseLimit = null, false, false, false,false),
            Card(CardId.SAUVAGE, 4, 6, CardFaction.BEAST, purchaseLimit = null, false, false, false,false),
            Card(CardId.SULTAN, 1, 3, CardFaction.HUMAN, purchaseLimit = null, true, false, false, true),
            Card(CardId.TISSEURDEMENSONGES, 3, 4, CardFaction.DEMON, purchaseLimit = null, false, false, false,false),
            Card(CardId.TRAPPEUR, 6, 3, CardFaction.HUMAN, purchaseLimit = 1, false, true, false,false),
            Card(CardId.REPRESAILLES, 3, 2, CardFaction.BEAST, purchaseLimit = null, false, false, false,false),

            )),
        // =====================================================
        // Cartes de booster saison 1
        // =====================================================
        CollectionGroup("BOOSTER_01", listOf(

            Card(CardId.ENIGME, 2, 3, CardFaction.BEAST, purchaseLimit = null, false, false, false, false),
            Card(CardId.LAMEERRANTE, 3, 3, CardFaction.HUMAN, purchaseLimit = null, false, false, false,false),
            Card(CardId.VISIONPERCANTE, 4, 4, CardFaction.BEAST, purchaseLimit = null, false, false, false, false),
            Card(CardId.LYCANTHROPE, 3, 4, CardFaction.HUMAN, purchaseLimit = null, false, false, false, false),
            Card(CardId.MOUCHERON, 1, 2, CardFaction.DEMON, purchaseLimit = null, true, false, false, false),
            Card(CardId.SEIGNEURVAMPIRE, 7, 7, CardFaction.DEMON, purchaseLimit = null, false, false, false, false),

            )),
        // =====================================================
        // Cartes de booster saison 2
        // =====================================================
        CollectionGroup("BOOSTER_02", listOf(
            //Card(CardId.INVENTEUR, 2, 3, CardFaction.HUMAN, purchaseLimit = null, false, false, false, false),
            //Card(CardId.REPONSE, 3, 4, CardFaction.BEAST, purchaseLimit = 2, false, false, false, false),
            //Card(CardId.GLADIATEURDAMNE, 4, 4, CardFaction.DEMON, purchaseLimit = null, false, false, false, false),
            //Card(CardId.MAITREDESPOTIONS, 5, 5, CardFaction.DEMON, purchaseLimit = null, false, false, false, false),
            //Card(CardId.MINEURDEFOND, 4, 5, CardFaction.BEAST, purchaseLimit = null, false, false, false, false),
            //Card(CardId.SABOTEUR, 3, 5, CardFaction.HUMAN, purchaseLimit = null, false, false, false, false),

        )),
        // =====================================================
        // Cartes de booster saison 3
        // =====================================================
        CollectionGroup("BOOSTER_03", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 4
        // =====================================================
        CollectionGroup("BOOSTER_04", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 5
        // =====================================================
        CollectionGroup("BOOSTER_05", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 6
        // =====================================================
        CollectionGroup("BOOSTER_06", listOf(
            // Card(CardId.INSTINCT, 4, 3, CardFaction.HUMAN, purchaseLimit = null, false, true, false, false),

        )),
        // =====================================================
        // Cartes de booster saison 7
        // =====================================================
        CollectionGroup("BOOSTER_07", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 8
        // =====================================================
        CollectionGroup("BOOSTER_08", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 9
        // =====================================================
        CollectionGroup("BOOSTER_09", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 10
        // =====================================================
        CollectionGroup("BOOSTER_10", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 11
        // =====================================================
        CollectionGroup("BOOSTER_11", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 12
        // =====================================================
        CollectionGroup("BOOSTER_12", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 13
        // =====================================================
        CollectionGroup("BOOSTER_13", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 14
        // =====================================================
        CollectionGroup("BOOSTER_14", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 15
        // =====================================================
        CollectionGroup("BOOSTER_15", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 16
        // =====================================================
        CollectionGroup("BOOSTER_16", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 17
        // =====================================================
        CollectionGroup("BOOSTER_17", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 18
        // =====================================================
        CollectionGroup("BOOSTER_18", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 19
        // =====================================================
        CollectionGroup("BOOSTER_19", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 20
        // =====================================================
        CollectionGroup("BOOSTER_20", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 21
        // =====================================================
        CollectionGroup("BOOSTER_21", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 22
        // =====================================================
        CollectionGroup("BOOSTER_22", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 23
        // =====================================================
        CollectionGroup("BOOSTER_23", listOf(

        )),
        // =====================================================
        // Cartes de booster saison 24
        // =====================================================
        CollectionGroup("BOOSTER_24", listOf(

        )),
        // =====================================================
        // cartes liée saison
        // =====================================================
        CollectionGroup("SEASON_LINKED", listOf(
            // S0
            Card(CardId.GOLEMDOCRE,8,0, CardFaction.MERCENARY, purchaseLimit = null, false, false, false,false),
            Card(CardId.BOULETDECANON, 1, 0, CardFaction.MERCENARY, purchaseLimit = null, false, false, false,false),
            // S1
            Card(CardId.LOUPGAROU, 5, 0, CardFaction.DEMON,purchaseLimit = null, false, false, false,false),

            // S??
            //Card(CardId.ARAIGNEEGOLIATH, 5, 0, CardFaction.BEAST, purchaseLimit = null, false, false, true,false),


        )),
        // =====================================================
        // MERCENAIRES SAISON 1
        // =====================================================
        CollectionGroup("MERCENARIES_01", listOf(
            Card(CardId.MERCENARY_TNT, 5, 3, CardFaction.MERCENARY, purchaseLimit = 1, false, false, false,false),
            Card(CardId.MERCENARY_ASSASSIN, 5, 3, CardFaction.MERCENARY, purchaseLimit = 1, false, false, false,false),
            Card(CardId.MERCENARY_COLOSSE, 4, 15, CardFaction.MERCENARY, purchaseLimit = 1, false, false, false,false),
            Card(CardId.MERCENARY_DIPLOMATE, 3, 4, CardFaction.MERCENARY, purchaseLimit = 1, false, false, false,false),
            Card(CardId.MERCENARY_FANATIQUE, 6, 2, CardFaction.MERCENARY, purchaseLimit = 1, false, false, false,false),
            Card(CardId.MERCENARY_MAITRE_D_ARMES, 5, 3, CardFaction.MERCENARY, purchaseLimit = 1, false, false, false,false),
            Card(CardId.MERCENARY_PORTEUR_DE_PESTE, 5, 5, CardFaction.MERCENARY, purchaseLimit = 1, false, false, false,false),
            Card(CardId.MERCENARY_PSYCHOPATHE, 6, 4, CardFaction.MERCENARY, purchaseLimit = 1, false, false, false,false),
            Card(CardId.MERCENARY_VOLEUR, 4, 4, CardFaction.MERCENARY, purchaseLimit = 1, false, false, false,false),



            )),
    )

    private val cardsById: Map<CardId, Card> =
        collectionGroups.flatMap { it.cards }.associateBy { it.id }

    private val categoriesByCardId = collectionGroups
        .flatMap { group -> group.cards.map { it.id to group.id } }
        .toMap()

    fun getCollectionCategory(cardId: CardId): String =
        categoriesByCardId[cardId].orEmpty()

    private val excludedFromShop = setOf(
        CardId.COLLECTOR,
        CardId.COLLECTOR_RECYCLE,
        CardId.WARRIOR,
        CardId.CURSED,
        CardId.HEALER,
        CardId.SQUELETTE_HANTE,
        CardId.SQUELETTE_MALEDICTION,
        CardId.SQUELETTE_FAIBLESSE,
        CardId.ARAIGNEESOLDAT,
        CardId.NOURRICEARAIGNEE,
        CardId.OEUFDARAIGNEE,
        CardId.GOLEMDOCRE,
        CardId.BOULETDECANON,
        CardId.LOUPGAROU,

        // =====================================================
        // MERCENAIRES (UNIQUEMENT MODE SAISON)
        // =====================================================
        CardId.MERCENARY_TNT,
        CardId.MERCENARY_ASSASSIN,
        CardId.MERCENARY_COLOSSE,
        CardId.MERCENARY_DIPLOMATE,
        CardId.MERCENARY_FANATIQUE,
        CardId.MERCENARY_MAITRE_D_ARMES,
        CardId.MERCENARY_PORTEUR_DE_PESTE,
        CardId.MERCENARY_PSYCHOPATHE,
        CardId.MERCENARY_VOLEUR,
    )

    fun isExcludedFromShop(cardId: CardId): Boolean {
        return cardId in excludedFromShop
    }

    fun getCard(cardId: CardId): Card {
        return cardsById[cardId]
            ?: error("No card found in CardCatalog for $cardId")
    }

    fun getAllCards(): List<Card> {
        return cardsById.values.toList()
    }
}
