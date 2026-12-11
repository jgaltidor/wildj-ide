# Sample project

A small Maven project (Java 11, no dependencies) to try the wildj plugin and extension on. [`docs/eclipse-guide.md`](../../docs/eclipse-guide.md) walks through importing it into Eclipse and running the plugin, [`docs/vscode-guide.md`](../../docs/vscode-guide.md) through opening it in VS Code and running the extension. It isn't part of the plugin's build. `SampleProjectTest` (in `tests/io.github.jgaltidor.wildj.ide.core.tests`) checks that the plugin finds the edits described here.

## What's in it

The package `zoo` (`src/main/java/zoo`):

| File | What it is |
|---|---|
| `Animal.java`, `Cat.java` | A class and its subclass. |
| `Source.java` | `Source<T>`, which only returns `T`s (`T next()`): **covariant** in `T`. A `Source<Cat>` can be used where a `Source<Animal>` is read from. |
| `Sink.java` | `Sink<T>`, which only takes `T`s (`void put(T)`): **contravariant** in `T`. A `Sink<Animal>` can be used where a `Sink<Cat>` is written to. |
| `Box.java` | `Box<T>`, which both returns and takes `T`s: **invariant**. |
| `Shelter.java` | Methods with parameters of those types: where wildj adds wildcards. |
| `Main.java` | A `main` method that uses `Box`. |

## What wildj finds

wildj makes 3 edits, all in `Shelter.java`, from the method signatures alone:

| Method | Before | After |
|---|---|---|
| `count` | `Source<Animal> animals` | `Source<? extends Animal> animals` |
| `adopt` | `Sink<Cat> home` | `Sink<? super Cat> home` |
| `move` | `Sink<Cat> to` | `Sink<? super Cat> to` |

After them, `count` also accepts a `Source<Cat>`, and `adopt` and `move` also accept a `Sink<Animal>` or a `Sink<Object>`. Callers that compiled before still compile. The project compiles with Eclipse's compiler before and after the edits (and with javac); `SampleProjectTest` checks it, so the sample can be used to check that the plugin turns Eclipse-compilable code into Eclipse-compilable code. Keep it that way: code that hits a difference between Eclipse's compiler and javac goes in `docs/ecj-examples/`, not here.

Two parameters keep their types:
- **`swap`'s `Box<Animal> box`.** `Box` is invariant: no wildcard would let `swap` both read and write it.
- **`move`'s `Source<Cat> from`.** `Source<? extends Cat>` would compile here, but wildj gives this one up. In `to.put(from.next())`, the value read from `from` flows into `Sink.put`'s parameter, whose type `T` is a type variable and can't take a wildcard. wildj (like VarJ, whose rules it implements) changes a declaration only if everything its values flow to can change too. That rule is stricter than this example needs, but other code needs it to stay safe: rules may give up rewrites, never break compilation.

## Trying it

- In VS Code (the extension is on the VS Code Marketplace and Open VSX: search the Extensions view for **wildj**): [`docs/vscode-guide.md`](../../docs/vscode-guide.md), steps 4 and 5. **Generalize Types in Project with Wildcards** on `Shelter.java` previews the same 3 edits; **Generalize Types in Selection with Wildcards** with the cursor on `to` makes `move`'s edit alone. The extension's end-to-end test (`vscode/src/test/e2e`) checks both.
- In Eclipse: [`docs/eclipse-guide.md`](../../docs/eclipse-guide.md), steps 4 and 5. **Refactor > Generalize Types in Project with Wildcards...** on the project previews the 3 edits in `Shelter.java`. In the Java editor, with the cursor on `to` in `move` (step 6, "One declaration"), **Refactor > Generalize Types in Selection with Wildcards...** makes `move`'s edit alone; on `from`, it says why `from` keeps its type.
- With wildj's command line, from this folder (`target/` is ignored by git):

  ```
  ../../../wildj/build/install/wildj/bin/wildj rewrite --source 11 -d target/wildj-out src/main/java
  diff -r -x wildj-edits.json src/main/java target/wildj-out
  ```

- With Maven: `mvn compile` builds it, and `mvn exec:java -Dexec.mainClass=zoo.Main` runs `Main`.
