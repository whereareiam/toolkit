package me.whereareiam.toolkit.shipshape

import me.whereareiam.toolkit.shipshape.ShipshapeBuild.Companion.API
import me.whereareiam.toolkit.shipshape.ShipshapeBuild.Companion.COMMON
import me.whereareiam.toolkit.shipshape.ShipshapeBuild.Companion.ROOT
import me.whereareiam.toolkit.shipshape.api.ShipshapeExtension
import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.spi.ToolProvider

class ToolkitShipshapePluginTest {
	@TempDir
	lateinit var directory: Path

	@Test
	fun `check holds a task of each category, a build that keeps every rule passes them, and an unchanged build is not read twice`() {
		val build = ShipshapeBuild.service(directory)

		val result = build.build("check")

		assertThat(TASKS.map { result.task(it)?.outcome }).containsOnly(TaskOutcome.SUCCESS)
		assertThat(REPORTS.map(build::read)).containsOnly("The standard is kept.\n")
		assertThat(TASKS.map { build.build("check").task(it)?.outcome }).containsOnly(TaskOutcome.UP_TO_DATE)
	}

	@Test
	fun `a breach of each category fails check, named with its rule, its place and what is asked, and counted in its report`() {
		val build = ShipshapeBuild.service(directory)
			.write("$API/SessionKind.java", KIND)
			.write("$COMMON/Sessions.java", SESSIONS.replace("import java.util.List;", "import java.util.*;"))
			.write("session-common/build.gradle.kts", "plugins {\n\t`java-library`\n\tbase\n}\n")

		val result = build.fail("check", "--continue")

		assertThat(result.output).contains(
			"The rules of packages were violated:\n" +
				" - role-folder $API/SessionKind.java:6 declares SessionKind outside of type/; an enum of an api lies below type/",
			"The rules of imports were violated:\n - wildcard-import $COMMON/Sessions.java:3 imports java.util.* whole; import each " +
				"name it uses",
			"The rules of buildfile were violated:\n - plugin-order session-common/build.gradle.kts:3 applies base behind java-library;",
		)
		assertThat(build.read("build/verify-imports/report.txt")).endsWith("wildcard-import 1: 1 place\n")
	}

	@Test
	fun `the checks read nothing a tool leaves behind, and so run beside the tasks that write it`() {
		val sandbox = "$ROOT\ntasks.register<Copy>(\"prepareTestSandbox\") {\n\tfrom(\"settings.gradle.kts\")\n" +
			"\tinto(\".intellijPlatform/sandbox\")\n}\n"
		val build = ShipshapeBuild.service(directory, sandbox)

		val result = build.build("prepareTestSandbox", "check")

		assertThat(TASKS.map { result.task(it)?.outcome }).containsOnly(TaskOutcome.SUCCESS)
	}

	@Test
	fun `the settings script is read by the build rules that read it, and a change to it is read anew`() {
		val build = ShipshapeBuild.service(directory)

		assertThat(build.build("verifyBuildfile").task(":verifyBuildfile")?.outcome).isEqualTo(TaskOutcome.SUCCESS)

		build.write("settings.gradle.kts", build.read("settings.gradle.kts") + "\nval yaml = \"org.yaml:snakeyaml:2.2\"\n")

		assertThat(build.fail("verifyBuildfile").output).contains(
			"The rules of buildfile were violated:\n - catalog-coordinate settings.gradle.kts:5 writes out org.yaml:snakeyaml:2.2 " +
				"with its version; name the library from the version catalog",
		)
	}

