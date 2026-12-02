package me.whereareiam.toolkit.linkage;

import me.whereareiam.toolkit.linkage.model.LinkageReference;
import me.whereareiam.toolkit.linkage.type.ProblemKind;
import me.whereareiam.toolkit.linkage.type.ReferenceKind;
import me.whereareiam.toolkit.linkage.type.Requirement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class LinkageResolverTest {
	@TempDir
	Path directory;

	private LinkageFixture fixture;

	@BeforeEach
	void compileFixture() {
		fixture = new LinkageFixture(directory);
	}

	@AfterEach
	void closeFixture() throws IOException {
		fixture.close();
	}

	@Test
	void resolvesMembersInheritedFromLibraryAndJdkSupertypes() throws IOException {
		try (ClassPath release = fixture.classPath(fixture.laterRelease())) {
			LinkageResolver resolver = new LinkageResolver(release);

			assertThat(resolver.failure(reference(ReferenceKind.METHOD, "lib/Api", "inherited()V", Requirement.INSTANCE))).isNull();
			assertThat(resolver.failure(reference(ReferenceKind.METHOD, "lib/Api", "hashCode()I", Requirement.INSTANCE))).isNull();
			assertThat(resolver.failure(reference(ReferenceKind.FIELD, "lib/Api", "NAME:Ljava/lang/String;", Requirement.STATIC)))
					.isEqualTo(new LinkageResolver.Failure(ProblemKind.MISSING_MEMBER, "field lib.Api NAME:Ljava/lang/String;"));
		}
	}

	@Test
	void resolvesAConstructorOnlyOnTheClassItNames() throws IOException {
		try (ClassPath release = fixture.classPath(fixture.laterRelease())) {
			LinkageResolver resolver = new LinkageResolver(release);

			assertThat(resolver.failure(reference(ReferenceKind.METHOD, "lib/Api", "<init>()V", Requirement.INSTANCE))).isNull();
			assertThat(resolver.failure(reference(ReferenceKind.METHOD, "lib/Listener", "<init>()V", Requirement.INSTANCE)))
					.isEqualTo(new LinkageResolver.Failure(ProblemKind.MISSING_MEMBER, "method lib.Listener <init>()V"));
		}
	}

	@Test
	void reportsAStaticMemberLinkedThroughAnInstanceAndAMissingClass() throws IOException {
		try (ClassPath release = fixture.classPath(fixture.firstRelease())) {
			LinkageResolver resolver = new LinkageResolver(release);

			assertThat(resolver.failure(reference(ReferenceKind.METHOD, "lib/Api", "count()I", Requirement.INSTANCE)))
					.isEqualTo(new LinkageResolver.Failure(ProblemKind.INSTANCE_EXPECTED, "method lib.Api count()I"));
			assertThat(resolver.failure(reference(ReferenceKind.CLASS, "lib/Gone", "")))
					.isEqualTo(new LinkageResolver.Failure(ProblemKind.MISSING_CLASS, "class lib.Gone"));
		}
	}

	private static LinkageReference reference(ReferenceKind kind, String owner, String member, Requirement... requirements) {
		return new LinkageReference("demo/Caller", kind, owner, member, Set.of(requirements));
	}
}
