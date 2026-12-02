package me.whereareiam.toolkit.linkage;

import me.whereareiam.toolkit.linkage.model.LinkageProblem;
import me.whereareiam.toolkit.linkage.model.LinkageReference;
import me.whereareiam.toolkit.linkage.type.ReferenceKind;
import me.whereareiam.toolkit.linkage.type.Requirement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class LinkageTest {
	private static final String ADAPTER = "demo/adapter/Adapter";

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
	void collectsEachReferenceWithItsClassAndWhatItsInstructionRequires() {
		Set<LinkageReference> references = fixture.linkage().references();

		assertThat(references).contains(
				reference(ReferenceKind.CLASS, "lib/Base", "", Requirement.CLASS),
				reference(ReferenceKind.CLASS, "lib/Listener", "", Requirement.INTERFACE),
				reference(ReferenceKind.METHOD, "lib/Api", "count()I", Requirement.STATIC, Requirement.CLASS),
				reference(ReferenceKind.METHOD, "lib/Api", "kept()V", Requirement.INSTANCE, Requirement.CLASS),
				reference(ReferenceKind.METHOD, "lib/Handler", "handle()V", Requirement.INSTANCE, Requirement.INTERFACE),
				reference(ReferenceKind.FIELD, "lib/Api", "version:Ljava/lang/String;", Requirement.STATIC)
		);
		assertThat(references).extracting(LinkageReference::from).containsOnly(ADAPTER);
	}

	@Test
	void linksEveryReferenceOnTheReleaseTheClassesCompiledAgainst() throws IOException {
		try (ClassPath running = fixture.running(fixture.firstRelease())) {
			assertThat(fixture.linkage().problems(running)).isEmpty();
		}
	}

	@Test
	void reportsMissingMembersStaticAndInterfaceChangesAndNarrowerAccessOnALaterRelease() throws IOException {
		try (ClassPath running = fixture.running(fixture.laterRelease())) {
			assertThat(fixture.linkage().problems(running)).extracting(LinkageProblem::toString).containsExactly(
					"class lib.Handler is a class, linked as an interface, referenced by demo.adapter.Adapter",
					"method lib.Api count()I is not static, linked as static, referenced by demo.adapter.Adapter",
					"method lib.Api narrowed()V is not accessible, referenced by demo.adapter.Adapter",
					"missing method lib.Api removed()V, referenced by demo.adapter.Adapter"
			);
		}
	}

	@Test
	void reportsAClassThatIsNoLongerPublicOrThatBecameAnInterface() throws IOException {
		Path changed = fixture.compile("changed", List.of(),
				"package lib; interface Handler { void handle(); }",
				"package lib; public interface Base { default void inherited() {} }");

		try (ClassPath running = fixture.running(changed, fixture.firstRelease())) {
			assertThat(fixture.linkage().problems(running)).extracting(LinkageProblem::message).contains(
					"class lib.Base is an interface, linked as a class",
					"class lib.Handler is not accessible",
					"missing method demo.adapter.Adapter helper()V"
			);
		}
	}

	@Test
	void letsASubclassReachAProtectedMemberButNoClassReachAPrivateOne() throws IOException {
		Path privateBase = fixture.compile("private", List.of(),
				"package lib; public class Base { public void inherited() {} private void helper() {} }");

		try (ClassPath running = fixture.running(privateBase, fixture.firstRelease())) {
			assertThat(fixture.linkage().problems(running)).extracting(LinkageProblem::message)
					.containsExactly("method lib.Base helper()V is not accessible");
		}
	}

	@Test
	void namesEveryClassThatReferencesOneSubjectTheSameWay() throws IOException {
		Path users = fixture.compile("users", List.of(fixture.firstRelease()),
				"package demo.users; public class First { void use() { new lib.Api().removed(); } }",
				"package demo.users; public class Second { void use() { new lib.Api().removed(); } }");

		try (ClassPath running = fixture.classPath(users, fixture.laterRelease())) {
			assertThat(Linkage.of(List.of(users)).problems(running)).singleElement()
					.satisfies(problem -> assertThat(problem.referencedBy()).containsExactly("demo.users.First", "demo.users.Second"));
		}
	}

	private static LinkageReference reference(ReferenceKind kind, String owner, String member, Requirement... requirements) {
		return new LinkageReference(ADAPTER, kind, owner, member, Set.of(requirements));
	}
}
