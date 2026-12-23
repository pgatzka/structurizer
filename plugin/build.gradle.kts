import java.io.RandomAccessFile
import net.ltgt.gradle.errorprone.errorprone

plugins {
    `java-gradle-plugin`
    jacoco
    alias(libs.plugins.spotless)
    alias(libs.plugins.errorprone)
    alias(libs.plugins.sonarqube)
    alias(libs.plugins.plugin.publish)
}

repositories {
    mavenCentral()
}

// google-java-format 2.0.0 and Error Prone 2.54.0 are compiled for Java 21, so Gradle itself has to
// run on JDK 21 or newer. Older Java versions are covered by running the tests on them, see
// `testJavaVersion` below.
require(JavaVersion.current() >= JavaVersion.VERSION_21) {
    "Building structurizer needs Gradle to run on JDK 21 or newer, but it runs on JDK " +
        "${JavaVersion.current()}. Use -PtestJavaVersion=17 to run the tests on an older Java."
}

/** The real JaCoCo agent jar, to be loaded into the Gradle daemons that TestKit starts. */
val jacocoRuntime = configurations.create("jacocoRuntime") {
    isCanBeConsumed = false
}

dependencies {
    // Streaming JSON parser, so that huge input files are never loaded into memory.
    implementation(libs.jackson.core)
    implementation(libs.jspecify)

    errorprone(libs.errorprone.core)
    errorprone(libs.nullaway)

    jacocoRuntime(variantOf(libs.jacoco.agent) { classifier("runtime") })

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

gradlePlugin {
    website = "https://github.com/pgatzka/structurizer"
    vcsUrl = "https://github.com/pgatzka/structurizer"
    plugins {
        create("structurizer") {
            id = "io.github.pgatzka.structurizer"
            implementationClass = "io.github.pgatzka.structurizer.StructurizerPlugin"
            displayName = "Structurizer"
            description =
                "Generates Java records from JSON sample files of any size, telling integral from " +
                "floating point numbers, nullable from non-null values and map-like objects from " +
                "structured ones."
            tags = listOf("json", "code-generation", "records", "pojo", "jackson", "jspecify")
        }
    }
}

tasks.withType<JavaCompile>().configureEach {
    // Gradle 9 itself runs on Java 17 or newer.
    options.release = 17
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    options.errorprone {
        // Gradle injects services through abstract getters.
        disable("JavaxInjectOnAbstractMethod", "InjectOnConstructorOfAbstractClass")
        error("NullAway")
        option("NullAway:OnlyNullMarked", "true")
        option("NullAway:JSpecifyMode", "true")
    }
}

spotless {
    java {
        target("src/*/java/**/*.java")
        googleJavaFormat(libs.versions.google.java.format.get())
    }
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

// Add a source set for the functional test suite
val functionalTestSourceSet = sourceSets.create("functionalTest") {
}

configurations["functionalTestImplementation"].extendsFrom(configurations["testImplementation"])
configurations["functionalTestRuntimeOnly"].extendsFrom(configurations["testRuntimeOnly"])

gradlePlugin.testSourceSets.add(functionalTestSourceSet)

// -PtestJavaVersion=17 runs the unit tests, and with them the builds that TestKit starts, on that
// Java version, while Gradle itself keeps running on its own JDK. CI uses this for its Java matrix.
val testJavaVersion = providers.gradleProperty("testJavaVersion").map { JavaLanguageVersion.of(it) }

tasks.withType<Test>().configureEach {
    if (testJavaVersion.isPresent) {
        javaLauncher = javaToolchains.launcherFor { languageVersion = testJavaVersion }
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform {
        excludeTags("large")
    }
}

/** Coverage of the plugin code that runs inside the Gradle daemons started by TestKit. */
val testKitCoverage = layout.buildDirectory.file("jacoco/functionalTestKit.exec")

val functionalTest = tasks.register<Test>("functionalTest") {
    description = "Runs the plugin in real builds with Gradle TestKit."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = functionalTestSourceSet.output.classesDirs
    classpath = functionalTestSourceSet.runtimeClasspath
    useJUnitPlatform()

    val agentJar = jacocoRuntime.elements.map { it.single().asFile.absolutePath }
    val coverageFile = testKitCoverage.map { it.asFile }
    inputs.files(jacocoRuntime).withPropertyName("jacocoRuntime").withNormalizer(ClasspathNormalizer::class)
    outputs.file(testKitCoverage).withPropertyName("testKitCoverage")
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOf(
                "-Dstructurizer.jacoco.agent=${agentJar.get()}",
                "-Dstructurizer.jacoco.destfile=${coverageFile.get().absolutePath}",
            )
        },
    )
    doFirst {
        coverageFile.get().delete()
    }
    doLast {
        // The daemons write their coverage when they exit, shortly after the test JVM has ended.
        // Wait until the file is there, no longer locked and no longer growing.
        val file = coverageFile.get()
        val deadline = System.currentTimeMillis() + 60_000
        var stableSince = 0L
        var lastLength = -1L
        while (System.currentTimeMillis() < deadline) {
            val length = if (file.exists()) file.length() else -1L
            val free =
                length > 0 &&
                    runCatching {
                        RandomAccessFile(file, "rw").use { raf ->
                            raf.channel.tryLock()?.also { it.release() } != null
                        }
                    }.getOrDefault(false)
            if (free && length == lastLength) {
                if (stableSince == 0L) stableSince = System.currentTimeMillis()
                if (System.currentTimeMillis() - stableSince >= 1_500) break
            } else {
                stableSince = 0L
            }
            lastLength = length
            Thread.sleep(250)
        }
        // Without this file the coverage rule would fail with a misleading "coverage too low".
        check(file.exists() && file.length() > 0) {
            "The TestKit daemons wrote no coverage data to $file within 60 seconds."
        }
    }
}

val largeFileTest = tasks.register<Test>("largeFileTest") {
    description = "Infers the structure of a JSON file of several hundred MB with a small heap."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("large")
    }
    maxHeapSize = "96m"
    systemProperty("structurizer.largeFile.megabytes", providers.gradleProperty("largeFileMegabytes").getOrElse("300"))
    extensions.configure<JacocoTaskExtension> {
        isEnabled = false
    }
    testLogging {
        showStandardStreams = true
    }
}

