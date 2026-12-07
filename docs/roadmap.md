# wildj-ide roadmap

Status: **Phase 0 (the repository and this plan) is done (2026-12-05, PR #1). wildj's Phase 7 (7a, 7b, 7c), which the plugin needs, is done (`../wildj/docs/roadmap.md`, "Repo 2", "Phases"). Phase 1, the Tycho build, is done (2026-12-06, branch `phase1-tycho-build`), except CI ("Open", 4). Next: Phase 2, the adapter.**

This repository is "Repo 3" of the plan in wildj's `docs/roadmap.md`: "Repo 1" is VarJ (public, the OOPSLA 2014 artifact), "Repo 2" is `wildj` (private; the analysis and the CLI on Eclipse JDT), and this is `wildj-ide` (private; the IDE plugins). wildj's roadmap keeps the decisions that concern both repos ("Repo 3: IDE plugins" there); this file is the plugin's plan.

## Goal

A refactoring, "Generalize Types with Wildcards", that adds or generalizes use-site wildcards in a selection (a project, package, file, type or member). It shows a preview of every edit across files with an explanation of each, and the user applies the edits, or undoes them, as with any Eclipse refactoring. The edits are wildj's: the same as `wildj rewrite` on the same sources.

First target (decided 2026-12-05, corrected the same day): **the features of Java 7 and older**, which is what wildj and VarJ refactor well (their rules come from the paper, which analyzed Java 5–7 code), in projects at any source level up to 11. In code that uses Java 8–11 features, wildj gives up rewrites that could break compilation (its Phase 7c); precise rules come with its Phase 8, and Java 12+ with its Phase 9.

Why the plugin now (decided 2026-12-05): to see what an IDE needs (projects, working copies, scope, preview, speed) before going further into newer Java.

## What makes a rewrite correct

The same rules as wildj's (its `CLAUDE.md`): a rewrite must never break compilation; sound and simple rules come before precise ones; give up return-type generalizations before parameter ones; a rewrite must not change which method a call resolves to. The plugin adds no analysis rules of its own: rules go in wildj (and are prototyped in VarJ where VarJ can parse the code). Two things are the plugin's job:
- **The scope must cover every use.** Influence crosses files and projects: rewriting a public declaration of project A can break project B, which depends on A. The plugin analyzes the selection's project together with the workspace projects that depend on it, and restricts the edits to the selection (wildj's `only`).
- **The edits must apply to what was analyzed.** If a file changes between the analysis and applying the edits (an unsaved editor, a build), LTK's checks reject the change instead of applying stale offsets.

## Design

- **wildj does the analysis; the plugin adapts.** The plugin gets `CompilationUnit`s with bindings from the workspace's JDT model and passes them to wildj's API (wildj's input mode (b), its Phase 7b), so the sources aren't parsed twice and the project's classpath, source level and unsaved editors are what the analysis sees. It turns wildj's edits (file, offset, length, replacement, explanation) into LTK `Change`s: a `TextFileChange` per file, one `ReplaceEdit` per edit, grouped so the preview shows each explanation.
- **wildj is a bundle, not a copy.** wildj's jar is an OSGi bundle (bnd, wildj's Phase 7a) that imports the IDE's JDT; the target platform reads it from Maven local (decided 2026-12-05, while both repos are private) through a Maven location. Later from GitHub Packages or Maven Central.
- **Build: Maven + Tycho** (decided; 5.0.4 as of 2026-12-05). **Target platform: Eclipse 2026-09** (JDT Core 3.47, the version wildj builds against). Java 21, as wildj.
- **Layout** (settled in Phase 1; Tycho expects each directory to be named after its bundle). The parent and aggregator POM is the root `pom.xml`, so `mvn verify` runs from the top; `releng/` holds the target platform and the update site:

```
wildj-ide/
  bundles/io.github.jgaltidor.wildj.ide.core/       # shared: JDT workspace model → wildj's API, edits → LTK changes; no UI
  bundles/io.github.jgaltidor.wildj.ide.ui/         # Eclipse: the refactoring's action, wizard and preview
  bundles/io.github.jgaltidor.wildj.ide.jdtls/      # later: the jdt.ls command handler
  tests/io.github.jgaltidor.wildj.ide.core.tests/   # headless workspace tests (tycho-surefire)
  features/io.github.jgaltidor.wildj.ide.feature/
  releng/io.github.jgaltidor.wildj.ide.target/      # the target platform (.target file)
  releng/io.github.jgaltidor.wildj.ide.site/        # the p2 update site (category.xml)
  pom.xml                                           # parent and aggregator
  vscode/                                           # later: the TypeScript extension that ships the jdt.ls bundle
```

