# Changelog

The extension's changes are listed with the Eclipse plugin's, in the repository's [CHANGELOG.md](https://github.com/jgaltidor/wildj-ide/blob/main/CHANGELOG.md): both are released together, with the same version.

## 1.2.1

- On Open VSX, for VSCodium and other editors built on VS Code.
- wildj 1.1.1: a field passed as an enum constant's argument, or as an argument of `new C(x) { ... }`, is no longer generalized past what the constructor accepts (the code then didn't compile).
- Eclipse's compiler check, which the Java language server runs too, no longer misses a new error on a line that already had one of the same kind; a file that can't be read gets a message naming it.
- A file that "changed after it was analyzed" again with no change: the message explains the encoding case.

## 1.2.0

- The first version for VS Code: **Generalize Types in Project with Wildcards** and **Generalize Types in Selection with Wildcards**, with VS Code's Refactor Preview.
