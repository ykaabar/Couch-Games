package petitbac

data class Record(
    val name: String,
    val avatar: Int,
    val games: Int,
    val wins: Int,
    val points: Int,
    val lastPlayed: Long,
)

/** Le classement général, d'une soirée à l'autre. Un prénom = un joueur. */
class Leaderboard(initial: List<Record> = emptyList(), private val onChange: (List<Record>) -> Unit = {}) {
    private val byName = initial.associateBy { Words.normalize(it.name) }.toMutableMap()

    /** Du meilleur au moins bon : victoires, puis total de points. */
    val ranking: List<Record>
        get() = byName.values.sortedWith(compareByDescending<Record> { it.wins }.thenByDescending { it.points }.thenBy { it.name })

    fun rankOf(record: Record) =
        1 + byName.values.count { it.wins > record.wins || (it.wins == record.wins && it.points > record.points) }

    /** Enregistre une partie terminée. Les ex æquo gagnent tous, sauf si personne n'a marqué. */
    fun addGame(players: List<Player>, now: Long) {
        // Quelqu'un parti sans avoir marqué n'a pas vraiment joué.
        val present = players.filter { it.connected || it.score > 0 }
        val best = present.maxOfOrNull { it.score } ?: return
        if (best == 0) return
        present.forEach { p ->
            val key = Words.normalize(p.name)
            val old = byName[key]
            byName[key] = Record(
                name = p.name,
                avatar = p.avatar,
                games = (old?.games ?: 0) + 1,
                wins = (old?.wins ?: 0) + if (p.score == best) 1 else 0,
                points = (old?.points ?: 0) + p.score,
                lastPlayed = now,
            )
        }
        onChange(ranking)
    }

    fun remove(name: String) {
        if (byName.remove(Words.normalize(name)) != null) onChange(ranking)
    }
}
