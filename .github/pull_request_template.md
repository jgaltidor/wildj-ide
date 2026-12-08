## Summary



## Checks

- [ ] CI passes (both jobs: `verify`, and `libraries`, the whole libraries). For a change to the adapter, `mvn verify` also passed locally (with wildj in Maven local: `./gradlew publishToMavenLocal` in `../wildj`). Markdown-only changes skip CI.
- [ ] `CHANGELOG.md` `[Unreleased]` updated, if the change is notable.
