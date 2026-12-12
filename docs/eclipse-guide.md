# Using the wildj plugin in Eclipse

This guide installs the plugin into Eclipse and runs it on a small sample project, step by step. For VS Code, see [`vscode-guide.md`](vscode-guide.md).

**What the plugin does.** It adds a refactoring, **Generalize Types with Wildcards**, to Eclipse's **Refactor** menus. You select a Java project, package, file, type or member and run it; it shows a preview of every wildcard it would add or generalize, with the reason each is safe, and applies them when you click **OK**. You can undo it as any Eclipse refactoring.

Contents:
1. [What you need](#1-what-you-need)
2. [Get the update site](#2-get-the-update-site)
3. [Install the plugin into Eclipse](#3-install-the-plugin-into-eclipse)
4. [Import the sample project](#4-import-the-sample-project)
5. [Run the refactoring](#5-run-the-refactoring)
6. [Undo it, and other ways to run it](#6-undo-it-and-other-ways-to-run-it)
7. [Compare with wildj's command line](#7-compare-with-wildjs-command-line)
8. [Update or uninstall the plugin](#8-update-or-uninstall-the-plugin)
9. [Troubleshooting](#9-troubleshooting)

In the paths below, `<wildj-ide>` is your copy of this repository (a clone, or GitHub's **Code > Download ZIP**, unzipped; for example `~/Documents/mywork/repos/wildj-ide`), and `<wildj>` is your clone of wildj, next to it. Installing the released plugin needs neither: only the sample project (step 4) comes from `<wildj-ide>`.

## 1. What you need

- **Eclipse 2023-12** (4.30) or later, any package with the Java tools. Download a package from https://www.eclipse.org/downloads/packages/: the newest release is at the top; older ones are under **More Downloads** (2023-12 is https://www.eclipse.org/downloads/packages/release/2023-12/r). On a Mac with Apple Silicon, pick **macOS AArch64**. Releases older than 2023-12, such as Kepler (2013), can't run the plugin, and current macOS refuses to open them ("Eclipse needs to be updated"). To import the sample as a Maven project you also need m2e, Eclipse's Maven support, which the "Eclipse IDE for Java Developers" and "for Java and DSL Developers" packages include. To check which Eclipse you have: **Eclipse > About Eclipse IDE** on macOS, **Help > About Eclipse IDE** elsewhere.
- Only to build the plugin yourself (step 2, "A local build") or to compare with wildj's command line (step 7): **JDK 21** and **Maven 3.9** or later (`java -version`, `mvn -v`), and a clone of **wildj** next to this repository (`<wildj>`).

## 2. Get the update site

An *update site* (a *p2 repository*) is the place Eclipse installs plugins from: a web address, or a folder. There are two:

- **The release** (use this one unless you are changing the plugin): **`https://jgaltidor.github.io/wildj-ide-updates/`**. It is signed with a PGP key, and has every released version. Nothing to build: go on to step 3.
- **A local build**, from your copy of this repository, to try a change to the plugin. Build it as below.

### A local build

```
cd <wildj>
./gradlew publishToMavenLocal installDist
cd <wildj-ide>
mvn verify
```

- `./gradlew publishToMavenLocal` puts wildj's jar where the plugin's build looks for it (`~/.m2/repository`). Run it again whenever wildj changes. `installDist` builds wildj's command line, which step 7 uses.
- `mvn verify` builds the plugin, runs its tests, and writes the update site. The first run downloads Eclipse's bundles and takes a few minutes; later runs take about a minute and a half. The UI tests open an Eclipse window for a few seconds; leave it alone until it closes. It ends with `BUILD SUCCESS`.

The update site is the folder

```
<wildj-ide>/releng/io.github.jgaltidor.wildj.ide.site/target/repository
```

It contains `artifacts.jar`, `content.jar`, and the folders `features` and `plugins`. The same files are also zipped in `<wildj-ide>/releng/io.github.jgaltidor.wildj.ide.site/target/io.github.jgaltidor.wildj.ide.site-1.2.1-SNAPSHOT.zip`.

## 3. Install the plugin into Eclipse

1. Start Eclipse and choose **Help > Install New Software...**. The **Install** window opens, showing **Available Software**.
2. Next to **Work with:**, click **Add...**. The **Add Repository** dialog opens, with the fields **Name** and **Location** and the buttons **Local...** and **Archive...**.
3. Fill in **Location**:
   - **For the release**, type `https://jgaltidor.github.io/wildj-ide-updates/` in **Location**, and go on to 4.
   - **For a local build**, click **Local...**. A folder chooser opens. Select the **`repository`** folder from step 2, the one that contains `content.jar` and `artifacts.jar`:
     `<wildj-ide>/releng/io.github.jgaltidor.wildj.ide.site/target/repository`.
     Select the folder itself, without opening it, and click **Open** (macOS) or **Select Folder** (Windows, Linux). On macOS, to type the path instead of clicking through folders, press **Cmd+Shift+G** in the folder chooser, paste the path, and press Return. **Location** now shows the path as a `file:/.../repository/` URL. Instead of **Local...** you can click **Archive...** and select the zip file from step 2. Either works.
4. In **Name**, type `wildj` (or `wildj (local build)` for a local build), and click **Add**.
5. Back in the **Install** window, the list shows a category, **wildj**. Check its box. Expanding it shows the feature **wildj: Generalize Types with Wildcards**.
   - For a local build, if the list says "There are no categorized items", you picked the wrong folder (one above or below `repository`). Choose **Manage...**, remove the entry, and repeat from 2.
6. Optional, to make the install faster: uncheck **Contact all update sites during install to find required software**. The plugin needs only what Eclipse already has (JDT).
7. Click **Next**. **Install Details** lists the feature. Click **Next**.
8. **Review Licenses**: select **I accept the terms of the license agreement** (Apache License 2.0) and click **Finish**.
9. Eclipse installs in the background (bottom right: "Installing Software"), and asks you to trust what it installs. The windows differ between the release and a local build:
   - **For the release**, two windows, one after the other (each asks once per Eclipse: once you trust the site and the key, later installs and updates skip that window):
     1. **Trust Authorities** asks whether you trust the site: the list shows `https://jgaltidor.github.io` with **5** units, and below it the site's certificate, `*.github.io`, issued by Let's Encrypt. Check the box next to `https://jgaltidor.github.io`, which enables **Trust Selected**. Leave **Remember selected authorities** checked and **Always trust all authorities** unchecked, and click **Trust Selected**.
     2. **Trust Artifacts** asks whether you trust the key that signed the plugin. The list has one row: type **PGP**, fingerprint `ae030b12521aad40c4640d3e03b32359a9ac8427`, name **John Altidor**, valid until 2029. Below it are the four signed artifacts (`io.github.jgaltidor.wildj`, `.ide.core`, `.ide.feature`, `.ide.ui`). Check the **PGP** row, leave **Remember selected signers** checked and **Always trust all content** unchecked, and click **Trust Selected**. Eclipse asks once: later versions signed with the same key install without this window. If the window lists anything **Unsigned**, click **Cancel** and report it: every release is signed.
   - **For a local build**, one window, asking **Do you trust unsigned content of unknown origin?**, because a local build isn't signed. Check the box labeled **Unsigned**, which enables **Trust Selected**, then click **Trust Selected**. The dialog's wording differs between Eclipse versions.
10. Eclipse asks to restart. Click **Restart Now**.

To check that the plugin is installed: **Help > About Eclipse IDE > Installation Details**. The **Installed Software** tab lists **wildj: Generalize Types with Wildcards**.

## 4. Import the sample project

The sample is a small Maven project in `<wildj-ide>/examples/sample-project` (its [README](../examples/sample-project/README.md) explains what wildj should find in it).

1. Choose **File > Import...**.
2. In the **Import** window, expand **Maven**, select **Existing Maven Projects**, and click **Next**.
3. Next to **Root Directory**, click **Browse...** and select the folder `<wildj-ide>/examples/sample-project` (the folder that contains `pom.xml`). Click **Open**.
4. **Projects** shows `/pom.xml   example:wildj-sample:1.0-SNAPSHOT [jar]`, checked. Click **Finish**.
5. Eclipse imports the project as **wildj-sample** and builds it. Wait until the progress at the bottom right is done.

Eclipse works on the folder in place, without copying it, so step 5 below changes `Shelter.java` in `<wildj-ide>`. To start again, in a clone: `git checkout examples/sample-project`, or copy the `sample-project` folder elsewhere before importing it.

Open the **Package Explorer** if it isn't showing: **Window > Show View > Package Explorer** (or **Window > Show View > Other... > Java > Package Explorer**). It shows **wildj-sample**, with `src/main/java` and the package `zoo`.

Eclipse may show a warning that no JRE strictly compatible with JavaSE-11 is installed. You can ignore it: the project compiles at Java 11 with a newer JDK, and the plugin uses the project's settings.

## 5. Run the refactoring

1. In the **Package Explorer**, right-click the project **wildj-sample** (the top node).
2. In the context menu, choose **Refactor > Generalize Types in Project with Wildcards...**. It is near the bottom of the **Refactor** submenu, just above **Generalize Types in Selection with Wildcards...** (for part of a project: step 6). It generalizes the whole project.
   - The main menu has it too: select the project, then **Refactor > Generalize Types in Project with Wildcards...** in the menu bar.
   - If a Java file of the project (or of a project that depends on it) is open in an editor with unsaved changes, a dialog titled **Generalize Types with Wildcards** first lists those files and asks to save them, because the analysis reads an editor's text, saved or not. Click **Save** to save them and go on, or **Cancel** to stop without opening the refactoring.
3. The **Generalize Types with Wildcards** window opens. It says what the refactoring does, and has one option:
   - **Analyze method bodies**: also infer from how method bodies use their parameters and variables, not only from signatures. Leave it unchecked for this sample; the plugin remembers your choice for next time.
   
   It has three buttons: **Preview >**, **Cancel** and **OK**.
4. Click **Preview >**. The analysis runs, with a progress bar in the window; for this project it takes a second or two. The preview page shows:
   - **Changes to be performed**: a tree with one file, **Shelter.java - wildj-sample/src/main/java/zoo**, and under it one line per edit, each with the change and its reason:
     - `Source<Animal> -> Source<? extends Animal>: zoo.Source's T is covariant.`
     - `Sink<Cat> -> Sink<? super Cat>: zoo.Sink's T is contravariant.` (twice: `adopt` and `move`)
   - Below it, **Original Source** and **Refactored Source** side by side. Click a line in the tree to see that edit highlighted. Uncheck a line to leave that edit out.
5. Click **OK**. Eclipse applies the edits and saves `Shelter.java`. Open it (double-click **Shelter.java** under **src/main/java > zoo**) to see `count(Source<? extends Animal> animals)`, `adopt(Sink<? super Cat> home, Cat cat)` and `move(Source<Cat> from, Sink<? super Cat> to)`.

Clicking **OK** on the first page, instead of **Preview >**, applies the edits without showing them.

**What else you may see:**
- **The selection has no declarations to generalize**: a window with this message opens instead of the wizard, with only **Cancel**. Nothing changes.
- **No declaration in the selection can be generalized safely**: the selection is already as general as wildj can make it, which is a fine result, not an error. After **Preview >**, a window with this message opens over the wizard, under **Review the information provided in the list below. Click 'Continue' to proceed.** Click **Continue** to see the preview page, which says **The refactoring does not change any source code.**, then **OK** to close it; or **< Back** to return to the first page (to check **Analyze method bodies**, for example); or **Cancel** to close both windows. If you click **OK** on the first page instead of **Preview >**, the wizard just closes. Nothing changes, and nothing is added to **Edit > Undo**. For example, running it again on wildj-sample after step 5 says this: its edits are already made.
- **Compile errors**: if the analyzed projects have compile errors, after **Preview >** (or **OK**) a window lists them as warnings under **The analyzed sources have N compile errors, which can hide uses from the analysis**, one line per error (file and line). Click **Continue** to see the preview anyway, **< Back** to return to the first page, or **Cancel** to close both windows and fix the errors first.
- **Some rewrites were given up because Eclipse's compiler would reject the result**: wildj checks its rewrites with javac; the plugin also compiles them with Eclipse's compiler, which rejects some code javac accepts, and leaves those out (`docs/ecj-differences.md`). This note shows after **Preview >**, in a window with **Continue**, which goes on to the preview.
- **"Shelter.java changed after it was analyzed"**: a file changed between the analysis and **OK** (you typed in an editor, for example). Nothing changes; run the refactoring again.
- **Closed projects that use ... weren't analyzed**: a warning, after **Preview >** (or **OK**), naming the closed projects of the workspace that depend on the selected project. Eclipse can't read a closed project's code, so its uses aren't checked, and a rewrite it uses can keep it from compiling once it's opened. Click **Cancel**, open those projects (right-click > **Open Project**), and run the refactoring again; or click **Continue** to go on without them.

**What gets analyzed.** The selected project, and every open workspace project that depends on it (closed ones get a warning, above): a change to a public declaration can break code that uses it, so their uses are checked too, and edits can fall in those projects. The edits are limited to the selection (and to declarations it can't change without), so selecting one type or method changes only that part.

## 6. Undo it, and other ways to run it

- **Undo**: **Edit > Undo Generalize Types with Wildcards** in the menu bar, with the Package Explorer active (the item names the refactoring, so you can see what it undoes). All the edits are undone together, in every file. **Edit > Redo** applies them again. Don't use Cmd+Z (Ctrl+Z) in a Java editor you opened after the refactoring: there it undoes only typing in that editor, so the refactoring stays, and a second run says nothing can be generalized because the edits are already made.
- **History**: **Refactor > History...** lists the refactoring with what it changed (the selected elements or declaration, and whether method bodies were analyzed).
- **The whole project, from the Java editor**: right-click anywhere in a Java file and choose **Refactor > Generalize Types in Project with Wildcards...** in the context menu (near the bottom of the **Refactor** submenu). It generalizes the file's project, as the main menu's **Refactor > Generalize Types in Project with Wildcards...** does.
- **One declaration, from the Java editor**: click in a variable's name or in its type (a field, a method's parameter or a local variable), or in a method's return type, then right-click there and choose **Refactor > Generalize Types in Selection with Wildcards...** (just below **Generalize Types in Project with Wildcards...**). The wizard's first page names what it generalizes, for example "Generalizes `to` in `Shelter.move`, and the declarations its value flows to, which must change with it.": that declaration, and those that receive its value (a parameter of a method it is passed to, a local it is assigned to), which must take the new type too. Nothing else changes. In the sample project, with the cursor on `to` in `move(Source<Cat> from, Sink<Cat> to)`, click **OK**: `to` becomes `Sink<? super Cat> to`, and `adopt`'s `Sink<Cat> home` stays as it is. If the declaration can't be generalized, click **Preview >**: a window says why, and you click **Cancel**. With the cursor on `from` in the same method, it says "`from` in `Shelter.move` can't be generalized safely: its value flows to zoo.Sink#put(java.lang.Object)#param0, which can't change: ..." (the sample's README explains this one); on `box` in `swap`, that "`box` in `Shelter.swap` is already as general as it can be." The type must have type arguments (`Sink<Cat>`, not `Cat`).
- **A member, from the Java editor**: right-click anywhere else inside a method, field or type (its name, its body) and choose **Refactor > Generalize Types in Selection with Wildcards...**. It refactors the member around the cursor, or the whole file if the cursor is outside any member.
- **On part of a project**: select packages, files, types, methods or fields in the Package Explorer (Cmd-click or Ctrl-click for several, all in one project), right-click one of them and choose **Refactor > Generalize Types in Selection with Wildcards...**. It generalizes the declarations in the selection, and the declarations their values flow to, which can be outside it; the window's first page says "Generalizes the declarations in the selection, ...". (**Refactor > Generalize Types in Project with Wildcards...** on the same selection generalizes the whole project.)
- **By key**: the refactoring has no key binding. To add one: **Eclipse > Settings** on macOS, **Window > Preferences** elsewhere, then **General > Keys**, search for **Generalize Types** (it finds both commands, **Generalize Types in Project with Wildcards** and **Generalize Types in Selection with Wildcards**), type a key in **Binding**, and click **Apply and Close**. Quick Access (Cmd+3 or Ctrl+3) also finds it by name. Eclipse's Refactor quick menu (**Alt+Shift+T**, **Cmd+Alt+T** on macOS) doesn't list the two items: JDT builds that menu in a way plugins can't add to.
- **Code with raw types**: the refactoring generalizes parameterized types (`List<String>`), not raw ones (`List`), which give it nothing to generalize. If your code still uses raw types, first run Eclipse's own **Refactor > Infer Generic Type Arguments...**, which adds the type arguments, then **Generalize Types in Project with Wildcards...**, which makes them wildcards where that is safe.

## 7. Compare with wildj's command line

The plugin makes the same edits as wildj's command line on the same sources (the tests check this). To see that on the sample, list the edits with the command line, on a copy:

```
cd <wildj-ide>/examples/sample-project
<wildj>/build/install/wildj/bin/wildj rewrite --source 11 -d target/wildj-out src/main/java
```

It prints:

```
  zoo/Shelter.java: 3 changes
3 changes in 1 of 7 files. Copies of all 7 files are in target/wildj-out
The list of edits is in target/wildj-out/wildj-edits.json
To see the changes: diff -r -x wildj-edits.json src/main/java target/wildj-out
```

Run the `diff` it suggests to see the three changes in `Shelter.java`:

```
7c7
<     public static int count(Source<Animal> animals) {
---
>     public static int count(Source<? extends Animal> animals) {
17c17
<     public static void adopt(Sink<Cat> home, Cat cat) {
---
>     public static void adopt(Sink<? super Cat> home, Cat cat) {
22c22
<     public static void move(Source<Cat> from, Sink<Cat> to) {
---
>     public static void move(Source<Cat> from, Sink<? super Cat> to) {
```


| Method | Before | After | Why |
|---|---|---|---|
| `count` | `Source<Animal> animals` | `Source<? extends Animal> animals` | `Source`'s `T` is covariant: it only returns `T`s. |
| `adopt` | `Sink<Cat> home` | `Sink<? super Cat> home` | `Sink`'s `T` is contravariant: it only takes `T`s. |
| `move` | `Sink<Cat> to` | `Sink<? super Cat> to` | the same. |

`move`'s other parameter, `Source<Cat> from`, keeps its type, and so does `swap`'s `Box<Animal>`; the sample's [README](../examples/sample-project/README.md) says why.

wildj writes rewritten copies and never changes the originals. `target/` is ignored by git, and `mvn clean` deletes it.

## 8. Update or uninstall the plugin

**With the release installed**, choose **Help > Check for Updates**: Eclipse installs a newer release from the update site, if there is one. The rest of this section is about local builds, except the uninstall steps, which are the same for both.

**To rebuild quickly** after a change, run `mvn package` instead of `mvn verify`:

```
cd <wildj>
./gradlew publishToMavenLocal    # only if wildj changed
cd <wildj-ide>
mvn package
```

`mvn package` writes the same update site (`<wildj-ide>/releng/io.github.jgaltidor.wildj.ide.site/target/repository`) in a few seconds, because it stops before Maven's `integration-test` phase, where the tests run. Use it to try a change in Eclipse; run `mvn verify` before committing, since only it checks the plugin's edits and the UI.

**After you rebuild** (with either command), install again as in step 3: each build's version ends in its build time (for example `1.0.0.20261208031745`), so Eclipse installs it as an update of the one installed. The update site entry from before is still in the **Work with:** list, so you can pick it there instead of adding it again.

**If wildj changed too**, uninstall the plugin first, then install again: wildj's bundle keeps the same version (`1.1.1`) in every build, so an update would keep the old wildj:

1. **Help > About Eclipse IDE > Installation Details**, tab **Installed Software**.
2. Select **wildj: Generalize Types with Wildcards** and click **Uninstall...**, then **Finish**, then **Restart Now**.
3. Install again as in step 3. The update site entry from before is still in the **Work with:** list, so you can pick it there instead of adding it again.

## 9. Troubleshooting

- **`mvn verify` fails with "Could not resolve ... io.github.jgaltidor:wildj:1.1.1"**: wildj isn't in Maven local. Run `./gradlew publishToMavenLocal` in `<wildj>`.
- **The install says "Cannot complete the install because one or more required items could not be found", naming `org.eclipse.jdt.core`**: your Eclipse is older than 2023-12 or has no Java tools. The plugin needs JDT Core 3.36 or later and Java 17.
- **macOS says "Eclipse" needs to be updated, or won't open it**: that Eclipse is too old for current macOS (and for the plugin). Download 2023-12 or later (step 1).
- **The install window lists something unsigned, installing the release**: click **Cancel**. If this Eclipse ever had a local build installed, see the next item; otherwise report it. Every release is signed; step 3, item 9, shows the windows to expect.
- **Installing the release asks "Do you trust unsigned content of unknown origin?", listing only `io.github.jgaltidor.wildj` 1.1.1, in an Eclipse that once had a local build**: Eclipse keeps a copy of every bundle it installed, with a record of where it came from, and keeps them after an uninstall. wildj's bundle has the same version (`1.1.1`) in a local build and in the release, so Eclipse reuses the local build's copy, whose record has no signature. The file is the same as the release's, but to install the signed copy:
  1. Remove the local build's entry (a `file:` location) under **Preferences > Install/Update > Available Software Sites**, and uninstall the plugin if it is installed (**Help > About Eclipse IDE > Installation Details**).
  2. Quit Eclipse, and run p2's cleanup, which removes bundles nothing installed uses. On macOS, with Eclipse in `/Applications`:
     ```
     /Applications/Eclipse.app/Contents/MacOS/eclipse -nosplash -application org.eclipse.equinox.p2.garbagecollector.application -profile <profile ID>
     ```
     The profile ID is the name of the only folder in `p2/org.eclipse.equinox.p2.engine/profileRegistry/` of the Eclipse installation (`/Applications/Eclipse.app/Contents/Eclipse/` on macOS), without `.profile`: for example `epp.package.java` for Eclipse IDE for Java Developers. With `.profile` it fails, and only the log in that installation's `configuration/` folder says why ("is not a valid profile identifier"). Check that `plugins/` no longer has `io.github.jgaltidor.wildj_1.1.1.jar`.
  3. Start Eclipse and install the release again: only the trust windows of step 3, item 9, open, or none if this Eclipse already trusts the site and the key.
- **No Generalize Types in Project with Wildcards... in the Refactor menu**: check that the plugin is installed (end of step 3), and that you right-clicked a Java element (a Java project, package, file, type or member) in the Package Explorer, or inside a Java file of a project's sources in the Java editor. In the menu bar, **Refactor** has it when the Package Explorer, a Java editor or another Java view is active.
- **"Generalize Types with Wildcards failed unexpectedly"**: a bug in the plugin. Nothing was changed. The details are in Eclipse's error log, **Window > Show View > Other... > General > Error Log**: please report the error with them.
- **Something else failed**: errors go to the same error log.
