# Changelog

All notable changes to wildj-ide are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- The repository: README, Apache License 2.0, `CLAUDE.md`, and the plan (`docs/roadmap.md`).
- The Tycho build (Tycho 5.0.4): a target platform with Eclipse 2026-09 and wildj from Maven local, the `core` and `ui` bundles, a headless test bundle, a feature and a p2 update site; `mvn verify` builds and tests it.
- `core`: a Java project's compilation units as wildj's sources (`ProjectSources`), progress and cancellation from Eclipse's progress monitor, and `ProjectAnalysis.rewrite`.
- `ui`: the command "Count Wildcard Rewrites" on a Java project (in the Package Explorer or the Project Explorer), which runs wildj and reports the number of edits without changing anything.
- `docs/user-guide.md`: installing the plugin in Eclipse and using it, step by step; `examples/sample-project`, a Maven project to try it on.
- `DEVELOPMENT.md`: how the plugin is built and how its code works, and the steps that created it.
