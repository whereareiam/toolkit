package me.whereareiam.toolkit.shipshape.rule.translations

/**
 * The arguments a value takes, as `String.format` reads them: `%s` takes the next argument and `%2$s` the second,
 * each with its conversion. A translation may order them as its language needs, so each is known by its place among
 * the arguments; `%%` and `%n` take none.
 */
internal object Arguments {
	private val SPECIFIER = Regex("""%(?:(\d+)\$)?[-#+ 0,(<]*\d*(?:\.\d+)?([a-zA-Z%])""")

	/** The arguments [value] takes, each as its place and conversion, `1$s`, sorted. */
	fun of(value: String): List<String> {
		var next = 0

		return SPECIFIER.findAll(value).mapNotNull { match ->
			val conversion = match.groupValues[2]
			if (conversion == "%" || conversion == "n") return@mapNotNull null

			val place = match.groupValues[1].ifEmpty { (++next).toString() }
			"$place\$${conversion.lowercase()}"
		}.sorted().toList()
	}
}
