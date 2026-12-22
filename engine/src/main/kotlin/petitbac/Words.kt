package petitbac

import java.text.Normalizer

/** Comparaison des réponses : sans accents, sans majuscules, sans article. */
object Words {
    private val marks = Regex("\\p{Mn}+")
    private val article = Regex("^(?:l'|(?:le|la|les|un|une|des)\\s+)")

    fun normalize(raw: String): String =
        Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFD)
            .replace(marks, "")
            .replace("œ", "oe").replace("æ", "ae")
            .replace('’', '\'')
            .replace(Regex("\\s+"), " ")

    /** « Le Havre » passe pour H comme pour L : en cas d'abus, la table conteste. */
    fun startsWith(raw: String, letter: Char): Boolean {
        val wanted = letter.lowercaseChar()
        val word = normalize(raw)
        return listOf(word, word.replace(article, ""))
            .any { w -> w.firstOrNull { it.isLetterOrDigit() } == wanted }
    }

    /** Deux réponses de même clé sont des doublons (« Tomates » = « une tomate »). */
    fun key(raw: String): String {
        val compact = normalize(raw).replace(article, "").filter { it.isLetterOrDigit() }
        return if (compact.length > 3) compact.trimEnd('s', 'x') else compact
    }
}
