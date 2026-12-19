package me.whereareiam.toolkit.linkage;

import me.whereareiam.toolkit.linkage.model.LinkageReference;
import me.whereareiam.toolkit.linkage.type.ReferenceKind;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClassPathTest {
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
	void listsTheClassesOfItsRootsWithoutTheJdk() throws IOException {
		try (ClassPath release = fixture.classPath(fixture.laterRelease(), directory.resolve("missing"))) {
			assertThat(release.classNames()).isEqualTo(Set.of("lib/Api", "lib/Base", "lib/Handler", "lib/Listener"));
			assertThat(release.contains("lib/Api")).isTrue();
			assertThat(release.contains("java/lang/Object")).isFalse();
		}
	}

	@Test
	void readsJdkClassesFromEveryModuleOfTheGivenInstallation() {
		JdkClasses jdk = fixture.jdk();

		assertThat(jdk.contains("java/lang/String")).isTrue();
		assertThat(jdk.contains("java/sql/Connection")).isTrue();
		assertThat(jdk.header("java/util/List")).satisfies(header -> assertThat(header.isInterface()).isTrue());
		assertThat(jdk.contains("lib/Api")).isFalse();
		assertThat(jdk.contains("Unnamed")).isFalse();
	}

	@Test
	void givesTheHeaderOfAClassOfItsRootsElseOfTheJdk() throws IOException {
		try (ClassPath release = fixture.classPath(fixture.firstRelease())) {
			assertThat(release.header("lib/Api")).satisfies(api -> {
				assertThat(api.superclass()).isEqualTo("lib/Base");
				assertThat(api.isEnum()).isFalse();
			});
			assertThat(release.header("java/util/concurrent/TimeUnit")).satisfies(unit -> assertThat(unit.isEnum()).isTrue());
			assertThat(release.header("lib/Missing")).isNull();
		}
	}

	@Test
	void opensTheClassFileOfAClassOfItsRootsAndNoneOfTheJdk() throws IOException {
		try (ClassPath release = fixture.classPath(fixture.firstRelease())) {
			assertThat(release.reader("lib/Api").getClassName()).isEqualTo("lib/Api");
			assertThatThrownBy(() -> release.reader("java/lang/String"))
					.isInstanceOf(IllegalArgumentException.class)
					.hasMessage("No root of the class path holds java/lang/String");
		}
	}

	@Test
	void namesAClassFileNewerThanTheLinkageCheckReads() throws IOException {
		Path classes = directory.resolve("future");
		byte[] api = Files.readAllBytes(fixture.firstRelease().resolve("lib/Api.class"));
		api[6] = 0;
		api[7] = 99;
		Files.createDirectories(classes.resolve("lib"));
		Files.write(classes.resolve("lib/Api.class"), api);

		try (ClassPath future = fixture.classPath(classes)) {
			LinkageResolver resolver = new LinkageResolver(future);
			LinkageReference reference = new LinkageReference("demo/Caller", ReferenceKind.CLASS, "lib/Api", "", Set.of());

			assertThatThrownBy(() -> resolver.failure(reference))
					.isInstanceOf(IllegalArgumentException.class)
					.hasMessageContaining("lib/Api.class has class file version 99 (Java 55)")
					.hasMessageContaining("use a newer ASM");
		}
		assertThatThrownBy(() -> Linkage.of(List.of(classes))).hasMessageContaining("class file version 99");
	}
}
