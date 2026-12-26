package com.jehutyx.apps.xpidermetal.core.util

/** What the user writes about when a song matters. */
enum class VisTheme { LOVE, FAMILY, FRIENDSHIP, LOSS, STRENGTH, MEMORIES, FREEDOM }

/**
 * What the comments of the Very Important Songs tell, read in the phone by looking for words in Spanish and English.
 * @property moods what each commented song makes the user feel, by the id of the song. Not there if its words tell nothing
 * @property themes in how many comments each one appears
 */
class VisComments private constructor(
    val count: Int,
    val moods: Map<Long, MoodProfile>,
    val themes: Map<VisTheme, Int>
) {
    /** Those that appear the most, the first one more than the others. */
    val topThemes: List<VisTheme> get() = themes.entries.sortedByDescending { it.value }.take(2).map { it.key }

    companion object {
        /** Those that end with `*` are the beginning of a word, and those of several words go together. */
        private val moodWords: Map<Mood, List<String>> = mapOf(
            Mood.RAGE to "rabia furia* furios* enoj* odio odia* coraje grit* rage anger angry hate* fury furious scream*",
            Mood.EPIC to "epic* leyenda* batalla* glor* heroe* heroic* victoria* grandios* legend* battle* hero victor* brave*",
            Mood.ENERGY to "energi* fuerza* motiva* entren* gimnasio gym adrenalin* animo energ* power* motivat* workout* strength",
            Mood.DARK to "oscur* sombr* miedo* vacio ansiedad angustia* dark* shadow* fear* empty emptiness anxi*",
            Mood.MELANCHOLY to "trist* llor* extran* dolor* duele* soledad nostalg* melancol* sad sadness cry cried crying tears pain* lonel* i_miss",
            Mood.CALM to "calma* tranquil* paz relaj* seren* respir* descans* calm* peace* relax* breath*",
            Mood.PARTY to "fiesta* bail* divert* divirt* risa* reir* alegr* feliz felic* party parties danc* fun laugh* happy happi* joy"
        ).mapValues { it.value.split(' ') }

        private val themeWords: Map<VisTheme, List<String>> = mapOf(
            VisTheme.LOVE to "amor amores enamor* novio novia novios espos* beso* pareja te_quiero te_amo love loved loves lover boyfriend " +
                "girlfriend wife husband kiss* wedding boda",
            // "Padre" alone also means that something is great
            VisTheme.FAMILY to "mama mami papa papi mis_padres mi_padre mi_madre herman* abuel* hijo hija hijos hijas familia* mi_tio mi_tia " +
                "mom mother dad father parents brother* sister* grandma grandpa grandmother grandfather my_son daughter* family",
            VisTheme.FRIENDSHIP to "amigo amiga amigos amigas amistad* cuate* compas friend*",
            VisTheme.LOSS to "murio murieron fallec* muerte perdi perdimos perdida* adios despedi* luto duelo funeral* ausencia* ya_no_esta died " +
                "death passed_away grief mourn* goodbye loss lost",
            VisTheme.STRENGTH to "superar* supere supero superacion fuerza* salir_adelante sali_adelante luch* sobreviv* aguant* me_ayud* " +
                "depresi* ansiedad strong* strength overcom* overcame surviv* fight* depress* helped heal*",
            VisTheme.MEMORIES to "recuerd* recordar* memor* infancia ninez juventud adolescen* escuela secundaria prepa preparatoria " +
                "universidad cuando_era nostalg* hace_anos remember* remind* childhood school youth teen* when_i_was years_ago",
            VisTheme.FREEDOM to "libertad libre libres liber* viaj* carretera* escap* volar free freedom travel* trip trips road*"
        ).mapValues { it.value.split(' ') }

        private val negations = setOf("no", "not", "nunca", "never", "sin", "without", "ni", "dont", "doesnt", "didnt", "isnt", "nor", "tampoco")
        private val WORD = Regex("""[\p{L}\p{N}]+""")
        private val APOSTROPHES = Regex("['’`]")

        val NONE = VisComments(0, emptyMap(), emptyMap())

        /** @param comments by the id of their song */
        fun of(comments: Map<Long, String>): VisComments {
            val written = comments.filterValues { it.isNotBlank() }.mapValues { wordsOf(it.value) }
            return VisComments(
                count = written.size,
                moods = written.mapNotNull { (id, words) ->
                    MoodProfile.of(moodWords.mapValues { (_, wanted) -> wanted.sumOf { count(words, it) }.toFloat() })?.let { id to it }
                }.toMap(),
                themes = themeWords.mapValues { (_, wanted) -> written.values.count { words -> wanted.any { count(words, it) > 0 } } }
                    .filterValues { it > 0 }
            )
        }

        private fun wordsOf(text: String): List<String> =
            WORD.findAll(MetalQueryNormalizer.foldDiacritics(text).lowercase().replace(APOSTROPHES, "")).map { it.value }.toList()

        /** Not where it is denied shortly before, as in "I'm not sad". */
        private fun count(words: List<String>, wanted: String): Int {
            val parts = wanted.split('_')
            return (0..words.size - parts.size).count { start ->
                parts.indices.all { fits(words[start + it], parts[it]) } &&
                    (maxOf(0, start - 2) until start).none { words[it] in negations }
            }
        }

        private fun fits(word: String, wanted: String) =
            if (wanted.endsWith('*')) word.startsWith(wanted.dropLast(1)) else word == wanted
    }
}
