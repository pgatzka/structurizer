plugins {
    id("java-gradle-plugin")
    alias(libs.plugins.org.jetbrains.kotlin.jvm)
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(platform(libs.tools.jackson.jackson.bom))
    implementation(libs.tools.jackson.module.jackson.module.kotlin)
    implementation(libs.com.palantir.javapoet.javapoet)
    testImplementation(libs.org.jetbrains.kotlin.kotlin.test)
    testRuntimeOnly(libs.org.junit.platform.junit.platform.launcher)
}

val functionalTestSourceSet = sourceSets.create("functionalTest") {
}

configurations["functionalTestImplementation"].extendsFrom(configurations["testImplementation"])
configurations["functionalTestRuntimeOnly"].extendsFrom(configurations["testRuntimeOnly"])

val functionalTest = tasks.register<Test>("functionalTest") {
    description = "Runs the functional tests."
    testClassesDirs = functionalTestSourceSet.output.classesDirs
    classpath = functionalTestSourceSet.runtimeClasspath
    useJUnitPlatform()
}

gradlePlugin {
    plugins.create("structurizer") {
        id = "io.github.pgatzka.structurizer"
        implementationClass = "io.github.pgatzka.structurizer.StructurizerPlugin"
    }
    testSourceSets.add(functionalTestSourceSet)
}

tasks {
    named<Task>("check").configure {
        dependsOn(functionalTest)
    }
    named<Test>("test") {
        useJUnitPlatform()
    }
}