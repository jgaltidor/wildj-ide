package io.github.jgaltidor.wildj.ide.ui;

import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.IExecutableExtension;
import org.eclipse.core.runtime.Status;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.jface.action.IAction;
import org.eclipse.jface.dialogs.ErrorDialog;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.jface.viewers.ISelectionProvider;
import org.eclipse.ui.IEditorActionDelegate;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IObjectActionDelegate;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchPart;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.IWorkbenchWindowActionDelegate;

/**
 * "Generalize Types in Project with Wildcards" in menus: the main Refactor menu (an
 * action set), the Refactor submenu of Java elements' context menus, and the
 * Java editor (through {@link EditorRefactorMenu}) ({@code plugin.xml} says why these take the
 * older extension points); also "Generalize Types in Selection with
 * Wildcards" in the context menus. Opens the wizard on the selection of the
 * part the menu belongs to, in the {@link Scope} that {@code plugin.xml}
 * names.
 */
public final class GeneralizeTypesActionDelegate implements IObjectActionDelegate, IEditorActionDelegate,
        IWorkbenchWindowActionDelegate, IExecutableExtension {

    private IWorkbenchWindow window;
    private IWorkbenchPart part;
    private ISelection selection;
    private Scope scope = Scope.PROJECT;

    @Override
    public void setInitializationData(IConfigurationElement config, String propertyName, Object data) {
        scope = Scope.of(data);
    }

    @Override
    public void init(IWorkbenchWindow workbenchWindow) {
        window = workbenchWindow;
    }

    @Override
    public void dispose() {
        window = null;
    }

    @Override
    public void setActivePart(IAction action, IWorkbenchPart targetPart) {
        part = targetPart;
    }

    @Override
    public void setActiveEditor(IAction action, IEditorPart targetEditor) {
        part = targetEditor;
    }

    @Override
    public void selectionChanged(IAction action, ISelection newSelection) {
        selection = newSelection;
    }

    @Override
    public void run(IAction action) {
        if (window != null) {
            // The main menu: the active part, with its current selection.
            IWorkbenchPage page = window.getActivePage();
            part = page == null ? null : page.getActivePart();
            ISelectionProvider provider = part == null ? null : part.getSite().getSelectionProvider();
            selection = provider == null ? null : provider.getSelection();
        }
        if (part == null) {
            return;
        }
        try {
            scope.open(part.getSite().getShell(), part, selection);
        } catch (JavaModelException e) {
            ErrorDialog.openError(part.getSite().getShell(), GeneralizeTypesWizard.TITLE, null,
                    Status.error("Couldn't read the selection", e));
        }
    }
}
