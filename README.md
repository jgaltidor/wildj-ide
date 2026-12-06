# wildj-ide

Private. IDE plugins that refactor Java generics by inferring wildcards: they add or generalize use-site wildcards (`? extends`, `? super`) where that makes declarations more reusable without breaking compilation. They are built on [`wildj`](https://github.com/jgaltidor/wildj) (private), which reimplements VarJ's analysis on Eclipse JDT. VarJ (https://github.com/jgaltidor/VarJ) is public: keep `wildj` and `wildj-ide` out of it (see `CLAUDE.md`).

First an Eclipse plugin, then VS Code through the Eclipse JDT Language Server, from one repository. **Java versions.** The first version refactors the features of **Java 7 and older** (generics, wildcards, varargs), which is what wildj and VarJ handle well, in projects at any source level up to Java 11. For code that uses Java 8+ features (lambdas, method references, `var`), wildj gives up rewrites rather than risk breaking compilation; better support comes later.

- [`docs/roadmap.md`](docs/roadmap.md): the plan, its phases and decisions.

Status: planning. Nothing to build yet; the plugin needs wildj's Phase 7 (`../wildj/docs/roadmap.md`).