val coverageData =
    files(tasks.named<Test>("test").map { it.extensions.getByType<JacocoTaskExtension>().destinationFile!! }, testKitCoverage)
        .filter { it.exists() }

tasks.named<JacocoReport>("jacocoTestReport") {
    description = "Merged coverage report of the unit tests and the TestKit builds."
    dependsOn(tasks.named("test"), functionalTest)
    executionData.setFrom(coverageData)
    reports {
        xml.required = true
        html.required = true
    }
}

tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
    dependsOn(tasks.named("test"), functionalTest)
    executionData.setFrom(coverageData)
    // Measured when the rule was added: 94.0 % of lines, 86.8 % of branches.
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = "0.93".toBigDecimal()
            }
            limit {
                counter = "BRANCH"
                minimum = "0.85".toBigDecimal()
            }
        }
    }
}

tasks.named<Javadoc>("javadoc") {
    // Only the public API is documented; everything in `internal` may change at any time.
    exclude("**/internal/**")
    (options as StandardJavadocDocletOptions).apply {
        addBooleanOption("Xdoclint:all", true)
        addBooleanOption("Werror", true)
    }
}

tasks.named<ValidatePlugins>("validatePlugins") {
    enableStricterValidation = true
    failOnWarning = true
}

tasks.named<Task>("check") {
    dependsOn(
        functionalTest,
        tasks.named("javadoc"),
        tasks.named("jacocoTestReport"),
        tasks.named("jacocoTestCoverageVerification"),
    )
}

sonar {
    properties {
        property("sonar.projectKey", "pgatzka_structurizer")
        property("sonar.organization", "pgatzka")
        property("sonar.host.url", "https://sonarcloud.io")
        property("sonar.projectName", "structurizer")
        property("sonar.tests", "src/test/java,src/functionalTest/java")
        property(
            "sonar.coverage.jacoco.xmlReportPaths",
            layout.buildDirectory.file("reports/jacoco/test/jacocoTestReport.xml").get().asFile.path,
        )
        property(
            "sonar.junit.reportPaths",
            listOf("test", "functionalTest").joinToString(",") {
                layout.buildDirectory.dir("test-results/$it").get().asFile.path
            },
        )
    }
}
