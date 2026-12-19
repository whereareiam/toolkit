package me.whereareiam.toolkit.linkage;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.ClassReader;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The classes of one class path on top of a JDK, read as class files and never loaded, which
 * {@link Linkage#problems(ClassPath)} resolves references on as the JVM links them.
 *
 * <p>Opening a class path lists its class files without reading them; each class is read once, when a resolution
 * first needs it. Like a class loader, the first root that holds a class wins, and a class the roots lack comes from
 * the JDK. JAR files and class directories are roots; other files and missing paths hold no classes. Close the
 * instance after use; the JDK stays open.</p>
 *
 * <pre>{@code
 * try (JdkClasses jdk = JdkClasses.open(javaHome);
 *      ClassPath classpath = ClassPath.open(List.of(release, dependency), jdk)) {
 *     Linkage.of(List.of(classes)).problems(classpath).forEach(System.out::println);
 * }
 * }</pre>
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassPath implements AutoCloseable {
	private final ClassRoots roots;
	private final JdkClasses jdk;
	private final Map<String, Optional<ClassHeader>> headers = new HashMap<>();

	/**
	 * Opens the classes of class path roots on top of a JDK.
	 *
	 * @param roots JAR files and class directories in class path order
	 * @param jdk the JDK the class path runs on
	 * @return the class path, to close after use
	 * @throws UncheckedIOException when a root cannot be listed
	 */
	public static @NotNull ClassPath open(@NotNull Collection<Path> roots, @NotNull JdkClasses jdk) {
		return new ClassPath(new ClassRoots(roots), jdk);
	}

	/**
	 * Opens the class path the current JVM runs on: the entries of its {@code java.class.path} on top of its own JDK.
	 *
	 * @return the class path, to close after use
	 */
	public static @NotNull ClassPath running() {
		List<Path> roots = new ArrayList<>();
		for (String entry : System.getProperty("java.class.path", "").split(Pattern.quote(File.pathSeparator)))
			if (!entry.isBlank()) roots.add(Path.of(entry));

		return open(roots, JdkClasses.running());
	}

	/**
	 * Returns the JDK the class path runs on.
	 *
	 * @return its JDK classes
	 */
	public @NotNull JdkClasses jdk() {
		return jdk;
	}

	/**
	 * Returns whether the class path itself, without the JDK, holds a class.
	 *
	 * @param className internal name of the class
	 * @return whether a root holds its class file
	 */
	public boolean contains(@NotNull String className) {
		return roots.files().containsKey(className);
	}

	/**
	 * Returns the internal names of the class path's classes, without the JDK.
	 *
	 * @return unmodifiable names in class path order
	 */
	public @NotNull Set<String> classNames() {
		return Collections.unmodifiableSet(roots.files().keySet());
	}

	/**
	 * Opens a class file of the class path itself, without the JDK, for ASM, to read more of it than its header.
	 *
	 * @param className internal name of the class
	 * @return a reader of its class file
	 * @throws IllegalArgumentException when no root holds the class, or its class file cannot be read
	 * @throws UncheckedIOException when its class file cannot be read from its root
	 */
	public @NotNull ClassReader reader(@NotNull String className) {
		ClassRoots.ClassFile file = roots.files().get(className);
		if (file == null) throw new IllegalArgumentException("No root of the class path holds " + className);

		return file.reader();
	}

	@Override
	public void close() throws IOException {
		roots.close();
	}

	/**
	 * Returns the header of a class of the class path, else of the JDK: its access flags, its supertypes and the
	 * members it declares. Each class is read once.
	 *
	 * @param className internal name of the class
	 * @return its header, or {@code null} when neither holds it
	 * @throws IllegalArgumentException when its class file cannot be read
	 */
	public @Nullable ClassHeader header(@NotNull String className) {
		ClassRoots.ClassFile file = roots.files().get(className);
		if (file == null) return jdk.header(className);

		return headers.computeIfAbsent(className, name -> Optional.of(ClassHeader.read(file.reader()))).orElse(null);
	}
}
