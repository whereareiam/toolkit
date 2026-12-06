package me.whereareiam.toolkit.shipshape.rule.translations

import groovy.json.JsonException
import groovy.json.JsonSlurper
import java.io.File

/**
 * A file of words in one language, `lang/en_us.json`: an object of keys, each with the words it is said by. A value
 * that is not text is read as its text.
 */
internal class LangFile private constructor(
	/** The file by its path from the root project's folder, with `/` between its parts. */
	val path: String,
	/** Each key with its words, in the order the file writes them; `null` where the file is no object of keys. */
	val words: Map<String, String>?,
	private val lines: List<String>,
) {
	/** The line [key] is written on, counted from 1; `null` where no line writes it. */
	fun lineOf(key: String): Int? {
		val written = Regex("\"${Regex.escape(key)}\"\\s*:")
		val index = lines.indexOfFirst(written::containsMatchIn)

		return if (index < 0) null else index + 1
	}

	companion object {
		/** Reads [file], whose path is taken from [root]. */
		fun read(file: File, root: File): LangFile {
			val text = file.readText()

			return LangFile(file.relativeTo(root).invariantSeparatorsPath, parse(text), text.lines())
		}

		private fun parse(text: String): Map<String, String>? {
			val parsed = try {
				JsonSlurper().parseText(text)
			} catch (_: JsonException) {
				return null
			}
			if (parsed !is Map<*, *>) return null

			return parsed.entries.associate { (key, value) -> key.toString() to value.toString() }
		}
	}
}
