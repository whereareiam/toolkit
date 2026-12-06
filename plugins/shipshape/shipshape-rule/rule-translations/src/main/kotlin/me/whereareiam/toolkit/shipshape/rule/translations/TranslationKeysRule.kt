package me.whereareiam.toolkit.shipshape.rule.translations

import me.whereareiam.toolkit.shipshape.api.RuleContext
import me.whereareiam.toolkit.shipshape.api.SourceRule
import me.whereareiam.toolkit.shipshape.api.java.JavaSources
import me.whereareiam.toolkit.shipshape.api.report.Breach
import me.whereareiam.toolkit.shipshape.api.type.Enforcement
import java.io.File

/**
 * Every folder `lang/` of a module's resources that holds the source language's file, `en_us.json`, holds a file of
 * each translation the build names beside it, `de_de.json`. A translation has exactly the source's keys, and each
 * value takes the same arguments as the source's (`%s`, `%1$s`), in whatever order its language needs.
 */
internal class TranslationKeysRule : SourceRule {
	override val id = "translation-keys"
	override val category = TranslationRules.CATEGORY

	override val enforcement = Enforcement.FAILS

	override val reads = setOf("**/src/*/resources/**/$LANG/*.json")

	override fun check(sources: JavaSources, context: RuleContext): List<Breach> {
		val source = context.translations.firstOrNull() ?: return emptyList()
		val translations = context.translations.drop(1)

		return sources.modules.flatMap { sourceFiles(sources.directoryOf(it), source) }.flatMap { file ->
			val read = LangFile.read(file, sources.directory)
			if (read.words == null) return@flatMap listOf(Breach(read.path, null, NO_OBJECT))

			translations.flatMap { check(read, file.resolveSibling("$it.json"), sources.directory) }
		}
	}

	/** The source files of the module at [directory]: `<source>.json` in a folder `lang/` below its resources. */
	private fun sourceFiles(directory: File, source: String): List<File> = directory.resolve("src").listFiles().orEmpty()
		.map { it.resolve("resources") }
		.filter(File::isDirectory)
		.flatMap { resources -> resources.walkTopDown().filter { it.isFile && it.name == "$source.json" && it.parentFile.name == LANG } }
		.sortedBy(File::getPath)

	/** What [file], the translation beside [source], breaks. */
	private fun check(source: LangFile, file: File, root: File): List<Breach> {
		val language = file.nameWithoutExtension
		val sourceName = source.path.substringAfterLast('/')
		val path = file.relativeTo(root).invariantSeparatorsPath
		if (!file.isFile) return listOf(Breach(path, null, "is missing: say every word of $sourceName in $language beside it"))

		val translation = LangFile.read(file, root)
		val translated = translation.words ?: return listOf(Breach(path, null, NO_OBJECT))
		val words = source.words.orEmpty()
		val missing = (words.keys - translated.keys).map { Breach(path, null, "lacks $it of $sourceName; say it in $language") }
		val extra = (translated.keys - words.keys).map {
			Breach(path, translation.lineOf(it), "has $it, which $sourceName does not; remove it or write it there first")
		}

		return missing + extra + arguments(words, translation, sourceName)
	}

	/** A breach for each key of [translation] whose value takes other arguments than the source's [words]. */
	private fun arguments(words: Map<String, String>, translation: LangFile, sourceName: String): List<Breach> {
		val translated = translation.words.orEmpty()

		return words.filterKeys(translated::containsKey).mapNotNull { (key, value) ->
			val asked = Arguments.of(value)
			val taken = Arguments.of(translated.getValue(key))
			if (asked == taken) return@mapNotNull null

			val asks = "says $key with the arguments $taken, where $sourceName takes $asked; take the same"
			Breach(translation.path, translation.lineOf(key), asks)
		}
	}

	private companion object {
		/** The name of the folders the words lie in. */
		const val LANG = "lang"

		/** What a file that holds no object of keys is asked. */
		const val NO_OBJECT = "is no JSON object of keys and their words; write one"
	}
}
