## Summary



## Checks

- [ ] CI passes (its jobs: `verify`; `libraries`, the whole libraries, in four jobs; and `vscode`, the VS Code extension). For a change to the adapter, `mvn verify` also passed locally (with wildj in Maven local: `./gradlew publishToMavenLocal` in `../wildj`). Markdown-only changes skip the jobs, and the required `ci` check passes.
- [ ] `CHANGELOG.md` `[Unreleased]` updated, if the change is notable.
