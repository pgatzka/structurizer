# No incubating Gradle APIs

Never use Gradle features or APIs that are incubating, meaning they
are annotated with `@Incubating` or described as incubating in the
Gradle documentation.

This applies to the build scripts, the plugin code and the tests.

If something is needed and no stable alternative exists, stop and
ask before using the incubating one.

Why: incubating APIs can change or be removed without notice, which
breaks the build or the plugin on the next Gradle or Kotlin upgrade.

Wrong: `gradlePlugin.testSourceSet(functionalTestSourceSet)`

Right: `gradlePlugin.testSourceSets.add(functionalTestSourceSet)`
