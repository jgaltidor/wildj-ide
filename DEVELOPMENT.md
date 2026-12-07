# Developing wildj-ide

How the plugin is built and how its code works, and the steps that created it, so you can make an Eclipse plugin like it yourself. For using the plugin, see [`docs/user-guide.md`](docs/user-guide.md). For the plan and the decisions, see [`docs/roadmap.md`](docs/roadmap.md).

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
| **Execution environment** | The minimum Java a bundle needs (`Bundle-RequiredExecutionEnvironment: JavaSE-21`). | JavaSE-21 everywhere |
| **Tycho** | Maven plugins that build bundles, features and p2 repositories the way Eclipse does: it reads dependencies from the manifests (not from `<dependencies>` in the POM) and resolves them against the target platform. | the whole build |
| **PDE** | Eclipse's Plug-in Development Environment: the editors, builders and launchers for developing bundles inside Eclipse. Tycho builds from the command line what PDE builds in the IDE, from the same files. | [section 6](#6-working-on-the-plugin-in-eclipse-pde) |

## 2. The repository

```
wildj-ide/
  pom.xml                                                  parent and aggregator POM (Tycho)
  releng/io.github.jgaltidor.wildj.ide.target/             the target platform (.target file)
  bundles/io.github.jgaltidor.wildj.ide.core/              no UI: a JDT project → wildj's analysis
  bundles/io.github.jgaltidor.wildj.ide.ui/                the Eclipse UI: menus, commands
  tests/io.github.jgaltidor.wildj.ide.core.tests/          headless tests of core
  features/io.github.jgaltidor.wildj.ide.feature/          the feature: core, ui and wildj
  releng/io.github.jgaltidor.wildj.ide.site/               the p2 update site
  examples/sample-project/                                 a Maven project to try the plugin on (not built)
```

Tycho expects each directory to be named after its bundle or feature (the artifact ID equals the `Bundle-SymbolicName`). Each module keeps Eclipse's project files (`.project`, and `.classpath` for bundles) in git, so the repository imports into Eclipse as is ([section 6](#6-working-on-the-plugin-in-eclipse-pde)).

