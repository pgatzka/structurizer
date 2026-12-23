# Contributing

Thank you for helping to improve Structurizer. This project follows a
[code of conduct](CODE_OF_CONDUCT.md); by taking part you agree to it.

## Reporting bugs and suggesting features

Use the issue forms of the repository. For a bug, the most useful thing
is the smallest JSON input that shows the problem, together with your
`structurizer { ... }` configuration.

Report security problems privately, as described in
[SECURITY.md](SECURITY.md).

## Building and testing

You need a JDK, version 21 or newer, because the formatter and Error
Prone do not run on older ones; on an older JDK the build stops with a
message. Gradle is provided by the wrapper.

The plugin itself supports Java 17. To run the tests on another Java
version than the one Gradle runs on, name it:

```bash
./gradlew check -PtestJavaVersion=17
```

Gradle then needs to find a JDK of that version on the machine.

```bash
./gradlew check
```

`check` runs the unit tests, the functional tests, the format check,
Error Prone with NullAway, the Javadoc check and the coverage check. The
functional tests start real Gradle builds and download dependencies from
Maven Central, so they need network access. The coverage report is
written to `plugin/build/reports/jacoco/test/html/index.html`.

A change in how files are read should also pass the large-file test,
which is not part of `check`:

```bash
./gradlew largeFileTest
```

## Making a change

1. For anything larger than a small fix, open an issue first so the
   approach can be agreed on before you write code.
1. Create a branch from `main`.
1. Add or update tests. A change in the generated code needs a test that
   shows the JSON input and the expected output.
1. Add an entry under "Unreleased" in [CHANGELOG.md](CHANGELOG.md) if
   users will notice the change.
1. Run `./gradlew check` and open a pull request.

## Code style

Java sources follow the Google Java Style as produced by
google-java-format: two spaces of indentation and at most 100 columns.
The [.editorconfig](.editorconfig) file sets up most editors for it.
Format your change before you commit:

```bash
./gradlew spotlessApply
```

The compiler treats warnings as errors. The code is checked by NullAway:
everything that can be null is marked with `@Nullable` from JSpecify.

## License of contributions

Contributions are accepted under the [Apache License 2.0](LICENSE), the
license of the project.
