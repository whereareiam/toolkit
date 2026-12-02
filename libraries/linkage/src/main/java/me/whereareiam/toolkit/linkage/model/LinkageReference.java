package me.whereareiam.toolkit.linkage.model;

import lombok.Value;
import me.whereareiam.toolkit.linkage.type.ReferenceKind;
import me.whereareiam.toolkit.linkage.type.Requirement;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * A class, field or method that one compiled class links against, with what its instruction requires of it.
 *
 * <p>Class names are JVM internal names ({@code a/b/C$D}). The member is {@code name:descriptor} for a field,
 * {@code name(parameters)return} for a method and empty for a class.</p>
 */
@Value
public class LinkageReference implements Comparable<LinkageReference> {
	private static final Comparator<LinkageReference> ORDER = Comparator.comparing(LinkageReference::owner)
			.thenComparing(LinkageReference::kind)
			.thenComparing(LinkageReference::member)
			.thenComparing(LinkageReference::from)
			.thenComparing(reference -> reference.requirements().toString());

	/**
	 * The class whose code holds the reference.
	 */
	@NotNull String from;

	/**
	 * What the reference names.
	 */
	@NotNull ReferenceKind kind;

	/**
	 * The class the reference names, or whose member it names.
	 */
	@NotNull String owner;

	/**
	 * The member the reference names, empty for a class.
	 */
	@NotNull String member;

	/**
	 * What the instruction requires of what the reference names.
	 */
	@NotNull Set<Requirement> requirements;

	/**
	 * Creates a reference.
	 *
	 * @param from internal name of the class whose code holds it
	 * @param kind what it names
	 * @param owner internal name of the class it names, or whose member it names
	 * @param member {@code name:descriptor} of a field, {@code name(parameters)return} of a method, empty for a class
	 * @param requirements what its instruction requires
	 */
	public LinkageReference(
			@NotNull String from,
			@NotNull ReferenceKind kind,
			@NotNull String owner,
			@NotNull String member,
			@NotNull Set<Requirement> requirements
	) {
		this.from = from;
		this.kind = kind;
		this.owner = owner;
		this.member = member;
		this.requirements = requirements.isEmpty()
				? Collections.emptySet()
				: Collections.unmodifiableSet(EnumSet.copyOf(requirements));
	}

	/**
	 * Names what the reference names, as problems name it.
	 *
	 * @return such as {@code class a.b.C}, {@code field a.b.C NAME:I} or {@code method a.b.C m()V}
	 */
	public @NotNull String subject() {
		String owner = binaryName(this.owner);
		if (kind == ReferenceKind.CLASS) return "class " + owner;

		return kind.name().toLowerCase(Locale.ROOT) + " " + owner + " " + member;
	}

	/**
	 * Returns a class's binary name, which problems name it by.
	 *
	 * @param internalName internal name, such as {@code a/b/C$D}
	 * @return the binary name, such as {@code a.b.C$D}
	 */
	public static @NotNull String binaryName(@NotNull String internalName) {
		return internalName.replace('/', '.');
	}

	@Override
	public int compareTo(@NotNull LinkageReference other) {
		return ORDER.compare(this, other);
	}
}