Why two bundles: `core` has no UI dependency, so it runs headless (in tests) and, later, inside jdt.ls for VS Code (the roadmap's Phase 6). `ui` is the Eclipse-specific part.

## 3. How this plugin was created, step by step

These are the steps taken for Phase 1, in order, with what each file does. To make your own plugin, follow the same steps with your own names.

### Step 1: make the library a bundle

The plugin calls wildj, so wildj must be a bundle that Equinox can load. That was done in wildj (its Phase 7a): the bnd Gradle plugin writes wildj's `MANIFEST.MF`. It exports the packages callers use (`io.github.jgaltidor.wildj.api` and `.jdt`) and requires JDT's bundles rather than shipping its own copy of JDT, so inside Eclipse wildj uses the IDE's JDT, and JDT objects pass between the plugin and wildj. `./gradlew publishToMavenLocal` puts it in `~/.m2/repository`, where this build reads it.

To check a jar's manifest: `unzip -p some.jar META-INF/MANIFEST.MF`.

If your plugin uses an ordinary jar that has no OSGi manifest, you have the same choice: give it one (bnd, as here), or let Tycho wrap it (a Maven location's `missingManifest="generate"`), or put the jar inside your bundle (`Bundle-ClassPath`).

### Step 2: choose the versions

- **Tycho**: the latest release, 5.0.4 (Maven Central lists them: `org.eclipse.tycho:tycho-maven-plugin`). Tycho 5 needs Java 21 and Maven 3.9.
- **Eclipse**: 2026-09 (4.41), whose JDT Core, 3.47, is the version wildj compiles against. Eclipse releases every three months; each release's p2 repository is `https://download.eclipse.org/releases/<yyyy-mm>/`.
- **Java**: 21, as wildj, and as Eclipse itself needs.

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
- **`tycho-packaging-plugin` with the `jgit` timestamp provider**: every bundle's version ends in `.qualifier`, which the build replaces. With jgit it becomes the last commit's time, so each build of a new commit has a higher version and Eclipse sees it as an update. With uncommitted changes it warns and falls back to a fixed time ([section 7](#7-problems-met-and-their-fixes)).
- **`tycho-compiler-plugin`**: `-Xlint:all`, as wildj.

### Step 4: the target platform

`releng/io.github.jgaltidor.wildj.ide.target/io.github.jgaltidor.wildj.ide.target.target` (the file must have the module's name) has two *locations*:

1. **An InstallableUnit location**: the Eclipse release's p2 repository and the units wanted from it, `org.eclipse.platform.feature.group` and `org.eclipse.jdt.feature.group` (a feature's p2 unit is its ID plus `.feature.group`). `includeMode="planner"` pulls in what they depend on; `version="0.0.0"` means the latest in that repository.
2. **A Maven location**: `io.github.jgaltidor:wildj:0.1.0-SNAPSHOT`, read through Maven's repositories, Maven local first. `includeDependencyDepth="none"` takes wildj alone: its POM lists JDT and JCommander as dependencies, but the plugin must use the IDE's JDT, and JCommander is only for wildj's command line. `missingManifest="error"` fails the build if the jar isn't a bundle.

Its module's `pom.xml` is only `<packaging>eclipse-target-definition</packaging>`.

The same file works in PDE, which can read a Maven location too (with m2e's PDE support, part of most Eclipse packages).

### Step 5: the `core` bundle

Three files make a bundle for Tycho:

- **`META-INF/MANIFEST.MF`**, written by hand:
  - `Bundle-SymbolicName: io.github.jgaltidor.wildj.ide.core;singleton:=true`: the ID. `singleton` allows only one version installed at a time; it's needed for any bundle with a `plugin.xml`, and harmless here.
  - `Bundle-Version: 0.1.0.qualifier`: the build replaces `qualifier` (step 3).
  - `Bundle-RequiredExecutionEnvironment: JavaSE-21`.
  - `Require-Bundle`: wildj, `org.eclipse.core.runtime`, `org.eclipse.core.resources` (the workspace) and `org.eclipse.jdt.core` (the Java model and the AST), each with a version range. `Require-Bundle` gives access to everything a bundle exports. The alternative, `Import-Package`, names packages one by one and lets any bundle provide them; Eclipse's own JDT clients use `Require-Bundle`, partly because some Eclipse packages are split across bundles (wildj's manifest uses it for the same reason).
  - `Export-Package: io.github.jgaltidor.wildj.ide.core`: what other bundles (`ui`, the tests) may use. A package that isn't exported is private to the bundle.
- **`build.properties`**: where the sources are (`source.. = src/`; `..` is the bundle's own jar) and what goes into the jar (`bin.includes`). PDE and Tycho both read it.
- **`pom.xml`**: the parent, the artifact ID (the symbolic name) and `<packaging>eclipse-plugin</packaging>`. No `<dependencies>`: Tycho reads them from the manifest.

The code is in [section 4](#4-the-code).

### Step 6: the `ui` bundle and its command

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

`features/io.github.jgaltidor.wildj.ide.feature/feature.xml` lists the three bundles to install: wildj, `core` and `ui` (`version="0.0.0"` means "the version this build has"). Including wildj in the feature is what makes it installable: Eclipse has JDT, but not wildj. `<requires>` documents that it needs JDT Core 3.47 and the UI; p2 also works this out from the manifests. `build.properties` has `bin.includes = feature.xml`; the POM's packaging is `eclipse-feature`.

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

### `core`: from a JDT project to wildj

wildj's API for IDEs is `JdtSources` (wildj's `jdt` package): the IDE parses, and wildj runs its analysis inside JDT's callbacks. Two JDT facts shape it:

- wildj's analysis is whole-program: influence crosses files, and it compares *bindings* (JDT's resolved types and methods). Bindings from different parses can't be compared, so every compilation unit must come from **one** `ASTParser.createASTs` call.
- Bindings can be walked only while JDT's lookup environment is open, that is inside `createASTs`'s callbacks. So wildj takes a callback, not a list of parsed units.

**`ProjectSources`** implements `JdtSources` for a project:
- `of(project)` collects the `ICompilationUnit`s (JDT's *model* of a `.java` file, as opposed to its AST) of the project's own source folders: `getPackageFragmentRoots()` of kind `K_SOURCE` whose project is this one (the list also includes jars and other projects' folders). They are sorted by workspace path, so results are the same run to run. Each unit's file is its location on disk (`getResource().getLocation()`), which is what wildj's edits and problems name, and `unit(path)` maps a file back to its unit (Phase 2 needs it, to turn edits into changes).
- `parse` creates an `ASTParser` for the latest Java (`AST.getJLSLatest()`), with `setProject(project)`, which gives the parser the project's classpath and compiler settings (source level, for example), so the analysis sees what the project's build sees. `setResolveBindings(true)` is what makes bindings exist, and `setBindingsRecovery(true)` keeps partial bindings in code with errors, as wildj's command line does. Then one `createASTs` over all units, forwarding JDT's `ASTRequestor` callbacks to wildj's `Requestor` with each unit's file.
- The units are the model's handles: when a file is open in an editor with unsaved changes, JDT parses the editor's text (its *primary working copy*). Phase 2 will test that and decide what to do about it.

**`MonitorProgress`** adapts Eclipse's `IProgressMonitor` to wildj's `Progress`. It wraps the monitor in a `SubMonitor`, the recommended way to report progress (it accepts null, and handles the bookkeeping of work units): `begin` sets the task name and the work to do, `worked` and `subTask` pass through, and `isCanceled` is how the user's Cancel button stops wildj.

**`ProjectAnalysis.rewrite(project, options, monitor)`** puts them together: `ProjectSources.of(project)`, then wildj's `JdtAnalyzer.rewrite(sources, options, progress)`. wildj signals cancellation with its own `AnalysisCanceledException`; this turns it into Eclipse's `OperationCanceledException`, which Eclipse's jobs treat as a cancel, not an error. The result is wildj's `RewriteResult`: the edits (file, offset, length, old type, replacement, explanation) and the compile errors seen.

### `ui`: the command

**`CountRewritesHandler`** extends `AbstractHandler`; Eclipse calls `execute` on the UI thread when the user picks the command.

- It reads the selection (`HandlerUtil.getCurrentStructuredSelection(event)`) and finds the Java project: adapt to `IJavaProject`, or to `IProject` and wrap it with `JavaCore.create`.
- It must not run the analysis on the UI thread, which would freeze Eclipse. So it creates a **`Job`**, Eclipse's background task: `Job.create(name, monitor -> ...)`. `setUser(true)` shows the progress dialog (with a Run in Background button), and the monitor passed in is the one Cancel acts on. The job returns a status: `OK`, or an error status, which Eclipse logs and shows.
- A dialog can be opened only from the UI thread, so the job hands the result back with `Display.asyncExec`, and opens `MessageDialog.openInformation` with the workbench's shell.

### Where things go next

Phase 2 adds to `core`: the projects that depend on the selected one, `only` from the selection, and turning edits into LTK `Change`s (LTK, the Language Toolkit, is Eclipse's refactoring framework: it gives the preview, undo and the checks). Phase 3 replaces the command in `ui` with the refactoring, a wizard and its preview. See the roadmap.

## 5. Building and testing

- Prerequisite: `./gradlew publishToMavenLocal` in `../wildj`, again each time wildj changes.
- `mvn verify` builds everything, runs the tests, and writes the update site. The first build downloads the target platform into `~/.m2/repository/p2` (minutes); later builds take about a minute. `mvn clean verify` starts from scratch.
- To run only the tests' module and what it needs: `mvn verify -pl tests/io.github.jgaltidor.wildj.ide.core.tests -am`.
- Test results: `tests/io.github.jgaltidor.wildj.ide.core.tests/target/surefire-reports`. The test runtime's log, if a bundle fails to start: `target/work/data/.metadata/.log` in the same module.

The tests (`tests/io.github.jgaltidor.wildj.ide.core.tests`):

| Test | What it checks |
|---|---|
| `ProjectAnalysisTest` | On a two-file project in the test workspace, the plugin's edits equal those of wildj's command line (`JdtAnalyzer` reading the same files standalone); an empty project; compile errors are reported; a canceled monitor stops the analysis. |
| `SampleProjectTest` | `examples/sample-project` gets the 3 edits the user guide describes, the same as the command line's. |

`TestProjects.create` makes a Java project in the test workspace: a project with the Java nature, a `src` folder, the running JRE, a source level, and the given files.

What isn't tested automatically yet: the UI (the menu and the dialog). UI tests need the UI harness (`useUIHarness=true`) and, on Linux CI, a virtual display; they come with the refactoring's wizard (Phase 3).

## 6. Working on the plugin in Eclipse (PDE)

The Maven build is enough to build and test. To edit with code completion, debug, or try a change without installing it, work in Eclipse with PDE (an Eclipse package with "RCP and RAP" or "Committers" in its name has it; so does "Java and DSL Developers"). Use a separate workspace from the one where you try the plugin.

1. **Import the projects.** **File > Import... > General > Existing Projects into Workspace > Next**. **Select root directory**: your `wildj-ide` clone. Check **Search for nested projects**, so it finds the modules' `.project` files. Leave `examples/sample-project` unchecked (it has no `.project` until imported as a Maven project anyway). **Finish**.
   (Importing as Maven projects would also work, through m2e's Tycho support, but it rewrites the `.project` files.)
2. **Set the target platform.** Open `releng/io.github.jgaltidor.wildj.ide.target/io.github.jgaltidor.wildj.ide.target.target`. In the editor, wait while it resolves (the first time it downloads Eclipse 2026-09's bundles), then click **Set as Active Target Platform** (top right). Until then, the bundles show errors, because PDE compiles against the Eclipse you're running, which has no wildj.
3. **Run a second Eclipse with the plugin.** Right-click `io.github.jgaltidor.wildj.ide.ui` > **Run As > Eclipse Application**. It starts a new Eclipse (the *runtime workbench*) with the workspace's bundles and the target platform, in its own workspace (`runtime-EclipseApplication`, next to yours). Import the sample project there (user guide, step 4) and run the command. **Debug As > Eclipse Application** does the same with the debugger: set a breakpoint in `CountRewritesHandler.execute`.
4. **Run the tests.** Right-click `io.github.jgaltidor.wildj.ide.core.tests` > **Run As > JUnit Plug-in Test**. In its launch configuration (**Run > Run Configurations...**), on the **Main** tab choose **Run an application: [No Application] - Headless Mode**, to match the Maven build. The tests also need the system property `-Dwildj.examples=<wildj-ide>/examples` (**Arguments** tab, **VM arguments**) for `SampleProjectTest`.

PDE's editors: double-click `MANIFEST.MF` or `plugin.xml` to open the **Plug-in Manifest Editor**, whose tabs (Overview, Dependencies, Runtime, Extensions, MANIFEST.MF, plugin.xml) edit the same files with forms, and know each extension point's schema.

## 7. Problems met, and their fixes

The first builds hit three problems. Each is typical.

| Symptom | Cause | Fix |
|---|---|---|
| `NoClassDefFoundError: org/junit/jupiter/api/function/Executable` in a test using `assertThrows`; the code compiled | The test bundle imported only `org.junit.jupiter.api`. `assertThrows` takes an `Executable`, from another package; javac sees it on the compile classpath, but OSGi's class loader gives the bundle only what its manifest imports. | Import `org.junit.jupiter.api.function` too. The general rule: every package your bundle's classes touch must be in its manifest. |
| The feature didn't resolve: `requires 'org.eclipse.equinox.p2.iu; .feature.group 0.0.0' but it could not be found` | `feature.xml` had `license-feature=""` (from a template). An empty license feature ID makes p2 require a feature with an empty name. | Remove the attribute; set it only to the ID of a real license feature. |
| Bundle versions ended in `198002010000` | Tycho's default qualifier here was a fixed, reproducible time. Eclipse would then never see a new build as an update. | The `jgit` timestamp provider (step 3): the qualifier is the last commit's time. With uncommitted changes it falls back to the fixed time and warns `Working tree is dirty`; that's fine for local builds. |

One more thing to know: wildj's bundle has the same version in every build (`0.1.0.SNAPSHOT`, from Gradle, with no qualifier), so reinstalling the update site doesn't replace an installed wildj. Uninstall the feature first (user guide, step 7), until wildj's bundle gets a qualifier or a release version.

## 8. Further reading

- Tycho's documentation: https://tycho.eclipseprojects.io/doc/latest/ (the packaging types, target platforms, tycho-surefire).
- Eclipse's help, at https://help.eclipse.org/latest/: the *Platform Plug-in Developer Guide* (commands, handlers, menus, jobs, the workspace), the *JDT Plug-in Developer Guide* (the Java model, `ASTParser`, bindings) and the *PDE Guide*. The Platform guide's reference section documents every extension point.
- Lars Vogel's tutorials, at https://www.vogella.com/tutorials/: Eclipse plug-in development, and building with Maven Tycho.
- LTK, for the refactoring in Phases 2 and 3: the article "The Language Toolkit: An API for Automated Refactorings in Eclipse-based IDEs", https://www.eclipse.org/articles/Article-LTK/ltk.html, and the `org.eclipse.ltk.core.refactoring` package in the Platform guide's API reference.
- OSGi bundles and manifests: the OSGi Core specification's module layer, https://docs.osgi.org/specification/.
