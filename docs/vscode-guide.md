# Using wildj in VS Code

This guide installs the wildj extension into VS Code and runs it on the sample project, step by step. For Eclipse, see [`eclipse-guide.md`](eclipse-guide.md).

**What the extension does.** It adds two commands, **Generalize Types in Project with Wildcards** and **Generalize Types in Selection with Wildcards**. They add or generalize wildcards (`? extends`, `? super`, `?`) where that makes Java declarations more reusable without breaking compilation. The edits are the same as the Eclipse plugin's and wildj's command line's. VS Code's **Refactor Preview** shows every edit, with the reason it is safe, before anything changes.

The extension is on the VS Code Marketplace: [**wildj: Generalize Types with Wildcards**](https://marketplace.visualstudio.com/items?itemName=jgaltidor.wildj), published by John Altidor. It is also on Open VSX, for VSCodium and other editors built on VS Code: [**jgaltidor/wildj**](https://open-vsx.org/extension/jgaltidor/wildj), since 1.2.1. In those editors, step 2 installs it from there the same way.

Contents:
1. [What you need](#1-what-you-need)
2. [Install the extension](#2-install-the-extension)
3. [Or install it from a .vsix file](#3-or-install-it-from-a-vsix-file)
4. [Open the sample project](#4-open-the-sample-project)
5. [Run the command](#5-run-the-command)
6. [Undo it, and other ways to run it](#6-undo-it-and-other-ways-to-run-it)
7. [Messages you may see](#7-messages-you-may-see)
8. [Update or uninstall the extension](#8-update-or-uninstall-the-extension)

In the paths below, `<wildj-ide>` is your copy of this repository, and `<wildj>` is your clone of wildj, next to it.

## 1. What you need

- **VS Code 1.88** or later (**Code > About Visual Studio Code** on macOS, **Help > About** elsewhere).
- **Language Support for Java(TM) by Red Hat** (`redhat.java`). VS Code installs it with the extension if you don't have it. It brings its own Java to run the Java language server. Your projects still need a JDK to build, as usual.
- Only to build a `.vsix` yourself (step 3): **JDK 21**, **Maven 3.9** or later, **Node.js 22** or later (`node -v`), and a clone of **wildj** next to this repository.

## 2. Install the extension

1. In VS Code, open the **Extensions** view: **View > Extensions** (Cmd+Shift+X on macOS, Ctrl+Shift+X elsewhere).
2. In the search box at the top of the view, type **wildj**.
3. Click **wildj: Generalize Types with Wildcards**, by **John Altidor** (its icon is `<?>` in white and amber on dark blue). Its page opens.
4. Click **Install**. VS Code installs it, and **Language Support for Java(TM) by Red Hat** too if you don't have it.
5. If a Java project was already open (the Java language server was running), reload the window, so that the language server loads wildj: open the Command Palette (**View > Command Palette...**, Cmd+Shift+P or Ctrl+Shift+P), type **Developer: Reload Window**, and press Return.

From a terminal, `code --install-extension jgaltidor.wildj` does the same as steps 1 to 4. You can also click **Install** on the extension's [Marketplace page](https://marketplace.visualstudio.com/items?itemName=jgaltidor.wildj). In VSCodium and other editors that use Open VSX, steps 1 to 5 are the same, except that step 3's publisher can show as **jgaltidor**, and the extension's page is [on Open VSX](https://open-vsx.org/extension/jgaltidor/wildj) (`codium --install-extension jgaltidor.wildj` in VSCodium).

To check: the **Extensions** view lists **wildj: Generalize Types with Wildcards** under **Installed**. Go on to step 4.

## 3. Or install it from a .vsix file

Skip this step if you installed the extension in step 2. A `.vsix` file is for an editor without access to either marketplace, or to try a version that isn't released yet.

**Get the file**, in one of these ways:

- **From CI.** Each run of the **test** workflow on GitHub builds one. On the repository's **Actions** tab, open a passing run of **test** on `main`. Under **Artifacts** at the bottom, download **vsix**. It is a zip file: unzip it to get `wildj-1.2.1.vsix` (the version can differ).
- **A local build**, from your copy of this repository:

  ```
  cd <wildj>
  ./gradlew publishToMavenLocal
  cd <wildj-ide>
  mvn package
  cd vscode
  npm ci
  npm run package
  ```

  `mvn package` builds the bundles without running the tests. `npm run package` copies three bundles into `vscode/server/` (wildj, and the plugin's `core` and `jdtls` bundles), compiles the extension, and writes **`<wildj-ide>/vscode/wildj-1.2.1.vsix`**. It ends with `DONE  Packaged: ...wildj-1.2.1.vsix (12 files, ...)`.

**Install it:**

1. In VS Code, open the **Extensions** view: **View > Extensions** (Cmd+Shift+X on macOS, Ctrl+Shift+X elsewhere).
2. At the top of the view, click **...** (**Views and More Actions**), then **Install from VSIX...**.
3. A file chooser opens. Select `wildj-1.2.1.vsix` and click **Install**.
4. VS Code installs it, and **Language Support for Java(TM) by Red Hat** too if you don't have it. A notification says **Completed installing extension wildj from VSIX**.
5. If a Java project was already open, run **Developer: Reload Window**, as in step 2.

From a terminal, `code --install-extension <path>/wildj-1.2.1.vsix` does the same as steps 1 to 4.

## 4. Open the sample project

The sample is a small Maven project in `<wildj-ide>/examples/sample-project` (its [README](../examples/sample-project/README.md) explains what wildj should find in it). VS Code edits it in place, so step 5 changes `Shelter.java` in `<wildj-ide>`. To start again, in a clone: `git checkout examples/sample-project`. Or copy the `sample-project` folder elsewhere first, and open the copy.

1. Choose **File > Open Folder...**, select the `sample-project` folder (the folder that contains `pom.xml`), and click **Open**.
2. If VS Code asks **Do you trust the authors of the files in this folder?**, click **Yes, I trust the authors**. The Java language server doesn't run in restricted mode.
3. The Java language server imports the project. This takes a few seconds, or longer the first time, while Maven downloads its plugins. In the status bar, the Java item (`{}` next to **Java**) shows progress, then a thumbs-up or **Java: Ready**.
   - If it shows **Java: Lightweight Mode**, click it and choose to switch to standard mode: wildj needs the standard mode, which imports projects.
4. In the **Explorer** (**View > Explorer**), open `src/main/java/zoo` and click **Shelter.java** to open it.

## 5. Run the command

1. In the **Explorer**, right-click **Shelter.java**.
2. In the context menu, choose **Generalize Types in Project with Wildcards**. It generalizes the whole project: the `wildj-sample` project, and any workspace project that depends on it.
3. A notification, **Generalizing types with wildcards**, shows while the analysis runs (a second or two here).
4. The **Refactor Preview** panel opens at the bottom of the window. It lists `Shelter.java` with three edits, each labeled with wildj's reason:
   - `Source<Animal> -> Source<? extends Animal>: zoo.Source's T is covariant.`
   - `Sink<Cat> -> Sink<? super Cat>: zoo.Sink's T is contravariant.` (twice: `adopt` and `move`)

   Click an entry to see the change in a diff editor. Uncheck an entry to leave that edit out.
5. Click **Apply** at the top of the panel. VS Code applies the edits to `Shelter.java`, and saves it (VS Code's setting **Files: Refactoring Auto Save**, on by default). It now has `count(Source<? extends Animal> animals)`, `adopt(Sink<? super Cat> home, Cat cat)` and `move(Source<Cat> from, Sink<? super Cat> to)`. **Discard** closes the panel and changes nothing.

Each run is logged in the **Output** panel (**View > Output**, then **wildj** in the list at its top right): the files, the projects analyzed, the number of edits and the messages.

## 6. Undo it, and other ways to run it

- **Undo**: in the edited file, **Edit > Undo** (Cmd+Z or Ctrl+Z). When the edits span several files, VS Code asks whether to undo them in all files.
- **From the Java editor**: right-click anywhere in a Java file. **Generalize Types in Project with Wildcards** generalizes the file's project.
- **One declaration**: in the Java editor, click in a variable's name or type (a field, a parameter or a local variable), or in a method's return type. Then right-click there and choose **Generalize Types in Selection with Wildcards**. It generalizes that declaration, and the declarations its value flows to, which must take the new type too. In the sample, with the cursor on `to` in `move(Source<Cat> from, Sink<Cat> to)`, the preview has one edit, `Sink<Cat> -> Sink<? super Cat>`, and `adopt`'s `Sink<Cat> home` stays as it is. With the cursor on `from`, a message says it can't be generalized safely, and why. On `box` in `swap`, a message says it is already as general as it can be.
- **A member**: with the cursor anywhere else inside a method or type, **Generalize Types in Selection with Wildcards** generalizes the member around the cursor. Outside every member, it generalizes the file.
- **Files and folders**: select Java files or folders in the **Explorer** (Cmd-click or Ctrl-click for several, all in one project), right-click one of them, and choose **Generalize Types in Selection with Wildcards**. A folder can be a package (`zoo`), a source folder (`src/main/java`), a folder that holds source folders (`src`), or the project's folder.
- **The Command Palette**: with a Java file open, type **wildj** in the Command Palette and choose a command. It acts as the editor's context menu does, at the cursor.
- **Method bodies**: by default wildj reads signatures only. To also infer from how method bodies use their parameters, open **Settings** (Cmd+, or Ctrl+,), search for **wildj**, and check **Analyze Method Bodies**. This finds more declarations to generalize, and takes longer.
- **Key bindings**: open **Keyboard Shortcuts** (**Code > Settings > Keyboard Shortcuts** on macOS, **File > Preferences > Keyboard Shortcuts** elsewhere), search for **Generalize Types**, and bind a key to either command.

## 7. Messages you may see

- **No declaration in the selection can be generalized safely.** The selection is already as general as wildj can make it, which is a fine result, not an error. For example, running the command again on the sample after step 5 says this.
- **A dialog: "The analyzed sources have N compile errors, which can hide uses from the analysis..."**, with one line per error. Click **Continue** to see the preview anyway, or **Cancel** to fix the errors first.
- **"Shelter.java changed after it was analyzed, so nothing was changed. Run the command again..."** A file changed between the analysis and the preview (you typed in it, for example). Run the command again. If it happens again with no change in between, the file isn't saved in UTF-8 and VS Code reads it with another encoding than the Java language server: click the encoding in the status bar, choose **Reopen with Encoding** and the file's encoding, or **Save with Encoding** and **UTF-8**.
- **"The Java language server is in its lightweight (syntax) mode..."** Switch it to standard mode (step 4) and run the command again.
- **"The Java language server returned nothing for wildj's command..."**, or an error that mentions `wildj.generalizeTypes`. The language server hasn't loaded wildj: run **Developer: Reload Window**. If it persists, the Java language server's log (**Java: Open Java Language Server Log File** in the Command Palette) says why.
- **"... isn't in the sources of a Java project the Java language server has imported."** The file or folder isn't in a Java project's source folders (or the import isn't finished: wait for **Java: Ready**).

## 8. Update or uninstall the extension

- **Update**: VS Code (or VSCodium, from Open VSX) updates extensions from the Marketplace by itself (unless you turned off **Extensions: Auto Update**), or shows **Update** on the extension in the **Extensions** view. From a `.vsix`, install the new file as in step 3; VS Code replaces the installed version. Either way, it asks to restart the extensions: then run **Developer: Reload Window**, so that the Java language server loads the new bundles.
- **Uninstall**: in the **Extensions** view, click the gear next to **wildj: Generalize Types with Wildcards** and choose **Uninstall**, then reload the window. **Language Support for Java(TM) by Red Hat** stays installed.
