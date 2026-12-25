plugins {
    `java-library`
    `maven-publish`
}

description = "What a library states of its own API for shipshape to hold the builds that use it to"

java {
    withSourcesJar()
    withJavadocJar()
}
