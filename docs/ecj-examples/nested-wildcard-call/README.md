# ECJ rejects a nested generic call on a wildcard type

`Min.java` is valid Java: javac accepts it (JDK 8, and JDK 21 at `--release 11`), but Eclipse's compiler (ECJ 3.46 and 3.47, at levels 8 to 21) rejects the nested call:

```
The method id(Iterator<? extends T>) in the type Min<X> is not applicable for the arguments (Iterator<capture#2-of ? extends X>)
```

wildj made code of this shape, until its nested-inference rule (2026-12-07) kept such returns, when it generalizes a generic method's parameter and return type from `Iterator<T>` to `Iterator<? extends T>` and a caller nests two calls (VarJ's `unittests/Lists.java`, line 93, `IList.idItr(IList.idItr(...))`). See [`docs/ecj-differences.md`](../../ecj-differences.md), which also has a bug report drafted for Eclipse JDT, to file once the repositories are public.

Two variants that ECJ compiles (checked 2026-12-06), which the bug report mentions:

```java
// one call
Iterator<? extends X> once() { return id(elems.iterator()); }

// the inner result in a local first
Iterator<? extends X> twice() {
    Iterator<? extends X> inner = id(elems.iterator());
    return id(inner);
}
```

To reproduce:

```
ECJ=/Applications/Eclipse.app/Contents/Eclipse/plugins/org.eclipse.jdt.core.compiler.batch_*.jar
java -jar $ECJ -11 -d /tmp/ecj-out Min.java      # 1 error
javac --release 11 -d /tmp/javac-out Min.java     # no error
```
