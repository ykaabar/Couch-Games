package petitbac.server

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import petitbac.Game
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket

/** Le serveur embarqué : pages de la télé et du téléphone, plus le WebSocket. */
class PetitBacServer(leaderboardFile: File, wantedPort: Int = DEFAULT_PORT) {
    companion object { const val DEFAULT_PORT = 8765 }

    val port = (wantedPort until wantedPort + 20).first(::isFree)
    private val room = Room(Game(leaderboard = LeaderboardFile.open(leaderboardFile)))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val engine = embeddedServer(CIO, port = port, host = "0.0.0.0") { routes() }

    fun start() {
        engine.start(wait = false)
        scope.launch {
            while (isActive) { room.tick(); delay(100) }
        }
        scope.launch(Dispatchers.IO) {
            // Relu régulièrement : le Wi-Fi peut arriver après le lancement.
            while (isActive) {
                room.url = lanAddress()?.let { "http://$it:$port" }
                delay(5_000)
            }
        }
    }

    fun stop() {
        scope.cancel()
        engine.stop(200, 500)
    }

    private fun Application.routes() {
        install(WebSockets) {
            pingPeriodMillis = 5_000
            timeoutMillis = 15_000
            maxFrameSize = 16_384
        }
        routing {
            get("/") { call.asset("play.html") }
            get("/tv") { call.asset("tv.html") }
            get("/qr.svg") {
                val url = room.url ?: return@get call.respond(HttpStatusCode.NotFound)
                call.respondText(qrSvg(url), ContentType.Image.SVG)
            }
            get("/assets/{path...}") { call.asset(call.parameters.getAll("path").orEmpty().joinToString("/")) }
            webSocket("/ws") {
                // Chaque état est complet : si un téléphone traîne, on jette les vieux.
                val outbox = Channel<String>(64, BufferOverflow.DROP_OLDEST)
                val client = Client { outbox.trySend(it) }
                val writer = launch { for (m in outbox) send(Frame.Text(m)) }
                room.connect(client)
                try {
                    for (frame in incoming) if (frame is Frame.Text) room.receive(client, frame.readText())
                } finally {
                    room.disconnect(client)
                    writer.cancel()
                }
            }
        }
    }

    private suspend fun ApplicationCall.asset(path: String) {
        val type = when (path.substringAfterLast('.')) {
            "html" -> ContentType.Text.Html.withCharset(Charsets.UTF_8)
            "css" -> ContentType.Text.CSS.withCharset(Charsets.UTF_8)
            "js" -> ContentType.Text.JavaScript.withCharset(Charsets.UTF_8)
            "woff2" -> ContentType("font", "woff2")
            else -> null
        }
        val bytes = if (type == null || ".." in path) null else withContext(Dispatchers.IO) {
            PetitBacServer::class.java.classLoader!!.getResourceAsStream("web/$path")?.use { it.readBytes() }
        }
        if (bytes == null) return respond(HttpStatusCode.NotFound)
        response.header(HttpHeaders.CacheControl, if (path.endsWith("woff2")) "max-age=604800" else "no-cache")
        respondBytes(bytes, type)
    }
}

private fun isFree(port: Int) = try { ServerSocket(port).close(); true } catch (e: java.io.IOException) { false }

/** L'adresse de la box vers la télé, en évitant VPN et réseaux virtuels. */
fun lanAddress(): String? = try {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
        .filterNot { n -> listOf("docker", "veth", "br-", "virbr", "vmnet", "vbox", "p2p", "tun").any { n.name.startsWith(it) } }
        .sortedByDescending { n -> listOf("wl", "eth", "en").any { n.name.startsWith(it) } }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .filter { !it.isLinkLocalAddress }
        .let { all -> all.firstOrNull { it.isSiteLocalAddress } ?: all.firstOrNull() }
        ?.hostAddress
} catch (e: java.net.SocketException) { null }

fun qrSvg(text: String): String {
    val m = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.MARGIN to 2, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
    )
    val path = StringBuilder()
    for (y in 0 until m.height) for (x in 0 until m.width) if (m[x, y]) path.append("M$x ${y}h1v1h-1z")
    return """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${m.width} ${m.height}" shape-rendering="crispEdges"><path fill="#fff" d="M0 0h${m.width}v${m.height}H0z"/><path fill="#1B2559" d="$path"/></svg>"""
}
