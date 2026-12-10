# wildj-ide

IDE plugins that refactor Java generics by inferring wildcards: they add or generalize use-site wildcards (`? extends`, `? super`, `?`) where that makes declarations more reusable without breaking compilation. They are built on [`wildj`](https://github.com/jgaltidor/wildj), which reimplements the analysis of [VarJ](https://github.com/jgaltidor/VarJ), the OOPSLA 2014 paper's tool, on Eclipse JDT. Install it from its signed update site (below); or from the [Eclipse Marketplace](https://marketplace.eclipse.org/content/wildj).

First an Eclipse plugin, then VS Code through the Eclipse JDT Language Server, from one repository. **Java versions.** The first version refactors the features of **Java 7 and older** (generics, wildcards, varargs), which is what wildj and VarJ handle well, in projects at any source level up to Java 11. For code that uses Java 8+ features (lambdas, method references, `var`), wildj gives up rewrites rather than risk breaking compilation; better support comes later.

- [`docs/user-guide.md`](docs/user-guide.md): installing the plugin in Eclipse and using it, step by step, on a sample project ([`examples/sample-project`](examples/sample-project)).
- [`docs/vscode-guide.md`](docs/vscode-guide.md): installing the VS Code extension (from a `.vsix`, not published yet) and using it, step by step, on the same sample.
- [`DEVELOPMENT.md`](DEVELOPMENT.md): how the plugin is built and how its code works, and the steps that created it.
- [`docs/roadmap.md`](docs/roadmap.md): the plan, its phases and decisions.
- [`RELEASING.md`](RELEASING.md): how a release is built, signed and published to the update site.

Status: the Eclipse refactoring works: **Refactor > Generalize Types in Project with Wildcards...** on a Java project, or **Refactor > Generalize Types in Selection with Wildcards...** on packages, files, types, members or the declaration under the caret, previews each edit with its reason, applies them as one undoable change, and analyzes the workspace projects that depend on the selection too. It has been checked on the paper's five libraries and on three Java 8+ libraries (Guava 33, Commons Collections 4, JGraphT): the same edits as wildj's command line, and no new build errors in Eclipse after applying them. Version 1.1.2 is released on a signed update site (below), and listed on the [Eclipse Marketplace](https://marketplace.eclipse.org/content/wildj). The VS Code extension ([`vscode/`](vscode)) gives VS Code users the same two commands, with VS Code's Refactor Preview, through the Java language server of **Language Support for Java by Red Hat**; it is built and tested by CI, which packages a `.vsix`, and isn't published to a marketplace yet ([`docs/vscode-guide.md`](docs/vscode-guide.md)). Version 1.2.0 is its first release; the Eclipse plugin is unchanged since 1.1.2.

## Install

**You need:** Eclipse 2023-12 (4.30) or later, with the Java tools, for example the "Eclipse IDE for Java Developers" package from https://www.eclipse.org/downloads/packages/. Older releases, such as Kepler, don't have what the plugin needs, and don't open on current macOS.

1. In Eclipse, choose **Help > Install New Software...**.
2. Next to **Work with:**, click **Add...**. In the **Add Repository** dialog, type `wildj` in **Name** and `https://jgaltidor.github.io/wildj-ide-updates/` in **Location**, and click **Add**.
3. Check the category **wildj** (the feature **wildj: Generalize Types with Wildcards**), and click **Next**, then **Next** again.
4. Select **I accept the terms of the license agreement** and click **Finish**.
5. A window titled **Trust Authorities** asks whether you trust the site `https://jgaltidor.github.io`, identified by its certificate (`*.github.io`, issued by Let's Encrypt). Check the box next to it and click **Trust Selected**.
6. Eclipse installs in the background, then a window titled **Trust Artifacts** asks whether you trust the PGP key that signed the plugin: `ae030b12521aad40c4640d3e03b32359a9ac8427`, John Altidor. Check it and click **Trust Selected**. (If this window lists anything unsigned, click **Cancel**: the release is signed.)
7. Click **Restart Now**.

Then run it as in [Run the refactoring](#3-run-the-refactoring) below. New versions arrive through **Help > Check for Updates**. [`docs/user-guide.md`](docs/user-guide.md) has every step in more detail, with the sample project and what to expect at each step.

## Build from source

This builds the plugin, installs your build into Eclipse and runs it on a Java project, to try a change to the plugin. [`docs/user-guide.md`](docs/user-guide.md) has the same steps in more detail.

**You need:** Eclipse 2023-12 (4.30) or later, with the Java tools; JDK 21 and Maven 3.9 or later; and a clone of [`wildj`](https://github.com/jgaltidor/wildj) next to this one.

In the paths below, `<wildj-ide>` is your clone of this repository (for example `~/repos/wildj-ide`) and `<wildj>` is your clone of wildj, in the same parent folder (`~/repos/wildj`).

### 1. Build the update site

```
cd <wildj>
./gradlew publishToMavenLocal
cd <wildj-ide>
mvn verify
```

The first `mvn verify` downloads Eclipse's bundles and takes a few minutes. Its UI tests open an Eclipse window for a few seconds: leave it alone until it closes. The build ends with `BUILD SUCCESS` and writes the update site, the folder Eclipse installs from (the build's last step: if the build fails, this folder isn't there; look for the first error above `BUILD FAILURE`):

```
<wildj-ide>/releng/io.github.jgaltidor.wildj.ide.site/target/repository
```

### 2. Install the plugin into Eclipse

1. In Eclipse, choose **Help > Install New Software...**.
2. Next to **Work with:**, click **Add...**. In the **Add Repository** dialog, click **Local...** and select the update site folder from step 1, `<wildj-ide>/releng/io.github.jgaltidor.wildj.ide.site/target/repository` (the one that contains `content.jar`; select the folder itself, without opening it). On macOS, **Cmd+Shift+G** in the folder chooser lets you paste the path. Type `wildj (local build)` in **Name** and click **Add**.
3. Check the category **wildj** (the feature **wildj: Generalize Types with Wildcards**), and click **Next**, then **Next** again.
4. Select **I accept the terms of the license agreement** and click **Finish**.
5. Eclipse installs in the background, then opens a window asking **Do you trust unsigned content of unknown origin?**, because this local build isn't signed. Check the box labeled **Unsigned**, which enables **Trust Selected**, then click **Trust Selected**.
6. Click **Restart Now**.

**Help > About Eclipse IDE > Installation Details** (**Eclipse > About Eclipse IDE** on macOS) now lists **wildj: Generalize Types with Wildcards**.

### 3. Run the refactoring

1. Open a Java project, for example the sample: **File > Import... > Maven > Existing Maven Projects**, click **Next**, then **Browse...** and select the folder `<wildj-ide>/examples/sample-project` ([`examples/sample-project`](examples/sample-project) in this repository), and click **Finish**. Eclipse works on the folder in place, so the refactoring changes your clone's files: `git checkout examples/sample-project` restores them.
2. In the **Package Explorer**, right-click the project and choose **Refactor > Generalize Types in Project with Wildcards...**: it generalizes the whole project. To generalize part of it, right-click packages, files, types or members instead and choose **Refactor > Generalize Types in Selection with Wildcards...**: it generalizes those, and the declarations their values flow to. In the Java editor, right-click and open **Refactor**: **Generalize Types in Project with Wildcards...** generalizes the file's project; **Generalize Types in Selection with Wildcards...**, with the cursor on a variable's name or type, or on a method's return type, generalizes that declaration alone, with the declarations its value flows to, and anywhere else the member around the cursor.
3. The **Generalize Types with Wildcards** window opens. Leave **Analyze method bodies** unchecked to infer from signatures only, or check it to also infer from how method bodies use their variables. Click **Preview >**.
4. The preview lists each edit with its reason, for example `Source<Animal> -> Source<? extends Animal>: zoo.Source's T is covariant.` Click an edit to see it in **Original Source** and **Refactored Source**; uncheck one to leave it out.
5. Click **OK** to apply the edits. On the sample project, `Shelter.java` gets three edits.

To undo, choose **Edit > Undo Generalize Types with Wildcards** from the menu bar, with the Package Explorer active: every edit is undone together. Cmd+Z in a Java editor you opened after the refactoring only undoes typing in that editor, not the refactoring. If the projects have compile errors, a window lists them first, because they can hide uses from the analysis: click **Continue** to see the preview anyway, or **Cancel** to fix them first.

To try a change in Eclipse quickly, rebuild with `mvn package` instead of `mvn verify`: it writes the same update site in seconds, without running the tests (run `mvn verify` before committing). Every build has a newer version (its build time), so installing it again (step 2) updates the plugin in place. If wildj changed, run `./gradlew publishToMavenLocal` in `<wildj>` first, and [uninstall](#uninstall) the plugin before installing again: wildj's own bundle keeps the same version in every build, so Eclipse would keep the old one (user guide, section 8).

## Limits to know

- **Java 7 features are what it refactors well.** Near newer features (lambdas, method references, `var`, records, patterns, switch expressions) it gives up rewrites instead of risking a compile error, so on modern code it finds fewer rewrites than it could. Precise rules for those features come later.
- **It sees only the workspace.** It checks the uses of a declaration in the selected project and the workspace projects that depend on it. If code outside the workspace compiles against the project's public API, a changed public signature can break that code.
- **Large projects take time:** about 30 seconds for Guava 33 (610 files), a few seconds for most projects.

## Uninstall

1. Choose **Help > About Eclipse IDE** (**Eclipse > About Eclipse IDE** on macOS), then click **Installation Details**.
2. On the **Installed Software** tab, select **wildj: Generalize Types with Wildcards** and click **Uninstall...**.
3. The **Uninstall** window lists the feature: click **Finish**.
4. Click **Restart Now**.

After the restart, **Generalize Types with Wildcards** is gone from the Refactor menus. To remove the update site too: **Help > Install New Software...**, click **Manage...**, select `wildj` or `wildj (local build)` and click **Remove**, then **Apply and Close**.

## Building and testing

`mvn verify` (step 1 above) builds the bundles, runs the fast tests headless, and writes the p2 update site. `mvn package` writes the same update site without running any tests (the tests run in Maven's `integration-test` phase, after `package`): a few seconds, for trying a change in Eclipse. `mvn verify -Plibraries` runs the tests on whole libraries (with `JDK7_RT` and `JDK8_HOME` set; see [`DEVELOPMENT.md`](DEVELOPMENT.md)). CI (`.github/workflows/test.yml`) runs both, with wildj built from source, on every pull request and push to `main` that changes code.

## Citing

The plugin is based on the OOPSLA 2014 paper *Refactoring Java Generics by Inferring Wildcards, In Practice*, by John Altidor and Yannis Smaragdakis ([doi:10.1145/2660193.2660203](https://doi.org/10.1145/2660193.2660203)). [`CITATION.cff`](CITATION.cff) has the citation in a form GitHub and reference managers read.

