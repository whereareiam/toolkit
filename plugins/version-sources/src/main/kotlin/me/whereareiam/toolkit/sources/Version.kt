package me.whereareiam.toolkit.sources

import java.io.File

/**
 * A version a directory is named after, such as `1.21.11`, ordered number by number: `1.21.4` is older than `1.21.11`.
 */
internal class Version private constructor(private val numbers: List<Int>) : Comparable<Version> {
	override fun compareTo(other: Version): Int {
		val length = maxOf(numbers.size, other.numbers.size)
		return (0 until length)
			.map { index -> numbers.getOrElse(index) { 0 }.compareTo(other.numbers.getOrElse(index) { 0 }) }
			.firstOrNull { it != 0 } ?: 0
	}

	companion object {
		private val NAME = Regex("""\d+(\.\d+)+""")

		/** The version [directory] is named after, or null when its name is none. */
		fun of(directory: File): Version? =
			directory.name.takeIf(NAME::matches)?.let { name -> Version(name.split('.').map(String::toInt)) }
	}
}
