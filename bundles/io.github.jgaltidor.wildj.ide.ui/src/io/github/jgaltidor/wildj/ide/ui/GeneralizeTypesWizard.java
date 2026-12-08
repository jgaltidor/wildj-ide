package io.github.jgaltidor.wildj.ide.ui;

import java.util.List;

import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.ltk.ui.refactoring.RefactoringWizard;
import org.eclipse.ltk.ui.refactoring.RefactoringWizardOpenOperation;
import org.eclipse.swt.widgets.Shell;

import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.GeneralizeTypesRefactoring;

/**
 * The refactoring's wizard: a page of options ({@link OptionsPage}), then
 * LTK's preview of every edit with its explanation; Finish applies the edits
 * as one undoable change.
 */
final class GeneralizeTypesWizard extends RefactoringWizard {

    static final String TITLE = Changes.NAME;

    GeneralizeTypesWizard(GeneralizeTypesRefactoring refactoring) {
        super(refactoring, DIALOG_BASED_USER_INTERFACE | PREVIEW_EXPAND_FIRST_NODE);
        setDefaultPageTitle(TITLE);
        setWindowTitle(TITLE);
    }

    @Override
    protected void addUserInputPages() {
        addPage(new OptionsPage((GeneralizeTypesRefactoring) getRefactoring()));
    }

    /**
     * Opens the wizard on {@code elements}, or on the declaration at the Java
     * editor's {@code caret} (-1: none), and returns when it closes. A
     * selection the refactoring can't take (none, gone, in several projects,
     * without declarations) is reported in a dialog instead
     * ({@link GeneralizeTypesRefactoring#checkInitialConditions}). First
     * offers to save the modified Java editors the analysis reads
     * ({@link SaveModifiedFiles}); canceling opens nothing.
     */
    static void open(Shell shell, List<IJavaElement> elements, int caret) {
        if (!SaveModifiedFiles.ask(shell, elements)) {
            return;
        }
        RefactoringWizardOpenOperation op = new RefactoringWizardOpenOperation(
                new GeneralizeTypesWizard(new GeneralizeTypesRefactoring(elements, caret)));
        try {
            op.run(shell, TITLE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
