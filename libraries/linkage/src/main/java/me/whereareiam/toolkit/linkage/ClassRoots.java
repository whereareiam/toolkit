package me.whereareiam.toolkit.linkage;

import org.jetbrains.annotations.NotNull;
import org.objectweb.asm.ClassReader;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The class files of class path roots, listed without being read: JAR files and class directories are roots, other
 * files and missing paths hold none. Like a class loader, the first root that holds a class wins. The JAR files stay
 * open until the roots are closed.
 */
final class ClassRoots implements AutoCloseable {
	private static final String CLASS_SUFFIX = ".class";
	private static final String MODULE_INFO = "module-info.class";
	private static final int MAGIC = 0xCAFEBABE;
	private static final int JAVA_OFFSET = 44;

	private final Map<String, ClassFile> files = new LinkedHashMap<>();
	private final List<ZipFile> jars = new ArrayList<>();

	/**
	 * Lists the class files of roots.
	 *
	 * @param roots JAR files and class directories in class path order
	 * @throws UncheckedIOException when a root cannot be listed
	 */
	ClassRoots(@NotNull Collection<Path> roots) {
		try {
			for (Path root : roots) list(root);
		} catch (IOException exception) {
			UncheckedIOException failure = new UncheckedIOException("Could not list the class path " + roots, exception);
			closeAll(failure);
			throw failure;
		} catch (UncheckedIOException failure) {
			closeAll(failure);
			throw failure;
		}
	}

	/**
	 * Returns the internal names of the listed classes and where each lies.
	 *
	 * @return the class files by internal name, in class path order
	 */
	@NotNull Map<String, ClassFile> files() {
		return files;
	}

	/**
	 * Opens a class file for ASM, turning ASM's refusal of a class file newer than it supports into a failure that
	 * names the class.
	 *
	 * @param bytes the class file
	 * @param origin where it was found, for the failure message
	 * @return a reader of the class file
	 * @throws IllegalArgumentException when the bytes are no class file or ASM cannot read its version
	 */
	static @NotNull ClassReader reader(byte @NotNull [] bytes, @NotNull String origin) {
		try {
			return new ClassReader(bytes);
		} catch (IllegalArgumentException exception) {
			if (bytes.length < 8 || readInt(bytes) != MAGIC) throw new IllegalArgumentException(origin + " is not a class file", exception);

			int major = ((bytes[6] & 0xFF) << 8) | (bytes[7] & 0xFF);
			throw new IllegalArgumentException(origin + " has class file version " + major + " (Java " + (major - JAVA_OFFSET)
					+ "), which the ASM library of the linkage check cannot read; use a newer ASM", exception);
		}
	}

	@Override
	public void close() throws IOException {
		IOException failure = null;
		for (ZipFile jar : jars) {
			try {
				jar.close();
			} catch (IOException exception) {
				if (failure == null) failure = exception;
				else failure.addSuppressed(exception);
			}
		}
		if (failure != null) throw failure;
	}

	private void list(Path root) throws IOException {
		if (Files.isDirectory(root)) {
			listDirectory(root);
			return;
		}
		if (!Files.isRegularFile(root) || !root.getFileName().toString().endsWith(".jar")) return;

		ZipFile jar = new ZipFile(root.toFile());
		jars.add(jar);
		jar.stream()
				.filter(entry -> !entry.isDirectory() && entry.getName().endsWith(CLASS_SUFFIX))
				.filter(entry -> !entry.getName().startsWith("META-INF/") && !entry.getName().endsWith(MODULE_INFO))
				.forEach(entry -> files.putIfAbsent(className(entry.getName()), new JarClassFile(root, jar, entry)));
	}

	private void listDirectory(Path root) throws IOException {
		try (Stream<Path> found = Files.walk(root)) {
			found.filter(Files::isRegularFile)
					.filter(file -> file.getFileName().toString().endsWith(CLASS_SUFFIX))
					.filter(file -> !file.getFileName().toString().equals(MODULE_INFO))
					.sorted()
					.forEach(file -> files.putIfAbsent(className(root.relativize(file).toString().replace(File.separatorChar, '/')),
							new DirectoryClassFile(file)));
		}
	}

	private void closeAll(Exception failure) {
		for (ZipFile jar : jars) {
			try {
				jar.close();
			} catch (IOException exception) {
				failure.addSuppressed(exception);
			}
		}
	}

	private static String className(String path) {
		return path.substring(0, path.length() - CLASS_SUFFIX.length());
	}

	private static int readInt(byte[] bytes) {
		return ((bytes[0] & 0xFF) << 24) | ((bytes[1] & 0xFF) << 16) | ((bytes[2] & 0xFF) << 8) | (bytes[3] & 0xFF);
	}

	/**
	 * Where a listed class file lies.
	 */
	interface ClassFile {
		/**
		 * Reads the class file.
		 *
		 * @return its bytes
		 * @throws UncheckedIOException when it cannot be read
		 */
		byte @NotNull [] read();

		/**
		 * Names where it lies, for failure messages.
		 *
		 * @return the file, or the JAR and its entry
		 */
		@NotNull String origin();

		/**
		 * Opens the class file for ASM.
		 *
		 * @return a reader of it
		 */
		default @NotNull ClassReader reader() {
			return ClassRoots.reader(read(), origin());
		}
	}

	private record DirectoryClassFile(Path file) implements ClassFile {
		@Override
		public byte @NotNull [] read() {
			try {
				return Files.readAllBytes(file);
			} catch (IOException exception) {
				throw new UncheckedIOException("Could not read " + file, exception);
			}
		}

		@Override
		public @NotNull String origin() {
			return file.toString();
		}
	}

	private record JarClassFile(Path root, ZipFile jar, ZipEntry entry) implements ClassFile {
		@Override
		public byte @NotNull [] read() {
			try (InputStream input = jar.getInputStream(entry)) {
				return input.readAllBytes();
			} catch (IOException exception) {
				throw new UncheckedIOException("Could not read " + origin(), exception);
			}
		}

		@Override
		public @NotNull String origin() {
			return root.getFileName() + "!/" + entry.getName();
		}
	}
}