## Phases

0. **The repository and this plan** (2026-12-05): README, Apache 2.0 license, `CLAUDE.md`, this roadmap.
1. **The Tycho build** (needs wildj's 7a): parent pom, the target platform (Eclipse 2026-09 and wildj from Maven local), the `core` and `ui` bundles, a test bundle, the feature and a p2 update site; a first command that runs wildj on a selected Java project and reports the number of edits, to prove wildj loads inside Eclipse with the IDE's JDT. `mvn verify` builds and tests headless. CI: see "Open". **Done 2026-12-06 (branch `phase1-tycho-build`), except CI:** Tycho 5.0.4, explicit POMs (not pomless). The target platform pins Eclipse 2026-09's release repository (`releases/2026-09/202609091000`: the platform and JDT features) and takes wildj from Maven local alone (`includeDependencyDepth="none"`). Qualifiers come from the last commit's time (jgit; a dirty tree falls back to a fixed time with a warning). `core` has `ProjectSources`, a `JdtSources` over a project's own source folders (one `createASTs` with `setProject`, units sorted by workspace path, files named by their location on disk), `MonitorProgress` (wildj's `Progress` on a `SubMonitor`) and `ProjectAnalysis.rewrite`; `ui` has the command "Count Wildcard Rewrites" in the context menu of a Java project, which runs wildj in a job and shows the number of edits. `core.tests` runs headless in a workspace (JUnit 5 through tycho-surefire): on a two-file project, the edits equal those of `JdtAnalyzer` reading the same files standalone (what `wildj rewrite` does); also an empty project, compile errors, and a canceled monitor. Checked by hand: the update site installs into Eclipse 2026-09 (4.41) with p2's director, and wildj, `core` and `ui` resolve there. Docs: `docs/user-guide.md` (installing and using the plugin, step by step, on `examples/sample-project`, a Maven project whose 3 edits `SampleProjectTest` checks) and `DEVELOPMENT.md` (the steps that created the plugin, and its code). Not checked: clicking the command in a running Eclipse (no UI tests yet). wildj's bundle has the same version in every build (`0.1.0.SNAPSHOT`, from Gradle), so reinstalling the update site doesn't replace an installed wildj: uninstall the feature first, until wildj's bundle gets a qualifier or a release version. Left for Phase 2: dependent projects, unsaved editors (the units are the model's handles, which read an open editor's primary working copy: to test, and to square with LTK's checks), `only` from the selection.
2. **The adapter** (`core`; needs wildj's 7b): the selection's project and its dependent workspace projects → the compilation units, with the project's classpath, compliance level and working copies, one batch per dependent project and the edits common to all batches ("Open", 1, decided); wildj's request (`only` from the selection; `--bodies` and `--all-private` as options); cancellation and progress from `IProgressMonitor`; edits → LTK changes; compile errors in the project reported as a warning, as the CLI does; until wildj's 7c, a warning that rewrites in projects at source level 8 or newer aren't checked against Java 8+ features. Tested in a headless workspace on wildj's and VarJ's test inputs imported as projects: **the plugin's edits must equal `wildj rewrite`'s on the same sources** (the CLI is the oracle; differences explained).
3. **The refactoring in Eclipse** (`ui`): "Generalize Types with Wildcards" in the Refactor menu, the Package Explorer's context menu and the Java editor; a wizard page with the options (analyze method bodies; private members); LTK's preview, undo and refactoring history. `checkFinalConditions` rejects a stale or empty selection.
4. **Checks on real projects** (Java 8–11 projects need wildj's 7c): the paper's five libraries (VarJ's `analyzed_libs/`) imported as Eclipse projects, and Java 8–11 projects: the edits equal the CLI's, and after applying them the workspace build has no new errors (compared with the errors before, as wildj's `CompileCheckTest` does). Time and memory on large projects; cancellation. Possibly a final check in the refactoring itself: reconcile the changed files in working copies and reject the change if it adds errors (a safety net, not a substitute for sound rules).
5. **Distribution of the Eclipse plugin**: the p2 update site; signing; Eclipse Marketplace once public.
6. **VS Code** through jdt.ls: the `jdtls` bundle (a delegate command handler, and possibly a code action), sharing `core`; the TypeScript extension in `vscode/` ships it (`javaExtensions` in `package.json`), adds a command, and previews the edits as a `WorkspaceEdit` with change annotations carrying the explanations. VS Code Marketplace and Open VSX once public.

Later ideas: a view or hover with each type parameter's inferred variance (`wildj variance`); the paper's statistics for a project (`wildj stats`); reporting rewrites that would redirect calls as suggestions (wildj's "Idea, not decided").

## Decisions

- Name `wildj-ide`, private (decided; created 2026-12-05). License Apache 2.0, as wildj (JDT and Eclipse are EPL-2.0: depend on them, don't copy their source into this repo's files).
- Order (decided 2026-12-05): the plugin before any newer Java, refactoring the features of Java 7 and older. wildj adds conservative rules that give up rewrites involving Java 8–11 features (lambdas, method references, `var`, Java 8 inference: its Phase 7c), because the plugin will meet them in nearly every Java 8+ project; they can come after this repo's first phases. The precise rules come later (wildj's Phase 8).
- wildj from Maven local while both repos are private (decided 2026-12-05).
- Several dependent projects: one analysis per dependent project, keeping the edits all of them make (decided 2026-12-06; "Open", 1).
- Eclipse first, then VS Code, from one repository (decided in wildj's roadmap; reasons below).

### VS Code: same repo or a separate one? (from wildj's roadmap)

VS Code's Java support runs the **Eclipse JDT Language Server (jdt.ls)**, which accepts extension **OSGi bundles**. So a VS Code version has two parts:
1. a jdt.ls extension bundle (Java, OSGi, depends on JDT, which is the same platform as the Eclipse plugin), and
2. a small VS Code extension (TypeScript) that ships that bundle and adds a command or code action, with preview through `WorkspaceEdit`.

**The same repo** (recommended there), as a multi-module project. Reasons:
- The adapter code from the JDT model to the core is shared by Eclipse and jdt.ls.
- Both bundles are built by the same Tycho build against the same JDT version.
- Releases stay coordinated.

The cost is two toolchains in one repo (Maven/Tycho and npm). Split `vscode/` into its own repo only if it ends up with a different release schedule or different maintainers.

### IntelliJ (deferred)

IntelliJ uses its own Java model (PSI), not JDT. Later options: run wildj's CLI or core out of process (including over LSP), or write a PSI-based constraint-generation frontend for wildj. wildj's JDT-free solver keeps that second option open.

## Open

1. **Several dependent projects.** *Decided 2026-12-06: one batch per dependent project, keeping the common edits.* wildj compares bindings, and bindings from different `createASTs` batches can't be compared, so one analysis needs one batch. Projects B and C that both depend on A, but not on each other, have no single classpath that sees all three. So the adapter runs one analysis per workspace project that depends on A (directly or not), each a batch of that project's sources with those of A and of the projects between them, parsed with that project's classpath, and keeps only the edits that every batch makes (the same file, offset, length and replacement). A project with no dependents is one batch. Each batch's edits are restricted to the selection (`only`), so the edits compared are all in A. Sound because an edit is kept only if every project that can see A's declarations allows it; the cost is one analysis per dependent project. The other option, excluding A's declarations that B or C use, was not taken. To settle in Phase 2: whether one `createASTs` call accepts units from several projects (else A's sources reach the batch through the dependent's classpath, and its edits must still name A's files), and whether a dependent that another dependent covers can be skipped.
2. **Code outside the workspace.** A library whose users compile against it elsewhere: its public API can't be rewritten safely by looking only at the workspace. An option such as "keep public and protected signatures" (wildj's `exclude` for those declarations) covers it; default to be decided.
3. **Minimum Eclipse version.** Start with 2026-09; how far back depends on the JDT API wildj uses and on Java 21 (Eclipse needs Java 21 since 4.36, 2025-06).
4. **CI.** A GitHub Actions build needs wildj, which is private: a token or deploy key to check it out and publish it to Maven local in the job, or GitHub Packages.
5. **Distribution while private.** A p2 site served from a private repository's releases needs authentication; until then, a local or zipped update site.
