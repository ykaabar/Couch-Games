package petitbac.server

import kotlinx.serialization.json.*
import petitbac.Leaderboard
import petitbac.Record
import java.io.File
import java.io.IOException

/** Le classement, rangé dans un petit fichier JSON relu au démarrage. */
object LeaderboardFile {
    fun open(file: File): Leaderboard = Leaderboard(read(file)) { write(file, it) }

    private fun read(file: File): List<Record> {
        if (!file.exists()) return emptyList()
        return try {
            Json.parseToJsonElement(file.readText()).jsonArray.map { it.jsonObject }.map { o ->
                fun int(key: String) = o.getValue(key).jsonPrimitive.int
                Record(
                    o.getValue("name").jsonPrimitive.content, int("avatar").coerceIn(0, petitbac.Game.AVATARS - 1),
                    int("games"), int("wins"), int("points"), o.getValue("lastPlayed").jsonPrimitive.long,
                )
            }
        } catch (e: Exception) {
            // Fichier abîmé : on le met de côté plutôt que de l'écraser ou de planter.
            file.renameTo(File(file.path + ".abime"))
            emptyList()
        }
    }

    private fun write(file: File, records: List<Record>) {
        val json = buildJsonArray {
            records.forEach { r ->
                addJsonObject {
                    put("name", r.name); put("avatar", r.avatar); put("games", r.games)
                    put("wins", r.wins); put("points", r.points); put("lastPlayed", r.lastPlayed)
                }
            }
        }
        try {
            file.absoluteFile.parentFile?.mkdirs()
            // Écriture à côté puis échange : une coupure de courant ne casse rien.
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        } catch (e: IOException) {
            System.err.println("Classement non enregistré : ${e.message}") // la partie continue
        }
    }
}
