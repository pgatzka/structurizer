# No deprecated APIs

Never use anything that is marked as deprecated: APIs, build script
syntax, plugin options or command line flags. Use the documented
replacement instead.

This applies to the build scripts, the plugin code and the tests.
Run `./gradlew check --warning-mode all` to find deprecations; the
build must report none.

If no non-deprecated alternative exists, stop and ask before using
the deprecated one.

Why: deprecated APIs can be removed without notice, which breaks the
build or the plugin on the next Gradle or Kotlin upgrade.

Wrong: `val functionalTest by tasks.registering(Test::class) { }`

Right: `val functionalTest = tasks.register<Test>("functionalTest") { }`
