# No experimental features

Never use experimental features or APIs, such as Kotlin APIs that
need an opt-in annotation or compiler flags that enable previews.

Pre-release versions count as experimental. Use only final releases
of Gradle, plugins and dependencies: no alpha, beta, RC, milestone
or snapshot versions.

This applies to the build scripts, the plugin code and the tests.

If something is needed and no stable alternative exists, stop and
ask before using the experimental one.

Why: experimental APIs can change or be removed without notice,
which breaks the build or the plugin on the next Gradle or Kotlin
upgrade.
