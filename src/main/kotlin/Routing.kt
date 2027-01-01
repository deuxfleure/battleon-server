package com.battleon

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import java.util.UUID
import com.battleon.SoloMissionStartRequest
import com.battleon.solo.SoloMissionDifficulty
import com.battleon.solo.SoloProgressService
import com.battleon.solo.SoloProgressResponse
import com.battleon.solo.SoloRuneLoadoutUpdateRequest
import com.battleon.solo.SoloRuneLoadoutUpdateResult


// !!!!!!!!!!!!!!!!!!!! A METTRE A JOUR A CHAQUE NOUVELLE VERSION !!!!!!!!!!!!!!!!!!!!!!!!!!!!
private const val MIN_SUPPORTED_APP_VERSION_CODE = 301 //0.3.01

private suspend fun ApplicationCall.getAuthorizedGame(
    gameId: String,
    userId: Int
): GameState? {

    val game = GameManager.getGame(gameId)

    if (game == null) {
        respond(
            HttpStatusCode.NotFound,
            mapOf("error" to "Game not found")
        )
        return null
    }

    if (
        game.playerUserId != userId &&
        game.opponentUserId != userId
    ) {
        System.err.println(
            "[WARNING][SECURITY][GAME_ACCESS] " +
                    "userId=$userId gameId=$gameId"
        )

        respond(
            HttpStatusCode.Forbidden,
            mapOf("error" to "USER_NOT_PART_OF_GAME")
        )
        return null
    }

    return game
}

/**
 * Toutes les réponses d'état de duel passent par ce point. Les clients
 * existants n'envoient pas de curseur et conservent le comportement actuel.
 */
private suspend fun ApplicationCall.respondDuelState(
    game: GameState,
    userId: Int
) {
    val cursor = GameplayEventTransport.parseCursor(
        request.headers[GameplayEventTransport.CURSOR_HEADER]
    )
    respond(GameStateMapper.toResponse(game, userId, eventCursor = cursor))
}

