package me.whereareiam.toolkit.linkage.model;

import lombok.Value;
import me.whereareiam.toolkit.linkage.type.ProblemKind;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * One way in which compiled classes do not link against a class path: what is wrong with which class or member, and
 * every class whose code references it that way.
 */
@Value
public class LinkageProblem implements Comparable<LinkageProblem> {
	private static final int NAMED_REFERRERS = 3;

	/**
	 * Why the references do not link.
	 */
	@NotNull ProblemKind kind;

	/**
	 * What the references name, such as {@code class a.b.C} or {@code method a.b.C m()V}.
	 */
	@NotNull String subject;

	/**
	 * Binary names of the classes whose code holds the references.
	 */
	@NotNull SortedSet<String> referencedBy;

	/**
	 * Creates a problem.
	 *
	 * @param kind why the references do not link
	 * @param subject what they name
	 * @param referencedBy binary names of the classes that hold them
	 */
	public LinkageProblem(@NotNull ProblemKind kind, @NotNull String subject, @NotNull SortedSet<String> referencedBy) {
		this.kind = kind;
		this.subject = subject;
		this.referencedBy = Collections.unmodifiableSortedSet(new TreeSet<>(referencedBy));
	}

	/**
	 * Says what is wrong, without the referencing classes.
	 *
	 * @return such as {@code missing method a.b.C m()V}
	 */
	public @NotNull String message() {
		return kind.describe(subject);
	}

	/**
	 * Says what is wrong and which classes reference it, naming the first few.
	 *
	 * @return such as {@code missing class a.b.C, referenced by x.Y and 2 more}
	 */
	@Override
	public String toString() {
		String named = String.join(", ", referencedBy.stream().limit(NAMED_REFERRERS).toList());
		int more = referencedBy.size() - NAMED_REFERRERS;

		return message() + ", referenced by " + named + (more > 0 ? " and " + more + " more" : "");
	}

	@Override
	public int compareTo(@NotNull LinkageProblem other) {
		int subjects = subject.compareTo(other.subject);
		return subjects != 0 ? subjects : kind.compareTo(other.kind);
	}
}
