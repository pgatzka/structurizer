plugins {
    `java-gradle-plugin`
    jacoco
    alias(libs.plugins.org.jetbrains.kotlin.jvm)
    alias(libs.plugins.com.diffplug.spotless)
    alias(libs.plugins.org.sonarqube)
}

group = "io.github.pgatzka"

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(libs.org.jetbrains.kotlin.kotlin.test)

    testRuntimeOnly(libs.org.junit.platform.junit.platform.launcher)
}

gradlePlugin {
    plugins.create("structurizer") {
        id = "io.github.pgatzka.structurizer"
        implementationClass = "io.github.pgatzka.StructurizerPlugin"
    }
}

val functionalTestSourceSet =
    sourceSets.create("functionalTest") {
    }

configurations["functionalTestImplementation"].extendsFrom(configurations["testImplementation"])
configurations["functionalTestRuntimeOnly"].extendsFrom(configurations["testRuntimeOnly"])

val functionalTest =
    tasks.register<Test>("functionalTest") {
        testClassesDirs = functionalTestSourceSet.output.classesDirs
        classpath = functionalTestSourceSet.runtimeClasspath
        useJUnitPlatform()
    }

gradlePlugin.testSourceSets.add(functionalTestSourceSet)

spotless {
    kotlin {
        ktlint()
    }
    kotlinGradle {
        ktlint()
    }
}

sonar {
    properties {
        property("sonar.host.url", "https://sonarcloud.io")
        property("sonar.organization", "pgatzka")
        property("sonar.projectKey", "io.github.pgatzka:structurizer")
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    finalizedBy(tasks.named("jacocoTestReport"))
}

tasks.named<JacocoReport>("jacocoTestReport") {
    dependsOn(tasks.named("test"))
    reports {
        xml.required = true
    }
}

tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
    dependsOn(tasks.named("test"))
    violationRules {
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

tasks.named<Task>("check") {
    dependsOn(functionalTest)
    dependsOn(tasks.named("jacocoTestCoverageVerification"))
}
