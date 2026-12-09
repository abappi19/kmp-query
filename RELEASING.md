# Releasing

1. In `gradle.properties`, set `VERSION_NAME` to the release version, without `-SNAPSHOT` (for example `2.1.0`).
2. In `CHANGELOG.md`:
   - Rename `## [Unreleased]` to `## [2.1.0] - YYYY-MM-DD`, and change its link line to `[2.1.0]: https://github.com/abappi19/kmp-query/releases/tag/2.1.0`.
   - Add a new empty `## [Unreleased]` section above it, with `[Unreleased]: https://github.com/abappi19/kmp-query/compare/2.1.0...HEAD`.
3. In `README.md`, set the version in the install snippet to `2.1.0`.
4. Commit and tag:
   ```
   git commit -am "Prepare version 2.1.0"
   git tag -am "Version 2.1.0" 2.1.0
   ```
5. In `gradle.properties`, set `VERSION_NAME` to the next snapshot (`2.2.0-SNAPSHOT`), then commit:
   ```
   git commit -am "Prepare next development version"
   ```
6. Push both commits and the tag:
   ```
   git push && git push --tags
   ```
   Pushing the tag runs `publish.yml`. It checks that the tag matches `VERSION_NAME`, publishes `kmp-query` and `kmp-query-compose` to Maven Central, and creates the GitHub release with the version's changelog section as notes.

`main` only takes changes through pull requests, so do steps 1 to 5 on a branch, open a pull request, and once it's merged, push the tag that points at the "Prepare version" commit:
```
git push origin 2.1.0
```
