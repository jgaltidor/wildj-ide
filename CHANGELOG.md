# Changelog

All notable changes to wildj-ide are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Changed

- Docs: the Eclipse guide's troubleshooting explains why installing the release in an Eclipse that once had a local build asks to trust `io.github.jgaltidor.wildj` 1.1.1 as unsigned, and how to clear that with p2's cleanup; step 3 says each trust window asks once per Eclipse; `RELEASING.md`'s install check uses an Eclipse that never had a local build.

## [1.2.1] - 2026-12-11

For both IDEs: wildj 1.1.1, with two unsafe rewrites fixed, and the fixes from a review of the whole plugin. The Eclipse update site and the Eclipse Marketplace listing move from 1.1.2 to 1.2.1. The VS Code extension is also on Open VSX (`jgaltidor.wildj`, for VSCodium and other editors built on VS Code); Open VSX held back 1.2.0, uploaded before its namespace claim was granted.

### Fixed
- wildj 1.1.1 (VarJ 1.0.1's unsafe rewrites 17 and 18): a field passed as an enum constant's argument, `ONE(x)`, or as an argument of `new C(x) { ... }` could be generalized past what the constructor accepts, and the code then didn't compile. The bundles require wildj 1.1.1 or later.
- Eclipse's compiler check could miss an error the edits add, on a line that already had an error of the same kind: errors are now counted per file, line and kind, not only matched (#47).
- A file whose text couldn't be read when it was analyzed made the refactoring fail with "failed unexpectedly" (a `NullPointerException`); it now fails with a message naming the file. Nothing is changed, as before (#47).
- A refactoring history entry with an argument this version doesn't take, or without an element, no longer fails when the history is read; running it again is refused with a message (#47).
- A member of a local class is described with the method around the class (`Outer.run.Local.size`), as a member of an anonymous class is described by the member around it (#47).

### Added
- A warning names the closed projects of the workspace that depend on the selected project: their code can't be read, so it isn't analyzed, and a rewrite it uses can keep them from compiling once they're opened (#47). The Eclipse guide says what to do.

### Changed
- VS Code: the message for a file that "changed after it was analyzed" says what to do when it happens again with no change: VS Code and the Java language server read the file with different encodings (#47).
- On Open VSX (https://open-vsx.org/extension/jgaltidor/wildj). `docs/vscode-guide.md`, the README, `RELEASING.md`, `DEVELOPMENT.md` and the roadmap say so.
- `RELEASING.md`: how to publish to Open VSX, claiming the namespace first. Before the claim is granted, Open VSX can hold back a version of an extension that is also on the VS Code Marketplace, and that version can't be uploaded again.
- README: an intro with an example, then parallel **Eclipse** and **VS Code** sections (requirements, install, use, uninstall, a link to each IDE's guide), shared limits, and links for contributors. Building from source moved to `DEVELOPMENT.md`, section 5. `docs/user-guide.md` is now `docs/eclipse-guide.md`, to match `docs/vscode-guide.md`.
- Stale docs brought up to date: `DEVELOPMENT.md` (the extension is on the VS Code Marketplace; the feature needs JDT Core 3.36; wildj's bundle version is 1.1.0), the roadmap (the test bundles in its layout, the editor's Refactor submenu since 1.1.2, the Eclipse releases through 1.1.2, the VS Code Marketplace, CI's `vscode` job), the pull request template's CI jobs, `RELEASING.md`'s intro (VS Code too), and the extension's README (VS Code 1.88 or later).
- The VS Code extension is on the VS Code Marketplace (`jgaltidor.wildj`, 1.2.0). `docs/vscode-guide.md` installs it from there, with a `.vsix` as the other way; README, `RELEASING.md` (how it was published: the publisher page's upload) and the roadmap say so.

## [1.2.0] - 2026-12-10

The first version for VS Code, as a `.vsix` for the VS Code Marketplace and Open VSX. **No change for Eclipse:** the feature's bundles are the same as 1.1.2's, so the Eclipse update site and the Eclipse Marketplace listing stay at 1.1.2 (`RELEASING.md`, "Which parts a release publishes").

### Added
- The VS Code extension's icon: the wildj logo (`<?>`, as on the Eclipse Marketplace listing), square (`docs/logo/wildj-logo-square.svg`, rendered to `vscode/images/icon.png`), with a Marketplace banner in its blue.
- The jdt.ls bundle (`io.github.jgaltidor.wildj.ide.jdtls`), the Java side of the coming VS Code extension (Phase 6a): it adds the command `wildj.generalizeTypes` to the Eclipse JDT Language Server, which analyzes a selection (files, packages, source folders, a project, or the declaration at a cursor) as Eclipse does and returns wildj's edits as an LSP `WorkspaceEdit`, one change annotation per edit with its explanation, and the hash of each file's analyzed text. Built and tested against jdt.ls 1.61.0 (`jdtls.target`). Not in the Eclipse feature.
- The VS Code extension (`vscode/`, Phase 6b): **Generalize Types in Project with Wildcards** and **Generalize Types in Selection with Wildcards** in the Java editor's and the Explorer's context menus and the Command Palette, for VS Code with `redhat.java`. It ships the jdt.ls bundle with `core` and wildj (`javaExtensions`), runs the analysis in the Java language server, and shows the edits in VS Code's Refactor Preview, each labeled with wildj's explanation; a file changed after the analysis is refused; compile errors ask before the preview; the setting `wildj.analyzeMethodBodies` analyzes method bodies. Unit tests, and an end-to-end test in VS Code with `redhat.java` 1.58.0 on the sample project. Not published yet: CI packages a `.vsix` (artifact **vsix**), or `npm run package` in `vscode/`; `docs/vscode-guide.md` installs and uses it step by step (Phase 6c).

### Changed
- CI's `ci` job passes when every other job passed or was skipped, and `main`'s ruleset requires it before a merge. Markdown-only changes now skip CI's jobs, not the whole workflow, so the check still reports.

## [1.1.2] - 2026-12-08

### Changed
- **Generalize Types with Wildcards...** is now **Generalize Types in Project with Wildcards...**, so it reads as the counterpart of **Generalize Types in Selection with Wildcards...**; the commands are renamed the same way. The refactoring keeps its name (the wizard, **Edit > Undo**, the history).
- In the Java editor both items are in the context menu's **Refactor** submenu, first in its last group (before Generalize Declared Type and Infer Generic Type Arguments), as in the Package Explorer; they were in the context menu itself. JDT rebuilds that submenu each time it opens, so `EditorRefactorMenu` adds them after each rebuild; if JDT's submenu isn't found, they stay in the context menu itself. `RefactoringUiTest` checks their place on Eclipse 2023-12 and 2026-09.

## [1.1.1] - 2026-12-08

### Changed
- Two menu items, for the whole project or the selection. **Generalize Types with Wildcards...** (the main Refactor menu, the Refactor submenu of Java elements' context menus, the Java editor's context menu) generalizes the whole project of the selection, or of the editor's file, with the projects that depend on it. **Generalize Types in Selection with Wildcards...**, new, right after it in the two context menus, generalizes the selected elements and the declarations their values flow to; in the Java editor, the declaration under the caret (1.1.0's feature), else the member around the caret, else the file. In 1.1.0 one item did both: in a view the selection, and in the editor, from the Refactor menu too, the declaration under the caret. Each item has a command for key bindings and Quick Access. The wizard's first page says which: the project, the selection, or the declaration. `RefactoringUiTest` checks both items in each menu.

### Fixed
- The feature's description (Installation Details, the install wizard) and the command's mention the unbounded `?` too, as the options page does since 1.1.0 (#19); the feature's description, copyright and license no longer show their XML indentation.

## [1.1.0] - 2026-12-08

Generalizing the declaration under the caret, with wildj 1.1.0, on the same signed update site (`RELEASING.md`).

### Added
- CI (`.github/workflows/test.yml`): on pull requests and pushes to `main` that change code, `mvn verify` (the UI tests in a virtual display) and `mvn verify -Plibraries`, in parallel, with wildj checked out next to this repository and built from source (its branch of the same name, if any, else `main`). Each job fails if a test was skipped. Markdown-only changes skip it. Possible now that wildj is public. The library tests run in four of its jobs (`NewerLibrariesTest` by `-Dwildj.libraryShard`: Guava 33 from signatures, Guava 33 with `--bodies`, the others; and every other library test), and the core tests get an 8 GB heap: on the runners' default 4 GB, Guava 33's cases ran up to 7 times slower than locally.
- Generalize the declaration under the caret (issue #21): in the Java editor, with the caret on a field's, parameter's or local's name or type, or on a method's return type, **Generalize Types with Wildcards...** generalizes that declaration alone, with the declarations its value flows to (wildj's selection by position, wildj#39); anywhere else, the member around the caret, as before. The wizard's first page names it ("Generalizes `to` in `Shelter.move`, and the declarations its value flows to, ..."), and if nothing changes, the status says why: wildj's reason it can't be generalized, or that it is already as general as it can be. The refactoring history records the caret and the declaration, and running it again refuses a file where the caret no longer selects it. `Declaration` finds it in the editor's syntax tree; `DeclarationSelectionTest` and `RefactoringUiTest` check it. Needs wildj 1.1.0.
- A logo, `<?>` (`docs/logo/`), used by the Eclipse Marketplace listing (https://marketplace.eclipse.org/content/wildj, submitted 2026-12-08).

### Changed
- Stale docs updated now that the repositories are public: the README and roadmap no longer call the Marketplace listing live (it awaits review) and point to the update site; `docs/marketplace-listing.md` records the listing's support URL, added once the repositories were public; the roadmap's and CLAUDE.md's status cover CI and 1.1.0.
- `docs/ecj-differences.md`: the ECJ bug wildj's rewrites used to trip wasn't reported to Eclipse: it was a regression in Eclipse 2026-09's compiler (ECJ 3.46.100 and 3.46.200), absent from 3.46.0 and older, and fixed in ECJ 3.47.0. The drafted report is removed.
- The README and the user guide install the release from its update site, https://jgaltidor.github.io/wildj-ide-updates/, first, with the two trust windows it opens (the site's certificate, then the signing key); building the plugin yourself comes second. `RELEASING.md`'s install check names both windows.
- The README is written for a public repository: no "Private", the Marketplace listing, and current limits (rewrites are given up near Java 8+ features, records and patterns included).
- The wizard's options page says it adds unbounded `?` wildcards too: "(? extends, ? super, ?)" (issue #19).

## [1.0.0] - 2026-12-08

The first public release, for Eclipse 2023-12 and later, with wildj 1.0.0. The PGP-signed update site is https://jgaltidor.github.io/wildj-ide-updates/ (`RELEASING.md`).

### Added
- The `sign` profile (`mvn clean verify -Psign -Dgpg.keyname=<key ID>`): Tycho's GPG plugin signs the bundles and the feature, and the update site carries the signatures and the public key, which Eclipse checks at install.
- `scripts/publish-site.sh` and `RELEASING.md`: publishing a release to the update-site repository's `gh-pages` branch, with a composite index of every release.
- `CITATION.cff`, citing the OOPSLA 2014 paper; the feature's description credits it and has a copyright; the README has a "Citing" section; the user guide says to run **Infer Generic Type Arguments** first on code with raw types.
- Before the wizard opens, a dialog lists the Java editors with unsaved changes that the analysis would read (the selection's project and its dependents) and offers **Save** or **Cancel**, so the analysis reads the same text as the files on disk (issue #12).
- An error net: an unexpected exception in the refactoring's checks (a bug in the plugin or in wildj) is logged to the Error Log and shown as a fatal error that asks to report it, with nothing changed, instead of a stack trace. `GeneralizeTypesRefactoring.setRewriter` lets tests replace the analysis.
- The repository: README, Apache License 2.0, `CLAUDE.md`, and the plan (`docs/roadmap.md`).
- The Tycho build (Tycho 5.0.4): a target platform with Eclipse 2026-09 and wildj from Maven local, the `core` and `ui` bundles, a headless test bundle, a feature and a p2 update site; `mvn verify` builds and tests it.
- `core`: a Java project's compilation units as wildj's sources (`ProjectSources`), progress and cancellation from Eclipse's progress monitor, and `ProjectAnalysis.rewrite`.
- `ui`: the command "Count Wildcard Rewrites" on a Java project (in the Package Explorer or the Project Explorer), which runs wildj and reports the number of edits without changing anything.
- `docs/user-guide.md`: installing the plugin in Eclipse and using it, step by step; `examples/sample-project`, a Maven project to try it on.
- `DEVELOPMENT.md`: how the plugin is built and how its code works, and the steps that created it.
- `core` (Phase 2): `Selection` (selected projects, folders, packages, files, types and members as wildj's `only`); `WorkspaceAnalysis`, which analyzes the selection's project and every workspace project that depends on it, one batch each, excluding declarations the batches disagree on until they agree; `Changes`, which turns wildj's edits into LTK changes (one per file, each edit with its explanation), refuses files whose text changed since the analysis, and reports compile errors as warnings.
- `docs/ecj-differences.md`: a rewrite Eclipse's compiler rejects and javac accepts (an ECJ bug), with an example.
- Phase 4a: `LibrariesTest` imports the paper's five libraries as Eclipse projects (JDK 7's `rt.jar`, the libraries' classpath): the plugin's edits equal wildj's command line's, from signatures and with bodies, and the workspace build has no new errors after applying them. A cancel after the last file is parsed stops the analysis within milliseconds. Tagged `libraries`: `mvn verify -Plibraries` runs them (with `JDK7_RT` set), and only them; a plain `mvn verify` leaves them out. `TestProjects.create` takes a class library jar and other jars in place of the running JRE.
- Phase 4b: `NewerLibrariesTest` imports wildj's Java 8+ libraries (Guava 33.8.0, Commons Collections 4.6.0, JGraphT 1.5.3, fetched by wildj's `scripts/fetch-newer-libs.sh`) as Eclipse projects at 1.8 and 11: the plugin's edits equal wildj's command line's, from signatures and with bodies, and the workspace build has no new errors after applying them. Tagged `libraries`; a case is skipped when its library (or, for Commons Collections, a JDK 8) is missing. `TestProjects.create` takes a class library entry (a JRE container or a jar).

- An ECJ check (`EcjCheck`): before edits are offered, the changed sources are compiled with Eclipse's compiler, and rewrites it would reject (though javac accepts them) are given up, with the reason in the refactoring status.

- The refactoring "Generalize Types with Wildcards" (Phase 3): in the main Refactor menu, the Refactor submenu of Java elements' context menus, and the Java editor's context menu (on the member at the caret); a wizard with the option to analyze method bodies, then LTK's preview with each edit's explanation; undo, and the refactoring history (`GeneralizeTypesRefactoring`, `GeneralizeTypesDescriptor`, `GeneralizeTypesContribution` in `core`). Nothing to generalize stops the refactoring with a message.
- UI tests (`tests/io.github.jgaltidor.wildj.ide.ui.tests`), run by `mvn verify` in a workbench window.
- `WorkspaceAnalysis.Rewriter`: the analysis run on each batch (wildj's, `WorkspaceAnalysis.WILDJ`, by default), so tests can feed the ECJ check rewrites wildj no longer makes.
- README: a quick start (build the update site, install the plugin into Eclipse, run the refactoring) and the limits to know, and how to uninstall it. README and user guide: `mvn package` to rebuild the update site without tests, and undo through **Edit > Undo Generalize Types with Wildcards**, not Cmd+Z in an editor opened after the refactoring.

### Changed
- Version 1.0.0 (from 0.1.0); the bundles require wildj 1.0.0 and each other in `[1.0.0,2.0.0)`.
- The plugin supports Eclipse 2023-12 (4.30) and later, not only 2026-09: its bundles need Java 17 (not 21), JDT Core 3.36 and JDT UI 3.31, and wildj's bundle accepts JDT 3.36. `mvn verify -Peclipse-2023-12` builds and tests against Eclipse 2023-12 (`releng/.../eclipse-2023-12.target`). The tests register the running JDK when Eclipse has none, turn off 2023-12's failing search for JDKs, pass progress monitors to LTK, and skip the two ECJ-bug cases where that Eclipse's compiler accepts the rewrite.
- Bundle and feature versions end in the build's time (`yyyyMMddHHmmss`, UTC) instead of the last commit's, so every build installs as an update, also after switching branches or with uncommitted changes (which got a fixed 1980 qualifier).
- Nothing to generalize is no longer a fatal error: the refactoring reports it as information (after **Preview >**, with **Continue** to a preview that changes no source code), and **OK** does nothing and adds nothing to undo or the refactoring history.
- wildj's nested-inference rule keeps the return of a generic method called inside a generic call, which removes the only known rewrite Eclipse's compiler rejects: on VarJ's `unittests` the plugin gives up nothing. The ECJ check stays as a safety net; `EcjCheckTest` adds the old edits through a `Rewriter`.
- "Count Wildcard Rewrites" also analyzes the projects that depend on the selected one.

### Removed
- `ProjectAnalysis`, replaced by `WorkspaceAnalysis`.
- The command "Count Wildcard Rewrites", replaced by the refactoring.

