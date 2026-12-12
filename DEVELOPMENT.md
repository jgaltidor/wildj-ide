# Developing wildj-ide

How the Eclipse plugin and the VS Code extension are built and how their code works, and the steps that created the plugin, so you can make an Eclipse plugin like it yourself. For using it, see [`docs/eclipse-guide.md`](docs/eclipse-guide.md) (Eclipse) and [`docs/vscode-guide.md`](docs/vscode-guide.md) (VS Code). For the plan and the decisions, see [`docs/roadmap.md`](docs/roadmap.md).

Contents:
1. [The concepts](#1-the-concepts)
2. [The repository](#2-the-repository)
3. [How this plugin was created, step by step](#3-how-this-plugin-was-created-step-by-step)
4. [The code](#4-the-code)
5. [Building and testing](#5-building-and-testing)
6. [Working on the plugin in Eclipse (PDE)](#6-working-on-the-plugin-in-eclipse-pde)
7. [Problems met, and their fixes](#7-problems-met-and-their-fixes)
8. [Further reading](#8-further-reading)

## 1. The concepts

Eclipse is a set of **OSGi bundles** running in **Equinox**, Eclipse's OSGi framework. Most of what you need to know comes down to a few terms.

| Term | What it is | Here |
|---|---|---|
| **Bundle** (or **plug-in**) | A jar whose `META-INF/MANIFEST.MF` names it (`Bundle-SymbolicName`), gives its version, and says what it needs (`Require-Bundle`, `Import-Package`) and what it offers (`Export-Package`). Each bundle has its own class loader, which sees only what the bundle declares it needs. A class missing from the manifest fails at run time with `NoClassDefFoundError`, even if it compiled. | `io.github.jgaltidor.wildj` (wildj itself), `...wildj.ide.core`, `...wildj.ide.ui` |
| **Extension point / extension** | How bundles plug into each other without code: a bundle's `plugin.xml` contributes *extensions* to *extension points* that other bundles declare. The Eclipse UI reads them to build menus, commands, views, and so on. Classes named there load only when they're first needed. | the `ui` bundle's `plugin.xml` |
| **Feature** | A list of bundles installed and updated together (`feature.xml`). Users install features, not bundles. | `features/io.github.jgaltidor.wildj.ide.feature` |
| **p2 repository** (or **update site**) | A folder or URL Eclipse installs features from: `content.jar` (metadata: what each unit needs and provides) and `artifacts.jar` (where the jars are), with the jars in `features/` and `plugins/`. **p2** is Eclipse's installer. | `releng/io.github.jgaltidor.wildj.ide.site` builds one |
| **Target platform** | The set of bundles your bundles compile and run against: the Eclipse you build for. It isn't the Eclipse you develop in. Described by a `.target` file. | `releng/io.github.jgaltidor.wildj.ide.target` |
| **Execution environment** | The minimum Java a bundle needs (`Bundle-RequiredExecutionEnvironment: JavaSE-17`). | JavaSE-17 in every bundle (since 2026-12-08); the build resolves Eclipse 2026-09 with JavaSE-21, which its own bundles need |
| **Tycho** | Maven plugins that build bundles, features and p2 repositories the way Eclipse does: it reads dependencies from the manifests (not from `<dependencies>` in the POM) and resolves them against the target platform. | the whole build |
| **PDE** | Eclipse's Plug-in Development Environment: the editors, builders and launchers for developing bundles inside Eclipse. Tycho builds from the command line what PDE builds in the IDE, from the same files. | [section 6](#6-working-on-the-plugin-in-eclipse-pde) |

## 2. The repository

```
wildj-ide/
  pom.xml                                                  parent and aggregator POM (Tycho)
  releng/io.github.jgaltidor.wildj.ide.target/             the target platform (.target file)
  bundles/io.github.jgaltidor.wildj.ide.core/              no UI: a JDT project → wildj's analysis
  bundles/io.github.jgaltidor.wildj.ide.ui/                the Eclipse UI: the menus and the wizard
  tests/io.github.jgaltidor.wildj.ide.core.tests/          headless tests of core
  tests/io.github.jgaltidor.wildj.ide.ui.tests/            UI tests in a running workbench
  bundles/io.github.jgaltidor.wildj.ide.jdtls/             VS Code: the command jdt.ls runs (built against jdt.ls)
  tests/io.github.jgaltidor.wildj.ide.jdtls.tests/         headless tests of the jdtls bundle
  features/io.github.jgaltidor.wildj.ide.feature/          the feature: core, ui and wildj
  releng/io.github.jgaltidor.wildj.ide.site/               the p2 update site
  vscode/                                                  the VS Code extension (TypeScript; npm, not Maven)
  examples/sample-project/                                 a Maven project to try the plugin on (not built)
```

Tycho expects each directory to be named after its bundle or feature (the artifact ID equals the `Bundle-SymbolicName`). Each module keeps Eclipse's project files (`.project`, and `.classpath` for bundles) in git, so the repository imports into Eclipse as is ([section 6](#6-working-on-the-plugin-in-eclipse-pde)).

Why separate bundles: `core` has no UI dependency, so it runs headless (in tests) and inside jdt.ls for VS Code (the roadmap's Phase 6). `ui` is the Eclipse-specific part, and `jdtls` the VS Code-specific part on the Java side ([section 4](#jdtls-the-command-for-vs-code)). `jdtls` isn't in the Eclipse feature or the update site.

## 3. How this plugin was created, step by step

These are the steps taken for Phase 1, in order, with what each file does. To make your own plugin, follow the same steps with your own names.

### Step 1: make the library a bundle

The plugin calls wildj, so wildj must be a bundle that Equinox can load. That was done in wildj (its Phase 7a): the bnd Gradle plugin writes wildj's `MANIFEST.MF`. It exports the packages callers use (`io.github.jgaltidor.wildj.api` and `.jdt`) and requires JDT's bundles rather than shipping its own copy of JDT, so inside Eclipse wildj uses the IDE's JDT, and JDT objects pass between the plugin and wildj. `./gradlew publishToMavenLocal` puts it in `~/.m2/repository`, where this build reads it.

To check a jar's manifest: `unzip -p some.jar META-INF/MANIFEST.MF`.

If your plugin uses an ordinary jar that has no OSGi manifest, you have the same choice: give it one (bnd, as here), or let Tycho wrap it (a Maven location's `missingManifest="generate"`), or put the jar inside your bundle (`Bundle-ClassPath`).

### Step 2: choose the versions

- **Tycho**: the latest release, 5.0.4 (Maven Central lists them: `org.eclipse.tycho:tycho-maven-plugin`). Tycho 5 needs Java 21 and Maven 3.9.
- **Eclipse**: 2026-09 (4.41), whose JDT Core, 3.47, is the version wildj compiles against. Eclipse releases every three months; each release's p2 repository is `https://download.eclipse.org/releases/<yyyy-mm>/`.
- **Java**: 21, as wildj, and as Eclipse itself needs. (Changed 2026-12-08: the bundles need Java 17, and the plugin supports Eclipse 2023-12 and later; section "The oldest supported Eclipse" below.)

The release URL is a *composite* repository, whose children can change. To pin the build to the exact release, find its children in `compositeContent.jar`:

```
curl -s -o c.jar https://download.eclipse.org/releases/2026-09/compositeContent.jar
unzip -p c.jar | grep location
```

It listed `202609091000`, so the target platform uses `https://download.eclipse.org/releases/2026-09/202609091000/`.

### Step 3: the parent POM

`pom.xml` at the root does two jobs: it lists the modules (`<modules>`, the build order Maven works out from dependencies anyway), and it is every module's parent, which configures Tycho once:

- **`tycho-maven-plugin` with `<extensions>true</extensions>`**: this is what teaches Maven the packaging types `eclipse-plugin`, `eclipse-test-plugin`, `eclipse-feature`, `eclipse-repository` and `eclipse-target-definition`, and makes it read dependencies from manifests.
- **`target-platform-configuration`**: which target platform to use (the `.target` module, by its Maven coordinates), the execution environment, and the `<environments>` (OS, windowing system, architecture) to resolve for. Eclipse has platform-specific bundles (SWT for each OS), so the build checks that the feature installs on Linux, macOS and Windows.
- **`tycho-packaging-plugin`'s qualifier from the build's time**: every bundle's version ends in `.qualifier`, which the build replaces with the build's time in UTC, to the second (`yyyyMMddHHmmss`), from `project.build.outputTimestamp`, set to `${maven.build.timestamp}` (Maven's default here is a fixed 1980 time). So every build has a higher version than the one before, and Eclipse installs it as an update: also after switching branches, or with uncommitted changes ([section 7](#7-problems-met-and-their-fixes)). A release build would pin `project.build.outputTimestamp`, for a reproducible version.
- **`tycho-compiler-plugin`**: `-Xlint:all`, as wildj.

### Step 4: the target platform

`releng/io.github.jgaltidor.wildj.ide.target/io.github.jgaltidor.wildj.ide.target.target` (the file must have the module's name) has two *locations*:

1. **An InstallableUnit location**: the Eclipse release's p2 repository and the units wanted from it, `org.eclipse.platform.feature.group` and `org.eclipse.jdt.feature.group` (a feature's p2 unit is its ID plus `.feature.group`). `includeMode="planner"` pulls in what they depend on; `version="0.0.0"` means the latest in that repository.
2. **A Maven location**: `io.github.jgaltidor:wildj:1.1.1`, read through Maven's repositories, Maven local first. `includeDependencyDepth="none"` takes wildj alone: its POM lists JDT and JCommander as dependencies, but the plugin must use the IDE's JDT, and JCommander is only for wildj's command line. `missingManifest="error"` fails the build if the jar isn't a bundle.

Its module's `pom.xml` is only `<packaging>eclipse-target-definition</packaging>`.

The same file works in PDE, which can read a Maven location too (with m2e's PDE support, part of most Eclipse packages).

### Step 5: the `core` bundle

Three files make a bundle for Tycho:

- **`META-INF/MANIFEST.MF`**, written by hand:
  - `Bundle-SymbolicName: io.github.jgaltidor.wildj.ide.core;singleton:=true`: the ID. `singleton` allows only one version installed at a time; it's needed for any bundle with a `plugin.xml`, and harmless here.
  - `Bundle-Version: X.Y.Z.qualifier`, the release's version (0.1.0 until the 1.0.0 release; `RELEASING.md`, step 1): the build replaces `qualifier` (step 3).
  - `Bundle-RequiredExecutionEnvironment: JavaSE-21` (JavaSE-17 since 2026-12-08).
  - `Require-Bundle`: wildj, `org.eclipse.core.runtime`, `org.eclipse.core.resources` (the workspace) and `org.eclipse.jdt.core` (the Java model and the AST), each with a version range. `Require-Bundle` gives access to everything a bundle exports. The alternative, `Import-Package`, names packages one by one and lets any bundle provide them; Eclipse's own JDT clients use `Require-Bundle`, partly because some Eclipse packages are split across bundles (wildj's manifest uses it for the same reason).
  - `Export-Package: io.github.jgaltidor.wildj.ide.core`: what other bundles (`ui`, the tests) may use. A package that isn't exported is private to the bundle.
- **`build.properties`**: where the sources are (`source.. = src/`; `..` is the bundle's own jar) and what goes into the jar (`bin.includes`). PDE and Tycho both read it.
- **`pom.xml`**: the parent, the artifact ID (the symbolic name) and `<packaging>eclipse-plugin</packaging>`. No `<dependencies>`: Tycho reads them from the manifest.

The code is in [section 4](#4-the-code).

### Step 6: the `ui` bundle and its command

Phase 1's command, "Count Wildcard Rewrites", is described here because it is the simplest way to put a command in Eclipse; Phase 3 replaced it with the refactoring, whose menus need the older extension points ([section 4](#ui-the-menus-and-the-wizard)).

The same three files, plus **`plugin.xml`**, which contributes to the Eclipse UI. Eclipse's UI separates *what* from *how* and *where*:

- **`org.eclipse.ui.commands`**: the command, "Count Wildcard Rewrites", with an ID. A command is an abstract action; key bindings and menus refer to it by ID.
- **`org.eclipse.ui.handlers`**: the class that runs it (`CountRewritesHandler`), and when it is enabled (`enabledWhen`).
- **`org.eclipse.ui.menus`**: where it appears. `popup:org.eclipse.ui.popup.any?after=additions` means every context menu, in its "additions" group. `visibleWhen` hides it unless the selection fits.
- **`org.eclipse.core.expressions.definitions`**: a named condition, `isJavaProject`, which `enabledWhen` and `visibleWhen` both use: the selected element adapts to `IJavaProject` (as in the Package Explorer), or to an `IProject` with the Java nature (as in the Project Explorer). *Adapting* is Eclipse's way of asking an object for another view of itself (`Adapters.adapt(object, IJavaProject.class)`).

The manifest adds `Bundle-ActivationPolicy: lazy` (start the bundle only when one of its classes is first loaded, so Eclipse starts fast) and requires `org.eclipse.ui` and `org.eclipse.core.expressions`, and `build.properties` adds `plugin.xml` to `bin.includes` (forgetting this is a classic: the bundle builds, and nothing shows in Eclipse).

### Step 7: the test bundle

`tests/io.github.jgaltidor.wildj.ide.core.tests` is a bundle too (`<packaging>eclipse-test-plugin</packaging>`), so the tests run inside Equinox, with the real workspace and Java model, as in Eclipse. **tycho-surefire** starts an OSGi runtime with the test bundle and everything it needs from the target platform, and runs JUnit 5 in it. Its configuration (`pom.xml`):

- `useUIHarness=false`, `useUIThread=false`: headless, no workbench. A workspace still exists (in `target/work/data`), and so does JDT's model.
- `argLine`: a system property with the path of `examples/`, for `SampleProjectTest`.

The manifest requires the bundles the tests use, including `org.eclipse.jdt.launching` (for the JRE container of the projects the tests create), and imports JUnit by package (`org.junit.jupiter.api`, and `org.junit.jupiter.api.function` for `assertThrows`: [section 7](#7-problems-met-and-their-fixes)).

A separate test bundle, rather than tests inside `core`, keeps JUnit out of the shipped bundle. Tycho also supports *fragments* (bundles that join another bundle's class loader) for tests that need non-exported classes; not needed yet.

### Step 8: the feature

`features/io.github.jgaltidor.wildj.ide.feature/feature.xml` lists the three bundles to install: wildj, `core` and `ui` (`version="0.0.0"` means "the version this build has"). Including wildj in the feature is what makes it installable: Eclipse has JDT, but not wildj. `<requires>` documents that it needs JDT Core 3.36 or later (Eclipse 2023-12's, [below](#the-oldest-supported-eclipse)), JDT UI, LTK's refactoring UI and the workbench; p2 also works this out from the manifests. `build.properties` has `bin.includes = feature.xml`; the POM's packaging is `eclipse-feature`.

### Step 9: the update site

`releng/io.github.jgaltidor.wildj.ide.site` has `<packaging>eclipse-repository</packaging>` and a `category.xml`, which puts the feature in a category, "wildj". The category matters: Eclipse's install wizard shows only categorized features by default. The build writes the p2 repository to `target/repository` and zips it.

### Step 10: build, then check in a real Eclipse

`mvn verify` built everything and ran the tests. Then a check that the bundles load in an actual Eclipse 2026-09 rather than only in the test runtime, without touching the Eclipse in `/Applications`:

```
cp -cR /Applications/Eclipse.app /tmp/scratch/Eclipse.app        # on macOS, -c clones without copying the data
E=/tmp/scratch/Eclipse.app/Contents/MacOS/eclipse
$E -nosplash -application org.eclipse.equinox.p2.director \
   -repository file:$PWD/releng/io.github.jgaltidor.wildj.ide.site/target/repository \
   -installIU io.github.jgaltidor.wildj.ide.feature.feature.group
```

p2's *director* is the installer without the UI. Then the OSGi console shows each bundle's state (`-console` reads commands from the terminal; `-noExit` keeps Equinox running after the application ends):

```
$E -nosplash -data /tmp/scratch/ws -console -noExit \
   -application org.eclipse.equinox.p2.director -list io.github.jgaltidor.wildj.ide.feature.feature.group
g! ss jgaltidor
675  RESOLVED    io.github.jgaltidor.wildj_0.1.0.SNAPSHOT
676  RESOLVED    io.github.jgaltidor.wildj.ide.core_0.1.0.202612070132
677  STARTING    io.github.jgaltidor.wildj.ide.ui_0.1.0.202612070132
```

`RESOLVED` means every requirement in the manifest was found; `STARTING` is a lazy bundle waiting for its first class load. An unresolved bundle shows `INSTALLED`, and `diag <id>` says which requirement is missing.

## 4. The code

### `core`: from the workspace to wildj and back

wildj's API for IDEs is `JdtSources` (wildj's `jdt` package): the IDE parses, and wildj runs its analysis inside JDT's callbacks. Two JDT facts shape it:

- wildj's analysis is whole-program: influence crosses files, and it compares *bindings* (JDT's resolved types and methods). Bindings from different parses can't be compared, so every compilation unit must come from **one** `ASTParser.createASTs` call.
- Bindings can be walked only while JDT's lookup environment is open, that is inside `createASTs`'s callbacks. So wildj takes a callback, not a list of parsed units.

**`ProjectSources`** implements `JdtSources` for one *batch* of compilation units:
- `of(project)` collects the `ICompilationUnit`s (JDT's *model* of a `.java` file, as opposed to its AST) of the project's own source folders: `getPackageFragmentRoots()` of kind `K_SOURCE` whose project is this one (the list also includes jars and other projects' folders). They are sorted by workspace path, so results are the same run to run. Each unit's file is its location on disk (`getResource().getLocation()`), which is what wildj's edits and problems name, and `unit(path)` maps a file back to its unit. `of(parserProject, sourceProjects)` takes the units of several projects and parses them with one project's settings: a dependent project's batch ([below](#the-batches-and-their-agreement)).
- `parse` creates an `ASTParser` for the latest Java (`AST.getJLSLatest()`), with `setProject(project)`, which gives the parser the project's classpath and compiler settings (source level, for example), so the analysis sees what the project's build sees. `setResolveBindings(true)` is what makes bindings exist, and `setBindingsRecovery(true)` keeps partial bindings in code with errors, as wildj's command line does. Then one `createASTs` over all units, forwarding JDT's `ASTRequestor` callbacks to wildj's `Requestor` with each unit's file.
- The units are the model's handles: when a file is open in an editor with unsaved changes, JDT parses the editor's text (its *primary working copy*). `parse` keeps the text each unit had (`analyzedText`), so `Changes` can check that edits still fit.

**`MonitorProgress`** adapts Eclipse's `IProgressMonitor` to wildj's `Progress`. It wraps the monitor in a `SubMonitor`, the recommended way to report progress (it accepts null, and handles the bookkeeping of work units): `begin` sets the task name and the work to do, `worked` and `subTask` pass through, and `isCanceled` is how the user's Cancel button stops wildj.

**`Selection`** turns what the user selected into wildj's `only` names (`DeclarationFilter` in wildj: a name selects a package, type or member and everything in it). A project selects everything (no names). A source folder, package or file selects its top-level types; a package's subpackages aren't included, because Eclipse's packages aren't nested. A type selects itself. A method selects its type's methods of that name, since wildj names methods without their parameters. A field selects itself, and a constructor or initializer selects its type, since wildj selects them through their type. A member of a local or anonymous class selects the named member around the class. `empty` marks a selection with no declarations (a package with no types), which is different from "no names" (the whole project). wildj also rewrites what a selected declaration reaches, so edits can fall outside the selection; that's what keeps them sound.

**`Declaration`** is the Java editor's other selection: with the caret on a variable's name (or just after it) or in its type, or in a method's return type, `Selection.of(elements, caret)` selects that one declaration, and `WorkspaceAnalysis` passes its position to wildj (`AnalysisOptions.withPosition`) instead of names. `Declaration.at` finds it in a syntax tree of the editor's text, parsed without bindings (fast, and enough to see where the caret is): the outermost type around the caret, or a variable's name, where wildj takes the variable as a declaration (a field; a method's, `catch`'s or enhanced `for`'s parameter; a local), and only if the type has type arguments. Anywhere else, the member around the caret, as before. Variables declared together (`List<T> a, b`) share their type, so a caret in it selects both. The position given to wildj is the name's start, or the type's for a return type and shared types. wildj's answer (`RewriteResult.selected`, merged across batches into `Result.selected`, keeping a reason if any batch gives one) lets `Changes.status` say why nothing changes. The descriptor records the caret and `describe()`; run again from the history, a caret that no longer selects that declaration is a fatal error rather than a different declaration.

#### The batches and their agreement

**`WorkspaceAnalysis.rewrite(selection, bodies, monitor)`** runs the analysis. Rewriting a public declaration of project A can break a project B that depends on A, so B's uses must be analyzed too. wildj compares bindings, so everything it analyzes together must come from one `createASTs` call, with one project's classpath. If B and C both depend on A but not on each other, no classpath sees all three. So (the roadmap's "Open", 1):

- **Batches**: one for A (A's sources, A's classpath), and one per project P that depends on A, directly or not (`dependents`, from each project's `getRequiredProjectNames()`). P's batch holds P's sources, A's, and those of the projects between them (`between`), parsed with P's classpath.
- **Agreement**: each batch's edits are sound for what that batch sees. But you can't just intersect them. With `only`, wildj also rewrites what a selected declaration reaches, possibly in B's files, and an edit kept from one batch may need another edit of that batch. Example (`DependentProjectsTest.batchesThatDisagreeExcludeTheDeclaration`): B's batch changes `Shelter.count` in A, and B's own parameter that is passed to it; C's batch, which sees an override of `count` that can't change, changes neither. Keeping the edits all batches make in A's file, but B's batch's edit in B's file, would break B. So wherever two batches that see the same file disagree on an edit in it, the declaration around the edit (`declarationAt`: the member at that offset, named as `Selection` names members) is added to wildj's `exclude`, and every batch runs again. Exclusions only take rewrites away, so the loop ends. When the batches agree, each batch's edits are exactly the union's edits in its files, so each project compiles as its batch checked, and the union is the result.
- **The analysis of a batch** is a `WorkspaceAnalysis.Rewriter`: wildj's (`WorkspaceAnalysis.WILDJ`) unless a caller passes another to `rewrite(selection, bodies, monitor, rewriter)`. Tests use that to feed the ECJ check rewrites wildj no longer makes (`EcjCheckTest`).
- **The ECJ check** (`EcjCheck`). wildj checks its rewrites with javac, but Eclipse builds with its own compiler, ECJ, which rejects some valid code javac accepts ([`docs/ecj-differences.md`](docs/ecj-differences.md)). So when the batches agree, each batch's sources are compiled with the edits applied, and the errors are compared with that batch's errors before the edits. The edited files are working copies of a private `WorkingCopyOwner`, so open editors and the files on disk aren't touched; `ASTParser.setWorkingCopyOwner` makes the parse see them. Errors compare by file, line and problem ID, so an old error whose message now names the new types isn't counted as new. Each new error excludes the member around it; its offset is first mapped back to the text before the edits (`originalOffset`), since earlier edits in the file shift it. Then everything runs again, agreement included. If an exclusion adds no new name, every edit is given up (`gaveUp`), which is always safe.
- The result also says which projects were analyzed, what was excluded, how many rounds it took, and the ECJ errors that caused exclusions (`ecjErrors`). wildj's `AnalysisCanceledException` becomes Eclipse's `OperationCanceledException`, which jobs and LTK treat as a cancel, not an error.

**`Changes`** turns the result into what LTK (the Language Toolkit, Eclipse's refactoring framework) applies, previews and undoes:

- `create(result)` returns a `CompositeChange` with one `TextFileChange` per file. Each edit is a `ReplaceEdit` under the file's `MultiTextEdit`, inside a `TextEditGroup` named by wildj's explanation, so the preview lists each edit with why it is safe.
- **Edits must apply to the text that was analyzed.** Before building a file's change, `Changes` compares the text analyzed with the text the change will edit, and refuses if they differ. That text is the file's *buffer*, from `FileBuffers.getTextFileBufferManager()`: an open editor's document, or else the file. `TextFileChange` edits the buffer, not JDT's working copy. In a Java editor the two hold the same text, but a working copy that some other tool made needn't, so the check compares with the buffer (`ChangesTest` covers both cases).
- `status(result)` is a `RefactoringStatus`: a warning per compile error (errors can hide uses from the analysis, as wildj's command line warns), information when rewrites were given up because ECJ would reject them, a warning if every edit was given up, and information when nothing can change. Phase 3's refactoring returns it from its condition checks.

#### The refactoring

An LTK refactoring is a `Refactoring` subclass with three steps, which LTK's wizard (or a test, or a refactoring script) calls in order: `checkInitialConditions` (cheap checks before the wizard's pages), `checkFinalConditions` (the real work, after the user's input) and `createChange`. LTK then previews the change, performs it, and puts its undo on the workbench's undo stack. A `RefactoringStatus` carries what the user should know: severities OK, INFO, WARNING, ERROR and FATAL. A FATAL status stops the refactoring. Otherwise the wizard shows the status in a dialog with **Continue**: after **Preview >**, any status that isn't OK (information included); after **OK** on the first page, WARNING and above (`RefactoringCore.getConditionCheckingFailedSeverity()`, fixed at WARNING; there is no preference for it).

**`GeneralizeTypesRefactoring`** (in `core`, so it runs headless too):
- `checkInitialConditions` rejects a selection that is gone, spans several projects, or has no declarations (FATAL).
- `checkFinalConditions` checks the selection again (it may have changed while the wizard was open, or since a history entry was recorded), runs `WorkspaceAnalysis` with the wizard's option (`setBodies`), builds the change (`Changes.create`; a file changed since the analysis is FATAL), and returns `Changes.status`: compile errors as warnings (the user can continue), information when nothing can be generalized (not an error: the preview says the refactoring changes no source code, and the change is disabled, so LTK doesn't perform it and nothing goes into undo or the history; a FATAL status until 2026-12-07).
- `createChange` returns that change. Its `getDescriptor()` returns a **`GeneralizeTypesDescriptor`**, the refactoring history's record of it: the selected elements' JDT handle identifiers and the `bodies` option, as string arguments. **`GeneralizeTypesContribution`**, registered in `core`'s `plugin.xml` (`org.eclipse.ltk.core.refactoring.refactoringContributions`, under the refactoring's ID), reads such a record back into a descriptor, and a descriptor into a refactoring, so **Refactor > History...** shows it and refactoring scripts can run it again.

### `ui`: the menus and the wizard

**`GeneralizeTypesWizard`** is a `RefactoringWizard` (dialog-based) with one page of its own, **`OptionsPage`** (a `UserInputWizardPage`: what will be analyzed, and **Analyze method bodies**, remembered in the bundle's dialog settings). LTK adds the preview page, and runs the condition checks with a progress bar in the wizard. `open` first calls **`SaveModifiedFiles.ask`** (issue #12): the dirty editors of Java files in the selection's project or its dependents (`WorkspaceAnalysis.dependents`), listed in a `MessageDialog` with **Save** and **Cancel**; **Save** saves them with `IWorkbenchPage.saveEditor` and goes on, **Cancel** (or a failed save) opens nothing. Decided for the first release: no **Continue without saving** and no preference to always save. Then `open` runs a `RefactoringWizardOpenOperation`, which checks the initial conditions first and shows a FATAL status in a dialog instead of the wizard. When the final conditions aren't OK (see above), LTK opens a separate modal status dialog with the wizard's title (**< Back**, **Continue** unless FATAL, **Cancel**); its **Cancel** closes the wizard too.

**Where the refactoring appears**, and why it takes the older extension points (`plugin.xml` explains each, and `RefactoringUiTest` checks each):
- **The main Refactor menu**: JDT builds it from an action set, and `org.eclipse.ui.menus` contributions don't reach it. So an action set (`org.eclipse.ui.actionSets`) declares JDT's Refactor menu again, by its ID, with its groups in JDT's order (action sets can be processed before JDT's, and Eclipse merges menus with the same ID), and puts the action in `typeGroup3`, before Generalize Declared Type and Infer Generic Type Arguments. `actionSetPartAssociations` shows it with the same parts as JDT's (the Package Explorer, the Java editor, the Java views).
- **The Refactor submenu of Java elements' context menus**: JDT fills it from its action groups, and only `org.eclipse.ui.popupMenus` object contributions reach it, by path (`org.eclipse.jdt.ui.refactoring.menu/typeGroup3`).
- **The Java editor's Refactor submenu** (since 1.1.2; until then the items were in the context menu itself): JDT's `RefactorActionGroup` creates that submenu each time the editor's context menu opens, and empties and refills it each time it opens, so no extension point reaches it. **`EditorRefactorMenu`**, a `dynamic` item contributed to `popup:#CompilationUnitEditorContext?after=additions` (with `?after=group.reorganize` it was never created: that group is added by JDT when the menu fills, after the contributions are placed), renders nothing itself: when the context menu fills, it finds JDT's submenu among the menu's items (by its ID, `org.eclipse.jdt.ui.refactoring.menu`) and adds a menu listener, which runs after JDT's refill and inserts the two items first in `typeGroup3`. Eclipse fills the item several times each time, so it hooks each submenu once. If JDT's submenu isn't there (a file outside the build path, or a future JDT built otherwise), the items go in the context menu itself. It relies on JDT internals that are the same in 2023-12 and 2026-09; `RefactoringUiTest` checks the items' place in both. The Refactor quick menu (Alt+Shift+T) doesn't have them: JDT's handler builds it with `QuickMenuCreator`, an anonymous `MenuManager` filled by `RefactorActionGroup`'s private `fillQuickMenu`, with no ID or listener to reach; replacing JDT's handler for that command, or a display-wide filter on every menu shown, were judged too fragile (2026-12-08). Formerly (1.1.1): in the context menu itself, in `group.reorganize`, next to the Source and Refactor submenus.
- A command (`org.eclipse.ui.commands`, in JDT's refactoring category) with **`GeneralizeTypesHandler`**, for key bindings and Quick Access.

Two items since 1.1.1: **Generalize Types in Project with Wildcards...** (named **Generalize Types with Wildcards...** in 1.1.1) (the whole project of the selection, or of the editor's file; in all three places) and **Generalize Types in Selection with Wildcards...** (the selection; in the editor, the declaration at the caret, else the member around it; in the two context menus only). Each has a command too. All the actions share **`GeneralizeTypesActionDelegate`** (one class can serve as a window, object and editor action delegate), which reads the part's selection and opens the wizard; the commands share **`GeneralizeTypesHandler`**. **`Scope`** tells the two apart by the class's initialization data in `plugin.xml` (`GeneralizeTypesActionDelegate:selection`), and `SelectedElements.projects` gives the projects for the first. In a `popupMenus` contribution Eclipse adds actions in reverse order of declaration, so "in Selection" is declared first to come second. **`SelectedElements`** turns a selection into Java elements: in a view, each element that adapts to a Java element (a Java project selected as a resource included); in a Java editor, the member around the caret (after reconciling the working copy, so new members count), or the file outside any member.

#### Where the plugin relies on JDT internals

One place, since 1.1.2: **`EditorRefactorMenu`**, which puts the two items in the Java editor's Refactor submenu (above, "The Java editor's Refactor submenu"). No API reaches that submenu, so it relies on four things JDT's `RefactorActionGroup` does today, unchanged from JDT UI 3.31 (Eclipse 2023-12) to 3.39 (2026-09):

1. The editor's context menu holds a `MenuManager` with the ID `org.eclipse.jdt.ui.refactoring.menu` (public: `RefactorActionGroup.MENU_ID`) by the time contributions to `#CompilationUnitEditorContext` are filled.
2. JDT refills that submenu in a menu listener added when it creates the submenu, so a listener added later runs after the refill.
3. The refilled submenu ends with a separator named `typeGroup3` (public: `RefactorActionGroup.GROUP_TYPE3`).
4. With nothing to offer, JDT adds a disabled action of a class named `NoActionAvailable`, which `EditorRefactorMenu` removes once it adds its items.

**If JDT changes:** without 1, the items fall back to the context menu itself (1.1.1's place); without 2, they would be missing from the editor's menus (the main Refactor menu keeps **Generalize Types in Project with Wildcards...**, and both commands still work by key or Quick Access); without 3, they go at the submenu's end; without 4, "No refactorings available" stays above them. Nothing fails or throws. **How it would be noticed:** `RefactoringUiTest.theEditorsRefactorSubmenuGeneralizesTheProject` checks the items' place, and the editor tests open them from the submenu. CI runs the UI tests on the target platform's Eclipse (2026-09); `RELEASING.md` step 3 runs them on 2023-12 too. When the target platform moves to a newer Eclipse, these tests are the check; a user on a newer Eclipse than the target's could meet a change first, so try the editor's Refactor submenu in each new Eclipse release.

### `jdtls`: the command for VS Code

VS Code's Java support (the extension `redhat.java`) runs the **Eclipse JDT Language Server (jdt.ls)**: an Equinox application with JDT, LTK and the workspace model, but no Eclipse UI. A VS Code extension can add OSGi bundles to it (`javaExtensions` in its `package.json`), and a bundle can add commands with jdt.ls's extension point `org.eclipse.jdt.ls.core.delegateCommandHandler`; the extension runs them with `java.execute.workspaceCommand`. So the jdtls bundle needs only `core` and wildj, which run in jdt.ls as in Eclipse, and turns VS Code's request into a selection and the result into LSP's JSON. The TypeScript extension that ships it is in `vscode/` (Phase 6b).

- **`GeneralizeTypesHandler`** (`plugin.xml`: the command `wildj.generalizeTypes`) implements jdt.ls's `IDelegateCommandHandler` (in an `internal` package, but the interface every jdt.ls extension implements) and does nothing else: it reads the one argument as a **`Request`** and passes it to **`GeneralizeTypesCommand.run`**. It's the bundle's only use of jdt.ls, so everything else is tested without starting jdt.ls.
- **`Request`**: a JSON object, `{"scope": "selection" | "project", "uris": [...], "position": {"line", "character"}, "bodies": false}`. jdt.ls passes command arguments as Gson elements; `Request.of` reads them with Gson.
- **`GeneralizeTypesCommand`**: each URI → Java elements in jdt.ls's workspace (`findFilesForLocationURI`, `findContainersForLocationURI`): a Java file's compilation unit; a folder's project, source folder or package; else the source folders under it (`src` above `src/main/java`). A file or folder can be in several projects (a Maven module's and its parent's): the one with the shortest workspace path, the module's, is taken. For `project`, their Java projects; with a `position` in one file, as Eclipse's Java editor does: the declaration at the cursor (`Declaration.at`, through `Selection.of(elements, caret)`), else the member around it, else the file. Then `WorkspaceAnalysis.rewrite`, as in Eclipse (dependent projects, the batches' agreement, the ECJ check), and `Changes.status` for the messages (each `RefactoringStatus` entry, with its severity). A selection that can't be analyzed, or an unexpected exception (logged to jdt.ls's log), gives an error message and no edit.
- **`Response`**: the edits as an LSP `WorkspaceEdit` (**`Lsp`**: plain classes in LSP's shape, which jdt.ls serializes with Gson; not lsp4j's, whose API changed in lsp4j 1.0, so the bundle runs whatever lsp4j a jdt.ls has): one `TextDocumentEdit` per file, with no version, and one `AnnotatedTextEdit` per edit, whose change annotation is labeled by wildj's explanation and asks for confirmation (VS Code then shows its refactoring preview). Positions are computed in the text analyzed (**`Positions`**: lines end with `\n`, `\r\n` or `\r`, characters are UTF-16 code units, as LSP's default encoding). `analyzed` gives, for each edited file, the SHA-256 of that text.
- **Edits apply only to what was analyzed.** jdt.ls keeps every document open in VS Code as a JDT working copy, with VS Code's text, so the analysis reads unsaved text, as in Eclipse. Eclipse's check (`Changes.create`) compares with the file buffers, which jdt.ls doesn't use for its documents, so it isn't used here: the extension compares each document's text with `analyzed` before applying, and refuses a file that changed.

**Its target platform** (`jdtls.target`): jdt.ls's milestone repository, pinned to 1.61.0 (JDT Core 3.47, as the Eclipse target), with wildj from Maven local, and JUnit's suite bundles from Maven Central (Tycho's JUnit 5 runner needs them; the jdt.ls repository lacks them). The two modules choose it in their POMs (`combine.self="override"`, so `-Peclipse-2023-12` doesn't change it); `core` resolves against it too, as the jdtls bundle requires it. 1.61.0 is the newest jdt.ls that runs on Java 21, which runs the build: from 1.62.0 some of its bundles need Java 25 (`redhat.java` ships its own Java 25 to run jdt.ls). The bundle runs in newer jdt.ls; `vscode/`'s end-to-end test runs it in the jdt.ls `redhat.java` ships.

### The VS Code extension (`vscode/`)

A TypeScript extension, built with npm (not part of the Maven build), that ships the jdtls bundle with `core` and wildj, and gives VS Code users the two commands Eclipse has.

- **`package.json`**: `extensionDependencies` on `redhat.java`; `contributes.javaExtensions` lists the three jars in `server/` (`io.github.jgaltidor.wildj.jar`, `...ide.core.jar`, `...ide.jdtls.jar`), which `redhat.java` installs into jdt.ls when it starts (so a new extension needs a window reload, as for any jdt.ls extension). Two commands, **Generalize Types in Project with Wildcards** and **Generalize Types in Selection with Wildcards**, in the Java editor's context menu (`editor/context`, in `1_modification`, next to **Refactor...**; VS Code has no Refactor submenu that extensions can add to), the Explorer's (`explorer/context`, for Java files and folders) and the Command Palette (for Java editors). The setting `wildj.analyzeMethodBodies` replaces the wizard's **Analyze method bodies**.
- **`src/extension.ts`**: the target of a command (VS Code passes the Explorer's whole selection as a second argument, the editor's menu only its file, the Command Palette nothing; in the editor, the selection's start is the cursor, as in Eclipse); `redhat.java`'s API (`serverMode`: lightweight mode can't run workspace commands; `serverReady()`); `java.execute.workspaceCommand` with the jdt.ls command `wildj.generalizeTypes`, under a progress notification; then the messages: an error stops, warnings (compile errors) ask in a modal dialog with **Continue**, as LTK's status page does, and nothing to change says why. **`apply`** reads each edited file's text (its open document's, else the file's; `openTextDocument` gives either) and refuses the edits if any file's SHA-256 isn't the analyzed text's; then it builds a `vscode.WorkspaceEdit`, each replacement with `needsConfirmation` and wildj's explanation as its label, and `workspace.applyEdit(edit, {isRefactoring: true})`, which opens the **Refactor Preview** because the edits ask for confirmation. The **wildj** output channel logs each run. Two internal commands (`wildj.internal.analyze`, `wildj.internal.apply`), not in `package.json` so not in the Command Palette, run the two halves for the end-to-end test, which can't click in the preview.
- **`src/protocol.ts`**: the request's and response's types, and what needs no VS Code (the plan of edits, the hash check, counts), so the unit tests run in Node alone.
- **`scripts/copy-server.mjs`** (`npm run copy-server`): copies the jdtls and core jars from the Maven build's `target/` and wildj's from Maven local (the version the target platform reads) into `server/`, checking the names against `javaExtensions`.

**Tests.** `npm test`: the unit tests (`src/test/unit`, Node's test runner). `npm run test:e2e`: the end-to-end test. `src/test/e2e/runTest.ts` downloads VS Code (stable) into `vscode/.vscode-test`, installs `redhat.java` 1.58.0 (which runs jdt.ls 1.63 on its own Java 25) into its own extensions folder there, copies the sample project to a temporary folder with settings (standard mode), and opens it with the extension; `suite.ts` runs inside VS Code: it waits for the sample's import, then checks that the bundles load into that jdt.ls and its command gives the Eclipse guide's three edits with their annotations and the document's hash, that the cursor on `move`'s `to` selects it alone, that a document changed after the analysis is refused, and that the edits apply and a second run (reading the edited, unsaved document) finds nothing more. It opens a VS Code window for a minute or two (don't type in it), and needs the network (`redhat.java`, and Maven's plugins for the sample's import).

**Packaging.** `npm run package` runs `vsce package`, which first runs `vscode:prepublish` (`copy-server`, then `compile`) and writes `vscode/wildj-<version>.vsix`: `package.json`, the README, `CHANGELOG.md`, `LICENSE` (a copy of the repository's), `images/icon.png` (the logo, square: `docs/marketplace-listing.md`, "Logo"), `out/` without the tests, and `server/` (`.vscodeignore` leaves out the rest; the extension has no runtime dependencies). `copy-server` refuses a `package.json` version other than the Maven version without `-SNAPSHOT`: the extension and the Eclipse plugin share one version, though a release publishes only the parts that changed (`RELEASING.md`, "Which parts a release publishes"). The extension is on the VS Code Marketplace since 1.2.0 (publisher `jgaltidor`, https://marketplace.visualstudio.com/items?itemName=jgaltidor.wildj; `RELEASING.md`, "The VS Code extension"), and on Open VSX since 1.2.1 (https://open-vsx.org/extension/jgaltidor/wildj). Users install it from either, or a `.vsix` with **Extensions > ... > Install from VSIX...** ([`docs/vscode-guide.md`](docs/vscode-guide.md), steps 2 and 3).

**CI** (`.github/workflows/test.yml`, job `vscode`, which `ci` requires): wildj to Maven local, `mvn package -DskipTests` for the target, `core` and `jdtls` (their tests run in `verify`), `npm ci` and `npm test`, `copy-server` and the end-to-end test under `xvfb-run` (VS Code on Linux needs a display), then `npm run package`; the `.vsix` is uploaded as the artifact **vsix**. Changes under `vscode/` (but its Markdown) run the workflow's jobs.

## 5. Building and testing

- Prerequisite: `./gradlew publishToMavenLocal` in `../wildj`, again each time wildj changes. The tests also read wildj's and VarJ's test inputs from `../wildj` (with its `varj` submodule checked out); `-Dwildj.repo=<path>` points elsewhere.
- You need JDK 21, Maven 3.9 or later, and a clone of [wildj](https://github.com/jgaltidor/wildj) next to this one (`../wildj`). To try a change in Eclipse, you also need Eclipse 2023-12 (4.30) or later, with the Java tools.
- `mvn verify` builds everything, runs the tests, and writes the update site, `releng/io.github.jgaltidor.wildj.ide.site/target/repository` (the folder Eclipse installs from; it isn't written if the build fails: look for the first error above `BUILD FAILURE`). The first build downloads the target platform into `~/.m2/repository/p2` (minutes); later builds take about a minute. Its UI tests open an Eclipse window for a few seconds: leave it alone until it closes. `mvn clean verify` starts from scratch.
- **To try a change in Eclipse**, `mvn package` writes the same update site in seconds, without running the tests, which run in Maven's `integration-test` phase, after `package` (run `mvn verify` before committing). Install it from the folder above as [`docs/eclipse-guide.md`](docs/eclipse-guide.md) explains in steps 2 and 3, "A local build". The local build isn't signed, so Eclipse asks you to trust unsigned content. Every build has a newer version (its build time), so installing it again updates the plugin in place. If wildj changed, first run `./gradlew publishToMavenLocal` in `../wildj`, then uninstall the plugin before installing it again ([section 7](#7-problems-met-and-their-fixes), end). To try a change in VS Code, see [the VS Code extension](#the-vs-code-extension-vscode) and [`docs/vscode-guide.md`](docs/vscode-guide.md), step 3.
- CI (`.github/workflows/test.yml`) runs `mvn verify`, `mvn verify -Plibraries` and the VS Code extension's tests, with wildj built from source, on every pull request and on every push to `main` that changes code.
- The paper's five libraries (`LibrariesTest`, tagged `libraries`; about 80 s): `JDK7_RT=<JDK 7's rt.jar> mvn verify -Plibraries` runs those tests and no others (no UI tests); a plain `mvn verify` leaves them out. `-Dtest='LibrariesTest#cancelingAfterTheLastFileStopsTheAnalysisSoon'` runs one. Run them before finishing a change to the adapter or after a wildj change to the analysis. wildj's Java 8+ libraries (`NewerLibrariesTest`, in the same group; about 3 minutes) need `scripts/fetch-newer-libs.sh` run in `../wildj` first, and `JDK8_HOME` (or `JAVA8_HOME`) for Commons Collections; each case is skipped without what it needs, so check the skipped count.
- To run only the tests' module and what it needs: `mvn verify -pl tests/io.github.jgaltidor.wildj.ide.core.tests -am` (or `...ui.tests`). `-am` doesn't follow the bundles' manifests, so for the jdtls tests name the modules: `mvn verify -pl releng/io.github.jgaltidor.wildj.ide.target,bundles/io.github.jgaltidor.wildj.ide.core,bundles/io.github.jgaltidor.wildj.ide.jdtls,tests/io.github.jgaltidor.wildj.ide.jdtls.tests`.
- The UI tests open an Eclipse window for a few seconds. Don't click in it or close it while they run: they drive its menus and dialogs, and a click can change what they find.
- Test results: `tests/io.github.jgaltidor.wildj.ide.core.tests/target/surefire-reports`. The test runtime's log, if a bundle fails to start: `target/work/data/.metadata/.log` in the same module.

The tests (`tests/io.github.jgaltidor.wildj.ide.core.tests`):

| Test | What it checks |
|---|---|
| `WorkspaceAnalysisTest` | On a two-file project in the test workspace, the plugin's edits equal those of wildj's command line (`JdtAnalyzer` reading the same files standalone); an empty project; compile errors are reported; a canceled monitor stops the analysis. |
| `InputsOracleTest` | wildj's four test inputs and VarJ's `unittests`, each imported as a project, from signatures and with method bodies: the edits equal the command line's, except those ECJ would reject (`ECJ_GIVEN_UP`, with the error that caused it in `ECJ_ERRORS`; [`docs/ecj-differences.md`](docs/ecj-differences.md)), and after applying them through LTK the workspace build has no new errors. |
| `EcjCheckTest` | wildj keeps the return of a nested generic call (its nested-inference rule), so ECJ has nothing to reject. With a `WorkspaceAnalysis.Rewriter` that adds the edits wildj made before that rule: a rewrite ECJ rejects is given up and an unrelated one in the same project kept; an ECJ error in a caller's file excludes the caller; the projects build after the edits. |
| `DependentProjectsTest` | Edits spanning two projects; batches that disagree, and the exclusion that makes them agree (a plain intersection would break a project); indirect dependents. Every case builds the projects before and after applying the edits. |
| `SelectionTest` | Selected elements → `only` names (method, type, package, file, constructor, project, an empty package, two projects refused), and the edits they give. |
| `DeclarationSelectionTest` | The caret's declaration on the sample project: a parameter (in its type, on its name, just after it) gives its edit alone, not its method's other parameters or `adopt`'s; anywhere else, the member; already as general as it can be, and can't be generalized (a library method's return it overrides), each with its status message; variables declared together; the history's caret and declaration, run again, and refused once the caret moved. |
| `ChangesTest` | The changes' structure (one `TextFileChange` per file, a group per edit named by its explanation, the preview); a file changed after the analysis is refused; an unsaved editor (its file buffer and working copy) is what's analyzed and changed; a working copy that isn't the buffer's text is refused; compile errors become warnings. |
| `GeneralizeTypesRefactoringTest` | The refactoring through LTK without the UI: perform and undo; the bodies option; the history's descriptor, read back as the same refactoring, refused when its element is gone or its arguments are wrong, and recorded when the refactoring is performed; selections that are gone, empty or in two projects rejected; nothing to generalize is information, with a disabled change and nothing to undo; after an undo, a second run finds the edits again; a file changed before applying is refused. |
| `LibrariesTest` (`-Plibraries`) | The paper's five libraries (VarJ's `analyzed_libs/`) imported as projects, as wildj's library tests analyze them: JDK 7's `rt.jar` as the class library (a library entry in place of the JRE), the shared classpath but for Apache, source level 1.7 (which Eclipse makes 1.8). From signatures and with bodies, the edits equal the command line's (`ECJ_GIVEN_UP` and `ECJ_ERRORS` are empty), and after applying them the workspace build has no new errors; the errors the edits remove are listed (`FIXED`: three of Apache's). Prints each analysis's time and heap. A cancel after Guava's last file is parsed stops the analysis within a second (it took 14 s before wildj checked for a cancel in its last callback). |
| `NewerLibrariesTest` (`-Plibraries`) | wildj's Java 8+ libraries (its `newer_libs/`: Guava 33.8.0, Commons Collections 4.6.0, JGraphT 1.5.3) imported as projects, as wildj's `NewerLibraries` analyzes them: Guava at 1.8 and JGraphT at 11 with the running JRE and `--release` off (the command line sees the whole class library), Commons Collections at 1.8 with JDK 8's `rt.jar`, their jars on the classpath, `module-info.java` left out. The same checks as `LibrariesTest`; no edits given up, none of the libraries' errors removed (Guava's 11 ECJ errors stay). |
| `SampleProjectTest` | `examples/sample-project` gets the 3 edits the Eclipse guide describes, the same as the command line's. |

The jdtls tests (`tests/io.github.jgaltidor.wildj.ide.jdtls.tests`, headless in jdt.ls's bundles; jdt.ls itself isn't started, which would need its whole runtime, m2e and Buildship included): **`PositionsTest`** (line ends, UTF-16, positions past a line's end) and **`GeneralizeTypesCommandTest`**, on the sample project as a project with the Maven layout: the whole project gives the core's edits (what Eclipse applies) at the right positions, each with its explanation as an annotation that asks for confirmation, and the analyzed text's hash; a file, a package, a source folder, a folder holding one, and the project select the same; the cursor on `move`'s `to` selects that declaration alone, and in `swap`'s body the member, with nothing to change; an unsaved working copy is what's analyzed, at its positions; a file outside every project is an error; the request read from JSON as jdt.ls passes it, and the response written with lsp4j's Gson, as jdt.ls sends it.

`TestProjects.create` makes a Java project in the test workspace: a project with the Java nature, a `src` folder, the running JRE (or a class library, a JRE container or a jar, and other jars, for the libraries), a source level, the given files, and the projects it requires. `javaFiles` reads a directory of inputs, placing each file by its `package` line; `build` runs a full workspace build and waits; `errors` reads the Java problem markers, as `file:line: message`. Applying a change in a test: `initializeValidationData`, `isValid`, then `perform`, each with a `NullProgressMonitor` (LTK's changes don't accept null).

The UI tests (`tests/io.github.jgaltidor.wildj.ide.ui.tests`, **`RefactoringUiTest`**) run in a real workbench: tycho-surefire's UI harness (`useUIHarness=true`, `useUIThread=true`, the application `org.eclipse.ui.ide.workbench`, with `org.eclipse.ui.ide.application` added to the test runtime; on macOS `-XstartOnFirstThread`, through the `macos` profile; on Linux, as in CI, a virtual display: `xvfb-run -a mvn verify`). They check the refactoring is in the main Refactor menu (enabled, next to JDT's type refactorings, and no second Refactor menu), in the Package Explorer's Refactor submenu, and in the Java editor's context menu, which runs the wizard on the member at the caret, previews, applies and undoes, and with the caret on `move`'s parameter `to` in the sample project names it on the first page and changes it alone; that compile errors are shown before the preview and **Continue** goes on; and that a second run shows LTK's status dialog with the information and **Continue**, then a preview with no source code changes, and **OK** on the first page closes without a dialog (nothing to undo either way); after an undo, from LTK or from the Java editor that was open during the first run, a second run finds the edits again; that unsaved changes in a file the analysis reads are asked about first (**Save** saves and goes on to the wizard, **Cancel** opens nothing and leaves the editor dirty) and not asked about in another project. How they drive SWT: a menu is filled only when it is shown, so they send it `SWT.Show`; a modal dialog's `open` returns only when it closes, so a `Display.timerExec` poll finds the dialog's shell by title and presses its buttons (`SWT.Selection`) from inside its event loop; a dialog opened by a button in a dialog needs its own poll, set before the press.

## 6. Working on the plugin in Eclipse (PDE)

The Maven build is enough to build and test. To edit with code completion, debug, or try a change without installing it, work in Eclipse with PDE (an Eclipse package with "RCP and RAP" or "Committers" in its name has it; so does "Java and DSL Developers"). Use a separate workspace from the one where you try the plugin.

1. **Import the projects.** **File > Import... > General > Existing Projects into Workspace > Next**. **Select root directory**: your `wildj-ide` clone. Check **Search for nested projects**, so it finds the modules' `.project` files. Leave `examples/sample-project` unchecked (it has no `.project` until imported as a Maven project anyway). **Finish**.
   (Importing as Maven projects would also work, through m2e's Tycho support, but it rewrites the `.project` files.)
2. **Set the target platform.** Open `releng/io.github.jgaltidor.wildj.ide.target/io.github.jgaltidor.wildj.ide.target.target`. In the editor, wait while it resolves (the first time it downloads Eclipse 2026-09's bundles), then click **Set as Active Target Platform** (top right). Until then, the bundles show errors, because PDE compiles against the Eclipse you're running, which has no wildj.
3. **Run a second Eclipse with the plugin.** Right-click `io.github.jgaltidor.wildj.ide.ui` > **Run As > Eclipse Application**. It starts a new Eclipse (the *runtime workbench*) with the workspace's bundles and the target platform, in its own workspace (`runtime-EclipseApplication`, next to yours). Import the sample project there (Eclipse guide, step 4) and run the refactoring (step 5). **Debug As > Eclipse Application** does the same with the debugger: set a breakpoint in `GeneralizeTypesRefactoring.checkFinalConditions`.
4. **Run the tests.** Right-click `io.github.jgaltidor.wildj.ide.core.tests` > **Run As > JUnit Plug-in Test**. In its launch configuration (**Run > Run Configurations...**), on the **Main** tab choose **Run an application: [No Application] - Headless Mode**, to match the Maven build. The tests also need the system properties `-Dwildj.examples=<wildj-ide>/examples -Dwildj.repo=<wildj>` (**Arguments** tab, **VM arguments**).

PDE's editors: double-click `MANIFEST.MF` or `plugin.xml` to open the **Plug-in Manifest Editor**, whose tabs (Overview, Dependencies, Runtime, Extensions, MANIFEST.MF, plugin.xml) edit the same files with forms, and know each extension point's schema.

## 7. Problems met, and their fixes

The builds hit these problems. Each is typical.

| Symptom | Cause | Fix |
|---|---|---|
| `NoClassDefFoundError: org/junit/jupiter/api/function/Executable` in a test using `assertThrows`; the code compiled | The test bundle imported only `org.junit.jupiter.api`. `assertThrows` takes an `Executable`, from another package; javac sees it on the compile classpath, but OSGi's class loader gives the bundle only what its manifest imports. | Import `org.junit.jupiter.api.function` too. The general rule: every package your bundle's classes touch must be in its manifest. |
| The feature didn't resolve: `requires 'org.eclipse.equinox.p2.iu; .feature.group 0.0.0' but it could not be found` | `feature.xml` had `license-feature=""` (from a template). An empty license feature ID makes p2 require a feature with an empty name. | Remove the attribute; set it only to the ID of a real license feature. |
| Phase 2: `NullPointerException: ... "pm" is null` in `CompositeChange.perform` | Unlike JDT's methods, LTK's changes require a progress monitor. | Pass a `NullProgressMonitor`. |
| Phase 2: `MalformedTreeException: End position lies outside document range` in a preview, after editing a working copy | The test set a JDT working copy's text, but `TextFileChange` edits the file's buffer, which still had the old text: offsets from one text, applied to another. | `Changes` compares the analyzed text with the buffer's and refuses a mismatch; the test does as an editor does, setting the buffer and the working copy. |
| Phase 2: `releaseDocument ... is not visible` | `TextFileChange.getCurrentDocument` has a protected counterpart, so a caller can't release the document it acquired. | Read the buffer through `FileBuffers.getTextFileBufferManager()`: `connect`, `getTextFileBuffer(...).getDocument()`, `disconnect`. |
| Phase 2: tests of a class deleted from the sources still ran, and failed | `mvn verify` without `clean` kept the old class files in `target/`. | `mvn clean verify` after removing or renaming classes. |
| Phase 2: the workspace build had an error after applying edits that wildj's command line also makes, and that javac compiles | Eclipse builds with its own compiler, ECJ, which has a bug with nested generic calls on wildcard types. | Recorded in [`docs/ecj-differences.md`](docs/ecj-differences.md); the plugin now compiles its edits with ECJ and gives up what it rejects (`EcjCheck`). The lesson: check rewrites with the compiler the users build with, not only javac. |
| Phase 3: a contribution to `menu:org.eclipse.jdt.ui.refactoring.menu` (`org.eclipse.ui.menus`) never appeared in the Refactor menus | JDT builds its Refactor menus with an action set and action groups, outside E4's menu contributions; the Java editor even refills its Refactor submenu each time it opens. | The older `actionSets` and `popupMenus` extension points, and for the editor `EditorRefactorMenu`, which adds the items after each refill ([section 4](#ui-the-menus-and-the-wizard)). |
| Phase 3: a UI test's dialog closed by itself, then `Widget is disposed` | Pressing **Preview >** with a FATAL final status opens a second modal dialog with the same title; the press blocked in its event loop, and nothing pressed its buttons. | A second `timerExec` poll for the status dialog, set before the press, which reads it and presses one of its buttons (**< Back**, now **Continue**). |
| Phase 4: a project set to source level 1.7 reports 1.8 | Eclipse 2026-09's JDT compiles Java 8 and later only (`JavaCore.isJavaSourceVersionSupportedByCompiler("1.7")` is false). | None needed: wildj's `--source 7` parses as 1.8 too, and the edits are the same (wildj's `docs/jdt-lessons.md`). |
| Phase 4: canceling the analysis of Guava did nothing for 14 s | wildj did most of its work in its last binding callback without checking for a cancel. | Fixed in wildj: it checks inside that callback, and its slowest part (overriding methods and overloads in subtypes) is 4 times faster. |
| Phase 4: a canceled analysis prints an `AnalysisCanceledException` stack trace on standard error | ECJ's `Compiler.handleInternalException` prints an exception thrown from a requestor's `acceptBinding` before passing it on. It isn't in the Error Log (`.metadata/.log`). | None yet: harmless, and seen only with a console. |
| Phase 6a: `Invalid Collect Request ... Invalid classifier: must not contain '..', '/', '\' or ':': lib/ant-antlr.jar` building the jdtls bundle | Tycho gives Maven the target platform's bundles as dependencies, a bundle's nested jars as classifiers. jdt.ls requires `org.eclipse.jdt.apt.core`, which requires Ant, whose `Bundle-ClassPath` lists `lib/*.jar`; Maven 3.10 validates classifiers and refuses `/`. | `.mvn/maven.config`: `-Dmaven.resolver.validation=mild`, which leaves classifiers alone. |
| Phase 6a: `org.eclipse.core.filesystem ... requires Execution Environment ... version=25` resolving jdt.ls 1.63.0 | From 1.62.0, jdt.ls's repository has Eclipse bundles that need Java 25; the build runs on Java 21. | Pinned jdt.ls 1.61.0, the newest on Java 21 ([section 4](#jdtls-the-command-for-vs-code)). |
| Phase 6a: `You requested to install 'java.package; org.junit.platform.suite.api ...'` | Tycho's JUnit 5 runner needs JUnit's suite bundles; Eclipse's release repository has them, jdt.ls's doesn't. | `jdtls.target` takes them from Maven Central. |
| Phase 6a: `NoClassDefFoundError: org/eclipse/m2e/core/internal/preferences/ProblemSeverity` loading `GeneralizeTypesHandler` in a test | Loading a class that implements jdt.ls's interface starts jdt.ls's bundle, whose activator needs m2e, Buildship and more. | The handler only passes the request along; the tests call `GeneralizeTypesCommand`, and `vscode/`'s end-to-end test runs the handler in a real jdt.ls. |
| Phase 6b: `command 'wildj.internal.analyze' not found` in the end-to-end test | The extension has no activation events: VS Code activates it for the commands in `package.json`, and the internal ones aren't there. | The suite activates the extension (`getExtension('jgaltidor.wildj').activate()`) first. |
| Phase 6b: the end-to-end test's pinned `redhat.java` was updated as it started ("Auto updating outdated extensions") | VS Code updates extensions by default, also in a test instance. | `runTest.ts` writes user settings with `extensions.autoUpdate` and `extensions.autoCheckUpdates` off. |
| Phase 6b: on macOS, an edit to a document changed after the analysis was applied anyway, to the file on disk | jdt.ls names files by their real path, `/private/var/...`, while VS Code's workspace folder was `/var/...` (a link, as `os.tmpdir()` is on macOS): the extension read and edited a second copy of the file, not the open document. | `fileUri` in `extension.ts` puts a path under a workspace folder's real path back under the folder as VS Code names it; the end-to-end test keeps the linked folder, so it covers this on macOS. |
| Bundle versions ended in `198002010000` | Tycho's default qualifier here was a fixed, reproducible time. Eclipse would then never see a new build as an update. | First the `jgit` timestamp provider: the qualifier was the last commit's time. But with uncommitted changes it fell back to the fixed time, and a branch whose last commit is older than the installed build's built an older version, which Eclipse refused ("a newer version is already installed"). Now the qualifier is the build's time (step 3). |

One more thing to know: wildj's bundle has the same version in every build (`1.1.1` today, from Gradle, with no qualifier; `0.1.0.SNAPSHOT` before 1.0.0, as in step 10's output), so installing a new build as an update keeps the installed wildj. After a wildj change, uninstall the feature first (Eclipse guide, step 8), until wildj's bundle gets a qualifier or a release version.

## 8. Further reading

- Tycho's documentation: https://tycho.eclipseprojects.io/doc/latest/ (the packaging types, target platforms, tycho-surefire).
- Eclipse's help, at https://help.eclipse.org/latest/: the *Platform Plug-in Developer Guide* (commands, handlers, menus, jobs, the workspace), the *JDT Plug-in Developer Guide* (the Java model, `ASTParser`, bindings) and the *PDE Guide*. The Platform guide's reference section documents every extension point.
- Lars Vogel's tutorials, at https://www.vogella.com/tutorials/: Eclipse plug-in development, and building with Maven Tycho.
- LTK, for the refactoring (Phases 2 and 3): the article "The Language Toolkit: An API for Automated Refactorings in Eclipse-based IDEs", https://www.eclipse.org/articles/Article-LTK/ltk.html, and the `org.eclipse.ltk.core.refactoring` package in the Platform guide's API reference.
- OSGi bundles and manifests: the OSGi Core specification's module layer, https://docs.osgi.org/specification/.

## The oldest supported Eclipse

Decided 2026-12-08, to reach as many Eclipse installations as possible: the plugin supports **Eclipse 2023-12 (4.30) and later**. Eclipse has needed Java 17 since 2022-09, JDT Core 3.36 is 2023-12's, and wildj's own code is compiled for Java 17 and accepts JDT 3.36 (wildj's `-PjdtVersion=3.36.0`). So:

- Every bundle's `Bundle-RequiredExecutionEnvironment` is `JavaSE-17`, and their `Require-Bundle` ranges start at 2023-12's versions where they were newer (`org.eclipse.jdt.core` 3.36.0, `org.eclipse.jdt.ui` 3.31.0); the feature imports `org.eclipse.jdt.core` 3.36.0.
- `mvn verify -Peclipse-2023-12` builds and tests against `releng/io.github.jgaltidor.wildj.ide.target/eclipse-2023-12.target` (Eclipse 2023-12's release repository, `releases/2023-12/202312061001`) with a JavaSE-17 resolution context; it combines with `-Plibraries`. Plain `mvn verify` stays on 2026-09, whose own bundles need Java 21, so its resolution context is JavaSE-21.

What running the tests on 2023-12 found:
- Its test runtime registers no JDK: its background search for JDKs ("Look up for installed JVMs") fails with a NullPointerException there, so the default JRE container was empty and the test projects couldn't resolve `java.lang.Object`. The tests turn the search off (`-DDetectVMInstallationsJob.disabled=true`) and register the running JDK as the default when there's none (`TestProjects.runningJre`). An Eclipse a user runs has a JRE configured, so the plugin itself needs nothing.
- wildj failed with `ArrayIndexOutOfBoundsException` on generic types JDT can't resolve; fixed in wildj (a declaration with such a type isn't a candidate), which also fixes it for projects with a missing dependency.
- 2023-12's LTK needs a progress monitor where 2026-09's accepts null (`CompositeChange.initializeValidationData`): the tests pass `NullProgressMonitor`. The plugin's code never passes null.
- 2023-12's ECJ doesn't have the bug two `EcjCheckTest` cases rely on (`docs/ecj-differences.md`): it accepts their added rewrite, so they're skipped there (`assumeEcjRejects`).
- 2023-12's ECJ doesn't report three compile errors in the original Apache Collections sources (javac and newer ECJ do), so `LibrariesTest` expects the edits to remove only the listed errors that this ECJ reports. No new errors after the edits, on either platform.
- Java 21 pattern `switch`es in `core` and the UI test became `if`/`instanceof` chains.

