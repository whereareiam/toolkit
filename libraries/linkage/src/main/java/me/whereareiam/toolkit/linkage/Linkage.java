package me.whereareiam.toolkit.linkage;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.toolkit.linkage.model.LinkageProblem;
import me.whereareiam.toolkit.linkage.model.LinkageReference;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * What a set of compiled classes links against, read from their class files without loading them, and why any of it
 * does not link on a class path. A build checks classes against each class path they will run on; a program checks
 * its own classes against the class path it runs on before it loads them.
 *
 * <pre>{@code
 * Linkage linkage = Linkage.of(List.of(Path.of("build/classes/java/main")));
 * try (ClassPath classpath = ClassPath.open(runtime, jdk)) {
 *     List<LinkageProblem> problems = linkage.problems(classpath);
 * }
 * }</pre>
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class Linkage {
	private final SortedSet<LinkageReference> references;

	/**
	 * Reads the references of every class file of class path roots.
	 *
	 * @param roots JAR files and class directories; other files and missing paths hold no classes
	 * @return the linkage of their classes
	 * @throws UncheckedIOException when a root or class file cannot be read
	 * @throws IllegalArgumentException when a file is no class file ASM can read
	 */
	public static @NotNull Linkage of(@NotNull Collection<Path> roots) {
		SortedSet<LinkageReference> references = new TreeSet<>();
		ReferenceCollector collector = new ReferenceCollector(references);
		try (ClassRoots classes = new ClassRoots(roots)) {
			classes.files().values().forEach(file -> collector.collect(file.reader()));
		} catch (IOException exception) {
			throw new UncheckedIOException("Could not close the class path " + roots, exception);
		}

		return new Linkage(Collections.unmodifiableSortedSet(references));
	}

	/**
	 * Returns every reference of the classes, those to each other and to the JDK included.
	 *
	 * @return sorted by what they name, then by the referencing class
	 */
	public @NotNull SortedSet<LinkageReference> references() {
		return references;
	}

	/**
	 * Finds every reference that does not link on a class path, grouped by what is wrong with which class or member.
	 *
	 * @param classpath the class path the classes run on, which holds the classes themselves too
	 * @return the problems sorted by their subject, empty when every reference links
	 * @throws IllegalArgumentException when a class file the resolution reads cannot be read
	 */
	public @NotNull List<LinkageProblem> problems(@NotNull ClassPath classpath) {
		LinkageResolver resolver = new LinkageResolver(classpath);
		Map<LinkageResolver.Failure, SortedSet<String>> found = new LinkedHashMap<>();
		for (LinkageReference reference : references) {
			LinkageResolver.Failure failure = resolver.failure(reference);
			if (failure == null) continue;

			found.computeIfAbsent(failure, key -> new TreeSet<>()).add(LinkageReference.binaryName(reference.from()));
		}

		List<LinkageProblem> problems = new ArrayList<>();
		found.forEach((failure, referencedBy) -> problems.add(new LinkageProblem(failure.kind(), failure.subject(), referencedBy)));
		Collections.sort(problems);

		return List.copyOf(problems);
	}
}
