plugins {
    `java-library`
    `maven-publish`
    id("io.freefair.lombok") version "9.8.3"
}

description = "Checks that compiled classes link against a class path as the JVM links them, from class files alone"

dependencies {
    api("org.ow2.asm:asm:9.11.1")

    compileOnly("org.jetbrains:annotations:26.1.0")

    testImplementation("org.assertj:assertj-core:3.27.7")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")

    testCompileOnly("org.jetbrains:annotations:26.1.0")

    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.3")
}

lombok {
    version.set("1.18.42")
}

java {
    withSourcesJar()
    withJavadocJar()
}
