# GitHub actions pinned by commit SHA

Reference every GitHub action by its full commit SHA, followed by the
release version as a comment:

`uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1`

Never reference an action by a tag or a branch, such as `@v7` or
`@main`. Take the SHA from the latest final release of the action.

This applies to every workflow file in `.github/workflows/`. Actions
from this repository, referenced with a `./` path, need no SHA.

Why: a tag can be moved to different code after the fact, while a
commit SHA always refers to the same code.
