package petitbac.server

import kotlinx.serialization.json.*
import petitbac.Game
import kotlin.random.Random
import kotlin.test.*

class RoomTest {
    private var now = 0L
    private val room = Room(Game(Random(3))) { now }

    private inner class Screen {
        val inbox = mutableListOf<String>()
        val client = Client { inbox += it }.also { room.connect(it) }
        fun say(json: String) = room.receive(client, json)
        val state get() = Json.parseToJsonElement(inbox.last { "\"type\":\"state\"" in it }).jsonObject
        val phase get() = state["phase"]!!.jsonPrimitive.content
        val letter get() = state["letter"]!!.jsonPrimitive.contentOrNull
        val token get() = state["you"]!!.jsonObject["token"]!!.jsonPrimitive.content
    }

    private fun tv() = Screen().apply { say("""{"type":"hello","role":"tv"}""") }
    private fun phone(name: String) = Screen().apply {
        say("""{"type":"hello","role":"phone"}""")
        say("""{"type":"join","name":"$name","avatar":0}""")
    }
    private fun Screen.write(word: String) =
        say("""{"type":"answers","round":1,"answers":{"Animal":"$letter$word"}}""")

    @Test fun `aucune réponse ni lettre ne fuit avant la correction`() {
        val tv = tv(); val a = phone("Ana"); val b = phone("Bob")
        tv.say("""{"type":"ok"}""")
        assertEquals("DRAW", tv.phase)
        assertNotNull(tv.letter)
        assertNull(a.letter)
        now += Game.DRAW_MS; room.tick()
        a.write("secretana"); b.write("secretbob")
        assertEquals(1, tv.state["players"]!!.jsonArray[0].jsonObject["filled"]!!.jsonPrimitive.int)
        assertTrue(tv.inbox.none { "secret" in it })
        assertTrue(b.inbox.none { "secretana" in it })
        assertTrue(a.inbox.none { "secretbob" in it })
        now += 200_000; room.tick()
        assertEquals("REVIEW", tv.phase)
        tv.say("""{"type":"ok"}""")
        assertTrue("secretana" in tv.inbox.last() && "secretbob" in tv.inbox.last())
        // Les jetons de reconnexion ne sortent jamais du téléphone concerné.
        val token = a.token
        assertTrue((tv.inbox + b.inbox).none { token in it })
    }

    @Test fun `un téléphone rechargé retrouve sa place et ses réponses`() {
        val tv = tv(); val a = phone("Ana"); phone("Bob")
        tv.say("""{"type":"ok"}""")
        now += Game.DRAW_MS; room.tick()
        a.write("mot")
        val token = a.token
        room.disconnect(a.client)
        val again = Screen().apply { say("""{"type":"hello","role":"phone","token":"$token"}""") }
        val you = again.state["you"]!!.jsonObject
        assertEquals("p1", you["id"]!!.jsonPrimitive.content)
        assertTrue("mot" in you["answers"].toString())
    }

    @Test fun `seul l'hôte règle et avance, un double appui ne saute rien`() {
        val a = phone("Ana"); val b = phone("Bob")
        b.say("""{"type":"settings","rounds":1}""")
        b.say("""{"type":"next","phase":"LOBBY"}""")
        assertEquals("LOBBY", a.phase)
        a.say("""{"type":"settings","rounds":1}""")
        assertEquals(1, a.state["settings"]!!.jsonObject["rounds"]!!.jsonPrimitive.int)
        a.say("""{"type":"next","phase":"LOBBY"}""")
        now += Game.DRAW_MS; room.tick()
        now += 200_000; room.tick()
        repeat(2) { a.say("""{"type":"next","phase":"REVIEW","index":0}""") }
        assertEquals(1, a.state["review"]!!.jsonObject["index"]!!.jsonPrimitive.int)
        for (i in 1..5) a.say("""{"type":"next","phase":"REVIEW","index":$i}""")
        assertEquals("SCORES", a.phase)
        a.say("""{"type":"next","phase":"SCORES"}""")
        assertEquals("END", a.phase)
        a.say("""{"type":"next","phase":"END"}""")
        assertEquals("LOBBY", a.phase)
    }

    @Test fun `classement proposé avant de rejoindre, modifiable par l'hôte seul`() {
        val a = phone("Ana"); val b = phone("Bob")
        a.say("""{"type":"settings","rounds":1}""")
        a.say("""{"type":"next","phase":"LOBBY"}""")
        now += Game.DRAW_MS; room.tick(); a.write("mot")
        now += 200_000; room.tick()
        for (i in 0..5) a.say("""{"type":"next","phase":"REVIEW","index":$i}""")
        val late = Screen().apply { say("""{"type":"hello","role":"phone"}""") }
        assertEquals(0, late.state["leaderboard"]!!.jsonArray.size)
        a.say("""{"type":"next","phase":"SCORES"}""")
        val top = late.state["leaderboard"]!!.jsonArray
        assertEquals("Ana", top[0].jsonObject["name"]!!.jsonPrimitive.content)
        assertEquals(1, top[0].jsonObject["wins"]!!.jsonPrimitive.int)
        a.say("""{"type":"next","phase":"END"}""")
        b.say("""{"type":"forget","name":"Ana"}""")
        assertEquals(2, a.state["leaderboard"]!!.jsonArray.size)
        a.say("""{"type":"forget","name":"bob"}""")
        assertEquals(1, a.state["leaderboard"]!!.jsonArray.size)
    }

    @Test fun `le classement survit au redémarrage et à un fichier abîmé`() {
        val dir = java.nio.file.Files.createTempDirectory("petitbac").toFile()
        val file = java.io.File(dir, "sous/classement.json")
        val zoe = petitbac.Player("p1", "t", "Zoé \"la reine\"", 3).apply { score = 40 }
        repeat(2) { LeaderboardFile.open(file).addGame(listOf(zoe), 5L) }
        assertEquals(listOf(petitbac.Record("Zoé \"la reine\"", 3, 2, 2, 80, 5L)), LeaderboardFile.open(file).ranking)
        file.writeText("[{oups")
        assertTrue(LeaderboardFile.open(file).ranking.isEmpty())
        assertTrue(java.io.File(file.path + ".abime").exists())
        dir.deleteRecursively()
    }

    @Test fun `les messages foireux n'arrêtent pas le salon`() {
        val a = phone("Ana")
        listOf("", "coucou", "[]", "{}", """{"type":[]}""", """{"type":"answers","round":1,"answers":3}""", """{"type":"contest"}""")
            .forEach { a.say(it) }
        assertEquals("LOBBY", phone("Bob").phase)
    }
}
