# Where Eclipse's compiler and javac differ on wildj's rewrites

wildj checks its rewrites by compiling them with javac (its `CompileCheckTest`). Eclipse builds with its own compiler, ECJ, which is a separate implementation of the Java language. Where ECJ rejects rewritten code that javac accepts, the rewrite is valid Java, but it would still put an error in an Eclipse user's build. So the plugin compiles its edits with ECJ before offering them and gives up the rewrites ECJ rejects (`EcjCheck`, in `WorkspaceAnalysis`), and its tests build the rewritten projects in the workspace (ECJ) too. This file lists the cases found, so the plugin's tests can name the rewrites it gives up, and so they can be reported to Eclipse JDT.

## 1. Nested generic calls on a wildcard type (found 2026-12-06)

**Where:** VarJ's `unittests/Lists.java`, from signatures and with `--bodies`. Until its nested-inference rule (VarJ's unsafe rewrite 14, wildj PR #31, 2026-12-07), wildj generalized

```java
public static <T> Iterator<T> idItr(Iterator<T> itr) { return itr; }
public Iterator<X> getIterator(IList<X> other) { ... return IList.idItr(IList.idItr(getElems().iterator())); }
```

to `Iterator<? extends T> idItr(Iterator<? extends T> itr)` and `Iterator<? extends X> getIterator(...)`. javac 8 and javac 21 (`--release 11`) compile the result; ECJ 3.47 (Eclipse 2026-09) reports, at line 93:

```
The method idItr(Iterator<? extends T>) in the type IList is not applicable for the arguments (Iterator<capture#6-of ? extends X>)
```

**Why it's ECJ's bug:** the inner call returns `Iterator<? extends X>` (T = X); the outer call's argument is its capture, `Iterator<CAP>` with `CAP <: X`, which `Iterator<? extends T>` accepts with T = X (or T = CAP). A minimal example is in [`docs/ecj-examples/nested-wildcard-call`](ecj-examples/nested-wildcard-call); ECJ rejects it at every level from 8 to 21 (its batch compiler no longer takes `-1.7`).

**wildj no longer makes it (2026-12-07).** Its nested-inference rule keeps the return of a generic method whose call is an argument of a call that infers its type arguments, because javac's Java 8 inference fails on the same shape in other cases (wildj's `docs/newer-libraries.md`, section 3). That is exactly this bug's shape: ECJ accepts the variants without the nested inferring call (one call, the inner result in a local, explicit type arguments `Min.<X>id(Min.<X>id(...))`, checked 2026-12-07 with the 2026-09 batch compiler), and wildj now keeps `idItr`'s return, so on `Lists.java` the CLI's edits compile with ECJ and the check gives up nothing. The ECJ check stays, as a safety net for differences not found yet (decided 2026-12-07); its tests (`EcjCheckTest`) add the edits wildj made before the rule through a `WorkspaceAnalysis.Rewriter`. The bug is still ECJ's, and still to report.

**Status before the rule:** the plugin gave these rewrites up: it compiles its edits with ECJ before offering them, and excludes the declarations around new errors (`EcjCheck`; done 2026-12-06). `InputsOracleTest` lists the CLI's edits given up (`ECJ_GIVEN_UP`: `idItr`'s parameter and return, `getIterator`'s return and its override's in `SpecialIList`) and the error that caused it (`ECJ_ERRORS`). Decided 2026-12-06 (`docs/roadmap.md`, "Open", 6): (a) the plugin checks its changes with ECJ and gives up the rewrites that ECJ rejects; (c) report the bug to Eclipse JDT once wildj and wildj-ide are public, with the draft below.

**Reporting it (to do once the repositories are public).** Where: https://github.com/eclipse-jdt/eclipse.jdt.core/issues. First search the open and closed issues there for "capture" and "not applicable for the arguments" with nested generic method calls, in case it is known or fixed; if fixed, note the version here and in `InputsOracleTest`. Before filing, run the reproduction again with the latest Eclipse and update the versions. The draft needs nothing from this repository: the example is self-contained.

> **Title:** ECJ rejects nested generic method call whose parameter is `Iterator<? extends T>` (javac accepts)
>
> **Versions:** Eclipse 2026-09 (4.41): JDT Core 3.47.0.v20260828-1141 in the IDE's build, and the batch compiler `org.eclipse.jdt.core.compiler.batch_3.46.100.v20260826-1225.jar` ("Eclipse Compiler for Java(TM) v20260826-1225, 3.46.100"). macOS, Java 21.
>
> **Code** (`Min.java`):
>
> ```java
> import java.util.Iterator;
> import java.util.List;
>
> class Min<X> {
>     List<X> elems;
>
>     static <T> Iterator<? extends T> id(Iterator<? extends T> itr) { return itr; }
>
>     Iterator<? extends X> twice() {
>         return id(id(elems.iterator()));
>     }
> }
> ```
>
> **Steps:** `java -jar org.eclipse.jdt.core.compiler.batch_3.46.100.v20260826-1225.jar -11 -d out Min.java` (also with `-8`, `-17`, `-21`; and the same error in the IDE's build).
>
> **Actual:**
>
> ```
> 1. ERROR in Min.java (at line 10)
> 	return id(id(elems.iterator()));
> 	       ^^
> The method id(Iterator<? extends T>) in the type Min<X> is not applicable for the arguments (Iterator<capture#2-of ? extends X>)
> ```
>
> **Expected:** no error. javac compiles it: javac 1.8.0_512, and javac 21.0.13.1 with `--release 8` and `--release 11`. The inner call returns `Iterator<? extends X>` (T = X); its capture `Iterator<CAP#1>`, with `CAP#1 <: X`, is compatible with the outer call's parameter `Iterator<? extends T>` for T = X (or T = CAP#1). Calling `id` once, or assigning the inner result to a local first, compiles with ECJ too.

The draft's claims were checked on 2026-12-06 with the versions it names (the variants are in the example's README).
