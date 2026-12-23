package petitbac

import kotlin.random.Random
import kotlin.test.*

class WordsTest {
    @Test fun `accents, majuscules et articles`() {
        assertTrue(Words.startsWith("Éléphant", 'E'))
        assertTrue(Words.startsWith("l’Italie", 'I'))
        assertTrue(Words.startsWith("Le Havre", 'H'))
        assertTrue(Words.startsWith("œuf", 'O'))
        assertFalse(Words.startsWith("Banane", 'A'))
        assertFalse(Words.startsWith("   ", 'A'))
        assertFalse(Words.startsWith("Lama", 'M'), "« la » collé n'est pas un article")
    }

    @Test fun doublons() {
        assertEquals(Words.key("Tomates"), Words.key("une tomate"))
        assertEquals(Words.key("Pays-Bas"), Words.key("pays bas"))
        assertNotEquals(Words.key("Paris"), Words.key("Parme"))
    }
}

class GameTest {
    private val cats = listOf("Prénom", "Animal", "Objet")
    private val names = listOf("Ana", "Bob", "Cid", "Dee", "Eve", "Flo", "Gus", "Hal", "Ida", "Jo")

    private fun game(n: Int = 3, settings: Settings = Settings(rounds = 2, categories = cats)) =
        Game(Random(1)).apply {
            repeat(n) { join(names[it], it, "t$it") }
            configure(settings)
        }

    /** Lance la partie et s'arrête en phase d'écriture ; renvoie l'heure. */
    private fun Game.toWriting(from: Long = 0): Long {
        if (phase == Phase.LOBBY) start(from)
        val t = from + Game.DRAW_MS
        tick(t)
        assertEquals(Phase.WRITING, phase)
        return t
    }

    private fun Game.fill(p: Player, suffix: String = p.id) =
        cats.forEach { answer(p, round, it, "$letter$suffix") }

    private fun Game.toReview(now: Long): Long {
        val t = maxOf(deadline, now) + Game.GRACE_MS
        tick(t)
        assertEquals(Phase.REVIEW, phase)
        return t
    }

    private fun Game.status(p: Player) = verdicts().first { it.playerId == p.id }.status

    @Test fun `il faut deux joueurs, dix au maximum`() {
        assertFailsWith<RuleError> { game(1).start(0) }
        assertFailsWith<RuleError> { game(10).join("Zoé", 0, "z") }
    }

    @Test fun `prénom pris et avatar pris`() {
        val g = game(2)
        assertFailsWith<RuleError> { g.join("ana", 5, "x") }
        assertEquals(2, g.join("Cid", 0, "x").avatar)
    }

    @Test fun `un joueur déconnecté reprend sa place par son prénom`() {
        val g = game(2)
        val ana = g.players[0].also { it.score = 30 }
        g.setConnected(ana, false, 0)
        assertSame(ana, g.join("ANA", 7, "nouveau"))
        assertTrue(ana.connected)
    }

    @Test fun `réglages refusés`() {
        val g = game()
        assertFailsWith<RuleError> { g.configure(Settings(categories = listOf("A", "a ", "B"))) }
        assertFailsWith<RuleError> { g.configure(Settings(categories = (1..9).map { "C$it" })) }
        assertFailsWith<RuleError> { g.configure(Settings(rounds = 0)) }
        g.start(0)
        assertFailsWith<RuleError> { g.configure(Settings()) }
    }

    @Test fun `stop exige toutes les cases, avec la bonne lettre`() {
        val g = game()
        val t = g.toWriting()
        val p = g.players[0]
        assertFailsWith<RuleError> { g.stop(p, t) }
        g.fill(p)
        g.answer(p, g.round, "Objet", "1truc")
        assertFailsWith<RuleError> { g.stop(p, t) }
        g.fill(p)
        g.stop(p, t)
        assertEquals(Phase.STOPPING, g.phase)
        assertEquals(t + Game.STOP_MS, g.deadline)
        g.answer(g.players[1], g.round, "Objet", "${g.letter}x")
        assertEquals(1, g.filled(g.players[1]), "les autres peuvent encore écrire")
    }

    @Test fun `le stop ne rallonge pas la manche`() {
        val g = game()
        g.toWriting()
        g.fill(g.players[0])
        val end = g.deadline
        g.stop(g.players[0], end - 2000)
        assertEquals(end, g.deadline)
    }

    @Test fun `le temps écoulé lance la correction, les réponses tardives sont ignorées`() {
        val g = game()
        val t = g.toWriting()
        g.toReview(t)
        g.fill(g.players[0])
        assertEquals(Status.EMPTY, g.status(g.players[0]))
    }

    @Test fun `une réponse d'une autre manche est ignorée`() {
        val g = game()
        g.toWriting()
        g.answer(g.players[0], g.round - 1, "Objet", "${g.letter}x")
        assertEquals(0, g.filled(g.players[0]))
    }

    @Test fun `unique 10, doublon 5, vide et mauvaise lettre 0`() {
        val g = game(5)
        val t = g.toWriting()
        val (a, b, c, d) = g.players
        val l = g.letter!!
        g.answer(a, 1, "Prénom", "${l}abcd")
        g.answer(b, 1, "Prénom", "${l.lowercaseChar()}abcds")
        g.answer(c, 1, "Prénom", "${l}autre")
        g.answer(d, 1, "Prénom", "1zut")
        g.toReview(t)
        assertEquals(
            listOf(Status.SHARED, Status.SHARED, Status.UNIQUE, Status.WRONG_LETTER, Status.EMPTY),
            g.verdicts().map { it.status },
        )
        g.next(t)
        assertEquals(listOf(5, 5, 10, 0, 0), g.players.map { it.score })
    }

