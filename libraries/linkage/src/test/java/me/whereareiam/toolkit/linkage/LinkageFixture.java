package me.whereareiam.toolkit.linkage;

import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A tiny library compiled in two releases, a port compiled against the first, and an adapter compiled against both
 * that implements the port. The later release drops {@code Api.removed()}, makes {@code Api.count()} an instance
 * method, narrows {@code Api.narrowed()} to protected and turns the {@code Handler} interface into a class.
 *
 * <p>The fixture opens the JDK that runs the tests from its Java home; close it after use.</p>
 */
final class LinkageFixture implements AutoCloseable {
	private static final Pattern PACKAGE = Pattern.compile("package ([\\w.]+);");
	private static final Pattern TYPE = Pattern.compile("(?:class|interface) (\\w+)");

	private final Path directory;
	private final JdkClasses jdk;
	private final Path firstRelease;
	private final Path laterRelease;
	private final Path port;
	private final Path adapter;

	LinkageFixture(@NotNull Path directory) {
		this.directory = directory;
		this.jdk = JdkClasses.open(Path.of(System.getProperty("java.home")));
		String base = "package lib; public class Base { public void inherited() {} protected void helper() {} }";
		String listener = "package lib; public interface Listener { default void onEvent() {} }";
		firstRelease = compile("first", List.of(), base, listener,
				"package lib; public interface Handler { void handle(); }",
				"""
				package lib;
				public class Api extends Base {
					public static final String NAME = "api";
					public static String version = "1";
					public void kept() {}
					public void removed() {}
					public static int count() { return 0; }
					public void narrowed() {}
				}
				""");
		laterRelease = jar(compile("later", List.of(), base, listener,
				"package lib; public abstract class Handler { public abstract void handle(); }",
				"""
				package lib;
				public class Api extends Base {
					public static String version = "2";
					public void kept() {}
					public int count() { return 0; }
					protected void narrowed() {}
				}
				"""));
		port = compile("port", List.of(firstRelease),
				"package demo.port; public interface Port { String describe(lib.Handler handler); }");
		adapter = compile("adapter", List.of(firstRelease, port), """
				package demo.adapter;
				import java.util.List;
				public final class Adapter extends lib.Base implements demo.port.Port, lib.Listener {
					@Override
					public String describe(lib.Handler handler) {
						lib.Api api = new lib.Api();
						api.kept();
						api.removed();
						api.inherited();
						api.narrowed();
						helper();
						onEvent();
						handler.handle();
						Runnable task = api::kept;
						task.run();
						return List.of(lib.Api.NAME, lib.Api.version, String.valueOf(lib.Api.count() + api.hashCode())).toString();
					}
				}
				""");
	}

	/**
	 * Returns the JDK that runs the tests.
	 */
	@NotNull JdkClasses jdk() {
		return jdk;
	}

	/**
	 * Returns the class directory of the release the adapter compiled against.
	 */
	@NotNull Path firstRelease() {
		return firstRelease;
	}

	/**
	 * Returns the JAR of the later release.
	 */
	@NotNull Path laterRelease() {
		return laterRelease;
	}

	/**
	 * Returns what the adapter's classes link against.
	 */
	@NotNull Linkage linkage() {
		return Linkage.of(List.of(adapter));
	}

	/**
	 * Opens the class path the adapter runs on with a release: the adapter, the port, then the release's roots.
	 */
	@NotNull ClassPath running(@NotNull Path... release) {
		List<Path> roots = new ArrayList<>(List.of(adapter, port));
		roots.addAll(List.of(release));

		return classPath(roots.toArray(Path[]::new));
	}

	/**
	 * Opens a class path of roots on the fixture's JDK.
	 */
	@NotNull ClassPath classPath(@NotNull Path... roots) {
		return ClassPath.open(List.of(roots), jdk);
	}

	@Override
	public void close() throws IOException {
		jdk.close();
	}

	/**
	 * Compiles sources into a class directory against a class path.
	 *
	 * @param name name of the class directory
	 * @param classpath class path roots
	 * @param sources complete sources, one type each
	 * @return the class directory
	 */
	@NotNull Path compile(@NotNull String name, @NotNull List<Path> classpath, @NotNull String... sources) {
		try {
			Path sourceRoot = directory.resolve(name + "-sources");
			Path output = Files.createDirectories(directory.resolve(name));
			List<String> arguments = new ArrayList<>(List.of("-d", output.toString(), "--release", "21"));
			if (!classpath.isEmpty()) {
				arguments.add("-classpath");
				arguments.add(classpath.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)));
			}
			for (String source : sources) arguments.add(write(sourceRoot, source.stripIndent()).toString());

			assertThat(ToolProvider.getSystemJavaCompiler().run(null, null, null, arguments.toArray(String[]::new)))
					.as("javac of %s", name)
					.isZero();

			return output;
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	private static Path write(Path sourceRoot, String text) throws IOException {
		Matcher packageName = PACKAGE.matcher(text);
		Matcher typeName = TYPE.matcher(text);
		if (!packageName.find() || !typeName.find()) throw new IllegalArgumentException("No type in " + text);

		Path file = sourceRoot.resolve(packageName.group(1).replace('.', '/')).resolve(typeName.group(1) + ".java");
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);

		return file;
	}

	private Path jar(Path classes) {
		Path jar = directory.resolve(classes.getFileName() + ".jar");
		try (OutputStream file = Files.newOutputStream(jar);
		     JarOutputStream output = new JarOutputStream(file);
		     Stream<Path> entries = Files.walk(classes)) {
			for (Path entry : entries.filter(Files::isRegularFile).sorted().toList()) {
				output.putNextEntry(new JarEntry(classes.relativize(entry).toString().replace('\\', '/')));
				Files.copy(entry, output);
				output.closeEntry();
			}
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}

		return jar;
	}
}
