package io.github.jgaltidor.wildj.ide.core;

import java.util.List;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.OperationCanceledException;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.Status;
import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.ltk.core.refactoring.Change;
import org.eclipse.ltk.core.refactoring.Refactoring;
import org.eclipse.ltk.core.refactoring.RefactoringStatus;

/**
 * The refactoring "Generalize Types with Wildcards" on selected Java elements,
 * as Eclipse runs refactorings (LTK): the wizard, the preview, undo and the
 * refactoring history all go through it. It has no UI, so tests run it
 * headless.
 *
 * <p>{@link #checkInitialConditions} checks the selection: it must still
 * exist, be in one project's sources, and have declarations.
 * {@link #checkFinalConditions} checks it again (it may have changed while
 * the wizard was open, or since a history entry was recorded), runs the
 * analysis ({@link WorkspaceAnalysis}) and creates the change
 * ({@link Changes}): a fatal error if a file changed while it was analyzed;
 * warnings for compile errors; information if nothing can be generalized
 * (the change is then disabled, so performing it does nothing).
 * {@link #createChange} returns that change.
 *
 * <p>An unexpected exception in either check (a bug in the plugin or in
 * wildj) is logged to Eclipse's error log and becomes a fatal error that
 * asks to report it, so nothing is changed and Eclipse shows no stack trace.
 */
public final class GeneralizeTypesRefactoring extends Refactoring {

    /** The refactoring's ID in the refactoring history. */
    public static final String ID = "io.github.jgaltidor.wildj.ide.generalizeTypes";

    /** Where to report a failure. */
    public static final String ISSUES = "https://github.com/jgaltidor/wildj-ide/issues";

    private final List<IJavaElement> elements;
    private final int caret;
    private String expectedDeclaration;
    private boolean bodies;
    private WorkspaceAnalysis.Rewriter rewriter = WorkspaceAnalysis.WILDJ;
    private Selection selection;
    private WorkspaceAnalysis.Result result;
    private Change change;

    /** The refactoring of {@code elements}: a project, or source folders, packages, files, types and members. */
    public GeneralizeTypesRefactoring(List<? extends IJavaElement> elements) {
        this(elements, -1);
    }

    /**
     * The refactoring of what the Java editor selects: the declaration at
     * {@code caret} in the one element's compilation unit, if there is one
     * ({@link Declaration#at}), else {@code elements} as in
     * {@link #GeneralizeTypesRefactoring(List)}. -1: no caret.
     */
    public GeneralizeTypesRefactoring(List<? extends IJavaElement> elements, int caret) {
        this.elements = List.copyOf(elements);
        this.caret = caret;
    }

    @Override
    public String getName() {
        return Changes.NAME;
    }

    /** The selected elements. */
    public List<IJavaElement> elements() {
        return elements;
    }

    /** The Java editor's caret, or -1. */
    public int caret() {
        return caret;
    }

    /**
     * For a refactoring run again from its history: the declaration the caret
     * must still select ({@link Declaration#describe}); the selection is a fatal
     * error otherwise, since the file has changed. Null: no check.
     */
    void expectDeclaration(String describe) {
        this.expectedDeclaration = describe;
    }

    /** True if method bodies are analyzed too (wildj's {@code --bodies}). */
    public boolean bodies() {
        return bodies;
    }

    /** Whether to analyze method bodies too (wildj's {@code --bodies}); the default is false. */
    public void setBodies(boolean bodies) {
        this.bodies = bodies;
    }

    /** The analysis to run; wildj's by default. Tests replace it, for example with one that fails. */
    public void setRewriter(WorkspaceAnalysis.Rewriter rewriter) {
        this.rewriter = rewriter;
    }

    /** The selection, once {@link #checkInitialConditions} accepted it; else null. */
    public Selection selection() {
        return selection;
    }

    /** The analysis's result, once {@link #checkFinalConditions} ran it; else null. */
    public WorkspaceAnalysis.Result result() {
        return result;
    }

    @Override
    public RefactoringStatus checkInitialConditions(IProgressMonitor pm) throws CoreException {
        try {
            return checkSelection();
        } catch (RuntimeException | StackOverflowError | LinkageError e) {
            return failed(e);
        }
    }

    @Override
    public RefactoringStatus checkFinalConditions(IProgressMonitor pm)
            throws CoreException, OperationCanceledException {
        try {
            return analyze(pm);
        } catch (OperationCanceledException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError | LinkageError e) {
            result = null;
            change = null;
            return failed(e);
        }
    }

    /**
     * A fatal error for an unexpected exception, which is logged: nothing is
     * changed, and the user is asked to report it.
     */
    static RefactoringStatus failed(Throwable e) {
        String what = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        Platform.getLog(GeneralizeTypesRefactoring.class).log(
                Status.error(Changes.NAME + " failed unexpectedly: " + what, e));
        return RefactoringStatus.createFatalErrorStatus(Changes.NAME + " failed unexpectedly (" + what
                + "), so nothing was changed. The details are in the Error Log (Window > Show View > Other... > "
                + "General > Error Log). Please report it, with those details, at " + ISSUES + ".");
    }

    private RefactoringStatus analyze(IProgressMonitor pm) throws CoreException {
        result = null;
        change = null;
        RefactoringStatus status = checkSelection();
        if (status.hasFatalError()) {
            return status;
        }
        result = WorkspaceAnalysis.rewrite(selection, bodies, pm, rewriter);
        status.merge(Changes.status(result, selection.declaration()));
        if (status.hasFatalError()) {
            return status;
        }
        try {
            change = Changes.create(result, GeneralizeTypesDescriptor.of(this));
        } catch (CoreException e) {
            status.addFatalError(e.getStatus().getMessage());
        }
        return status;
    }

    /**
     * The selection must still exist, be in one project's sources, and have
     * declarations; a fatal error otherwise.
     */
    private RefactoringStatus checkSelection() throws JavaModelException {
        selection = null;
        if (elements.isEmpty()) {
            return RefactoringStatus.createFatalErrorStatus(
                    "Select a Java project, source folder, package, file, type or member.");
        }
        for (IJavaElement e : elements) {
            if (!e.exists()) {
                return RefactoringStatus.createFatalErrorStatus("'" + e.getElementName()
                        + "' no longer exists. Select what to generalize again.");
            }
        }
        Selection s;
        try {
            s = Selection.of(elements, caret);
        } catch (IllegalArgumentException e) {
            return RefactoringStatus.createFatalErrorStatus("Can't generalize this selection: " + e.getMessage() + ".");
        }
        if (s.empty()) {
            return RefactoringStatus.createFatalErrorStatus("The selection has no declarations to generalize.");
        }
        if (expectedDeclaration != null
                && (s.declaration() == null || !s.declaration().describe().equals(expectedDeclaration))) {
            return RefactoringStatus.createFatalErrorStatus("The file has changed: " + expectedDeclaration
                    + " is no longer where this refactoring found it.");
        }
        selection = s;
        return new RefactoringStatus();
    }

    @Override
    public Change createChange(IProgressMonitor pm) throws CoreException {
        if (change == null) {
            throw new IllegalStateException("checkFinalConditions didn't accept the refactoring");
        }
        return change;
    }
}