	@Test
	fun `the translations the build names are held to its source language, and a change to a lang file is read anew`() {
		val named = "$ROOT\nshipshape {\n\ttranslations.addAll(\"en_us\", \"de_de\")\n}\n"
		val lang = "session-common/src/main/resources/assets/session/lang"
		val build = ShipshapeBuild.service(directory, named).write("$lang/en_us.json", "{ \"session.open\": \"Open the session\" }")

		assertThat(build.fail("verifyTranslations").output).contains(
			"The rules of translations were violated:\n - translation-keys $lang/de_de.json is missing: say every word of " +
				"en_us.json in de_de beside it",
		)

		build.write("$lang/de_de.json", "{ \"session.open\": \"Sitzung öffnen\" }")

		assertThat(build.build("verifyTranslations").task(":verifyTranslations")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
	}

	@Test
	fun `a module's role is the kind the architecture plugin gives it, and the inferred one where the plugin is not applied`() {
		val build = ShipshapeBuild.service(directory).write("$COMMON/SessionKind.java", KIND)

		assertThat(build.build("verifyPackages").task(":verifyPackages")?.outcome).isEqualTo(TaskOutcome.SUCCESS)

		build.write("session-common/build.gradle.kts", "plugins {\n\tid(\"$ARCHITECTURE\")\n}\n\narchitecture {\n\tkind = api\n}\n")

		assertThat(build.fail("verifyPackages").output)
			.contains(" - role-folder $COMMON/SessionKind.java:6 declares SessionKind outside of type/; an enum of an api lies below type/")
	}

	@Test
	fun `a declared place is excused, and a declaration that excuses nothing fails the build`() {
		val excused = "import me.whereareiam.toolkit.shipshape.rule.language.LanguageRules\n\n$ROOT\nshipshape {\n" +
			"\texempt(LanguageRules.CATCHES_EVERYTHING, \"com.example.session.Sessions\", \"A listing must answer\")\n}\n"
		val build = ShipshapeBuild.service(directory, excused).write("$COMMON/Sessions.java", CATCHING)

		assertThat(build.build("verifyLanguage").task(":verifyLanguage")?.outcome).isEqualTo(TaskOutcome.SUCCESS)

		build.write("$COMMON/Sessions.java", SESSIONS)

		assertThat(build.fail("verifyLanguage").output).contains(
			" - unused-exemption build.gradle.kts declares catchesEverything(\"com.example.session.Sessions\") in shipshape, and nothing " +
				"there needs it; remove the declaration",
		)
	}

	@Test
	fun `code newer than the JDK that runs Gradle fails each task that parses it, and none calls an exemption unused`() {
		val running = Runtime.version().feature()
		val newer = "import me.whereareiam.toolkit.shipshape.rule.flow.FlowRules\n" +
			"import me.whereareiam.toolkit.shipshape.rule.language.LanguageRules\n\n$ROOT\nshipshape {\n" +
			"\tjavaRelease = ${running + 1}\n\tdefer(FlowRules.CATEGORY, \"Sessions branches too much\")\n" +
			"\texempt(LanguageRules.FORCED_STATIC, \"com.example.session.Sessions.all\", \"A listing is shared\")\n}\n"

		val result = ShipshapeBuild.service(directory, newer).fail("check", "--continue")

		assertThat(PARSING.map { result.task(it)?.outcome }).containsOnly(TaskOutcome.FAILED)
		assertThat((TASKS - PARSING.toSet()).map { result.task(it)?.outcome }).containsOnly(TaskOutcome.SUCCESS)
		assertThat(result.output).contains(
			"verifyLanguage cannot check the code: Gradle runs on Java $running, which cannot parse Java ${running + 1}. " +
				"Run Gradle on a JDK ${running + 1} or newer.",
		).doesNotContain("unused-exemption")
	}

	@Test
	fun `a runtime without the compiler is refused as the plugin is applied, and a JDK is asked for`() {
		val build = ShipshapeBuild.service(directory.resolve("build"))
		val runtime = runtimeWithoutCompiler()

		assertThat(build.fail("check", "-Dorg.gradle.java.home=$runtime").output)
			.contains("Shipshape cannot check the code: Gradle runs on a Java ")
			.contains(" runtime without the compiler, which parses it. Run Gradle on a JDK.")
	}

	@Test
	fun `a file the parser does not understand fails the task with its place`() {
		val build = ShipshapeBuild.service(directory)
			.write("$COMMON/Sessions.java", "package com.example.session;\n\nclass Sessions {\n\tvoid open( {\n}\n")

		assertThat(build.fail("verifySize").output)
			.contains("verifySize cannot check the code: The parser of Java ", "\n - $COMMON/Sessions.java:4 ")
	}

	@Test
	fun `a deferred category warns of its breaches in check, and fails once the build keeps its rules`() {
		val deferring = "import me.whereareiam.toolkit.shipshape.rule.imports.ImportRules\n\n$ROOT\nshipshape {\n" +
			"\tdefer(ImportRules.CATEGORY, \"Sessions still imports whole packages\")\n}\n"
		val build = ShipshapeBuild.service(directory, deferring)
			.write("$COMMON/Sessions.java", SESSIONS.replace("import java.util.List;", "import java.util.*;"))

		val deferred = build.build("check")

		assertThat(deferred.task(":verifyImports")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
		assertThat(deferred.output).contains(
			"verifyImports: the standard is not kept in 1 place. The build defers the rules of imports: Sessions still imports " +
				"whole packages\n - wildcard-import $COMMON/Sessions.java:3 imports java.util.* whole;",
		)

		build.write("$COMMON/Sessions.java", SESSIONS)

		assertThat(build.fail("check").output).contains(
			"The build keeps the rules of imports, which shipshape defers (Sessions still imports whole packages); remove its defer",
		)
	}

	@Test
	fun `the configuration cache keeps the rules, and a build it reuses holds them alike`() {
		val build = ShipshapeBuild.service(directory)

		build.build("check", "--configuration-cache")
		val reused = build.build("check", "--configuration-cache")

		assertThat(reused.output).contains("Reusing configuration cache.")
		assertThat(TASKS.map { reused.task(it)?.outcome }).containsOnly(TaskOutcome.UP_TO_DATE)
	}

	@Test
	fun `a class rule reads the classes the compiler wrote, which its category's task waits for, and knows which type a call is made on`() {
		val build = ShipshapeBuild.service(directory)
			.write("session-api/build.gradle.kts", "plugins {\n\t`java-library`\n}\n")
			.write("$API/type/SessionKind.java", "package com.example.session.type;\n\npublic enum SessionKind {\n\tWEB\n}\n")
			.write("$API/PlayerHit.java", "package com.example.session;\n\npublic record PlayerHit(String name) {\n}\n")
			.write("$API/SessionWords.java", WORDS)

		val first = build.fail("verifyTypes", "--configuration-cache")

		assertThat(first.task(":session-api:compileJava")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
		assertThat(first.output).contains(
			"The rules of types were violated:\n - enum-name-word $API/SessionWords.java:9 makes an enum's word from the name of " +
				"its constant; the enum knows its word, as a field or a method of its own",
		)
		assertThat(build.read("build/verify-types/report.txt")).contains("enum-name-word 1: 1 place")

		build.write("$API/SessionWords.java", WORDS.replace("kind.name().toLowerCase(Locale.ROOT)", "kind.toString()"))

		val reused = build.build("verifyTypes", "--configuration-cache")
		assertThat(reused.output).contains("Reusing configuration cache.")
		assertThat(reused.task(":verifyTypes")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
	}

	@Test
	fun `a class rule knows the types a class was compiled against where modules build in parallel and one compiles nothing`() {
		val build = ShipshapeBuild.service(directory)
		build.write("settings.gradle.kts", build.read("settings.gradle.kts") + "\ninclude(\":session-bundle\")\n")
			.write("session-api/build.gradle.kts", "plugins {\n\t`java-library`\n}\n")
			.write("session-common/build.gradle.kts", DEPENDS_ON_API)
			.write("session-bundle/build.gradle.kts", DEPENDS_ON_API)
			.write("$API/type/SessionKind.java", "package com.example.session.type;\n\npublic enum SessionKind {\n\tWEB\n}\n")
			.write("$API/PlayerHit.java", "package com.example.session;\n\npublic record PlayerHit(String name) {\n}\n")
			.write("$COMMON/SessionWords.java", WORDS)

		val refused = build.fail("verifyTypes", "--parallel")

		assertThat(refused.task(":session-bundle:compileJava")?.outcome).isEqualTo(TaskOutcome.NO_SOURCE)
		assertThat(refused.output).contains("The rules of types were violated:\n - enum-name-word $COMMON/SessionWords.java:9 ")

		build.write("$COMMON/SessionWords.java", WORDS.replace("kind.name().toLowerCase(Locale.ROOT)", "kind.toString()"))

		assertThat(build.build("verifyTypes", "--parallel").task(":verifyTypes")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
		assertThat(build.build("verifyTypes", "--parallel").task(":verifyTypes")?.outcome).isEqualTo(TaskOutcome.UP_TO_DATE)
	}

	@Test
	fun `a build that names no package root of its own is told to`() {
		val build = ShipshapeBuild.service(directory, "plugins {\n\tid(\"me.whereareiam.toolkit.shipshape\")\n}\n")

		assertThat(build.fail("verifyBuildfile").output)
			.contains("verifyBuildfile needs the packages the build's own types lie in: set shipshape { packageRoots } or the group")
	}

	@Test
	fun `a module excuses a place below its own folder, and a declaration that excuses nothing is named in its build file`() {
		val build = ShipshapeBuild.service(directory)
			.write("session-common/build.gradle.kts", exempting("com.example.session.Sessions"))
			.write("$COMMON/Sessions.java", CATCHING)

		assertThat(build.build("verifyLanguage", "--configuration-cache").task(":verifyLanguage")?.outcome).isEqualTo(TaskOutcome.SUCCESS)

		build.write("$COMMON/Sessions.java", SESSIONS)

		val refused = build.fail("verifyLanguage", "--configuration-cache")
		assertThat(refused.output).contains("Reusing configuration cache.").contains(
			" - unused-exemption session-common/build.gradle.kts declares catchesEverything(\"com.example.session.Sessions\") in " +
				"shipshape, and nothing there needs it; remove the declaration",
		)
	}

	@Test
	fun `a module excuses nothing outside its own folder`() {
		val build = ShipshapeBuild.service(directory)
			.write("session-api/build.gradle.kts", exempting("com.example.session.Sessions"))
			.write("$COMMON/Sessions.java", CATCHING)

		assertThat(build.fail("verifyLanguage").output).contains(
			" - broad-catch $COMMON/Sessions.java:",
			" - unused-exemption session-api/build.gradle.kts declares catchesEverything(\"com.example.session.Sessions\")",
		)
	}

	@Test
	fun `a role folder a module names may hold one file there, and a change to the names is read anew`() {
		val build = ShipshapeBuild.service(directory)
			.write("session-common/build.gradle.kts", namingRoleFolder("store"))
			.write("$COMMON/store/SessionStore.java", STORE)

		assertThat(build.build("verifyPackages", "--configuration-cache").task(":verifyPackages")?.outcome).isEqualTo(TaskOutcome.SUCCESS)

		build.write("session-common/build.gradle.kts", namingRoleFolder("cache"))

		assertThat(build.fail("verifyPackages", "--configuration-cache").output)
			.contains(" - lone-package $COMMON/store is a package made for SessionStore alone")
	}

	@Test
	fun `a module declares exemptions only in a build shipshape holds`() {
		val build = ShipshapeBuild.service(directory, "")
			.write("session-api/build.gradle.kts", "plugins {\n\tid(\"me.whereareiam.toolkit.shipshape\")\n}\n")

		assertThat(build.fail("help").output).contains(
			"me.whereareiam.toolkit.shipshape holds a build from its root project; apply it there, before :session-api declares exemptions",
		)
	}

	@Test
	fun `another plugin registers its rules and the exemption kinds they read, and their breaches are excused and counted alike`() {
		val root = "import com.example.rules.ManagerRulesPlugin\n\nplugins {\n\tid(\"manager-rules\")\n}\n\ngroup = \"com.example\"\n\n" +
			"shipshape {\n\texempt(ManagerRulesPlugin.MANAGES_TRUST, \"com.example.session.TrustManager\", \"The JDK names it so\")\n}\n"
		val build = ShipshapeBuild.service(directory, root)
			.pluginInBuildSrc(mapOf("manager-rules" to "com.example.rules.ManagerRulesPlugin"), MANAGER_RULES)
			.write("$COMMON/TrustManager.java", manager("TrustManager"))
			.write("$COMMON/SessionManager.java", manager("SessionManager"))

		val refused = build.failWithBuildSrc("verifyNames")

		assertThat(refused.output).contains(
			" - manager-name $COMMON/SessionManager.java is named …Manager; name it after what it does",
		).doesNotContain("TrustManager.java")
		assertThat(build.read("build/verify-names/report.txt")).endsWith("manager-name 1: 1 place\n")

		build.remove("$COMMON/SessionManager.java").remove("$COMMON/TrustManager.java")

		assertThat(build.failWithBuildSrc("verifyNames").output).contains(
			" - unused-exemption build.gradle.kts declares managesTrust(\"com.example.session.TrustManager\") in shipshape, and nothing " +
				"there needs it; remove the declaration",
		)
	}

	@Test
	fun `a plugin that registers a rule under a name shipshape has is refused`() {
		val root = "plugins {\n\tid(\"duplicate-rules\")\n}\n\ngroup = \"com.example\"\n"
		val build = ShipshapeBuild.service(directory, root)
			.pluginInBuildSrc(mapOf("duplicate-rules" to "com.example.rules.DuplicateRulesPlugin"), DUPLICATE_RULES)

		assertThat(build.failWithBuildSrc("help").output)
			.contains("shipshape already has a rule wildcard-import: " +
				"me.whereareiam.toolkit.shipshape.rule.imports.WildcardImportRule")
	}

	/** A module's build file that excuses [type] from catching everything. */
	private fun exempting(type: String): String = "import me.whereareiam.toolkit.shipshape.rule.language.LanguageRules\n\n" +
		"plugins {\n\tid(\"me.whereareiam.toolkit.shipshape\")\n}\n\n" +
		"shipshape {\n\texempt(LanguageRules.CATCHES_EVERYTHING, \"$type\", \"A listing must answer\")\n}\n"

	/** A module's build file that names [folder] a role folder of its own. */
	private fun namingRoleFolder(folder: String): String = "plugins {\n\tid(\"me.whereareiam.toolkit.shipshape\")\n}\n\n" +
		"shipshape {\n\troleFolders.add(\"$folder\")\n}\n"

	private fun manager(type: String): String = "package com.example.session;\n\n/**\n * Manages.\n */\npublic interface $type {\n}\n"

	/** A Java runtime Gradle runs on, cut out of the JDK that runs the tests with the modules Gradle needs and no compiler. */
	private fun runtimeWithoutCompiler(): Path {
		val runtime = directory.resolve("runtime")
		val linked = ToolProvider.findFirst("jlink").orElseThrow()
			.run(System.out, System.err, "--add-modules", "java.se,jdk.unsupported,jdk.zipfs", "--output", runtime.toString())
		assertThat(linked).isZero()

		return runtime
	}

	private companion object {
		val CATEGORIES = listOf(
			"buildfile", "documentation", "flow", "format", "imports", "language", "lombok", "models", "packages", "size", "tests",
			"translations", "types",
		)
		val TASKS = CATEGORIES.map { ":verify" + it.replaceFirstChar(Char::uppercaseChar) }

		/** The tasks whose categories have rules of the classes' shape, which the JDK that runs Gradle parses. */
		val PARSING = listOf("flow", "format", "language", "lombok", "models", "packages", "size", "types")
			.map { ":verify" + it.replaceFirstChar(Char::uppercaseChar) }

		const val ARCHITECTURE = "me.whereareiam.toolkit.architecture"
		const val KIND = "package com.example.session;\n\n/**\n * Where a session is held.\n */\npublic enum SessionKind {\n\tWEB\n}\n"

		val REPORTS = CATEGORIES.map { "build/verify-$it/report.txt" }

		/** The build file of a module that Gradle's Java plugin compiles against the API. */
		const val DEPENDS_ON_API = "plugins {\n\t`java-library`\n}\n\ndependencies {\n\timplementation(project(\":session-api\"))\n}\n"

		const val STORE = "package com.example.session.store;\n\n/**\n * Holds sessions.\n */\npublic interface SessionStore {\n}\n"

		val WORDS = """
			package com.example.session;

			import com.example.session.type.SessionKind;
			import java.util.List;
			import java.util.Locale;

			public class SessionWords {
				public String word(SessionKind kind) {
					return kind.name().toLowerCase(Locale.ROOT);
				}

				public List<PlayerHit> found(List<PlayerHit> hits, String held) {
					return hits.stream().filter(hit -> hit.name().toLowerCase(Locale.ROOT).contains(held)).toList();
				}
			}
		""".trimIndent() + "\n"

		val SESSIONS = """
			package com.example.session;

			import java.util.List;

			/**
			 * Lists the sessions of a user.
			 */
			public class Sessions {
				List<Integer> list() {
					return List.of();
				}
			}

		""".trimIndent()

		val MANAGER_RULES = mapOf(
			"com.example.rules.ManagerRulesPlugin" to """
				package com.example.rules;

				import me.whereareiam.toolkit.shipshape.api.RuleCategory;
				import me.whereareiam.toolkit.shipshape.api.ShipshapeExtension;
				import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionKind;
				import org.gradle.api.Plugin;
				import org.gradle.api.Project;

				public class ManagerRulesPlugin implements Plugin<Project> {
					public static final ExemptionKind MANAGES_TRUST = new ExemptionKind("managesTrust");
					public static final RuleCategory NAMES = new RuleCategory("names", "Verifies what types are named.");

					@Override
					public void apply(Project project) {
						project.getPluginManager().apply("me.whereareiam.toolkit.shipshape");
						ShipshapeExtension shipshape = project.getExtensions().getByType(ShipshapeExtension.class);
						shipshape.exemptionKind(MANAGES_TRUST);
						shipshape.source(new ManagerNameRule());
					}
				}
			""".trimIndent(),
			"com.example.rules.ManagerNameRule" to """
				package com.example.rules;

				import java.util.ArrayList;
				import java.util.List;
				import java.util.Set;
				import me.whereareiam.toolkit.shipshape.api.java.JavaSource;
				import me.whereareiam.toolkit.shipshape.api.java.JavaSources;
				import me.whereareiam.toolkit.shipshape.api.RuleCategory;
				import me.whereareiam.toolkit.shipshape.api.SourceRule;
				import me.whereareiam.toolkit.shipshape.api.RuleContext;
				import me.whereareiam.toolkit.shipshape.api.report.Breach;
				import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionKind;
				import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionPlace;
				import me.whereareiam.toolkit.shipshape.api.type.Enforcement;

				public class ManagerNameRule implements SourceRule {
					@Override
					public String getId() {
						return "manager-name";
					}

					@Override
					public RuleCategory getCategory() {
						return ManagerRulesPlugin.NAMES;
					}

					@Override
					public Enforcement getEnforcement() {
						return Enforcement.FAILS;
					}

					@Override
					public Set<ExemptionKind> getExemptions() {
						return Set.of(ManagerRulesPlugin.MANAGES_TRUST);
					}

					@Override
					public Set<String> getReads() {
						return Set.of();
					}

					@Override
					public List<Breach> check(JavaSources sources, RuleContext context) {
						List<Breach> found = new ArrayList<>();
						for (JavaSource source : sources.getAll()) {
							if (!source.getMain() || !source.getTypeName().endsWith("Manager")) continue;
							ExemptionPlace place = new ExemptionPlace(ManagerRulesPlugin.MANAGES_TRUST, source.getQualifiedName());
							found.add(new Breach(source.getPath(), null, "is named …Manager; name it after what it does", place));
						}
						return found;
					}
				}
			""".trimIndent(),
		)

		val DUPLICATE_RULES = mapOf(
			"com.example.rules.DuplicateRulesPlugin" to """
				package com.example.rules;

				import java.util.List;
				import java.util.Set;
				import me.whereareiam.toolkit.shipshape.api.RuleCategory;
				import me.whereareiam.toolkit.shipshape.api.ShipshapeExtension;
				import me.whereareiam.toolkit.shipshape.api.java.JavaSources;
				import me.whereareiam.toolkit.shipshape.api.SourceRule;
				import me.whereareiam.toolkit.shipshape.rule.imports.ImportRules;
				import me.whereareiam.toolkit.shipshape.api.RuleContext;
				import me.whereareiam.toolkit.shipshape.api.report.Breach;
				import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionKind;
				import me.whereareiam.toolkit.shipshape.api.type.Enforcement;
				import org.gradle.api.Plugin;
				import org.gradle.api.Project;

				public class DuplicateRulesPlugin implements Plugin<Project>, SourceRule {
					@Override
					public void apply(Project project) {
						project.getPluginManager().apply("me.whereareiam.toolkit.shipshape");
						project.getExtensions().getByType(ShipshapeExtension.class).source(this);
					}

					@Override
					public String getId() {
						return "wildcard-import";
					}

					@Override
					public RuleCategory getCategory() {
						return ImportRules.CATEGORY;
					}

					@Override
					public Enforcement getEnforcement() {
						return Enforcement.FAILS;
					}

					@Override
					public Set<ExemptionKind> getExemptions() {
						return Set.of();
					}

					@Override
					public Set<String> getReads() {
						return Set.of();
					}

					@Override
					public List<Breach> check(JavaSources sources, RuleContext context) {
						return List.of();
					}
				}
			""".trimIndent(),
		)

		/** [SESSIONS] with a listing that catches everything. */
		val CATCHING = SESSIONS.replace(
			"return List.of();",
			"try {\n\t\t\treturn List.of();\n\t\t} catch (RuntimeException failure) {\n\t\t\treturn List.of();\n\t\t}",
		)
	}
}
