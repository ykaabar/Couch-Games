package petitbac.server

import java.io.File

/** Lancement sur PC, pour jouer ou développer sans Fire Stick. */
fun main() {
    val scores = System.getenv("PETITBAC_SCORES") ?: "${System.getProperty("user.home")}/.petit-bac/classement.json"
    val server = PetitBacServer(File(scores), System.getenv("PETITBAC_PORT")?.toIntOrNull() ?: PetitBacServer.DEFAULT_PORT)
    server.start()
    println("Télé       : http://localhost:${server.port}/tv")
    println("Téléphones : http://${lanAddress() ?: "localhost"}:${server.port}")
    Thread.currentThread().join()
}
