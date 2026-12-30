package com.battleon

object EffectPhaseCardResolver {

    fun applyEffect(
        game: GameState,
        owner: ChoiceOwner
    ): GameState {
        if (game.isFinished) return game

        val ownerIsPlayer = owner == ChoiceOwner.PLAYER
        val target = if (ownerIsPlayer) ChoiceOwner.OPPONENT else ChoiceOwner.PLAYER

        val currentCard = if (ownerIsPlayer) {
            game.lastPlayerCard
        } else {
            game.lastOpponentCard
        } ?: return game

        val origin = ResourceEventOrigin(
            kind = ResourceEventSourceKind.CARD,
            owner = owner,
            cardId = currentCard.id
        )

        return when (currentCard.id) {

            CardId.AGILE -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildAgilePendingChoice(
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.ARAIGNEESOLDAT -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildAraigneeSoldatPendingChoice(
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.CHAMANE -> {
                CardEffectManager.startChamaneSubterfuge(
                    game = game,
                    owner = owner
                )
            }

            CardId.COLLECTOR_RECYCLE -> {

                val gameWithGold = ResourceManager.gainGold(game, owner, 1, origin)
                if (gameWithGold.isFinished) return gameWithGold

                gameWithGold.copy(
                    pendingChoice = CardEffectManager.buildRecyclePendingChoice(
                        game = gameWithGold,
                        owner = owner,
                        sourceId = currentCard.id
                    ),
                    infoMessage = null
                )
            }

            CardId.COLLECTOR,
            CardId.ROIBAMBOU,
            CardId.ECUMEDESMERS,
            CardId.DUC -> {
                val goldGain = if (currentCard.id == CardId.DUC) 2 else 1
                ResourceManager.gainGold(game.copy(infoMessage = null), owner, goldGain, origin)
            }

            CardId.PYROMANCIEN,
            CardId.JONGLEURDEJANTE -> {
                val explosiveDamage = if (currentCard.id == CardId.JONGLEURDEJANTE) 2 else 1
                DamageManager.applyDamage(
                    game = game.copy(infoMessage = null),
                    request = DamageRequest(
                        target = target,
                        type = DamageType.EXPLOSIVE,
                        amount = explosiveDamage,
                        origin = DamageOrigin(owner = owner, cardId = currentCard.id)
                    )
                ).game
            }

            CardId.BOULETDECANON -> {
                if (
                    CardEffectManager.hasCardInAmbush(
                        game = game,
                        owner = owner,
                        cardId = CardId.CANONNIER
                    )
                ) {
                    DamageManager.applyDamage(
                        game = game.copy(infoMessage = null),
                        request = DamageRequest(
                            target = target,
                            type = DamageType.CARD_EFFECT,
                            amount = 1,
                            origin = DamageOrigin(owner = owner, cardId = currentCard.id)
                        )
                    ).game
                } else {
                    game.copy(infoMessage = null)
                }
            }

            CardId.CURSED,
            CardId.SQUELETTE_HANTE -> {
                CardEffectManager.discardTopCardWithReshuffleIfNeeded(
                    game = game,
                    targetIsPlayer = ownerIsPlayer
                )
            }

            CardId.DEVINDELUMIERE -> {
                CardEffectManager.startScry(
                    game = game,
                    sourceId = CardId.DEVINDELUMIERE.name,
                    resolver = owner,
                    target = owner,
                    amount = 2,
                    canDiscardViewedCards = true
                )
            }

            CardId.DEVINDESTENEBRES -> {
                CardEffectManager.startScry(
                    game = game,
                    sourceId = CardId.DEVINDESTENEBRES.name,
                    resolver = owner,
                    target = if (ownerIsPlayer) ChoiceOwner.OPPONENT else ChoiceOwner.PLAYER,
                    amount = 2,
                    canDiscardViewedCards = true
                )
            }

            CardId.ENIGME -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildEnigmePendingChoice(
                        game = game,
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.ENRAGE -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildEnragePendingChoice(
                        game = game,
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.ENVOUTEUSE -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildEnvouteusePendingChoice(
                        game = game,
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.EVEQUE -> {
                val healedGame = TokenManager.heal(
                    game = game,
                    target = owner,
                    amount = 1,
                    origin = origin
                )

                if (healedGame.isFinished) return healedGame

                CardEffectManager.startScry(
                    game = healedGame,
                    sourceId = CardId.EVEQUE.name,
                    resolver = owner,
                    target = owner,
                    amount = 1,
                    canDiscardViewedCards = true,
                    chainedScry = ChainedScry(
                        target = if (ownerIsPlayer) {
                            ChoiceOwner.OPPONENT
                        } else {
                            ChoiceOwner.PLAYER
                        },
                        amount = 1,
                        canDiscardViewedCards = true
                    )
                )
            }

            CardId.EXPERIENCEDELABORATOIRE -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildExperienceLaboratoirePendingChoice(
                        game = game,
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.FIDELE -> {
                CardEffectManager.applyFideleEffect(
                    game = game,
                    owner = owner
                )
            }

            CardId.HEALER -> {
                TokenManager.heal(
                    game = game,
                    target = owner,
                    amount = 1,
                    origin = origin
                )
            }

            CardId.LAMEERRANTE -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildLameErrantePendingChoice(
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.LYCANTHROPE -> {
                CardEffectManager.startScry(
                    game = game,
                    sourceId = CardId.LYCANTHROPE.name,
                    resolver = owner,
                    target = if (ownerIsPlayer) {
                        ChoiceOwner.OPPONENT
                    } else {
                        ChoiceOwner.PLAYER
                    },
                    amount = 1,
                    canDiscardViewedCards = true
                )
            }

            CardId.MAGE -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildMagePendingChoice(
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.MAITREDESCARNAGES -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildMasterOfCarnagesPendingChoice(
                        game = game,
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.MANIPULATEUR -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildManipulateurPendingChoice(
                        game = game,
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.MAUVAISGENIE -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildBadGeniePendingChoice(
                        game = game,
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.NOURRICEARAIGNEE -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildNourriceAraigneePendingChoice(
                        game = game,
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.OEIL -> {
                val hasLessHp = if (ownerIsPlayer) {
                    game.playerHp < game.opponentHp
                } else {
                    game.opponentHp < game.playerHp
                }

                val updatedGame = if (hasLessHp) {
                    ResourceManager.gainGold(game, owner, 1, origin)
                } else {
                    game
                }
                if (updatedGame.isFinished) return updatedGame

                CardEffectManager.startScry(
                    game = updatedGame,
                    sourceId = CardId.OEIL.name,
                    resolver = owner,
                    target = if (ownerIsPlayer) ChoiceOwner.OPPONENT else ChoiceOwner.PLAYER,
                    amount = 1,
                    canDiscardViewedCards = true
                )
            }

            CardId.ONIFLEAUDEGIVRE -> {
                val pendingChoice = CardEffectManager.buildOniFleauDeGivrePendingChoice(
                    game = game,
                    owner = owner
                )

                if (pendingChoice != null) {
                    game.copy(
                        pendingChoice = pendingChoice,
                        infoMessage = null
                    )
                } else {
                    game
                }
            }

            CardId.PORTEPAROLE -> {
                CardEffectManager.addEmblemToken(
                    game = game,
                    target = owner,
                    origin = origin
                )
            }

            CardId.REPRESAILLES -> {
                CardEffectManager.addDiseaseToken(
                    game = game,
                    target = if (ownerIsPlayer) {
                        ChoiceOwner.OPPONENT
                    } else {
                        ChoiceOwner.PLAYER
                    },
                    origin = origin
                )
            }

            CardId.REVENDEUR -> {
                val gameWithGold = ResourceManager.gainGold(game, owner, 1, origin)
                if (gameWithGold.isFinished) return gameWithGold

                CardEffectManager.startScry(
                    game = gameWithGold,
                    sourceId = CardId.REVENDEUR.name,
                    resolver = owner,
                    target = owner,
                    amount = 1,
                    canDiscardViewedCards = true
                )
            }

            CardId.SAUVAGE -> {
                val beastCount = CardEffectManager.countBeastLink(
                    game = game,
                    owner = owner
                )

                if (beastCount >= 2) {
                    game.copy(
                        pendingChoice = CardEffectManager.buildSauvagePendingChoice(
                            game = game,
                            owner = owner
                        ),
                        infoMessage = null
                    )
                } else {
                    game
                }
            }

            CardId.SEIGNEURVAMPIRE -> {
                val hp = if (ownerIsPlayer) {
                    game.playerHp
                } else {
                    game.opponentHp
                }

                if (hp <= 0) {
                    game
                } else {
                    game.copy(
                        pendingChoice =
                            CardEffectManager.buildVampireDamagePendingChoice(
                                game = game,
                                owner = owner
                            ),
                        infoMessage = null
                    )
                }
            }

            CardId.SQUELETTE_FAIBLESSE -> {
                if (ownerIsPlayer) {
                    game.copy(
                        playerNextCardPowerBonus = game.playerNextCardPowerBonus - 1
                    )
                } else {
                    game.copy(
                        opponentNextCardPowerBonus = game.opponentNextCardPowerBonus - 1
                    )
                }
            }

            CardId.SQUELETTE_MALEDICTION -> {
                when (
                    listOf(
                        TokenManager.TokenIds.DISEASE,
                        TokenManager.TokenIds.BURN,
                        TokenManager.TokenIds.POISON
                    ).random()
                ) {
                    TokenManager.TokenIds.DISEASE -> {
                        CardEffectManager.addDiseaseToken(
                            game = game,
                            target = owner,
                            origin = origin
                        )
                    }

                    TokenManager.TokenIds.BURN -> {
                        CardEffectManager.addBurnToken(
                            game = game,
                            target = owner,
                            origin = origin
                        )
                    }

                    TokenManager.TokenIds.POISON -> {
                        CardEffectManager.addPoisonToken(
                            game = game,
                            source = owner,
                            target = owner,
                            origin = origin
                        )
                    }

                    else -> game
                }
            }

            CardId.TACTICIEN -> {
                game.copy(
                    pendingChoice = CardEffectManager.buildTacticienPendingChoice(
                        owner = owner
                    ),
                    infoMessage = null
                )
            }

            CardId.TISSEURDEMENSONGES -> {
                ResourceManager.gainGold(game, owner, 1, origin)
            }

            CardId.VISIONPERCANTE -> {
                val playerCard = game.lastPlayerCard
                val opponentCard = game.lastOpponentCard

                if (playerCard == null || opponentCard == null) {
                    game
                } else {
                    val playerPower = CardEffectManager.getEffectivePower(
                        game = game,
                        card = playerCard,
                        ownerGold = game.playerGold,
                        nextCardPowerBonus = game.playerCurrentCardPowerBonus,
                        isPlayer = true
                    )

                    val opponentPower = CardEffectManager.getEffectivePower(
                        game = game,
                        card = opponentCard,
                        ownerGold = game.opponentGold,
                        nextCardPowerBonus = game.opponentCurrentCardPowerBonus,
                        isPlayer = false
                    )

                    val amount = kotlin.math.abs(playerPower - opponentPower)

                    CardEffectManager.startScry(
                        game = game,
                        sourceId = CardId.VISIONPERCANTE.name,
                        resolver = owner,
                        target = owner,
                        amount = amount,
                        canDiscardViewedCards = true
                    )
                }
            }

            else -> game.copy(infoMessage = null)
        }
    }
}
