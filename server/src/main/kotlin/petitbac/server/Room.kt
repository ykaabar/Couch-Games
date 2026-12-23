package petitbac.server

import kotlinx.serialization.json.*
import petitbac.*
import java.util.UUID

/** Un écran branché : la télé, ou un téléphone (avec ou sans joueur). */
class Client(val send: (String) -> Unit) {
    var isTv = false
    var player: Player? = null
}

/**
 * Le salon : relie les écrans au moteur. Toutes les méthodes publiques sont
 * synchronisées, donc le moteur n'est jamais touché par deux fils à la fois.
 */
class Room(
    private val game: Game = Game(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private companion object { const val LEADERBOARD_SENT = 50 }

    /** Adresse à scanner, affichée par la télé. Null si pas de réseau local. */
    var url: String? = null
        @Synchronized set(value) {
            if (field != value) { field = value; broadcast() }
        }

    private val clients = mutableListOf<Client>()

    @Synchronized fun connect(client: Client) { clients += client }

    @Synchronized fun disconnect(client: Client) {
        clients -= client
        val p = client.player ?: return
        if (p in game.players && clients.none { it.player === p }) {
            game.setConnected(p, false, clock())
            broadcast()
        }
    }

    @Synchronized fun tick() { if (game.tick(clock())) broadcast() }

    @Synchronized fun receive(client: Client, raw: String) {
        try {
            handle(client, Json.parseToJsonElement(raw).jsonObject)
        } catch (e: RuleError) {
            client.send(buildJsonObject { put("type", "error"); put("message", e.message) }.toString())
        } catch (e: IllegalArgumentException) {
            // JSON mal formé ou champ manquant : on ignore, le salon continue.
        }
    }

    private fun handle(client: Client, msg: JsonObject) {
        val now = clock()
        fun str(key: String) = msg[key]?.jsonPrimitive?.contentOrNull ?: throw IllegalArgumentException(key)
        fun flag(key: String) = msg[key]?.jsonPrimitive?.booleanOrNull ?: false

        when (str("type")) {
            "hello" -> {
                client.isTv = msg["role"]?.jsonPrimitive?.contentOrNull == "tv"
                if (!client.isTv) game.byToken(msg["token"]?.jsonPrimitive?.contentOrNull)?.let {
                    client.player = it
                    game.setConnected(it, true, now)
                }
                return broadcast()
            }
            "join" -> {
                if (client.player == null) {
                    client.player = game.join(str("name"), msg["avatar"]?.jsonPrimitive?.intOrNull ?: 0, UUID.randomUUID().toString())
                    game.setConnected(client.player!!, true, now)
                }
                return broadcast()
            }
            "ok" -> {
                if (client.isTv) { game.next(now); broadcast() }
                return
            }
        }

        val p = client.player?.takeIf { it in game.players } ?: return
        val isHost = p.id == game.hostId
        when (str("type")) {
            "answers" -> {
                val before = game.filled(p)
                val round = msg["round"]?.jsonPrimitive?.intOrNull ?: return
                msg["answers"]?.jsonObject?.forEach { (cat, v) ->
                    game.answer(p, round, cat, v.jsonPrimitive.contentOrNull.orEmpty())
                }
                if (game.filled(p) == before) return
            }
            "stop" -> game.stop(p, now)
            "contest" -> game.contest(p, str("target"), flag("on"))
            "ready" -> game.setReady(p, flag("on"))
            "stuck" -> game.setStuck(p, flag("on"))
            "react" -> game.react(p, str("reaction"), now)
            "leave" -> {
                game.leave(p)
                clients.filter { it.player === p }.forEach { it.player = null }
            }
            "settings" -> if (isHost) game.configure(
                Settings(
                    rounds = msg["rounds"]?.jsonPrimitive?.intOrNull ?: game.settings.rounds,
                    seconds = msg["seconds"]?.jsonPrimitive?.intOrNull ?: game.settings.seconds,
                    hardLetters = msg["hardLetters"]?.jsonPrimitive?.booleanOrNull ?: game.settings.hardLetters,
                    categories = msg["categories"]?.jsonArray?.map { it.jsonPrimitive.content } ?: game.settings.categories,
                )
            )
            // « phase » évite qu'un double appui saute deux écrans.
            "next" -> {
                val sameCategory = game.phase != Phase.REVIEW || msg["index"]?.jsonPrimitive?.intOrNull == game.reviewIndex
                if (isHost && str("phase") == game.phase.name && sameCategory) game.next(now)
            }
            "forget" -> if (isHost && game.phase == Phase.LOBBY) game.leaderboard.remove(str("name"))
            "lobby" -> if (isHost) game.toLobby()
            else -> return
        }
        broadcast()
    }

    private fun broadcast() = clients.toList().forEach { it.send(view(it).toString()) }

    /**
     * L'état vu par un écran. Règle d'or : tant qu'on écrit, personne ne reçoit
     * les réponses des autres (seulement le nombre de cases remplies), et
     * les téléphones n'ont pas la lettre pendant le tirage.
     */
    private fun view(client: Client): JsonObject = buildJsonObject {
        val now = clock()
        val g = game
        put("type", "state")
        put("phase", g.phase.name)
        put("round", g.round)
        put("letter", g.letter?.takeIf { client.isTv || g.phase != Phase.DRAW }?.toString())
        if (g.phase in setOf(Phase.DRAW, Phase.WRITING, Phase.STOPPING)) put("remainingMs", maxOf(0, g.deadline - now))
        put("hostId", g.hostId)
        put("stopperId", g.stopperId)
        putJsonObject("settings") {
            put("rounds", g.settings.rounds)
            put("seconds", g.settings.seconds)
            put("hardLetters", g.settings.hardLetters)
            putJsonArray("categories") { g.settings.categories.forEach { add(it) } }
        }
        putJsonArray("players") {
            g.players.forEach { p ->
                addJsonObject {
                    put("id", p.id)
                    put("name", p.name)
                    put("avatar", p.avatar)
                    put("connected", p.connected)
                    put("score", p.score)
                    put("roundPoints", p.roundPoints)
                    put("filled", g.filled(p))
                    put("ready", p.ready)
                    put("stuck", p.stuck)
                    put("reaction", p.reaction)
                    put("reactionSeq", p.reactionSeq)
                }
            }
        }
        if (g.phase == Phase.REVIEW) putJsonObject("review") {
            put("index", g.reviewIndex)
            put("category", g.reviewCategory)
            putJsonArray("answers") {
                g.verdicts().forEach { v ->
                    addJsonObject {
                        put("playerId", v.playerId)
                        put("text", v.text)
                        put("status", v.status.name)
                        put("points", v.status.points)
                        put("against", v.against)
                    }
                }
            }
        }
        // Utile au salon, à la fin, et à quiconque n'a pas encore choisi son prénom.
        if (g.phase == Phase.LOBBY || g.phase == Phase.END || (!client.isTv && client.player == null)) {
            putJsonArray("leaderboard") {
                g.leaderboard.ranking.take(LEADERBOARD_SENT).forEach { r ->
                    addJsonObject {
                        put("rank", g.leaderboard.rankOf(r))
                        put("name", r.name)
                        put("avatar", r.avatar)
                        put("games", r.games)
                        put("wins", r.wins)
                        put("points", r.points)
                        put("lastPlayed", r.lastPlayed)
                    }
                }
            }
        }
        if (client.isTv) put("url", url)
        val me = client.player?.takeIf { it in g.players }
        if (me != null) putJsonObject("you") {
            put("id", me.id)
            put("token", me.token)
            putJsonObject("answers") { me.answers.forEach { (k, v) -> put(k, v) } }
            putJsonArray("contested") { g.contested(me).forEach { add(it) } }
        }
        if (!client.isTv && g.phase == Phase.LOBBY) putJsonArray("library") { Categories.library.forEach { add(it) } }
    }
}
