package petitbac

import kotlin.test.*

class LeaderboardTest {
    private fun p(name: String, score: Int, connected: Boolean = true) =
        Player(name, name, name, 0).also { it.score = score; it.connected = connected }

    @Test fun `cumule par prénom, sans tenir compte des accents ni des majuscules`() {
        val l = Leaderboard()
        l.addGame(listOf(p("Zoé", 30), p("Léo", 50)), 1)
        l.addGame(listOf(p("zoe", 60), p("Léo", 10)), 2)
        assertEquals(listOf(Record("zoe", 0, 2, 1, 90, 2), Record("Léo", 0, 2, 1, 60, 2)), l.ranking)
    }

    @Test fun `ex æquo, absents et parties à zéro`() {
        val l = Leaderboard()
        l.addGame(listOf(p("Ana", 0), p("Bob", 0)), 1)
        assertTrue(l.ranking.isEmpty(), "personne n'a marqué : rien à retenir")
        l.addGame(listOf(p("Ana", 20), p("Bob", 20), p("Cid", 0, connected = false), p("Dee", 5, connected = false)), 1)
        assertEquals(listOf("Ana" to 1, "Bob" to 1, "Dee" to 0), l.ranking.map { it.name to it.wins })
        assertEquals(listOf(1, 1, 3), l.ranking.map(l::rankOf))
    }
}
