# wildj-ide

IDE plugins that refactor Java generics by inferring wildcards: they add or generalize use-site wildcards (`? extends`, `? super`, `?`) where that makes declarations more reusable without breaking compilation. There are two, built from this repository, which give the same edits:

- **[Eclipse](#eclipse)**: a plugin, version 1.2.1, from its signed update site or the [Eclipse Marketplace](https://marketplace.eclipse.org/content/wildj).
- **[VS Code](#vs-code)**: an extension, version 1.2.1, from the [VS Code Marketplace](https://marketplace.visualstudio.com/items?itemName=jgaltidor.wildj) and [Open VSX](https://open-vsx.org/extension/jgaltidor/wildj).

For example, in the sample project ([`examples/sample-project`](examples/sample-project)), a method that only reads animals from a `Source` gets a wildcard, so it also accepts a `Source<Cat>`:

```java
public static int count(Source<Animal> animals)            // before
public static int count(Source<? extends Animal> animals)  // after: zoo.Source's T is covariant.
```

Before anything changes, the IDE shows a preview of every edit, with the reason it is safe. You can leave out any edit, and undo them all at once.

Both are built on [`wildj`](https://github.com/jgaltidor/wildj). wildj reimplements on Eclipse JDT the analysis of [VarJ](https://github.com/jgaltidor/VarJ), the tool of the OOPSLA 2014 paper ([Citing](#citing)).

**Java versions.** Both refactor the features of **Java 7 and older** (generics, wildcards, varargs) well, in projects at any source level up to Java 11. Near code that uses Java 8+ features (lambdas, method references, `var`), wildj gives up rewrites rather than risk breaking compilation. Better support comes later.

## Eclipse

**You need:** Eclipse 2023-12 (4.30) or later, with the Java tools, for example the "Eclipse IDE for Java Developers" package from https://www.eclipse.org/downloads/packages/. Older releases, such as Kepler, don't have what the plugin needs, and don't open on current macOS.

**Install:**

1. In Eclipse, choose **Help > Install New Software...**.
2. Next to **Work with:**, click **Add...**. In the **Add Repository** dialog, type `wildj` in **Name** and `https://jgaltidor.github.io/wildj-ide-updates/` in **Location**, and click **Add**.
3. Check the category **wildj** (the feature **wildj: Generalize Types with Wildcards**), and click **Next**, then **Next** again.
4. Select **I accept the terms of the license agreement** and click **Finish**.
5. A window titled **Trust Authorities** asks whether you trust the site `https://jgaltidor.github.io`, identified by its certificate (`*.github.io`, issued by Let's Encrypt). Check the box next to it and click **Trust Selected**.
6. Eclipse installs in the background. Then a window titled **Trust Artifacts** asks whether you trust the PGP key that signed the plugin: `ae030b12521aad40c4640d3e03b32359a9ac8427`, John Altidor. Check it and click **Trust Selected**. (If this window lists anything unsigned, click **Cancel**: the release is signed.)
7. Click **Restart Now**.

Or install it from the [Eclipse Marketplace](https://marketplace.eclipse.org/content/wildj): choose **Help > Eclipse Marketplace...**, type `wildj` in **Find**, click **Install** on its result, and answer the same two trust windows. New versions arrive through **Help > Check for Updates**.

**Use it:**

1. In the **Package Explorer**, right-click a Java project and choose **Refactor > Generalize Types in Project with Wildcards...** to generalize the whole project. To generalize part of it, right-click packages, files, types or members instead and choose **Refactor > Generalize Types in Selection with Wildcards...**. In the Java editor, both items are in the context menu's **Refactor** submenu. There, **Generalize Types in Selection with Wildcards...** with the cursor on a variable's name or type, or on a method's return type, generalizes that declaration alone, with the declarations its value flows to.
2. The **Generalize Types with Wildcards** window opens. Leave **Analyze method bodies** unchecked to infer from signatures only, or check it to also infer from how method bodies use their variables. Click **Preview >**.
3. The preview lists each edit with its reason. Click an edit to see it in **Original Source** and **Refactored Source**. Uncheck an edit to leave it out.
4. Click **OK** to apply the edits. To undo them all, choose **Edit > Undo Generalize Types with Wildcards** with the Package Explorer active.

**[`docs/eclipse-guide.md`](docs/eclipse-guide.md)** has every step in more detail, with the sample project and what to expect at each step, and how to install a build of your own.

**Uninstall:** choose **Help > About Eclipse IDE** (**Eclipse > About Eclipse IDE** on macOS), click **Installation Details**, select **wildj: Generalize Types with Wildcards** on the **Installed Software** tab, click **Uninstall...**, then **Finish**, then **Restart Now**.

## VS Code

**You need:** VS Code 1.88 or later, and **Language Support for Java(TM) by Red Hat** (`redhat.java`), which VS Code installs with the extension if you don't have it. The extension runs inside that extension's Java language server.

**Install:**

1. In VS Code, open the **Extensions** view: **View > Extensions** (Cmd+Shift+X on macOS, Ctrl+Shift+X elsewhere).
2. Search for **wildj**, click **wildj: Generalize Types with Wildcards**, by John Altidor, and click **Install**.
3. If a Java project was already open, run **Developer: Reload Window** from the Command Palette, so that the Java language server loads wildj.

From a terminal, `code --install-extension jgaltidor.wildj` does the same. In VSCodium and other editors built on VS Code, the same steps install it from [Open VSX](https://open-vsx.org/extension/jgaltidor/wildj).

**Use it:**

1. Open a folder with a Java project, and wait until the status bar shows **Java: Ready**.
2. In the **Explorer**, right-click a Java file and choose **Generalize Types in Project with Wildcards** to generalize the whole project. To generalize part of it, right-click Java files or folders, or a declaration in the Java editor, and choose **Generalize Types in Selection with Wildcards**. Both commands are also in the Command Palette (type **wildj**).
3. The **Refactor Preview** panel lists each edit with its reason. Click one to see it in a diff. Uncheck one to leave it out. Click **Apply**.
4. To undo, choose **Edit > Undo** in the edited file. To also infer from method bodies, check the setting **wildj: Analyze Method Bodies**.

**[`docs/vscode-guide.md`](docs/vscode-guide.md)** has every step in more detail, with the sample project and what to expect at each step.

**Uninstall:** in the **Extensions** view, click the gear next to **wildj: Generalize Types with Wildcards**, choose **Uninstall**, then reload the window.

## Limits to know

These hold in both IDEs.

- **Java 7 features are what it refactors well.** Near newer features (lambdas, method references, `var`, records, patterns, switch expressions) it gives up rewrites instead of risking a compile error, so on modern code it finds fewer rewrites than it could. Precise rules for those features come later.
- **It sees only the workspace.** It checks the uses of a declaration in the selected project and the open workspace projects that depend on it. If code outside the workspace compiles against the project's public API, a changed public signature can break that code. Closed projects aren't analyzed either: in Eclipse, a warning names those that depend on the selected project, so you can open them first.
- **Compile errors can hide uses.** If the projects have compile errors, it lists them before the preview: **Continue** shows the preview anyway, **Cancel** lets you fix them first.
- **Large projects take time:** about 30 seconds for Guava 33 (610 files), a few seconds for most projects.

It has been checked on the paper's five libraries and on three Java 8+ libraries (Guava 33, Commons Collections 4, JGraphT). It makes the same edits as wildj's command line, and no new build errors appear in Eclipse after applying them.

## For contributors

- [`DEVELOPMENT.md`](DEVELOPMENT.md): building from source (`mvn verify`, with a clone of wildj next to this one), trying a change in Eclipse or VS Code, the tests, how the code works, and the steps that created it.
- [`docs/roadmap.md`](docs/roadmap.md): the plan, its phases and decisions.
- [`RELEASING.md`](RELEASING.md): how a release is built, signed and published.
- [`CHANGELOG.md`](CHANGELOG.md): what changed in each version.

## Citing

The plugins are based on the OOPSLA 2014 paper *Refactoring Java Generics by Inferring Wildcards, In Practice*, by John Altidor and Yannis Smaragdakis ([doi:10.1145/2660193.2660203](https://doi.org/10.1145/2660193.2660203)). [`CITATION.cff`](CITATION.cff) has the citation in a form GitHub and reference managers read.
