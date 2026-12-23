# Security policy

## Supported versions

Only the latest released version receives security fixes.

## Reporting a vulnerability

Do not open a public issue for a security problem.

Report it privately through GitHub's
[private vulnerability reporting form](https://github.com/pgatzka/structurizer/security/advisories/new)
of this repository. Include:

- The plugin version and the Gradle version
- What an attacker can do, and under which conditions
- Steps or a minimal project that reproduce the problem

You can expect a first answer within a week. Once a fix is released, the
advisory is published and you are credited, unless you prefer not to be.

## Scope

The plugin reads JSON files and writes Java source files during a build.
Of particular interest are reports where a crafted JSON file makes the
plugin write outside its output directory, generate code that does
something other than declare data types, or exhaust memory in a way the
documented limits should prevent.
