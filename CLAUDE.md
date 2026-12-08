# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

`wildj-ide`: IDE plugins for refactoring Java generics by inferring wildcards, built on `wildj` (`../wildj`, private), which reimplements VarJ's analysis on Eclipse JDT. Eclipse first, then VS Code through jdt.ls, from this one repository. First target: the features of Java 7 and older, which wildj and VarJ refactor well, in projects at any source level up to 11 (wildj gives up rewrites involving Java 8+ features).

**Status:** Phase 0 (the repository and the plan), Phase 1 (the Tycho build, a first command, headless tests; CI still open) and Phase 2 (the adapter: selections, dependent projects in batches that must agree, LTK changes) are done. Phase 2 found that Eclipse's compiler (ECJ) rejects a rewrite javac accepts (`docs/ecj-differences.md`). The plugin now compiles its edits with ECJ and gives up what ECJ rejects (`EcjCheck`, done), and the bug is reported to Eclipse JDT once wildj and wildj-ide are public (the report is drafted in `docs/ecj-differences.md`; until then, nothing about it goes public). Phase 3, the refactoring in Eclipse ("Generalize Types with Wildcards": the Refactor menus and the Java editor's context menu, a wizard with an option, LTK's preview, undo and history), is done. Phase 4, checks on real projects, is done: 4a, the paper's five libraries (`LibrariesTest`), and 4b, wildj's Java 8+ libraries (`NewerLibrariesTest`: Guava 33, Commons Collections 4, JGraphT). Open: Guava 33 takes over 30 s to analyze (roadmap, "Open", 7). See `docs/roadmap.md`.

## Layout and commands

- `pom.xml` (parent and aggregator; Tycho 5.0.4), `releng/io.github.jgaltidor.wildj.ide.target/` (the target platform: Eclipse 2026-09's release repository, pinned, and wildj from Maven local; `eclipse-2023-12.target`, the oldest supported Eclipse, for `mvn verify -Peclipse-2023-12`), `bundles/io.github.jgaltidor.wildj.ide.core/` (no UI: `ProjectSources`, a batch of compilation units as wildj's `JdtSources`, keeping the text analyzed; `Selection`, selected elements → wildj's `only`; `WorkspaceAnalysis`, the selection's project and its dependents in batches that must agree; `EcjCheck`, which compiles a batch with the edits applied, in private working copies, so `WorkspaceAnalysis` gives up what ECJ would reject; `Changes`, edits → LTK changes, refusing stale text, and a `RefactoringStatus`; `GeneralizeTypesRefactoring`, the LTK refactoring, with `GeneralizeTypesDescriptor` and `GeneralizeTypesContribution` for the refactoring history; `MonitorProgress`), `bundles/io.github.jgaltidor.wildj.ide.ui/` (the Eclipse UI: the wizard, `OptionsPage`, and the menus, which take the older `actionSets` and `popupMenus` extension points because `org.eclipse.ui.menus` can't reach JDT's Refactor menus: `plugin.xml` explains), `tests/io.github.jgaltidor.wildj.ide.core.tests/` (headless workspace tests, JUnit 5 through tycho-surefire), `tests/io.github.jgaltidor.wildj.ide.ui.tests/` (`RefactoringUiTest`, in a running workbench: it opens a window for a few seconds; don't click in it. A dialog opened by a button in a dialog, such as LTK's status dialog, needs its own `timerExec` poll), `features/io.github.jgaltidor.wildj.ide.feature/` (the bundles and wildj), `releng/io.github.jgaltidor.wildj.ide.site/` (the p2 update site, `target/repository`). Each directory is named after its bundle, and keeps its PDE `.project` (and `.classpath`) in git.
- First publish wildj to Maven local: `./gradlew publishToMavenLocal` in `../wildj` (again whenever wildj changes; the target platform reads `io.github.jgaltidor:wildj:0.1.0-SNAPSHOT`). Then `mvn verify` (about a minute once the target platform is cached in `~/.m2`) builds the bundles, runs the tests headless, and builds the update site. `mvn verify -Plibraries` (with `JDK7_RT` and `JDK8_HOME` set, about 4 minutes) runs only the tests tagged `libraries`: the paper's five libraries as projects (`LibrariesTest`) and wildj's Java 8+ libraries (`NewerLibrariesTest`; fetch them first with `scripts/fetch-newer-libs.sh` in `../wildj`, or its cases are skipped); run it before finishing a change to the adapter, and after wildj changes its analysis. JDK 21 runs Maven, as it does wildj.
- The tests read wildj's and VarJ's test inputs from `../wildj` (its `varj` submodule checked out; `-Dwildj.repo=` to override). `InputsOracleTest` is the CLI oracle: the plugin's edits equal `JdtAnalyzer`'s standalone run on the same files, except those the ECJ check gives up (`ECJ_GIVEN_UP`, explained in `docs/ecj-differences.md`), and the workspace build (ECJ) has no new errors after the edits. Check rewrites with ECJ, not only javac: Eclipse users build with ECJ. Use `mvn clean verify` after removing or renaming classes (stale classes in `target/` still run).
- Bundle manifests are written by hand (`META-INF/MANIFEST.MF`, `Require-Bundle` as Eclipse's JDT clients do); a test bundle imports each JUnit package it uses (`org.junit.jupiter.api.function` for `assertThrows`).
- `examples/sample-project/`: a Maven project for users to import and try the plugin on (not in the build); `SampleProjectTest` checks the edits its README and `docs/user-guide.md` describe: update all three together.
- Docs: `docs/ecj-differences.md` (rewrites ECJ rejects and javac accepts, each with a minimal example in `docs/ecj-examples/`, kept out of `examples/`, which holds only projects to import whose rewrites compile with ECJ), `docs/user-guide.md` (installing and using the plugin, step by step: keep its menu paths and the sample's expected output current when the UI or the analysis changes), `DEVELOPMENT.md` (how the plugin is built, the steps that created it, the code, problems met: add to it as phases add pieces).
- To check the update site in a real Eclipse without touching the user's: clone `Eclipse.app` (`cp -cR` on macOS) into the scratchpad, install with p2's director (`eclipse -nosplash -application org.eclipse.equinox.p2.director -repository file:<site> -installIU io.github.jgaltidor.wildj.ide.feature.feature.group`), and check bundle states with the OSGi console (`DEVELOPMENT.md`, step 10).

## The roadmap

`docs/roadmap.md` is the plan and the source of truth for this repo's decisions and status. Read it before starting work, and update its status when a phase finishes. Decisions that concern wildj too are in wildj's `docs/roadmap.md` ("Repo 3: IDE plugins"); keep the two consistent. In wildj's roadmap, "Repo 1" is VarJ, "Repo 2" is wildj and "Repo 3" is this repo.

## Working across the three repos

Sessions can start here, in `../wildj` or in `../VarJ` (the clones sit side by side in `~/Documents/mywork/repos/`). wildj's `docs/roadmap.md` keeps the decisions that concern all three, and its "Open in wildj" lists the analysis work this plugin is waiting on (Guava 33's analysis time, type annotations). When the plugin needs an analysis change, make it in `../wildj` (its `CLAUDE.md`: a rule for Java ≤ 11 code is prototyped in VarJ first, in VarJ's own terms), then `./gradlew publishToMavenLocal` there and run `mvn verify` and `mvn verify -Plibraries` here. The library tests need `JDK7_RT` and `JDK8_HOME` (or `JAVA8_HOME`), and wildj's Java 8+ libraries fetched by its `scripts/fetch-newer-libs.sh`; without them cases are skipped, so check the skipped count.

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
