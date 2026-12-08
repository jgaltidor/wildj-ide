package io.github.jgaltidor.wildj.ide.ui;

import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.IWorkbenchPart;

/**
 * What a menu item generalizes: the whole project of the selection
 * ("Generalize Types in Project with Wildcards...") or the selection itself
 * ("Generalize Types in Selection with Wildcards..."). {@code plugin.xml}
 * picks one with the class's initialization data: {@code Class:selection}
 * for the selection, nothing for the project.
 */
enum Scope {

    /** The Java project of each selected element, or of the Java editor's file. */
    PROJECT,

    /**
     * The selected elements; in the Java editor, the declaration at the caret,
     * else the member around it, else the file.
     */
    SELECTION;

    /** The scope named by {@code plugin.xml}'s initialization data. */
    static Scope of(Object data) {
        return "selection".equals(data) ? SELECTION : PROJECT;
    }

    /** Opens the wizard on this scope of {@code selection} in {@code part}. */
    void open(Shell shell, IWorkbenchPart part, ISelection selection) throws JavaModelException {
        if (this == PROJECT) {
            GeneralizeTypesWizard.open(shell, SelectedElements.projects(part, selection), -1);
        } else {
            GeneralizeTypesWizard.open(shell, SelectedElements.of(part, selection),
                    SelectedElements.caret(part, selection));
        }
    }
}
