package me.whereareiam.toolkit.linkage;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.toolkit.linkage.model.LinkageReference;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The linkable shape of one class: its name and access flags, its supertypes, and the fields and methods it declares
 * with their access flags. Fields are keyed by {@code name:descriptor}, methods by {@code name(parameters)return}.
 * {@link ClassPath#header(String)} gives the header of a class of a class path or of its JDK.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassHeader {
	private final String name;
	private final int access;
	private final @Nullable String superclass;
	private final List<String> supertypes;
	private final Map<String, Integer> fields;
	private final Map<String, Integer> methods;

	/**
	 * Reads the header of a class file.
	 *
	 * @param reader reader of the class file
	 * @return its header
	 */
	static @NotNull ClassHeader read(@NotNull ClassReader reader) {
		Map<String, Integer> fields = new HashMap<>();
		Map<String, Integer> methods = new HashMap<>();
		reader.accept(new ClassVisitor(Opcodes.ASM9) {
			@Override
			public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
				fields.put(name + ":" + descriptor, access);
				return null;
			}

			@Override
			public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
				methods.put(name + descriptor, access);
				return null;
			}
		}, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

		List<String> supertypes = new ArrayList<>();
		if (reader.getSuperName() != null) supertypes.add(reader.getSuperName());
		supertypes.addAll(Arrays.asList(reader.getInterfaces()));

		return new ClassHeader(reader.getClassName(), reader.getAccess(), reader.getSuperName(), List.copyOf(supertypes),
				Map.copyOf(fields), Map.copyOf(methods));
	}

	/**
	 * Returns the class's internal name.
	 *
	 * @return such as {@code a/b/C}
	 */
	public @NotNull String name() {
		return name;
	}

	/**
	 * Returns the class's access flags.
	 *
	 * @return its flags as the class file holds them
	 */
	public int access() {
		return access;
	}

	/**
	 * Returns whether the class is an interface.
	 *
	 * @return whether its access flags carry {@code ACC_INTERFACE}
	 */
	public boolean isInterface() {
		return (access & Opcodes.ACC_INTERFACE) != 0;
	}

	/**
	 * Returns whether the class is an enum, or the class of an enum constant's body.
	 *
	 * @return whether its access flags carry {@code ACC_ENUM}
	 */
	public boolean isEnum() {
		return (access & Opcodes.ACC_ENUM) != 0;
	}

	/**
	 * Returns the superclass, which an interface's class file names as {@code java/lang/Object}.
	 *
	 * @return its internal name, or {@code null} for {@code java/lang/Object}
	 */
	public @Nullable String superclass() {
		return superclass;
	}

	/**
	 * Returns the supertypes, the superclass first.
	 *
	 * @return internal names
	 */
	public @NotNull List<String> supertypes() {
		return supertypes;
	}

	/**
	 * Returns the access flags of the member a reference names when this class declares it.
	 *
	 * @param reference a field or method reference
	 * @return the member's flags, or {@code null} when the class does not declare it
	 */
	@Nullable Integer memberAccess(@NotNull LinkageReference reference) {
		return switch (reference.kind()) {
			case CLASS -> null;
			case FIELD -> fields.get(reference.member());
			case METHOD -> methods.get(reference.member());
		};
	}
}
