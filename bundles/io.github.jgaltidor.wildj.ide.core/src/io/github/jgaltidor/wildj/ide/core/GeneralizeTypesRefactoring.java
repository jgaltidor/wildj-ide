package io.github.jgaltidor.wildj.ide.core;

import java.util.List;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.OperationCanceledException;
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
 */
public final class GeneralizeTypesRefactoring extends Refactoring {

    /** The refactoring's ID in the refactoring history. */
    public static final String ID = "io.github.jgaltidor.wildj.ide.generalizeTypes";

    private final List<IJavaElement> elements;
    private boolean bodies;
    private Selection selection;
    private WorkspaceAnalysis.Result result;
    private Change change;

    /** The refactoring of {@code elements}: a project, or source folders, packages, files, types and members. */
    public GeneralizeTypesRefactoring(List<? extends IJavaElement> elements) {
        this.elements = List.copyOf(elements);
    }

    @Override
    public String getName() {
        return Changes.NAME;
    }

    /** The selected elements. */
    public List<IJavaElement> elements() {
        return elements;
    }

    /** True if method bodies are analyzed too (wildj's {@code --bodies}). */
    public boolean bodies() {
        return bodies;
    }

    /** Whether to analyze method bodies too (wildj's {@code --bodies}); the default is false. */
    public void setBodies(boolean bodies) {
        this.bodies = bodies;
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
        return checkSelection();
    }

    @Override
    public RefactoringStatus checkFinalConditions(IProgressMonitor pm)
            throws CoreException, OperationCanceledException {
        result = null;
        change = null;
        RefactoringStatus status = checkSelection();
        if (status.hasFatalError()) {
            return status;
        }
        result = WorkspaceAnalysis.rewrite(selection, bodies, pm);
        status.merge(Changes.status(result));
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
            s = Selection.of(elements);
        } catch (IllegalArgumentException e) {
            return RefactoringStatus.createFatalErrorStatus("Can't generalize this selection: " + e.getMessage() + ".");
        }
        if (s.empty()) {
            return RefactoringStatus.createFatalErrorStatus("The selection has no declarations to generalize.");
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
