# Using the wildj plugin in Eclipse

This guide installs the plugin into Eclipse and runs it on a small sample project, step by step.

**What the plugin does today (Phase 1).** It has one command, **Count Wildcard Rewrites**. You run it on a Java project, and it reports how many wildcards wildj would add or generalize there. It changes nothing. The refactoring itself, with a preview of each edit, comes in Phases 2 and 3 (`docs/roadmap.md`). To see the edits themselves today, use wildj's command line on the same sources ([step 6](#6-see-the-edits-with-wildjs-command-line)).

Contents:
1. [What you need](#1-what-you-need)
2. [Build the update site](#2-build-the-update-site)
3. [Install the plugin into Eclipse](#3-install-the-plugin-into-eclipse)
4. [Import the sample project](#4-import-the-sample-project)
5. [Run Count Wildcard Rewrites](#5-run-count-wildcard-rewrites)
6. [See the edits with wildj's command line](#6-see-the-edits-with-wildjs-command-line)
7. [Update or uninstall the plugin](#7-update-or-uninstall-the-plugin)
8. [Troubleshooting](#8-troubleshooting)

In the paths below, `<wildj-ide>` is your clone of this repository (for example `~/Documents/mywork/repos/wildj-ide`), and `<wildj>` is your clone of wildj, next to it.

## 1. What you need

- **Eclipse 2026-09** (4.41) or later, any package with the Java tools. To import the sample as a Maven project you also need m2e, Eclipse's Maven support, which the "Eclipse IDE for Java Developers" and "for Java and DSL Developers" packages include. To check which Eclipse you have: **Eclipse > About Eclipse IDE** on macOS, **Help > About Eclipse IDE** elsewhere.
- **JDK 21** and **Maven 3.9** or later, to build the plugin (`java -version`, `mvn -v`).
- A clone of **wildj** next to this repository (`<wildj>`).

## 2. Build the update site

An *update site* (a *p2 repository*) is the folder Eclipse installs plugins from. The build writes one.

```
cd <wildj>
./gradlew publishToMavenLocal installDist
cd <wildj-ide>
mvn verify
```

- `./gradlew publishToMavenLocal` puts wildj's jar where the plugin's build looks for it (`~/.m2/repository`). Run it again whenever wildj changes. `installDist` builds wildj's command line, which step 6 uses.
- `mvn verify` builds the plugin, runs its tests, and writes the update site. The first run downloads Eclipse's bundles and takes a few minutes; later runs take about a minute. It ends with `BUILD SUCCESS`.

The update site is the folder

```
<wildj-ide>/releng/io.github.jgaltidor.wildj.ide.site/target/repository
```

It contains `artifacts.jar`, `content.jar`, and the folders `features` and `plugins`. The same files are also zipped in `<wildj-ide>/releng/io.github.jgaltidor.wildj.ide.site/target/io.github.jgaltidor.wildj.ide.site-0.1.0-SNAPSHOT.zip`.

## 3. Install the plugin into Eclipse

1. Start Eclipse and choose **Help > Install New Software...**. The **Install** window opens, showing **Available Software**.
2. Next to **Work with:**, click **Add...**. The **Add Repository** dialog opens, with the fields **Name** and **Location** and the buttons **Local...** and **Archive...**.
3. Click **Local...**. A folder chooser opens. Select the **`repository`** folder from step 2, the one that contains `content.jar` and `artifacts.jar`:
   `<wildj-ide>/releng/io.github.jgaltidor.wildj.ide.site/target/repository`.
   Select the folder itself, without opening it, and click **Open** (macOS) or **Select Folder** (Windows, Linux).
   - On macOS, to type the path instead of clicking through folders, press **Cmd+Shift+G** in the folder chooser, paste the path, and press Return.
   - **Location** now shows the path as a `file:/.../repository/` URL.
   - Instead of **Local...** you can click **Archive...** and select the zip file from step 2. Either works.
4. In **Name**, type `wildj (local build)`, and click **Add**.
5. Back in the **Install** window, the list shows a category, **wildj**. Check its box. Expanding it shows the feature **wildj: Generalize Types with Wildcards**.
   - If the list says "There are no categorized items", you picked the wrong folder (one above or below `repository`). Choose **Manage...**, remove the entry, and repeat from 2.
6. Optional, to make the install faster: uncheck **Contact all update sites during install to find required software**. The plugin needs only what Eclipse already has (JDT).
7. Click **Next**. **Install Details** lists the feature. Click **Next**.
8. **Review Licenses**: select **I accept the terms of the license agreement** (Apache License 2.0) and click **Finish**.
9. Eclipse installs in the background (bottom right: "Installing Software"). Then it asks whether to trust the content, because this local build isn't signed. The dialog lists the unsigned plugins (`io.github.jgaltidor.wildj`, `...wildj.ide.core`, `...wildj.ide.ui` and the feature). Select them all (**Select All**, or check each row), then click **Trust Selected**. The dialog's wording differs between Eclipse versions.
10. Eclipse asks to restart. Click **Restart Now**.

To check that the plugin is installed: **Help > About Eclipse IDE > Installation Details**. The **Installed Software** tab lists **wildj: Generalize Types with Wildcards**.

## 4. Import the sample project

The sample is a small Maven project in `<wildj-ide>/examples/sample-project` (its [README](../examples/sample-project/README.md) explains what wildj should find in it).

1. Choose **File > Import...**.
2. In the **Import** window, expand **Maven**, select **Existing Maven Projects**, and click **Next**.
3. Next to **Root Directory**, click **Browse...** and select the folder `<wildj-ide>/examples/sample-project` (the folder that contains `pom.xml`). Click **Open**.
4. **Projects** shows `/pom.xml   example:wildj-sample:1.0-SNAPSHOT [jar]`, checked. Click **Finish**.
5. Eclipse imports the project as **wildj-sample** and builds it. Wait until the progress at the bottom right is done.

Open the **Package Explorer** if it isn't showing: **Window > Show View > Package Explorer** (or **Window > Show View > Other... > Java > Package Explorer**). It shows **wildj-sample**, with `src/main/java` and the package `zoo`.

Eclipse may show a warning that no JRE strictly compatible with JavaSE-11 is installed. You can ignore it: the project compiles at Java 11 with a newer JDK, and the plugin uses the project's settings.

## 5. Run Count Wildcard Rewrites

1. In the **Package Explorer**, right-click the project **wildj-sample** itself (the top node, not a package or a file).
2. In the context menu, choose **Count Wildcard Rewrites**. It is near the bottom of the menu.
3. The analysis runs in the background; for a project this small it takes a second. Then a dialog, **Count Wildcard Rewrites**, says:

   > wildj-sample: wildj would make 3 edits in 1 file, from signatures only. Nothing was changed.

4. Click **OK**.

If other projects in the workspace depend on the one you selected, the analysis covers them too, because a change to a public declaration can break the code that uses it, and the dialog says how many it covered. Edits can then fall in those projects as well.

wildj checks its rewrites with the Java compiler, javac. The plugin also compiles them with Eclipse's own compiler, which rejects some code javac accepts, and gives up those rewrites; the dialog then says that some rewrites were given up. That way the edits are checked against the compiler your Eclipse build uses.

The command is in the menu only when exactly one Java project is selected, and it is greyed out for anything else. If the project has compile errors, the dialog says so too: errors can hide uses from the analysis.

You can run it on any Java project in your workspace the same way.

## 6. See the edits with wildj's command line

The plugin makes the same edits as wildj's command line on the same sources (the tests check this). Until the plugin shows a preview, the command line lists them:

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

## 7. Update or uninstall the plugin

**After you rebuild** (new commits in wildj-ide or wildj), the simplest way to get the new build is to uninstall and install again, because the wildj bundle keeps the same version (`0.1.0.SNAPSHOT`) in every build and Eclipse wouldn't replace it:

1. **Help > About Eclipse IDE > Installation Details**, tab **Installed Software**.
2. Select **wildj: Generalize Types with Wildcards** and click **Uninstall...**, then **Finish**, then **Restart Now**.
3. Install again as in step 3. The update site entry from before is still in the **Work with:** list, so you can pick it there instead of adding it again.

## 8. Troubleshooting

- **`mvn verify` fails with "Could not resolve ... io.github.jgaltidor:wildj:0.1.0-SNAPSHOT"**: wildj isn't in Maven local. Run `./gradlew publishToMavenLocal` in `<wildj>`.
- **The install says "Cannot complete the install because one or more required items could not be found", naming `org.eclipse.jdt.core`**: your Eclipse is older than 2026-09 or has no Java tools. The plugin needs JDT Core 3.47 or later.
- **No Count Wildcard Rewrites in the context menu**: check that the plugin is installed (end of step 3), and that you right-clicked one Java project (the project's top node) in the Package Explorer or the Project Explorer.
- **Something failed**: errors go to Eclipse's error log, **Window > Show View > Other... > General > Error Log**.
