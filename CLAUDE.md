# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

`wildj-ide`: IDE plugins for refactoring Java generics by inferring wildcards, built on `wildj` (`../wildj`, private), which reimplements VarJ's analysis on Eclipse JDT. Eclipse first, then VS Code through jdt.ls, from this one repository. First target: the features of Java 7 and older, which wildj and VarJ refactor well, in projects at any source level up to 11 (wildj gives up rewrites involving Java 8+ features).

**Status:** Phase 0 (the repository and the plan) and Phase 1 (the Tycho build, a first command that runs wildj on a project, headless tests) are done, except CI. Next: Phase 2, the adapter. See `docs/roadmap.md`.

## Layout and commands

- `pom.xml` (parent and aggregator; Tycho 5.0.4), `releng/io.github.jgaltidor.wildj.ide.target/` (the target platform: Eclipse 2026-09's release repository, pinned, and wildj from Maven local), `bundles/io.github.jgaltidor.wildj.ide.core/` (no UI: `ProjectSources`, a project's compilation units as wildj's `JdtSources`; `MonitorProgress`; `ProjectAnalysis`), `bundles/io.github.jgaltidor.wildj.ide.ui/` (the Eclipse UI: for now the command "Count Wildcard Rewrites"), `tests/io.github.jgaltidor.wildj.ide.core.tests/` (headless workspace tests, JUnit 5 through tycho-surefire), `features/io.github.jgaltidor.wildj.ide.feature/` (the bundles and wildj), `releng/io.github.jgaltidor.wildj.ide.site/` (the p2 update site, `target/repository`). Each directory is named after its bundle, and keeps its PDE `.project` (and `.classpath`) in git.
- First publish wildj to Maven local: `./gradlew publishToMavenLocal` in `../wildj` (again whenever wildj changes; the target platform reads `io.github.jgaltidor:wildj:0.1.0-SNAPSHOT`). Then `mvn verify` (about a minute once the target platform is cached in `~/.m2`) builds the bundles, runs the tests headless, and builds the update site. JDK 21 runs Maven, as it does wildj.
- Bundle manifests are written by hand (`META-INF/MANIFEST.MF`, `Require-Bundle` as Eclipse's JDT clients do); a test bundle imports each JUnit package it uses (`org.junit.jupiter.api.function` for `assertThrows`).
- `examples/sample-project/`: a Maven project for users to import and try the plugin on (not in the build); `SampleProjectTest` checks the edits its README and `docs/user-guide.md` describe: update all three together.
- Docs: `docs/user-guide.md` (installing and using the plugin, step by step: keep its menu paths and the sample's expected output current when the UI or the analysis changes), `DEVELOPMENT.md` (how the plugin is built, the steps that created it, the code, problems met: add to it as phases add pieces).
- To check the update site in a real Eclipse without touching the user's: clone `Eclipse.app` (`cp -cR` on macOS) into the scratchpad, install with p2's director (`eclipse -nosplash -application org.eclipse.equinox.p2.director -repository file:<site> -installIU io.github.jgaltidor.wildj.ide.feature.feature.group`), and check bundle states with the OSGi console (`DEVELOPMENT.md`, step 10).

## The roadmap

`docs/roadmap.md` is the plan and the source of truth for this repo's decisions and status. Read it before starting work, and update its status when a phase finishes. Decisions that concern wildj too are in wildj's `docs/roadmap.md` ("Repo 3: IDE plugins"); keep the two consistent. In wildj's roadmap, "Repo 1" is VarJ, "Repo 2" is wildj and "Repo 3" is this repo.

## Private: keep it out of VarJ

This repository and `wildj` are **private**; VarJ (`jgaltidor/VarJ`) is **public**. Never mention `wildj`, `wildj-ide`, the JDT reimplementation, IDE plugins, or "Repo 2/3" in anything public in VarJ: its files, commit messages, PR titles and descriptions, or release notes. When work here needs a change in VarJ, describe it in VarJ in VarJ's own terms.

## Where things go

- **Analysis rules go in wildj, not here.** The plugin adapts the IDE to wildj's API (JDT model → compilation units with bindings; wildj's edits → LTK changes or LSP `WorkspaceEdit`s) and adds no rule of its own. A rule the plugin needs is specified and tested in wildj (and prototyped in VarJ when VarJ can parse the code).
- **wildj's CLI is the oracle.** On the same sources, the plugin's edits equal `wildj rewrite`'s, or the difference is explained.
- **A rewrite must never break compilation** (wildj's `CLAUDE.md`, "What makes a rewrite correct"). The plugin's own part of that: the analysis must cover every project that uses the code it rewrites, and edits must apply only to the text that was analyzed.

## Conventions

Carried over from wildj:
- Each phase or change gets its own branch off `main` and its own PR. Commit or push only when the user asks.
- `CHANGELOG.md` (Keep a Changelog, SemVer): add notable changes to `[Unreleased]` in the same PR.
- Java code is indented with 4 spaces (`.editorconfig`).
- License Apache 2.0. Eclipse and JDT are EPL-2.0: depend on them, don't copy their source into this repo's files.
