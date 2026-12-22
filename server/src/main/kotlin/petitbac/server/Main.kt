package petitbac.server

/** Lancement sur PC, pour jouer ou développer sans Fire Stick. */
fun main() {
    val server = PetitBacServer()
    server.start()
    println("Télé       : http://localhost:${server.port}/tv")
    println("Téléphones : http://${lanAddress() ?: "localhost"}:${server.port}")
    Thread.currentThread().join()
}
