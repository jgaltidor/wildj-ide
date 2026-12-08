package io.github.jgaltidor.wildj.ide.ui;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import org.eclipse.core.runtime.Status;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.jface.action.Action;
import org.eclipse.jface.action.ActionContributionItem;
import org.eclipse.jface.action.ContributionItem;
import org.eclipse.jface.action.IContributionItem;
import org.eclipse.jface.action.IMenuManager;
import org.eclipse.jface.action.MenuManager;
import org.eclipse.jface.dialogs.ErrorDialog;
import org.eclipse.jface.viewers.ISelectionProvider;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.ui.IWorkbenchPart;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;

/**
 * The two items in the Java editor's Refactor submenu, in JDT's
 * {@code typeGroup3}, as in the Package Explorer's.
 *
 * <p>No extension point reaches that submenu: JDT's {@code RefactorActionGroup}
 * creates it each time the editor's context menu opens, and empties and
 * refills it each time it opens. So this item, contributed to the context
 * menu itself ({@code plugin.xml}), finds JDT's submenu when the context menu
 * is filled (JDT has added it by then) and adds a listener to it, which runs
 * after JDT's own listener, so after the refill, and adds the two items.
 * This relies on how JDT builds the submenu (the same in Eclipse 2023-12 and
 * 2026-09); if the submenu isn't found, the items go in the context menu
 * itself, where 1.1.1 put them. {@code RefactoringUiTest} checks where they
 * are.
 */
public final class EditorRefactorMenu extends ContributionItem {

    /** JDT's {@code RefactorActionGroup.MENU_ID}: the Refactor submenu. */
    static final String REFACTOR_MENU = "org.eclipse.jdt.ui.refactoring.menu";
    /** JDT's {@code RefactorActionGroup.GROUP_TYPE3}: Generalize Declared Type, Infer Generic Type Arguments. */
    static final String TYPE_GROUP3 = "typeGroup3";

    static final String PROJECT_LABEL = "Generalize Types in &Project with Wildcards...";
    static final String SELECTION_LABEL = "Generalize Types in &Selection with Wildcards...";

    private static final String PROJECT_ID = "io.github.jgaltidor.wildj.ide.ui.editorRefactorMenu.project";
    private static final String SELECTION_ID = "io.github.jgaltidor.wildj.ide.ui.editorRefactorMenu.selection";

    /**
     * The Refactor submenus already given a listener: Eclipse fills this item
     * several times each time the context menu opens.
     */
    private static final Set<MenuManager> HOOKED = Collections.newSetFromMap(new WeakHashMap<>());

    public EditorRefactorMenu() {
        super("io.github.jgaltidor.wildj.ide.ui.editorRefactorMenu");
    }

    @Override
    public boolean isDynamic() {
        return true;
    }

    @Override
    public void fill(Menu parent, int index) {
        IWorkbenchWindow window = PlatformUI.getWorkbench().getActiveWorkbenchWindow();
        IWorkbenchPart part = window == null || window.getActivePage() == null ? null
                : window.getActivePage().getActivePart();
        if (part == null) {
            return;
        }
        MenuManager refactor = refactorSubmenu(parent);
        if (refactor != null) {
            if (HOOKED.add(refactor)) {
                refactor.addMenuListener(menu -> addTo(menu, part));
            }
        } else {
            // At index and the next, or appended (index -1): the project's item first.
            new ActionContributionItem(new Item(Scope.PROJECT, part)).fill(parent, index);
            new ActionContributionItem(new Item(Scope.SELECTION, part)).fill(parent, index < 0 ? -1 : index + 1);
        }
    }

    /** JDT's Refactor submenu among {@code menu}'s items, or null. */
    private static MenuManager refactorSubmenu(Menu menu) {
        for (MenuItem item : menu.getItems()) {
            if (item.getData() instanceof MenuManager m && REFACTOR_MENU.equals(m.getId())) {
                return m;
            }
        }
        return null;
    }

    /** After JDT refilled {@code menu}: the two items first in typeGroup3, or at the end. */
    private static void addTo(IMenuManager menu, IWorkbenchPart part) {
        if (menu.find(PROJECT_ID) != null) {
            return;
        }
        for (IContributionItem item : menu.getItems()) {
            // JDT's "No refactorings available", when it found none.
            if (item instanceof ActionContributionItem a && a.getAction().getClass().getName().endsWith("NoActionAvailable")) {
                menu.remove(item);
            }
        }
        ActionContributionItem project = new ActionContributionItem(new Item(Scope.PROJECT, part));
        ActionContributionItem selection = new ActionContributionItem(new Item(Scope.SELECTION, part));
        if (menu.find(TYPE_GROUP3) != null) {
            menu.insertAfter(TYPE_GROUP3, selection);
            menu.insertAfter(TYPE_GROUP3, project);
        } else {
            menu.add(project);
            menu.add(selection);
        }
    }

    /** One of the two items: opens the wizard on the editor's selection, in its scope. */
    private static final class Item extends Action {

        private final Scope scope;
        private final IWorkbenchPart part;

        Item(Scope scope, IWorkbenchPart part) {
            super(scope == Scope.PROJECT ? PROJECT_LABEL : SELECTION_LABEL);
            this.scope = scope;
            this.part = part;
            setId(scope == Scope.PROJECT ? PROJECT_ID : SELECTION_ID);
            // Shows the command's key binding, if the user set one.
            setActionDefinitionId(scope == Scope.PROJECT ? "io.github.jgaltidor.wildj.ide.ui.generalizeTypes"
                    : "io.github.jgaltidor.wildj.ide.ui.generalizeTypesInSelection");
        }

        @Override
        public void run() {
            ISelectionProvider provider = part.getSite().getSelectionProvider();
            try {
                scope.open(part.getSite().getShell(), part, provider == null ? null : provider.getSelection());
            } catch (JavaModelException e) {
                ErrorDialog.openError(part.getSite().getShell(), GeneralizeTypesWizard.TITLE, null,
                        Status.error("Couldn't read the selection", e));
            }
        }
    }
}
