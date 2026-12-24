## What and why

## What an app notices

<!-- Changed behavior, new or deprecated API, a new version of a dependency. "Nothing" is a good answer. -->

## Checks

- [ ] `./gradlew test -x testDebugUnitTest ktlintCheck` passes, a fix has a test that failed before it
- [ ] `./exportApi.sh` is run and the changed `api/` files are committed
- [ ] The API stays compatible: nothing public is removed or renamed, a new parameter is last and has a default value
- [ ] Changed `inline` functions with `reified` types are checked by hand, they are not in the `api/` files
- [ ] `CHANGELOG.md` has an entry under `Unreleased`
- [ ] A change of the UI has a screenshot or a recording
