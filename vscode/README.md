# wildj for VS Code: Generalize Types with Wildcards

Adds or generalizes use-site wildcards (`? extends`, `? super`, `?`) in Java code, where that makes it more reusable without breaking compilation. You see a preview of every edit, with why it is safe, before anything changes.

For example, a method that only reads from a `Source<Animal>` can take a `Source<? extends Animal>`, and then callers can pass it a `Source<Cat>`:

```java
public static int count(Source<Animal> animals)            // before
public static int count(Source<? extends Animal> animals)  // after
```

The analysis is [wildj](https://github.com/jgaltidor/wildj)'s, the same as in the [Eclipse plugin](https://github.com/jgaltidor/wildj-ide) and on wildj's command line. It reimplements the analysis of [VarJ](https://github.com/jgaltidor/VarJ), the tool of the OOPSLA 2014 paper *Refactoring Java Generics by Inferring Wildcards, In Practice*, by John Altidor and Yannis Smaragdakis ([doi:10.1145/2660193.2660203](https://doi.org/10.1145/2660193.2660203)).

## Requirements

- **VS Code 1.88** or later.
- **Language Support for Java(TM) by Red Hat** (`redhat.java`), which VS Code installs with this extension. Its Java language server must be in standard mode, not lightweight mode.
- A Java project that the Java language server has imported (Maven, Gradle, or a folder of Java files). wildj refactors the features of Java 7 and older well, in projects at any source level up to 11. It gives up rewrites that involve newer features.

## Usage

Two commands, in the Java editor's context menu, in the Explorer's context menu (for Java files and folders), and in the Command Palette (**wildj: ...**):

- **Generalize Types in Project with Wildcards**: the whole project of the file or folder, and the projects in the workspace that depend on it.
- **Generalize Types in Selection with Wildcards**: the selected files and folders (a package, a source folder, a project, or a folder that holds source folders). In the Java editor, the declaration at the cursor (a field, parameter, local variable or method return type, with the declarations its value flows to). If the cursor isn't on one, the method or type around the cursor; outside those, the file.

Each command analyzes the code, then opens VS Code's **Refactor Preview** with one entry per edit, labeled with wildj's explanation. Check or uncheck the edits, then click **Apply** (or **Discard**). Undo with **Edit > Undo** in an edited file.

The analysis reads the text of your open editors, saved or not. If a file changes between the analysis and **Apply**, nothing is changed: run the command again.

When the analyzed sources have compile errors, a dialog says so before the preview, because errors can hide uses from the analysis. Click **Continue** to see the edits anyway. When nothing can be generalized, a message says why. Each run is logged in the **Output** panel, under **wildj**.

## Settings

- `wildj.analyzeMethodBodies` (default `false`): also analyze method bodies (wildj's `--bodies`). This finds more declarations to generalize, such as a parameter whose method only reads from it, and takes longer.

## How it works

The extension adds three OSGi bundles to the Java language server (Eclipse JDT LS), through `redhat.java`'s `javaExtensions`: wildj, and the Eclipse plugin's `core` and `jdtls` bundles. The `jdtls` bundle adds a command that analyzes the selection in the language server's workspace, as Eclipse does, and returns the edits as an LSP `WorkspaceEdit`. The extension shows that edit in the preview. Development: [`DEVELOPMENT.md`](https://github.com/jgaltidor/wildj-ide/blob/main/DEVELOPMENT.md), section "The VS Code extension".

## License

Apache License 2.0.
