package petitbac

class RuleError(message: String) : Exception(message)

data class Settings(
    val rounds: Int = 5,
    val seconds: Int = 120,
    val hardLetters: Boolean = false,
    val categories: List<String> = Categories.default,
) {
    /** Remet la config au propre, ou refuse avec un message affichable. */
    fun checked(): Settings {
        if (rounds !in 1..10) throw RuleError("Choisis entre 1 et 10 manches.")
        if (seconds !in 30..300) throw RuleError("Choisis un temps entre 30 secondes et 5 minutes.")
        val clean = categories.map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }
            .distinctBy { Words.normalize(it) }
        if (clean.any { it.length > Categories.MAX_LENGTH }) {
            throw RuleError("Raccourcis la catégorie : ${Categories.MAX_LENGTH} caractères maximum.")
        }
        if (clean.size < Categories.MIN) throw RuleError("Garde au moins ${Categories.MIN} catégories.")
        if (clean.size > Categories.MAX) throw RuleError("${Categories.MAX} catégories maximum : retires-en une d'abord.")
        return copy(categories = clean)
    }
}

object Categories {
    const val MIN = 3
    const val MAX = 8
    const val MAX_LENGTH = 28

    val default = listOf("Prénom", "Animal", "Pays ou ville", "Métier", "Fruit ou légume", "Objet")

    val library = default + listOf(
        "Plat ou dessert", "Boisson", "Célébrité", "Film ou série", "Chanson", "Sport",
        "Marque", "Vêtement", "Personnage de fiction", "Partie du corps", "Fleur ou arbre",
        "Moyen de transport", "Dans la cuisine", "Dans la salle de bain", "Ça fait peur",
        "Ça fait du bruit", "Cadeau pourri", "Excuse pour être en retard", "À la plage",
        "À ne pas dire à table",
    )
}

object Letters {
    val easy = "ABCDEFGHIJLMNOPRSTV".toList()
    val hard = "KQUWXYZ".toList()
}
