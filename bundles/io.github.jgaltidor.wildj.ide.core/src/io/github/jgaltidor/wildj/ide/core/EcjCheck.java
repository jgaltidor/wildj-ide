package io.github.jgaltidor.wildj.ide.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.SubMonitor;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.jdt.core.WorkingCopyOwner;
import org.eclipse.jdt.core.compiler.IProblem;
import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.ASTRequestor;
import org.eclipse.jdt.core.dom.CompilationUnit;

import io.github.jgaltidor.wildj.api.Edit;

/**
 * Compiles a batch's sources with Eclipse's compiler (ECJ), with or without
 * edits, to find the errors the edits would add.
 *
 * <p>wildj checks its rewrites with javac, but Eclipse builds with ECJ,
 * which rejects some valid code javac accepts ({@code docs/ecj-differences.md}).
 * So before the plugin offers edits, it compiles the edited text the way the
 * workspace build will: every unit of the batch, with the batch's project's
 * classpath, the edited files as working copies of a private
 * {@link WorkingCopyOwner} (open editors and the files aren't touched).
 */
final class EcjCheck {

    /**
     * A compile error. Its offset is in the text before the edits (an offset
     * inside an edit is the edit's start). Errors compare by file, line and
     * kind ({@link #added}): an error that was there before the edits, at the
     * same line and of the same kind, isn't new even if its message now names
     * the new types. Edits never add or remove a line break, so lines match.
     */
    record Error(Path file, int line, int id, int offset, String message) {
        Key key() {
            return new Key(file, line, id);
        }

        record Key(Path file, int line, int id) {
        }
    }

    private EcjCheck() {
    }

    /** The errors ECJ reports in {@code batch}'s sources as they are. */
    static List<Error> errors(ProjectSources batch, IProgressMonitor monitor) throws JavaModelException {
        return errors(batch, List.of(), monitor);
    }

    /**
     * The errors ECJ reports in {@code batch}'s sources with the {@code edits}
     * that fall in its files applied to the text analyzed.
     */
    static List<Error> errors(ProjectSources batch, List<Edit> edits, IProgressMonitor monitor)
            throws JavaModelException {
        Map<Path, List<Edit>> byFile = new HashMap<>();
        for (Edit e : edits) {
            if (batch.unit(e.file()) != null) {
                byFile.computeIfAbsent(e.file(), f -> new ArrayList<>()).add(e);
            }
        }
        WorkingCopyOwner owner = new WorkingCopyOwner() {
        };
        Map<ICompilationUnit, Path> units = new HashMap<>();
        List<ICompilationUnit> workingCopies = new ArrayList<>();
        try {
            for (Map.Entry<Path, ICompilationUnit> entry : batch.units().entrySet()) {
                Path file = entry.getKey();
                ICompilationUnit unit = entry.getValue();
                if (byFile.containsKey(file)) {
                    String analyzed = batch.analyzedText(file);
                    if (analyzed == null) {
                        // Its text couldn't be read when it was analyzed, so its
                        // edits can't be applied to it (Changes refuses them too).
                        throw new JavaModelException(new CoreException(Status.error(file.getFileName()
                                + " couldn't be read, so its edits can't be checked with Eclipse's compiler;"
                                + " nothing was changed. Check that the file exists and is readable,"
                                + " and run the refactoring again.")));
                    }
                    ICompilationUnit copy = unit.getWorkingCopy(owner, null);
                    workingCopies.add(copy);
                    copy.getBuffer().setContents(apply(analyzed, byFile.get(file)));
                    unit = copy;
                }
                units.put(unit, file);
            }
            List<Error> errors = new ArrayList<>();
            ASTParser parser = ASTParser.newParser(AST.getJLSLatest());
            parser.setProject(batch.parserProject());
            parser.setWorkingCopyOwner(owner);
            parser.setResolveBindings(true);
            parser.setBindingsRecovery(true);
            parser.createASTs(units.keySet().toArray(new ICompilationUnit[0]), new String[0], new ASTRequestor() {
                @Override
                public void acceptAST(ICompilationUnit source, CompilationUnit ast) {
                    Path file = units.get(source);
                    List<Edit> fileEdits = byFile.getOrDefault(file, List.of());
                    for (IProblem p : ast.getProblems()) {
                        if (p.isError()) {
                            errors.add(new Error(file, p.getSourceLineNumber(), p.getID(),
                                    originalOffset(p.getSourceStart(), fileEdits), p.getMessage()));
                        }
                    }
                }
            }, SubMonitor.convert(monitor));
            return errors;
        } finally {
            for (ICompilationUnit copy : workingCopies) {
                copy.discardWorkingCopy();
            }
        }
    }

    /**
     * The errors of {@code after} that {@code before} doesn't have, counted:
     * with two errors of a kind at a line before the edits and three after,
     * one of the three is new (the last, in ECJ's order).
     */
    static List<Error> added(List<Error> before, List<Error> after) {
        Map<Error.Key, Integer> old = new HashMap<>();
        before.forEach(e -> old.merge(e.key(), 1, Integer::sum));
        List<Error> added = new ArrayList<>();
        for (Error e : after) {
            int left = old.getOrDefault(e.key(), 0);
            if (left > 0) {
                old.put(e.key(), left - 1);
            } else {
                added.add(e);
            }
        }
        return added;
    }

    /**
     * The offset in the text before {@code edits} of {@code offset} in the text
     * after them; an offset inside a replacement maps to the edit's start.
     */
    static int originalOffset(int offset, List<Edit> edits) {
        List<Edit> sorted = new ArrayList<>(edits);
        sorted.sort(Comparator.comparingInt(Edit::offset));
        int shift = 0;
        for (Edit e : sorted) {
            int start = e.offset() + shift;
            if (offset < start) {
                break;
            }
            if (offset < start + e.replacement().length()) {
                return e.offset();
            }
            shift += e.replacement().length() - e.length();
        }
        return offset - shift;
    }

    /** {@code text} with {@code edits} (which don't overlap) applied. */
    static String apply(String text, List<Edit> edits) {
        List<Edit> sorted = new ArrayList<>(edits);
        sorted.sort(Comparator.comparingInt(Edit::offset).reversed());
        StringBuilder b = new StringBuilder(text);
        for (Edit e : sorted) {
            b.replace(e.offset(), e.offset() + e.length(), e.replacement());
        }
        return b.toString();
    }
}
