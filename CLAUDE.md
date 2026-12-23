# Structurizer

Gradle plugin that generates Java records from JSON sample files. What it
does for users, and all options, are described in `README.md`; do not
repeat that here.

## Commands

```bash
./gradlew check            # everything: tests, format, lint, coverage
./gradlew spotlessApply    # format the Java sources
./gradlew test             # unit tests only
./gradlew functionalTest   # TestKit tests, start real Gradle builds
./gradlew largeFileTest    # 300 MB input with a 96 MB heap, not in check
./gradlew sonar            # needs SONAR_TOKEN and a finished check
./gradlew publishPlugins   # release only, never run it unasked
```

The functional tests need network access to Maven Central.

## Architecture

- The package `io.github.pgatzka.structurizer.internal` holds the
  inference and code generation. It must not use any Gradle type, so it
  can be tested without Gradle.
- The classes directly in `io.github.pgatzka.structurizer` are the
  public API of the plugin: the plugin, the extension and the task.
- Input files can be several gigabytes. Read them only as a stream, and
  never keep anything per value or per map key; memory may only grow
  with the structure of the JSON.

## Rules

- Generated code must be deterministic: the same input gives the same
  files, byte for byte, on every operating system.
- Generated records must compile without warnings.
- A change in behavior that users can see needs an update of `README.md`
  and an entry in `CHANGELOG.md`.
- Supported are only the latest Gradle version and Java 17 or newer;
  the plugin itself is compiled for Java 17.
- The plugin never adds dependencies to the consuming project.
- Never commit, push, tag or release without being asked.

## Pitfalls

- Gradle must run on JDK 21 or newer, because google-java-format and
  Error Prone need it; the build stops on an older JDK. Java 17 is
  covered by `./gradlew check -PtestJavaVersion=17`, which runs the
  tests and the TestKit builds on that version. CI does this for 17, 21
  and 25.
- The compiler runs with `-Werror`, and NullAway treats both packages as
  `@NullMarked`; mark everything that can be null with `@Nullable`.
- Coverage of the plugin and the task comes from the Gradle daemons that
  TestKit starts, through a JaCoCo agent set in the `gradle.properties`
  of each test project. The functional test task fails when the
  daemons wrote no coverage data.
- `check` fails below the coverage minimum in `plugin/build.gradle.kts`.
  Raise the minimum when coverage rises; do not lower it.
- Public classes outside `internal` need complete Javadoc; the `javadoc`
  task fails on any warning.
