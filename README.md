# wildj-ide

Private. IDE plugins that refactor Java generics by inferring wildcards: they add or generalize use-site wildcards (`? extends`, `? super`) where that makes declarations more reusable without breaking compilation. They are built on [`wildj`](https://github.com/jgaltidor/wildj) (private), which reimplements VarJ's analysis on Eclipse JDT. VarJ (https://github.com/jgaltidor/VarJ) is public: keep `wildj` and `wildj-ide` out of it (see `CLAUDE.md`).

First an Eclipse plugin, then VS Code through the Eclipse JDT Language Server, from one repository. **Java versions.** The first version refactors the features of **Java 7 and older** (generics, wildcards, varargs), which is what wildj and VarJ handle well, in projects at any source level up to Java 11. For code that uses Java 8+ features (lambdas, method references, `var`), wildj gives up rewrites rather than risk breaking compilation; better support comes later.

- [`docs/user-guide.md`](docs/user-guide.md): installing the plugin in Eclipse and using it, step by step, on a sample project ([`examples/sample-project`](examples/sample-project)).
- [`DEVELOPMENT.md`](DEVELOPMENT.md): how the plugin is built and how its code works, and the steps that created it.
- [`docs/roadmap.md`](docs/roadmap.md): the plan, its phases and decisions.

Status: the build works, with a first command ("Count Wildcard Rewrites" on a Java project) that runs wildj inside Eclipse and reports how many edits it would make. The refactoring itself comes in Phases 2 and 3 of the roadmap.

## Building

Needs JDK 21, Maven 3.9 or later, and wildj in Maven local:

```
cd ../wildj && ./gradlew publishToMavenLocal && cd -
mvn verify
```

`mvn verify` builds the bundles, runs the tests headless, and writes a p2 update site to `releng/io.github.jgaltidor.wildj.ide.site/target/repository`. To install it in Eclipse and try it, follow [`docs/user-guide.md`](docs/user-guide.md).
