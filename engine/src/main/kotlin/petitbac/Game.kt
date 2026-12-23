package petitbac

import kotlin.random.Random

enum class Phase { LOBBY, DRAW, WRITING, STOPPING, REVIEW, SCORES, END }

enum class Status(val points: Int) {
    UNIQUE(10), SHARED(5), REFUSED(0), WRONG_LETTER(0), EMPTY(0)
}

data class Verdict(val playerId: String, val text: String, val status: Status, val against: Int)

class Player(val id: String, val token: String, var name: String, var avatar: Int) {
    var score = 0
    var roundPoints = 0
    var connected = true
    var lostAt = 0L
    var ready = false
    /** « Je suis bloqué » : quand tous les présents le sont, la manche s'arrête. */
    var stuck = false
    var reaction: String? = null
    var reactionSeq = 0
    var reactionAt = 0L
    val answers = mutableMapOf<String, String>()
}

/**
 * Toutes les règles du petit bac. Aucune dépendance réseau ni horloge :
 * l'heure est passée en paramètre, et [tick] fait avancer les chronos.
 */
class Game(private val random: Random = Random.Default, val leaderboard: Leaderboard = Leaderboard()) {
    companion object {
        const val MIN_PLAYERS = 2
        const val MAX_PLAYERS = 10
        const val AVATARS = 10
        const val MAX_ANSWER = 40
        const val DRAW_MS = 4_500L
        const val STOP_MS = 10_000L
        /** Délai pour laisser arriver les dernières lettres tapées. */
        const val GRACE_MS = 700L
        const val READY_MS = 1_200L
        const val LOBBY_DROP_MS = 60_000L
        const val HOST_DROP_MS = 20_000L
        const val REACTION_MS = 2_500L
        val reactions = setOf("rire", "bravo", "menteur", "doute")
    }

    val players = mutableListOf<Player>()
    var settings = Settings(); private set
    var phase = Phase.LOBBY; private set
    var round = 0; private set
    var letter: Char? = null; private set
    var deadline = 0L; private set
    var stopperId: String? = null; private set
    var hostId: String? = null; private set
    var reviewIndex = 0; private set

    private val usedLetters = mutableSetOf<Char>()
    private val gameLetters = mutableSetOf<Char>()
    /** Contestations de la catégorie affichée : auteur → votants. */
    private val contests = mutableMapOf<String, MutableSet<String>>()
    private var allReadyAt = 0L
    private var seq = 0

    val reviewCategory: String? get() = settings.categories.getOrNull(reviewIndex)

    fun byToken(token: String?) = players.firstOrNull { it.token == token }
    fun byId(id: String) = players.firstOrNull { it.id == id }

    // ---- Joueurs ----

    fun join(rawName: String, wantedAvatar: Int, token: String): Player {
        val name = rawName.trim().replace(Regex("\\s+"), " ").take(14)
        if (name.isEmpty()) throw RuleError("Écris ton prénom pour entrer.")
        players.firstOrNull { Words.normalize(it.name) == Words.normalize(name) }?.let {
            // Téléphone rechargé en navigation privée : on lui rend sa place.
            if (it.connected) throw RuleError("$name est déjà pris. Ajoute une initiale.")
            it.connected = true
            return it
        }
        if (players.size >= MAX_PLAYERS) throw RuleError("La partie est complète : $MAX_PLAYERS joueurs maximum.")
        val taken = players.map { it.avatar }
        val avatar = wantedAvatar.takeIf { it in 0 until AVATARS && it !in taken }
            ?: (0 until AVATARS).first { it !in taken }
        val player = Player("p${++seq}", token, name, avatar)
        players += player
        if (hostId == null) hostId = player.id
        return player
    }

    fun setConnected(player: Player, connected: Boolean, now: Long) {
        player.connected = connected
        if (!connected) player.lostAt = now
        if (byId(hostId ?: "") == null) hostId = player.id
    }

    fun leave(player: Player) {
        players.remove(player)
        contests.remove(player.id)
        contests.values.forEach { it.remove(player.id) }
        if (hostId == player.id) hostId = (players.firstOrNull { it.connected } ?: players.firstOrNull())?.id
        if (players.isEmpty()) toLobby()
    }

    fun react(player: Player, reaction: String, now: Long) {
        if (reaction !in reactions || now - player.reactionAt < REACTION_MS) return
        player.reaction = reaction
        player.reactionSeq++
        player.reactionAt = now
    }

    // ---- Partie ----

    fun configure(new: Settings) {
        if (phase != Phase.LOBBY) throw RuleError("Les réglages se changent avant la partie.")
        settings = new.checked()
    }

    fun start(now: Long) {
        if (phase != Phase.LOBBY) return
        if (players.count { it.connected } < MIN_PLAYERS) throw RuleError("Il faut au moins $MIN_PLAYERS joueurs.")
        players.forEach { it.score = 0; it.roundPoints = 0 }
        round = 0
        gameLetters.clear()
        nextRound(now)
    }

    private fun nextRound(now: Long) {
        round++
        letter = drawLetter()
        stopperId = null
        players.forEach { it.answers.clear(); it.roundPoints = 0; it.ready = false; it.stuck = false }
        phase = Phase.DRAW
        deadline = now + DRAW_MS
    }

    private fun drawLetter(): Char {
        val pool = Letters.easy + if (settings.hardLetters) Letters.hard else emptyList()
        // Sac vide : on le remplit, mais sans les lettres de la partie en cours.
        if (pool.all { it in usedLetters }) { usedLetters.clear(); usedLetters += gameLetters }
        return pool.filter { it !in usedLetters }.random(random).also { usedLetters += it; gameLetters += it }
    }

