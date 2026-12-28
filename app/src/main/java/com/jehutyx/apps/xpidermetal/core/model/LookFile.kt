package com.jehutyx.apps.xpidermetal.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import java.util.UUID

/** One build in a JSON file, with everything that it has, so that it can be shared and loaded in another phone. */
@Serializable
data class LookFile(val app: String = APP, val version: Int = 1, val name: String = "", val look: Look) {
    companion object {
        private const val APP = "XpiderMetal"
        const val MAX_NAME = 40
        const val MAX_BYTES = 64 * 1024
        private const val OPAQUE = 0xFF000000L

        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            // The whole look is in the file, or it would change if the usual one does
            encodeDefaults = true
            prettyPrint = true
        }

        fun write(name: String, look: Look): String = json.encodeToString(serializer(), LookFile(name = name, look = look.normalized()))

        /** Null if it isn't one of these files. */
        fun read(text: String): LookFile? = runCatching {
            val all = json.parseToJsonElement(text.removePrefix("\uFEFF")) as JsonObject
            // Every field has a usual value, so any other file with a look would seem to be one
            if ((all["look"] as? JsonObject)?.containsKey("theme") != true) return null
            val file = json.decodeFromJsonElement(serializer(), all)
            file.copy(name = file.name.filterNot { it.isISOControl() }.trim().take(MAX_NAME).trim(), look = file.look.withSafePalette().normalized())
        }.getOrNull()

        /** The files may have been written by hand, and a color that can be seen through breaks the screens. */
        private fun Look.withSafePalette() = copy(
            palette = palette?.run {
                copy(
                    name = name.filterNot { it.isISOControl() }.take(MAX_NAME), primaryArgb = opaque(primaryArgb), secondaryArgb = opaque(secondaryArgb),
                    backgroundArgb = opaque(backgroundArgb), surfaceArgb = opaque(surfaceArgb)
                )
            }
        )

        private fun opaque(argb: Long) = (argb and 0xFFFFFFL) or OPAQUE

        fun fileName(name: String): String =
            "XpiderMetal - ${name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim(' ', '.').ifEmpty { "build" }}.json"

        /** The [files] as builds of the user, without those that are already in [here]. A name that is taken gets a number. */
        fun newBuilds(files: List<LookFile>, here: List<OwnBuild>, unnamed: String): List<OwnBuild> {
            val all = here.toMutableList()
            for (file in files) {
                val name = file.name.ifEmpty { unnamed }
                if (all.any { it.look.normalized() == file.look && (it.name == name || it.name.matches(Regex(Regex.escape(name) + " \\(\\d+\\)"))) }) continue
                val free = generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name ($it)" }.first { wanted -> all.none { it.name == wanted } }
                all += OwnBuild(UUID.randomUUID().toString(), free, file.look)
            }
            return all.drop(here.size)
        }
    }
}
