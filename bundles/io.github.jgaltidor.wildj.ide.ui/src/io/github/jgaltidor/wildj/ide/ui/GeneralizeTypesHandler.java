package io.github.jgaltidor.wildj.ide.ui;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.ui.IWorkbenchPart;
import org.eclipse.ui.handlers.HandlerUtil;

/**
 * The command "Generalize Types with Wildcards" (the main Refactor menu, and
 * a key binding if the user sets one): opens the refactoring's wizard on the
 * current selection, in a view or in a Java editor (where the caret can
 * select one declaration).
 */
public final class GeneralizeTypesHandler extends AbstractHandler {

    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        try {
            IWorkbenchPart part = HandlerUtil.getActivePart(event);
            ISelection selection = HandlerUtil.getCurrentSelection(event);
            GeneralizeTypesWizard.open(HandlerUtil.getActiveShellChecked(event),
                    SelectedElements.of(part, selection), SelectedElements.caret(part, selection));
        } catch (JavaModelException e) {
            throw new ExecutionException("Couldn't read the selection", e);
        }
        return null;
    }
}