    @Test fun `contestation à la majorité stricte des autres`() {
        val g = game(5)
        val t = g.toWriting()
        val (a, b, c, d) = g.players
        g.fill(a)
        g.toReview(t)
        g.contest(a, a.id, true)
        g.contest(b, a.id, true)
        g.contest(c, a.id, true)
        assertEquals(Status.UNIQUE, g.status(a), "2 sur 4 : égalité, accordé")
        g.contest(d, a.id, true)
        assertEquals(Status.REFUSED, g.status(a))
        g.contest(d, a.id, false)
        assertEquals(Status.UNIQUE, g.status(a))
    }

    @Test fun `un doublon redevient unique si l'autre est refusé`() {
        // Trois joueurs : les deux autres contestent Ana, qui a le même mot que Bob.
        val g = game(3)
        val t = g.toWriting()
        val (a, b, c) = g.players
        g.fill(a, "mot"); g.fill(b, "mot")
        g.toReview(t)
        assertEquals(Status.SHARED, g.status(b))
        g.contest(b, a.id, true); g.contest(c, a.id, true)
        assertEquals(Status.UNIQUE, g.status(b))
    }

    @Test fun `tout le monde prêt fait avancer, les absents ne bloquent pas`() {
        val g = game(3)
        var t = g.toReview(g.toWriting())
        g.setReady(g.players[0], true)
        g.tick(t)
        g.setReady(g.players[1], true)
        g.setConnected(g.players[2], false, t)
        g.tick(t)
        assertEquals(0, g.reviewIndex)
        t += Game.READY_MS
        g.tick(t)
        assertEquals(1, g.reviewIndex)
        assertTrue(g.players.none { it.ready })
    }

    @Test fun `partie complète de 2 à 10 joueurs`() {
        for (n in 2..10) {
            val g = game(n)
            var t = 0L
            val letters = mutableSetOf<Char>()
            repeat(2) {
                t = g.toWriting(t)
                letters += g.letter!!
                g.players.forEach { g.fill(it) }
                g.stop(g.players.last(), t)
                t = g.toReview(t)
                repeat(cats.size) { g.next(t) }
                assertEquals(Phase.SCORES, g.phase)
                g.next(t)
            }
            assertEquals(Phase.END, g.phase)
            assertEquals(2, letters.size, "pas deux fois la même lettre")
            assertTrue(g.players.all { it.score == 60 })
            g.next(t)
            assertEquals(Phase.LOBBY, g.phase)
        }
    }

    @Test fun `lettres corsées seulement si demandées, et jamais deux fois avant épuisement`() {
        fun letters(hard: Boolean, count: Int): List<Char> {
            val g = game(2, Settings(rounds = 1, hardLetters = hard, categories = cats))
            return List(count) { g.start(0); g.letter!!.also { g.toLobby() } }
        }
        assertEquals(Letters.easy.toSet(), letters(false, Letters.easy.size).toSet())
        assertEquals(26, letters(true, 26).toSet().size)
    }

    @Test fun `jamais deux fois la même lettre dans une partie, même après plusieurs parties`() {
        for (hard in listOf(false, true)) {
            val g = game(2, Settings(rounds = 10, hardLetters = hard, categories = cats))
            var t = 0L
            repeat(30) {
                g.start(t)
                val letters = mutableListOf<Char>()
                repeat(10) {
                    letters += g.letter!!
                    t = g.toReview(g.toWriting(t))
                    repeat(cats.size + 1) { g.next(t) }
                }
                assertEquals(10, letters.toSet().size, "$letters")
                g.next(t)
            }
        }
    }

    @Test fun `la manche s'arrête quand tous les présents sont bloqués`() {
        val g = game(3)
        val t = g.toWriting()
        val (a, b, c) = g.players
        g.setStuck(a, true); g.setStuck(b, true)
        g.tick(t + 1000)
        assertEquals(Phase.WRITING, g.phase)
        g.setStuck(a, false)
        g.setConnected(c, false, t)
        g.tick(t + 2000)
        assertTrue(g.deadline > t + 2000, "Ana a trouvé une idée, on continue")
        g.setStuck(a, true)
        g.tick(t + 3000)
        g.answer(b, 1, "Objet", "${g.letter}dernier")
        g.tick(t + 3000 + Game.GRACE_MS)
        assertEquals(Phase.REVIEW, g.phase)
        assertEquals(1, g.filled(b))
        repeat(cats.size + 1) { g.next(t + 4000) }
        assertTrue(g.players.none { it.stuck }, "remis à zéro à la manche suivante")
    }

    @Test fun `l'hôte change s'il disparaît, le salon oublie les absents`() {
        val g = game(3)
        g.setConnected(g.players[0], false, 0)
        g.tick(Game.HOST_DROP_MS)
        assertEquals("p1", g.hostId)
        g.tick(Game.HOST_DROP_MS + 1)
        assertEquals("p2", g.hostId)
        g.tick(Game.LOBBY_DROP_MS + 1)
        assertEquals(listOf("p2", "p3"), g.players.map { it.id })
    }
}
