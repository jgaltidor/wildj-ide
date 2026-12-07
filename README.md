# wildj-ide

Private. IDE plugins that refactor Java generics by inferring wildcards: they add or generalize use-site wildcards (`? extends`, `? super`) where that makes declarations more reusable without breaking compilation. They are built on [`wildj`](https://github.com/jgaltidor/wildj) (private), which reimplements VarJ's analysis on Eclipse JDT. VarJ (https://github.com/jgaltidor/VarJ) is public: keep `wildj` and `wildj-ide` out of it (see `CLAUDE.md`).

First an Eclipse plugin, then VS Code through the Eclipse JDT Language Server, from one repository. **Java versions.** The first version refactors the features of **Java 7 and older** (generics, wildcards, varargs), which is what wildj and VarJ handle well, in projects at any source level up to Java 11. For code that uses Java 8+ features (lambdas, method references, `var`), wildj gives up rewrites rather than risk breaking compilation; better support comes later.

- [`docs/user-guide.md`](docs/user-guide.md): installing the plugin in Eclipse and using it, step by step, on a sample project ([`examples/sample-project`](examples/sample-project)).
- [`DEVELOPMENT.md`](DEVELOPMENT.md): how the plugin is built and how its code works, and the steps that created it.
- [`docs/roadmap.md`](docs/roadmap.md): the plan, its phases and decisions.

Status: the Eclipse refactoring works: **Refactor > Generalize Types with Wildcards...** on a Java project, package, file, type or member (also in the Java editor's context menu) previews each edit with its reason, applies them as one undoable change, and analyzes the workspace projects that depend on the selection too. Next: checks on large real projects (the roadmap's Phase 4), then distribution and VS Code.

## Building

Needs JDK 21, Maven 3.9 or later, and wildj in Maven local:

```
cd ../wildj && ./gradlew publishToMavenLocal && cd -
mvn verify
```

`mvn verify` builds the bundles, runs the tests headless, and writes a p2 update site to `releng/io.github.jgaltidor.wildj.ide.site/target/repository`. To install it in Eclipse and try it, follow [`docs/user-guide.md`](docs/user-guide.md).
