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

**Why it's ECJ's bug:** the inner call returns `Iterator<? extends X>` (T = X); the outer call's argument is its capture, `Iterator<CAP>` with `CAP <: X`, which `Iterator<? extends T>` accepts with T = X (or T = CAP). A minimal example is in [`docs/ecj-examples/nested-wildcard-call`](ecj-examples/nested-wildcard-call); ECJ 3.46.100 rejects it at every level from 8 to 21 (its batch compiler no longer takes `-1.7`).

**wildj no longer makes it (2026-12-07).** Its nested-inference rule keeps the return of a generic method whose call is an argument of a call that infers its type arguments, because javac's Java 8 inference fails on the same shape in other cases (wildj's `docs/newer-libraries.md`, section 3). That is exactly this bug's shape: ECJ accepts the variants without the nested inferring call (one call, the inner result in a local, explicit type arguments `Min.<X>id(Min.<X>id(...))`, checked 2026-12-07 with the 2026-09 batch compiler), and wildj now keeps `idItr`'s return, so on `Lists.java` the CLI's edits compile with ECJ and the check gives up nothing. The ECJ check stays, as a safety net for differences not found yet (decided 2026-12-07); its tests (`EcjCheckTest`) add the edits wildj made before the rule through a `WorkspaceAnalysis.Rewriter`. The bug was ECJ's, and is fixed (below).

**Status before the rule:** the plugin gave these rewrites up: it compiles its edits with ECJ before offering them, and excludes the declarations around new errors (`EcjCheck`; done 2026-12-06). `InputsOracleTest` lists the CLI's edits given up (`ECJ_GIVEN_UP`: `idItr`'s parameter and return, `getIterator`'s return and its override's in `SpecialIList`) and the error that caused it (`ECJ_ERRORS`). Decided 2026-12-06 (`docs/roadmap.md`, "Open", 6): (a) the plugin checks its changes with ECJ and gives up the rewrites that ECJ rejects; (c) report the bug to Eclipse JDT once wildj and wildj-ide are public: not needed, since it was fixed by then (below).

**Fixed in ECJ; not reported (2026-12-08).** It was a regression, already fixed when the repositories went public. On `Min.java` at `-11`:

| ECJ batch compiler | Build | `Min.java` |
|---|---|---|
| 3.34.0, 3.36.0 (Eclipse 2023-12), 3.38.0, 3.42.0, 3.46.0 | 2023-05 to 2026-05 | compiles |
| 3.46.100 (Eclipse 2026-09), 3.46.200 | v20260826-1225, v20261008-1115 | the error above |
| 3.47.0 (Maven Central, 2026-12-07) | v20261112-1300 | compiles, at `-8`, `-11`, `-17` and `-21` |

No issue in https://github.com/eclipse-jdt/eclipse.jdt.core/issues names this shape. The closest, #5597 (a capture variable bounded by a wildcard type not applicable to a generic method's parameters, closed 2026-12-03), may be the same fix; not confirmed. So only an Eclipse whose compiler is from the 2026-09 release (or a later 3.46 service build) has the bug; the plugin's check still covers it there.

**For `EcjCheckTest`:** its tests that add the old edits rely on the bug, and skip where ECJ accepts them (`assumeEcjRejects`): with Eclipse 2023-12's target, and with a target that has the fix. CI fails on a skipped test, so moving the main target past Eclipse 2026-09 needs those tests to use another ECJ difference, or to change.