fun Application.configureRouting() {
    routing {
        get("/") {
            call.respondText("Battleon server is running")
        }

        get("/health") {
            call.respond(HttpStatusCode.OK, mapOf("status" to "ok"))
        }

        post("/register") {
            val user = call.receive<User>()

            val username = user.username.trim()
            val displayName = user.displayName.trim()

            // règle sécurité améliorée
            if (user.password.isBlank()) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    mapOf("error" to "Password cannot be empty")
                )
                return@post
            }
            if (user.password.length < 6) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    mapOf("error" to "Password must be at least 6 characters long")
                )
                return@post
            }

            if (username.isBlank() || displayName.isBlank()) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    mapOf("error" to "Username and display name cannot be empty")
                )
                return@post
            }

            if (username.equals(displayName, ignoreCase = true)) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    mapOf("error" to "Username and display name must be different")
                )
                return@post
            }

            if (UserService.userExists(username)) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    mapOf("error" to "User already exists")
                )
                return@post
            }

            UserService.createUser(
                user.copy(
                    username = username,
                    displayName = displayName
                )
            )

            val authUser = UserService.getAuthUserByUsername(username)
            if (authUser != null) {
                UserService.initializePlayerCollection(authUser.id)
            }

            call.respond(mapOf("message" to "User $username registered"))
        }

        post("/login") {
            val loginRequest = call.receive<LoginRequest>()

            val appVersionCode = loginRequest.appVersionCode ?: 0L

            if (appVersionCode < MIN_SUPPORTED_APP_VERSION_CODE) {
                call.respond(
                    HttpStatusCode.UpgradeRequired,
                    mapOf("error" to "Votre version de BattleOn est trop ancienne. Merci de mettre l'application à jour.")
                )
                return@post
            }

            val authUser = UserService.validateUser(
                loginRequest.username,
                loginRequest.password
            )

            if (authUser != null) {
                val token = JwtConfig.generateToken(
                    userId = authUser.id,
                    username = authUser.username
                )

                call.respond(
                    mapOf(
                        "message" to "Login successful",
                        "token" to token
                    )
                )
            } else {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    mapOf("error" to "Invalid username or password")
                )
            }
        }

        authenticate("auth-jwt") {
            get("/me") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val me = UserService.getMe(userId)

                if (me != null) {
                    call.respond(me)
                } else {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "User not found")
                    )
                }
            }

            get("/leaderboard") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val leaderboard = LeaderboardService.getLeaderboard(
                    currentUserId = userId
                )

                if (leaderboard != null) {
                    call.respond(leaderboard)
                } else {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Player not found in leaderboard")
                    )
                }
            }

            post("/me/profile") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val request = call.receive<UpdateProfileRequest>()

                when (UserService.updateProfile(userId, request)) {
                    ProfileUpdateResult.UPDATED -> Unit
                    ProfileUpdateResult.NOT_FOUND -> {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "User not found"))
                        return@post
                    }
                    ProfileUpdateResult.COSMETIC_NOT_OWNED -> {
                        call.respond(HttpStatusCode.Forbidden, mapOf("error" to "COSMETIC_NOT_OWNED"))
                        return@post
                    }
                    ProfileUpdateResult.INVALID_EMOTE_WHEEL -> {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "INVALID_EMOTE_WHEEL"))
                        return@post
                    }
                }

                val updatedMe = UserService.getMe(userId)

                if (updatedMe == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "User not found")
                    )
                    return@post
                }

                call.respond(updatedMe)
            }

            get("/me/profile/cosmetics") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val response = UserService.getUnlockedProfileCosmetics(userId)

                call.respond(response)
            }

            get("/solo/progress") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val response = SoloProgressResponse(
                    missions = SoloProgressService.getAllProgress(userId),
                    runeIds = SoloProgressService.getUnlockedRuneIds(userId),
                    activeRunes = SoloProgressService.getRuneLoadout(userId)
                )

                call.respond(response)
            }

            post("/solo/runes/loadout") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val request = call.receive<SoloRuneLoadoutUpdateRequest>()

                when (
                    val result = SoloProgressService.updateRuneLoadout(
                        userId = userId,
                        request = request
                    )
                ) {
                    is SoloRuneLoadoutUpdateResult.Success -> {
                        call.respond(result.loadout)
                    }

                    is SoloRuneLoadoutUpdateResult.Invalid -> {
                        call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to result.reason)
                        )
                    }
                }
            }

            get("/collection") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val collection = CollectionPresentationService.getCollection(userId)

                call.respond(mapOf("cards" to collection))
            }

            post("/collection/skin") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()
                val request = call.receive<CollectionSkinRequest>()
                val error = CollectionPresentationService.setSkin(userId, request)
                if (error != null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to error))
                } else {
                    call.respond(mapOf("cards" to CollectionPresentationService.getCollection(userId)))
                }
            }


            // =====================================================
            // PAQUETS
            // =====================================================

            get("/paquets/rules") {
                call.respond(
                    HttpStatusCode.OK,
                    PaquetService.getRules()
                )
            }

            get("/paquets") {

                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val slots = PaquetService.getPaquetSlots(userId)

                call.respond(HttpStatusCode.OK, slots)
            }

            post("/paquets/{slotNumber}/save") {

                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val slotNumber = call.parameters["slotNumber"]?.toIntOrNull()

                if (
                    slotNumber == null ||
                    !PaquetRules.isValidSlotNumber(slotNumber)
                ) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        SavePaquetResponse(
                            success = false,
                            error = "INVALID_SLOT_NUMBER"
                        )
                    )
                    return@post
                }

                val request = call.receive<SavePaquetRequest>()

                val result = PaquetService.savePaquet(
                    userId = userId,
                    slotNumber = slotNumber,
                    request = request
                )

                val status = when {
                    result.success -> HttpStatusCode.OK

                    result.error == "SLOT_LOCKED" ||
                            result.error == "PAQUET_MODIFICATION_FORBIDDEN" ->
                        HttpStatusCode.Forbidden

                    result.error == "SLOT_NOT_FOUND" ||
                            result.error == "PROFILE_NOT_FOUND" ->
                        HttpStatusCode.NotFound

                    else -> HttpStatusCode.BadRequest
                }

                call.respond(status, result)
            }


            post("/profile/activate-battlepass") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val success = UserService.activateBattlePassWithCoupon(userId)

                if (success) {
                    call.respond(
                        mapOf("message" to "Battle Pass activé avec un coupon")
                    )
                } else {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Impossible d'activer le Battle Pass")
                    )
                }
            }


            post("/shop/boosters/buy") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val request = call.receive<BoosterBuyRequest>()


                val validRequestId = try {
                    UUID.fromString(request.requestId).toString() == request.requestId
                } catch (_: IllegalArgumentException) {
                    false
                }

                if (!validRequestId) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Identifiant d'achat invalide")
                    )
                    return@post
                }


                val boosterType = BoosterType.entries.firstOrNull {
                    it.name == request.type
                }

                if (boosterType == null) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Type de booster invalide")
                    )
                    return@post
                }

                val result = BoosterService.buyAndOpenOnce(
                    userId = userId,
                    type = boosterType,
                    requestId = request.requestId
                )

                if (result.success) {
                    call.respond(HttpStatusCode.OK, result)
                } else {
                    call.respond(HttpStatusCode.BadRequest, result)
                }
            }


            post("/shop/cosmetic-boosters/buy") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()
                val request = call.receive<CosmeticBoosterBuyRequest>()

                val validRequestId = try {
                    UUID.fromString(request.requestId).toString() == request.requestId
                } catch (_: IllegalArgumentException) {
                    false
                }
                if (!validRequestId) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        CosmeticBoosterOpenResult(false, "Identifiant d'achat invalide")
                    )
                    return@post
                }

                val payment = CosmeticBoosterPayment.entries.firstOrNull {
                    it.name == request.payment
                }
                if (payment == null) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        CosmeticBoosterOpenResult(false, "Mode de paiement invalide")
                    )
                    return@post
                }

                val result = CosmeticBoosterService.buyAndOpenOnce(
                    userId = userId,
                    payment = payment,
                    requestId = request.requestId
                )
                call.respond(
                    if (result.success) HttpStatusCode.OK else HttpStatusCode.BadRequest,
                    result
                )
            }

            // TODO TEMP_BOOSTER_TEST : supprimer ces trois routes avant la sortie publique.
            post("/laboratory/test/reset") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                if (!BoosterTestService.isAllowed(userId)) {
                    call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Compte non autorisé"))
                    return@post
                }

                if (BoosterTestService.reset(userId)) {
                    call.respond(HttpStatusCode.OK, mapOf("message" to "Réinitialisation réussie"))
                } else {
                    call.respond(HttpStatusCode.NotFound, mapOf("error" to "Profil introuvable"))
                }
            }

            post("/laboratory/test/grant-gems") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                if (!BoosterTestService.isAllowed(userId)) {
                    call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Compte non autorisé"))
                    return@post
                }

                if (BoosterTestService.grantGems(userId)) {
                    call.respond(HttpStatusCode.OK, mapOf("message" to "10 000 gemmes ajoutées"))
                } else {
                    call.respond(HttpStatusCode.Conflict, mapOf("error" to "Profil introuvable ou solde maximal atteint"))
                }
            }

            post("/laboratory/test/grant-dust") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                if (!BoosterTestService.isAllowed(userId)) {
                    call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Compte non autorisé"))
                    return@post
                }

                if (BoosterTestService.grantDust(userId)) {
                    call.respond(HttpStatusCode.OK, mapOf("message" to "1 000 poussières ajoutées"))
                } else {
                    call.respond(HttpStatusCode.Conflict, mapOf("error" to "Profil introuvable ou solde maximal atteint"))
                }
            }

            post("/shop/redeem-code") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val request = call.receive<RedeemPromoCodeRequest>()

                val response = UserService.redeemPromoCode(
                    userId = userId,
                    rawCode = request.code
                )

                if (response.success) {
                    call.respond(response)
                } else {
                    call.respond(HttpStatusCode.BadRequest, response)
                }
            }

            post("/matchmaking/join") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()
                val request = call.receive<MatchmakingJoinRequest>()
                val mode = parseMatchmakingMode(request.mode)

                val me = UserService.getMe(userId)

                if (me == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "User not found")
                    )
                    return@post
                }

                val ownedCardIds = UserService.getOwnedCardIds(userId)

                val response = MatchmakingManager.joinQueue(
                    userId = userId,
                    displayName = me.displayName,
                    ownedCardIds = ownedCardIds,
                    mode = mode,
                    slotNumber = request.slotNumber
                )

                call.respond(response)
            }

            get("/matchmaking/status") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()
                val mode = parseMatchmakingMode(call.request.queryParameters["mode"])

                val response = MatchmakingManager.getStatus(
                    userId = userId,
                    mode = mode
                )

                call.respond(response)
            }

            post("/matchmaking/cancel") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()
                val mode = parseMatchmakingMode(call.request.queryParameters["mode"])

                val response = MatchmakingManager.cancelSearch(
                    userId = userId,
                    mode = mode
                )

                call.respond(response)
            }

            post("/duel/training/start") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val me = UserService.getMe(userId)

                if (me == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "User not found")
                    )
                    return@post
                }

                val ownedCardIds = UserService.getOwnedCardIds(userId)

                val gameState = try {
                    MatchmakingManager.createGameIfAllowed(userId) {
                        GameManager.createTrainingGame(
                            playerUserId = userId,
                            playerName = me.displayName,
                            ownedCardIds = ownedCardIds
                        )
                    }
                } catch (e: IllegalStateException) {
                    if (e.message !in listOf(
                            "ALREADY_SEARCHING",
                            "ACTIVE_GAME"
                        )
                    ) throw e

                    call.respond(
                        HttpStatusCode.Conflict,
                        mapOf("error" to e.message.orEmpty())
                    )
                    return@post
                }

                call.respondDuelState(gameState, userId)
            }


            post("/duel/training/start-with-shop-card") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val me = UserService.getMe(userId)

                if (me == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "User not found")
                    )
                    return@post
                }

                val request = call.receive<TrainingShopCardRequest>()

                val ownedCardIds = UserService.getOwnedCardIds(userId)

                val gameState = try {
                    MatchmakingManager.createGameIfAllowed(userId) {
                        GameManager.createTrainingGameWithForcedShopCard(
                            playerUserId = userId,
                            playerName = me.displayName,
                            ownedCardIds = ownedCardIds,
                            forcedCardId = request.cardId
                        )
                    }
                } catch (e: IllegalStateException) {
                    if (e.message !in listOf(
                            "ALREADY_SEARCHING",
                            "ACTIVE_GAME"
                        )
                    ) throw e

                    call.respond(
                        HttpStatusCode.Conflict,
                        mapOf("error" to e.message.orEmpty())
                    )
                    return@post
                }

                call.respondDuelState(gameState, userId)
            }

            post("/duel/solo/start") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val me = UserService.getMe(userId)

                if (me == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "User not found")
                    )
                    return@post
                }

                val request = call.receive<SoloMissionStartRequest>()

                val difficulty = try {
                    SoloMissionDifficulty.valueOf(request.difficulty)
                } catch (_: Exception) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Invalid solo difficulty")
                    )
                    return@post
                }

                val runeLoadout = SoloProgressService.getRuneLoadout(userId)

                val serverSelectedRuneIds = listOfNotNull(
                    runeLoadout.majorRuneId,
                    runeLoadout.minorLeftRuneId,
                    runeLoadout.minorRightRuneId
                )


                val ownedCardIds = UserService.getOwnedCardIds(userId)

                val gameState = try {
                    MatchmakingManager.createGameIfAllowed(userId) {
                        GameManager.createSoloMissionGame(
                            playerUserId = userId,
                            playerName = me.displayName,
                            missionId = request.missionId,
                            difficulty = difficulty,
                            selectedRuneIds = serverSelectedRuneIds,
                            selectedCardIds = request.selectedCardIds,
                            ownedCardIds = ownedCardIds
                        )
                    }
                } catch (e: IllegalStateException) {
                    if (e.message !in listOf(
                            "ALREADY_SEARCHING",
                            "ACTIVE_GAME"
                        )
                    ) throw e

                    call.respond(
                        HttpStatusCode.Conflict,
                        mapOf("error" to e.message.orEmpty())
                    )
                    return@post
                }


                if (gameState == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Solo mission not found")
                    )
                    return@post
                }

                call.respondDuelState(gameState, userId)
            }

            get("/duel/{gameId}/state") {
                val gameId = call.parameters["gameId"]
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@get
                }

                val gameState = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@get

                val checkedGameState = GameManager.applyConnectionTimeoutIfNeeded(
                    gameId = gameId,
                    checkingUserId = userId
                ) ?: gameState

                if (checkedGameState.isFinished) {
                    MatchmakingManager.clearMatchedGameForGame(checkedGameState)
                }

                call.respondDuelState(checkedGameState, userId)
            }

            post("/duel/{gameId}/emote/{emoteId}") {
                val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asInt()
                if (userId == null) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "UNAUTHENTICATED"))
                    return@post
                }
                val gameId = call.parameters["gameId"]
                val emoteId = call.parameters["emoteId"]
                if (gameId.isNullOrBlank() || emoteId.isNullOrBlank()) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "MISSING_EMOTE"))
                    return@post
                }

                // L'autorisation et le cooldown sont contrôlés sous le verrou
                // dans GameManager, pas à partir d'un état fourni par le client.
                when (val result = GameManager.sendEmote(gameId, userId, emoteId)) {
                    is DuelEmoteSendResult.Accepted -> call.respondDuelState(result.game, userId)
                    is DuelEmoteSendResult.Rejected -> {
                        val status = when (result.reason) {
                            DuelEmoteRejection.GAME_NOT_FOUND -> HttpStatusCode.NotFound
                            DuelEmoteRejection.NOT_PART_OF_GAME,
                            DuelEmoteRejection.NOT_EQUIPPED -> HttpStatusCode.Forbidden
                            DuelEmoteRejection.NOT_AVAILABLE -> HttpStatusCode.Conflict
                            DuelEmoteRejection.COOLDOWN -> HttpStatusCode.TooManyRequests
                        }
                        call.respond(status, mapOf("error" to result.reason.name))
                    }
                }
            }

            post("/duel/{gameId}/advance") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val gameId = call.parameters["gameId"]

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                val existingGame = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@post

                val isPlayer = existingGame.playerUserId == userId

                val updatedGame = GameManager.advanceUntilDecision(
                    gameId = gameId,
                    isPlayer = isPlayer,
                    preStartOnly = call.request.queryParameters["preStartOnly"] == "true"
                )

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                if (updatedGame.isFinished) {
                    MatchmakingManager.clearMatchedGameForGame(updatedGame)
                }

                call.respondDuelState(updatedGame, userId)
            }


            post("/duel/{gameId}/resolve-choice") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val gameId = call.parameters["gameId"]

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                val existingGame = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@post

                val isPlayer = existingGame.playerUserId == userId

                val request = call.receive<ResolveChoiceRequest>()

                val updatedGame = GameManager.resolvePendingChoice(
                    gameId = gameId,
                    choice = request.choice,
                    isPlayer = isPlayer
                )

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                call.respondDuelState(updatedGame, userId)
            }

            post("/duel/{gameId}/ambush/discard/{cardId}/activate") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal
                    ?.payload
                    ?.getClaim("userId")
                    ?.asInt()

                if (userId == null) {
                    call.respond(
                        HttpStatusCode.Unauthorized,
                        mapOf("error" to "Utilisateur non authentifié")
                    )
                    return@post
                }

                val gameId = call.parameters["gameId"]

                if (gameId == null) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "gameId manquant")
                    )
                    return@post
                }

                val cardIdString = call.parameters["cardId"]

                val cardId = try {
                    CardId.valueOf(cardIdString ?: "")
                } catch (e: IllegalArgumentException) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Invalid cardId")
                    )
                    return@post
                }

                val existingGame = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@post

                val owner = if (existingGame.playerUserId == userId) {
                    ChoiceOwner.PLAYER
                } else {
                    ChoiceOwner.OPPONENT
                }

                val updatedGame = GameManager.activateDiscardCard(
                    gameId = gameId,
                    owner = owner,
                    cardId = cardId
                )

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Partie introuvable")
                    )
                    return@post
                }

                call.respondDuelState(updatedGame, userId)
            }

            post("/duel/{gameId}/ambush/token/{tokenId}/activate") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val gameId = call.parameters["gameId"]
                val tokenId = call.parameters["tokenId"]

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                if (tokenId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing tokenId")
                    )
                    return@post
                }

                val existingGame = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@post

                val owner = if (existingGame.playerUserId == userId) {
                    ChoiceOwner.PLAYER
                } else {
                    ChoiceOwner.OPPONENT
                }

                val option = call.request.queryParameters["option"]

                val updatedGame = GameManager.activateToken(
                    gameId = gameId,
                    owner = owner,
                    tokenId = tokenId,
                    option = option
                )

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                call.respondDuelState(updatedGame, userId)
            }

            post("/duel/{gameId}/ambush/rune/{runeId}/activate") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val gameId = call.parameters["gameId"]
                val runeId = call.parameters["runeId"]

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                if (runeId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing runeId")
                    )
                    return@post
                }

                val existingGame = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@post

                val owner = if (existingGame.playerUserId == userId) {
                    ChoiceOwner.PLAYER
                } else {
                    ChoiceOwner.OPPONENT
                }

                val updatedGame = GameManager.activateRune(
                    gameId = gameId,
                    owner = owner,
                    runeId = runeId
                )

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                call.respondDuelState(updatedGame, userId)
            }

            post("/duel/{gameId}/ambush/tactical/{index}/activate") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val gameId = call.parameters["gameId"]
                val tacticalCardIndex = call.parameters["index"]?.toIntOrNull()

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                if (tacticalCardIndex == null) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Invalid tactical card index")
                    )
                    return@post
                }

                val existingGame = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@post

                val owner = if (existingGame.playerUserId == userId) {
                    ChoiceOwner.PLAYER
                } else {
                    ChoiceOwner.OPPONENT
                }

                val updatedGame = GameManager.activateTacticalCard(
                    gameId = gameId,
                    owner = owner,
                    tacticalCardIndex = tacticalCardIndex
                )

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                call.respondDuelState(updatedGame, userId)
            }

            post("/duel/{gameId}/ambush/action/open") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.getClaim("userId")?.asInt()

                if (userId == null) {
                    call.respond(
                        HttpStatusCode.Unauthorized,
                        mapOf("error" to "User not authenticated")
                    )
                    return@post
                }

                val gameId = call.parameters["gameId"]

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                val existingGame = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@post

                val owner = if (existingGame.playerUserId == userId) {
                    ChoiceOwner.PLAYER
                } else {
                    ChoiceOwner.OPPONENT
                }

                val updatedGame = GameManager.openAmbushActionMenu(
                    gameId = gameId,
                    owner = owner
                )

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                call.respondDuelState(updatedGame, userId)
            }

            post("/duel/{gameId}/ambush/pass") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val gameId = call.parameters["gameId"]

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                val existingGame = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@post

                val owner = if (existingGame.playerUserId == userId) {
                    ChoiceOwner.PLAYER
                } else {
                    ChoiceOwner.OPPONENT
                }

                val updatedGame = GameManager.passAmbushWindow(
                    gameId = gameId,
                    owner = owner
                )

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                call.respondDuelState(updatedGame, userId)
            }

            post("/duel/{gameId}/shop/buy/{cardId}") {
                val gameId = call.parameters["gameId"]
                val cardId = call.parameters["cardId"]
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                if (cardId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing cardId")
                    )
                    return@post
                }

                val existingGame = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@post

                val isPlayer = existingGame.playerUserId == userId

                val rawSlotIndex =
                    call.request.queryParameters["slotIndex"]

                val slotIndex = rawSlotIndex?.toIntOrNull()

                if (rawSlotIndex != null && slotIndex == null) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "INVALID_SLOT_INDEX")
                    )
                    return@post
                }

                val updatedGame = try {
                    GameManager.requestShopPurchase(
                        gameId = gameId,
                        cardId = cardId,
                        isPlayer = isPlayer,
                        slotIndex = slotIndex
                    )
                } catch (e: IllegalStateException) {
                    if (e.message !in listOf(
                            "SHOP_PURCHASE_NOT_ALLOWED",
                            "SHOP_ALREADY_PASSED",
                            "INVALID_SLOT_INDEX",
                            "SHOP_CARD_NOT_AVAILABLE",
                            "SHOP_LIMIT_REACHED",
                            "SHOP_NOT_ENOUGH_GOLD"
                        )
                    ) throw e

                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to e.message.orEmpty())
                    )
                    return@post
                }

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                call.respondDuelState(updatedGame, userId)
            }

            post("/duel/{gameId}/shop/pass") {
                val gameId = call.parameters["gameId"]
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                val existingGame = call.getAuthorizedGame(
                    gameId,
                    userId
                ) ?: return@post

                val isPlayer = existingGame.playerUserId == userId

                val updatedGame = try {
                    GameManager.passShop(
                        gameId = gameId,
                        isPlayer = isPlayer
                    )
                } catch (e: IllegalStateException) {
                    if (e.message != "SHOP_PASS_NOT_ALLOWED") throw e

                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to e.message.orEmpty())
                    )
                    return@post
                }

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                call.respondDuelState(updatedGame, userId)
            }

            post("/duel/{gameId}/forfeit") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val gameId = call.parameters["gameId"]

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                call.getAuthorizedGame(gameId, userId) ?: return@post

                val updatedGame = GameManager.forfeitGame(
                    gameId = gameId,
                    forfeitingUserId = userId
                )

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                if (updatedGame.isFinished) {
                    MatchmakingManager.clearMatchedGameForGame(updatedGame)
                }

                call.respondDuelState(updatedGame, userId)
            }

            post("/duel/{gameId}/heartbeat") {
                val principal = call.principal<JWTPrincipal>()
                val userId = principal!!.payload.getClaim("userId").asInt()

                val gameId = call.parameters["gameId"]

                if (gameId.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "Missing gameId")
                    )
                    return@post
                }

                call.getAuthorizedGame(gameId, userId) ?: return@post

                val updatedGame = GameManager.heartbeat(
                    gameId = gameId,
                    userId = userId
                )

                if (updatedGame == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        mapOf("error" to "Game not found")
                    )
                    return@post
                }

                call.respondDuelState(updatedGame, userId)
            }
        }
    }
}