    fun answer(player: Player, forRound: Int, category: String, text: String) {
        if (phase != Phase.WRITING && phase != Phase.STOPPING) return
        if (forRound != round || category !in settings.categories) return
        player.answers[category] = text.trim().take(MAX_ANSWER)
    }

    fun filled(player: Player): Int {
        val l = letter ?: return 0
        return settings.categories.count { Words.startsWith(player.answers[it].orEmpty(), l) }
    }

    fun stop(player: Player, now: Long) {
        if (phase != Phase.WRITING) return
        if (filled(player) < settings.categories.size) {
            throw RuleError("Remplis toutes les cases avec un mot en $letter avant de crier stop.")
        }
        stopperId = player.id
        phase = Phase.STOPPING
        // Le stop ne doit jamais rallonger une manche qui touchait à sa fin.
        deadline = minOf(deadline, now + STOP_MS)
    }

    fun setStuck(player: Player, on: Boolean) {
        if (phase == Phase.WRITING) player.stuck = on
    }

    private fun startReview() {
        phase = Phase.REVIEW
        reviewIndex = 0
        openCategory()
    }

    private fun openCategory() {
        contests.clear()
        players.forEach { it.ready = false }
        allReadyAt = 0
    }

    fun contested(player: Player): Set<String> =
        contests.filterValues { player.id in it }.keys

    fun contest(player: Player, authorId: String, on: Boolean) {
        if (phase != Phase.REVIEW || authorId == player.id || byId(authorId) == null) return
        val voters = contests.getOrPut(authorId) { mutableSetOf() }
        if (on) voters += player.id else voters -= player.id
    }

    fun setReady(player: Player, on: Boolean) {
        if (phase == Phase.REVIEW) player.ready = on
    }

    /** Verdicts de la catégorie affichée, contestations en cours comprises. */
    fun verdicts(): List<Verdict> {
        val category = reviewCategory ?: return emptyList()
        val l = letter ?: return emptyList()
        val valid = mutableListOf<String>()
        val first = players.map { p ->
            val text = p.answers[category].orEmpty()
            val against = contests[p.id]?.size ?: 0
            // Majorité stricte des autres joueurs présents, l'auteur ne vote pas.
            val others = players.count { it.id != p.id && (it.connected || it.id in contests[p.id].orEmpty()) }
            val status = when {
                text.isEmpty() -> Status.EMPTY
                !Words.startsWith(text, l) -> Status.WRONG_LETTER
                against * 2 > others -> Status.REFUSED
                else -> Status.UNIQUE.also { valid += Words.key(text) }
            }
            Verdict(p.id, text, status, against)
        }
        return first.map { v ->
            if (v.status == Status.UNIQUE && valid.count { it == Words.key(v.text) } > 1) v.copy(status = Status.SHARED) else v
        }
    }

    /** Passe à la suite : catégorie, scores, manche ou fin. Hôte ou télécommande. */
    fun next(now: Long) {
        when (phase) {
            Phase.LOBBY -> start(now)
            Phase.REVIEW -> {
                verdicts().forEach { v ->
                    byId(v.playerId)?.let { it.roundPoints += v.status.points; it.score += v.status.points }
                }
                reviewIndex++
                if (reviewCategory == null) phase = Phase.SCORES else openCategory()
            }
            Phase.SCORES -> if (round >= settings.rounds) {
                phase = Phase.END
                leaderboard.addGame(players, now)
            } else nextRound(now)
            Phase.END -> toLobby()
            Phase.DRAW, Phase.WRITING, Phase.STOPPING -> Unit
        }
    }

    fun toLobby() {
        phase = Phase.LOBBY
        round = 0
        letter = null
        stopperId = null
        reviewIndex = 0
        players.forEach { it.score = 0; it.roundPoints = 0; it.answers.clear(); it.ready = false }
    }

    /** À appeler plusieurs fois par seconde. Renvoie vrai si quelque chose a changé. */
    fun tick(now: Long): Boolean {
        var changed = false
        when (phase) {
            Phase.LOBBY -> players.filter { !it.connected && now - it.lostAt > LOBBY_DROP_MS }
                .forEach { leave(it); changed = true }
            Phase.DRAW -> if (now >= deadline) {
                phase = Phase.WRITING
                deadline = now + settings.seconds * 1000L
                changed = true
            }
            Phase.WRITING, Phase.STOPPING -> {
                val present = players.filter { it.connected }
                if (now >= deadline + GRACE_MS) {
                    startReview()
                    changed = true
                } else if (phase == Phase.WRITING && now < deadline && present.isNotEmpty() && present.all { it.stuck }) {
                    deadline = now // les derniers mots tapés ont encore GRACE_MS pour arriver
                    changed = true
                }
            }
            Phase.REVIEW -> {
                val present = players.filter { it.connected }
                if (present.isEmpty() || present.any { !it.ready }) {
                    allReadyAt = 0
                } else if (allReadyAt == 0L) {
                    allReadyAt = now
                } else if (now - allReadyAt >= READY_MS) {
                    next(now)
                    changed = true
                }
            }
            Phase.SCORES, Phase.END -> Unit
        }
        val host = byId(hostId ?: "")
        if (host != null && !host.connected && now - host.lostAt > HOST_DROP_MS) {
            players.firstOrNull { it.connected }?.let { hostId = it.id; changed = true }
        }
        return changed
    }
}
