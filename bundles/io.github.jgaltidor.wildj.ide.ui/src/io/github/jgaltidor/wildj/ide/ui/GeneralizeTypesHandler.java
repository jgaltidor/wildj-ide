package io.github.jgaltidor.wildj.ide.ui;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.IExecutableExtension;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.ui.IWorkbenchPart;
import org.eclipse.ui.handlers.HandlerUtil;

/**
 * The commands "Generalize Types in Project with Wildcards" and "Generalize Types in
 * Selection with Wildcards" (for key bindings and Quick Access): open the
 * refactoring's wizard on the current selection, in a view or in a Java
 * editor, in the {@link Scope} that {@code plugin.xml} names.
 */
public final class GeneralizeTypesHandler extends AbstractHandler implements IExecutableExtension {

    private Scope scope = Scope.PROJECT;

    @Override
    public void setInitializationData(IConfigurationElement config, String propertyName, Object data) {
        scope = Scope.of(data);
    }

    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        try {
            IWorkbenchPart part = HandlerUtil.getActivePart(event);
            ISelection selection = HandlerUtil.getCurrentSelection(event);
            scope.open(HandlerUtil.getActiveShellChecked(event), part, selection);
        } catch (JavaModelException e) {
            throw new ExecutionException("Couldn't read the selection", e);
        }
        return null;
    }
}
