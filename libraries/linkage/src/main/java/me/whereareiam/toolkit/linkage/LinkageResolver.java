package me.whereareiam.toolkit.linkage;

import lombok.RequiredArgsConstructor;
import me.whereareiam.toolkit.linkage.model.LinkageReference;
import me.whereareiam.toolkit.linkage.type.ProblemKind;
import me.whereareiam.toolkit.linkage.type.ReferenceKind;
import me.whereareiam.toolkit.linkage.type.Requirement;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Resolves references on one class path as the JVM links them, and finds why one does not link.
 *
 * <p>The named class must exist, be accessible from the referencing class and be a class or an interface as the
 * instruction requires. A member may be declared by the named class or inherited from its superclasses and
 * interfaces, JDK supertypes included; a constructor or class initializer only by the named class itself. The member
 * must be static or not as the instruction requires and accessible from the referencing class: public, protected to a
 * subclass or the same package, package-private to the same package and private to the same top-level class. A
 * member that is not accessible is named by the class that declares it, the others by the class the reference
 * names.</p>
 */
@RequiredArgsConstructor
final class LinkageResolver {
	private final ClassPath classpath;

	/**
	 * Finds why a reference does not link.
	 *
	 * @param reference the reference
	 * @return why it does not link and what is wrong, or {@code null} when it links
	 * @throws IllegalArgumentException when a class file it reads cannot be read
	 */
	@Nullable Failure failure(@NotNull LinkageReference reference) {
		String ownerClass = "class " + LinkageReference.binaryName(reference.owner());
		ClassHeader owner = classpath.header(reference.owner());
		if (owner == null) return new Failure(ProblemKind.MISSING_CLASS, ownerClass);
		if (!accessible(owner.access(), owner.name(), reference.from())) return new Failure(ProblemKind.INACCESSIBLE, ownerClass);

		Set<Requirement> requirements = reference.requirements();
		if (requirements.contains(Requirement.CLASS) && owner.isInterface()) return new Failure(ProblemKind.CLASS_EXPECTED, ownerClass);
		if (requirements.contains(Requirement.INTERFACE) && !owner.isInterface())
			return new Failure(ProblemKind.INTERFACE_EXPECTED, ownerClass);
		if (reference.kind() == ReferenceKind.CLASS) return null;

		ClassHeader declaring = declaring(reference);
		if (declaring == null) return new Failure(ProblemKind.MISSING_MEMBER, reference.subject());

		int access = declaring.memberAccess(reference);
		boolean isStatic = (access & Opcodes.ACC_STATIC) != 0;
		if (requirements.contains(Requirement.STATIC) && !isStatic) return new Failure(ProblemKind.STATIC_EXPECTED, reference.subject());
		if (requirements.contains(Requirement.INSTANCE) && isStatic) return new Failure(ProblemKind.INSTANCE_EXPECTED, reference.subject());
		if (accessible(access, declaring.name(), reference.from())) return null;

		String declared = reference.kind().name().toLowerCase(Locale.ROOT) + " " + LinkageReference.binaryName(declaring.name())
				+ " " + reference.member();
		return new Failure(ProblemKind.INACCESSIBLE, declared);
	}

	private @Nullable ClassHeader declaring(LinkageReference reference) {
		if (!isInitializer(reference)) return declaring(reference, reference.owner(), new HashSet<>());

		ClassHeader owner = classpath.header(reference.owner());
		return owner != null && owner.memberAccess(reference) != null ? owner : null;
	}

	private @Nullable ClassHeader declaring(LinkageReference reference, String type, Set<String> visited) {
		if (!visited.add(type)) return null;

		ClassHeader header = classpath.header(type);
		if (header == null) return null;
		if (header.memberAccess(reference) != null) return header;

		for (String supertype : header.supertypes()) {
			ClassHeader declaring = declaring(reference, supertype, visited);
			if (declaring != null) return declaring;
		}
		return null;
	}

	private boolean accessible(int access, String declaring, String from) {
		if ((access & Opcodes.ACC_PUBLIC) != 0) return true;
		if ((access & Opcodes.ACC_PRIVATE) != 0) return topLevel(declaring).equals(topLevel(from));
		if (packageOf(declaring).equals(packageOf(from))) return true;

		return (access & Opcodes.ACC_PROTECTED) != 0 && extendsClass(from, declaring);
	}

	private boolean extendsClass(String type, String superclass) {
		Set<String> visited = new HashSet<>();
		String current = type;
		while (current != null && visited.add(current)) {
			if (current.equals(superclass)) return true;

			ClassHeader header = classpath.header(current);
			current = header == null ? null : header.superclass();
		}
		return false;
	}

	private static boolean isInitializer(LinkageReference reference) {
		return reference.kind() == ReferenceKind.METHOD
				&& (reference.member().startsWith("<init>(") || reference.member().startsWith("<clinit>("));
	}

	private static String packageOf(String className) {
		int separator = className.lastIndexOf('/');
		return separator < 0 ? "" : className.substring(0, separator);
	}

	private static String topLevel(String className) {
		int nested = className.indexOf('$', className.lastIndexOf('/') + 1);
		return nested < 0 ? className : className.substring(0, nested);
	}

	/**
	 * Why a reference does not link, and what is wrong: the named class for a problem with the class, else what the
	 * reference names.
	 */
	record Failure(@NotNull ProblemKind kind, @NotNull String subject) {
	}
}
