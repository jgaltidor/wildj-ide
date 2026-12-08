package io.github.jgaltidor.wildj.ide.ui.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.IMethod;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.launching.JavaRuntime;
import org.eclipse.jdt.ui.IPackagesViewPart;
import org.eclipse.jdt.ui.JavaUI;
import org.eclipse.jface.text.ITextOperationTarget;
import org.eclipse.jface.text.ITextViewer;
import org.eclipse.jface.viewers.StructuredSelection;
import org.eclipse.ltk.core.refactoring.RefactoringCore;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;
import org.eclipse.ui.IViewPart;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.ide.IDE;
import org.eclipse.ui.part.ISetSelectionTarget;
import org.eclipse.ui.texteditor.ITextEditor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The refactoring in a running workbench: where its menu items are, and the
 * wizard from the menu to the applied edits.
 */
class RefactoringUiTest {

    private static final String LABEL = "Generalize Types in Project with Wildcards...";
    private static final String SELECTION_LABEL = "Generalize Types in Selection with Wildcards...";
    private static final String TITLE = "Generalize Types with Wildcards";

    private static final String SOURCE = """
            package p;

            public interface Source<T> {
                T next();
            }
            """;
    private static final String USE = """
            package p;

            public class Use {
                public static Object first(Source<String> s) {
                    return s.next();
                }

                public static Object second(Source<Integer> s) {
                    return s.next();
                }
            }
            """;

    private IWorkbenchWindow window;
    private IWorkbenchPage page;
    private IJavaProject project;

    @BeforeEach
    void setUp() throws Exception {
        window = PlatformUI.getWorkbench().getWorkbenchWindows()[0];
        page = PlatformUI.getWorkbench().showPerspective(JavaUI.ID_PERSPECTIVE, window);
        project = createProject("ui-test", Map.of("p/Source.java", SOURCE, "p/Use.java", USE));
        processEvents();
    }

    @AfterEach
    void tearDown() throws CoreException {
        page.closeAllEditors(false);
        project.getProject().delete(true, true, null);
    }

    @Test
    void theMainRefactorMenuHasTheRefactoring() throws Exception {
        select(project);

        Menu bar = window.getShell().getMenuBar();
        Menu refactor = show(find(bar, "Refactor").getMenu());
        MenuItem item = find(refactor, LABEL);

        assertTrue(item.isEnabled(), "enabled on a Java project");
        assertEquals(1, labels(bar).stream().filter("Refactor"::equals).count(), labels(bar)::toString);
        assertNextTo(refactor, false);
    }

    @Test
    void thePackageExplorersRefactorSubmenuHasTheRefactoring() throws Exception {
        IPackagesViewPart explorer = (IPackagesViewPart) select(project.findType("p.Use"));
        Control tree = explorer.getTreeViewer().getControl();

        Menu context = show(tree.getMenu());
        assertNextTo(show(find(context, "Refactor").getMenu()), true);
    }

    /**
     * With a method selected in the Package Explorer, "Generalize Types in
     * Project with Wildcards..." changes the whole project (both methods), and "...in
     * Selection..." that method alone.
     */
    @Test
    void thePackageExplorerGeneralizesTheProjectOrTheSelection() throws Exception {
        IFile use = project.getProject().getFile("src/p/Use.java");
        IMethod second = project.findType("p.Use").getMethods()[1];
        assertEquals("second", second.getElementName());
        String both = USE.replace("Source<String> s", "Source<? extends String> s")
                .replace("Source<Integer> s", "Source<? extends Integer> s");

        List<String> firstPage = new ArrayList<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        whenWizardOpens(failure, wizard -> {
            firstPage.addAll(texts(wizard));
            press(wizard, "OK");
        });
        runFromPackageExplorer(second, SELECTION_LABEL);
        assertEquals(USE.replace("Source<Integer> s", "Source<? extends Integer> s"), text(use));
        assertTrue(firstPage.stream().anyMatch(t -> t.startsWith(
                "Generalizes the declarations in the selection, and the declarations their values flow to")),
                firstPage::toString);
        RefactoringCore.getUndoManager().performUndo(null, null);
        assertEquals(USE, text(use));

        firstPage.clear();
        whenWizardOpens(failure, wizard -> {
            firstPage.addAll(texts(wizard));
            press(wizard, "OK");
        });
        runFromPackageExplorer(project.findType("p.Use").getMethods()[1], LABEL);
        if (failure.get() != null) {
            fail(failure.get());
        }
        assertEquals(both, text(use));
        assertTrue(firstPage.stream().anyMatch(t -> t.startsWith(
                "Generalizes the declarations in the project 'ui-test'.")), firstPage::toString);
    }

    /**
     * From the Java editor's Refactor submenu, with the caret in {@code second}:
     * "Generalize Types in Project with Wildcards..." changes the whole project,
     * both methods, as the main Refactor menu does. Both items are in that
     * submenu, where the Package Explorer has them, and not in the context
     * menu itself.
     */
    @Test
    void theEditorsRefactorSubmenuGeneralizesTheProject() throws Exception {
        IFile use = project.getProject().getFile("src/p/Use.java");
        ITextEditor editor = (ITextEditor) IDE.openEditor(page, use, JavaUI.ID_CU_EDITOR);
        editor.selectAndReveal(USE.indexOf("second"), 0);
        processEvents();
        ITextViewer viewer = (ITextViewer) editor.getAdapter(ITextOperationTarget.class);

        Menu context = show(viewer.getTextWidget().getMenu());
        assertTrue(!labels(context).contains(LABEL) && !labels(context).contains(SELECTION_LABEL),
                labels(context)::toString);
        Menu refactor = show(find(context, "Refactor").getMenu());
        assertNextTo(refactor, true);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        whenWizardOpens(failure, wizard -> press(wizard, "OK"));
        find(refactor, LABEL).notifyListeners(SWT.Selection, new Event());
        processEvents();

        if (failure.get() != null) {
            fail(failure.get());
        }
        editor.doSave(null);
        assertEquals(USE.replace("Source<String> s", "Source<? extends String> s")
                .replace("Source<Integer> s", "Source<? extends Integer> s"), text(use));
    }

    /**
     * From the Java editor's context menu, with the caret in {@code second}:
     * "...in Selection..." analyzes that method, shows the preview, and OK changes it
     * alone; undo puts the file back.
     */
    @Test
    void theEditorsContextMenuRunsTheWizardOnTheMemberAtTheCaret() throws Exception {
        IFile use = project.getProject().getFile("src/p/Use.java");
        ITextEditor editor = (ITextEditor) IDE.openEditor(page, use, JavaUI.ID_CU_EDITOR);
        editor.selectAndReveal(USE.indexOf("second"), 0);
        processEvents();
        ITextViewer viewer = (ITextViewer) editor.getAdapter(ITextOperationTarget.class);

        MenuItem item = find(editorRefactorMenu(viewer), SELECTION_LABEL);
        List<String> preview = new ArrayList<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        whenWizardOpens(failure, wizard -> {
            press(wizard, "Preview >");
            preview.addAll(treeItems(wizard));
            press(wizard, "OK");
        });
        item.notifyListeners(SWT.Selection, new Event());
        processEvents();

        if (failure.get() != null) {
            fail(failure.get());
        }
        assertTrue(preview.stream().anyMatch(t -> t.contains("Use.java")), preview::toString);
        editor.doSave(null);
        assertEquals(USE.replace("Source<Integer> s", "Source<? extends Integer> s"), text(use));

        RefactoringCore.getUndoManager().performUndo(null, null);
        editor.doSave(null);
        assertEquals(USE, text(use));
    }

    /**
     * From the Java editor's context menu, with the caret on {@code move}'s
     * parameter {@code to} in the sample project: the first page names it, and
     * OK changes {@code Sink<Cat> to} alone, not {@code adopt}'s
     * {@code Sink<Cat> home}, which the whole method or file would change too.
     */
    @Test
    void theCaretOnAParameterGeneralizesItAlone() throws Exception {
        Map<String, String> files = new TreeMap<>();
        Path zoo = Path.of(System.getProperty("wildj.examples"), "sample-project/src/main/java/zoo");
        try (Stream<Path> list = Files.list(zoo)) {
            for (Path f : list.toList()) {
                files.put("zoo/" + f.getFileName(), Files.readString(f));
            }
        }
        IJavaProject sample = createProject("ui-sample", files);
        try {
            IFile shelter = sample.getProject().getFile("src/zoo/Shelter.java");
            String before = text(shelter);
            ITextEditor editor = (ITextEditor) IDE.openEditor(page, shelter, JavaUI.ID_CU_EDITOR);
            editor.selectAndReveal(before.indexOf("to) {"), 0);
            processEvents();
            ITextViewer viewer = (ITextViewer) editor.getAdapter(ITextOperationTarget.class);

            MenuItem item = find(editorRefactorMenu(viewer), SELECTION_LABEL);
            List<String> firstPage = new ArrayList<>();
            AtomicReference<Throwable> failure = new AtomicReference<>();
            whenWizardOpens(failure, wizard -> {
                firstPage.addAll(texts(wizard));
                press(wizard, "OK");
            });
            item.notifyListeners(SWT.Selection, new Event());
            processEvents();

            if (failure.get() != null) {
                fail(failure.get());
            }
            assertTrue(firstPage.stream().anyMatch(t -> t.startsWith(
                    "Generalizes `to` in `Shelter.move`, and the declarations its value flows to")), firstPage::toString);
            editor.doSave(null);
            assertEquals(before.replace("Sink<Cat> to)", "Sink<? super Cat> to)"), text(shelter));
        } finally {
            page.closeAllEditors(false);
            sample.getProject().delete(true, true, null);
        }
    }

    /**
     * Run again after its edits are applied, the refactoring finds nothing,
     * which isn't an error: Preview opens LTK's status dialog with the
     * information and Continue, then the preview says no source code changes,
     * and OK closes the wizard. OK on the first page closes it without a
     * dialog. Neither adds anything to undo.
     */
    @Test
    void aSecondRunSaysThereIsNothingToGeneralize() throws Exception {
        IFile use = project.getProject().getFile("src/p/Use.java");
        List<String> texts = new ArrayList<>();
        List<String> preview = new ArrayList<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        whenWizardOpens(failure, wizard -> press(wizard, "OK"));
        runFromPackageExplorer();
        String after = text(use);
        RefactoringCore.getUndoManager().flush();

        whenWizardOpens(failure, wizard -> {
            whenDialogOpens(failure, wizard, status -> {
                texts.addAll(texts(status));
                press(status, "Continue");
            });
            press(wizard, "Preview >");
            preview.addAll(texts(wizard));
            press(wizard, "OK");
        });
        runFromPackageExplorer();
        whenWizardOpens(failure, wizard -> {
            whenDialogOpens(failure, wizard, status -> {
                throw new AssertionError("a dialog after OK: " + texts(status));
            });
            press(wizard, "OK");
        });
        runFromPackageExplorer();

        if (failure.get() != null) {
            fail(failure.get());
        }
        assertTrue(texts.contains("No declaration in the selection can be generalized safely."), texts::toString);
        assertTrue(texts.contains("button Continue"), texts::toString);
        assertTrue(preview.contains("The refactoring does not change any source code."), preview::toString);
        assertEquals(after, text(use));
        assertTrue(!RefactoringCore.getUndoManager().anythingToUndo(), "nothing to undo");
    }

    /**
     * Applied, then undone, the refactoring finds the same edits when run
     * again: with the file opened in the Java editor after the first run and
     * undone there (Edit > Undo with the editor active), or undone with the
     * file closed.
     */
    @Test
    void afterAnUndoInTheEditorASecondRunFindsTheEditsAgain() throws Exception {
        secondRunAfterUndo(true);
    }

    @Test
    void afterAnUndoASecondRunFindsTheEditsAgain() throws Exception {
        secondRunAfterUndo(false);
    }

    private void secondRunAfterUndo(boolean inEditor) throws Exception {
        IFile use = project.getProject().getFile("src/p/Use.java");
        String after = USE.replace("Source<String> s", "Source<? extends String> s")
                .replace("Source<Integer> s", "Source<? extends Integer> s");
        AtomicReference<Throwable> failure = new AtomicReference<>();
        ITextEditor editor = null;
        if (inEditor) {
            editor = (ITextEditor) IDE.openEditor(page, use, JavaUI.ID_CU_EDITOR);
            processEvents();
        }
        whenWizardOpens(failure, wizard -> press(wizard, "OK"));
        runFromPackageExplorer();
        page.saveAllEditors(false);
        assertEquals(after, text(use));

        if (inEditor) {
            page.activate(editor);
            processEvents();
            editor.getAction(org.eclipse.ui.texteditor.ITextEditorActionConstants.UNDO).run();
            processEvents();
            if (editor.isDirty()) {
                editor.doSave(null);
            }
            processEvents();
        } else {
            RefactoringCore.getUndoManager().performUndo(null, null);
            processEvents();
        }
        assertEquals(USE, text(use));

        List<String> preview = new ArrayList<>();
        List<String> status = new ArrayList<>();
        whenWizardOpens(failure, wizard -> {
            whenDialogOpens(failure, wizard, dialog -> {
                status.addAll(texts(dialog));
                press(dialog, "Cancel");
            });
            press(wizard, "Preview >");
            if (!wizard.isDisposed()) {
                preview.addAll(treeItems(wizard));
                press(wizard, "OK");
            }
        });
        runFromPackageExplorer();

        if (failure.get() != null) {
            fail(failure.get());
        }
        assertEquals(List.of(), status);
        assertTrue(preview.stream().anyMatch(t -> t.contains("Use.java")), preview::toString);
        page.saveAllEditors(false);
        assertEquals(after, text(use));
    }

    /** Opens {@code file} in the Java editor and inserts {@code text} at its start, without saving. */
    private ITextEditor modify(IFile file, String text) throws Exception {
        ITextEditor editor = (ITextEditor) IDE.openEditor(page, file, JavaUI.ID_CU_EDITOR);
        editor.getDocumentProvider().getDocument(editor.getEditorInput()).replace(0, 0, text);
        processEvents();
        assertTrue(editor.isDirty());
        return editor;
    }

    /**
     * With unsaved changes in an editor of a file the analysis reads, a
     * dialog lists the file first; Save saves it, and the wizard then opens
     * and rewrites the saved text (issue #12).
     */
    @Test
    void unsavedChangesAreSavedFirst() throws Exception {
        IFile use = project.getProject().getFile("src/p/Use.java");
        ITextEditor editor = modify(use, "// edited\n");
        List<String> texts = new ArrayList<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        whenDialogOpens(failure, null, dialog -> {
            texts.addAll(texts(dialog));
            whenWizardOpens(failure, wizard -> press(wizard, "OK"));
            press(dialog, "Save");
        });
        runFromPackageExplorer();

        if (failure.get() != null) {
            fail(failure.get());
        }
        assertTrue(texts.stream().anyMatch(t -> t.contains("These files have unsaved changes:")
                && t.contains("Use.java (ui-test)")), texts::toString);
        assertTrue(texts.contains("button Save") && texts.contains("button Cancel"), texts::toString);
        page.saveAllEditors(false);
        assertEquals("// edited\n" + USE.replace("Source<String> s", "Source<? extends String> s")
                .replace("Source<Integer> s", "Source<? extends Integer> s"), text(use));
        assertTrue(!editor.isDirty());
    }

    /** Cancel in that dialog opens nothing, and leaves the editor unsaved. */
    @Test
    void cancelingTheSaveOpensNothing() throws Exception {
        IFile use = project.getProject().getFile("src/p/Use.java");
        ITextEditor editor = modify(use, "// edited\n");
        AtomicReference<Throwable> failure = new AtomicReference<>();
        List<String> opened = new ArrayList<>();
        Display display = Display.getCurrent();
        whenDialogOpens(failure, null, dialog -> {
            // Once: a wizard opened after Cancel is recorded and closed.
            display.timerExec(500, () -> {
                for (Shell shell : display.getShells()) {
                    if (shell.isVisible() && TITLE.equals(shell.getText())) {
                        opened.add(String.join(" | ", texts(shell)));
                        shell.close();
                    }
                }
            });
            press(dialog, "Cancel");
        });
        runFromPackageExplorer();
        long end = System.currentTimeMillis() + 1000;
        while (System.currentTimeMillis() < end) {
            processEvents();
            Thread.sleep(20);
        }

        if (failure.get() != null) {
            fail(failure.get());
        }
        assertEquals(List.of(), opened);
        assertTrue(editor.isDirty());
        assertEquals(USE, text(use));
    }

    /** No dialog for unsaved changes in a project the analysis doesn't read. */
    @Test
    void unsavedChangesElsewhereAreNotAsked() throws Exception {
        IJavaProject other = createProject("ui-test-other", Map.of("p/Other.java", "package p;\n\npublic class Other {}\n"));
        try {
            modify(other.getProject().getFile("src/p/Other.java"), "// edited\n");
            List<String> first = new ArrayList<>();
            AtomicReference<Throwable> failure = new AtomicReference<>();
            whenWizardOpens(failure, wizard -> {
                first.addAll(texts(wizard));
                press(wizard, button(wizard, "Save") != null ? "Cancel" : "OK");
            });
            runFromPackageExplorer();

            if (failure.get() != null) {
                fail(failure.get());
            }
            assertTrue(first.stream().noneMatch(t -> t.contains("unsaved changes")), first::toString);
        } finally {
            page.closeAllEditors(false);
            other.getProject().delete(true, true, null);
        }
    }

    /**
     * With a compile error in the project, Preview first shows the warning
     * (LTK shows any status that isn't OK); Continue goes on to the preview,
     * and OK applies the edits.
     */
    @Test
    void compileErrorsAreShownBeforeThePreview() throws Exception {
        IFile broken = project.getProject().getFile("src/p/Broken.java");
        broken.create(new ByteArrayInputStream("""
                package p;

                public class Broken {
                    Missing m;
                }
                """.getBytes(StandardCharsets.UTF_8)), true, null);
        List<String> texts = new ArrayList<>();
        List<String> preview = new ArrayList<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        whenWizardOpens(failure, wizard -> {
            whenDialogOpens(failure, wizard, status -> {
                texts.addAll(texts(status));
                press(status, "Continue");
            });
            press(wizard, "Preview >");
            preview.addAll(treeItems(wizard));
            press(wizard, "OK");
        });
        runFromPackageExplorer();

        if (failure.get() != null) {
            fail(failure.get());
        }
        assertTrue(texts.stream().anyMatch(t -> t.startsWith("The analyzed sources have 1 compile error")),
                texts::toString);
        assertTrue(texts.stream().anyMatch(t -> t.startsWith("Broken.java:4: ")), texts::toString);
        assertTrue(preview.stream().anyMatch(t -> t.contains("Use.java")), preview::toString);
        assertTrue(text(project.getProject().getFile("src/p/Use.java")).contains("Source<? extends Integer> s"));
    }

    /**
     * In a Java file outside the build path, JDT's context menu has no
     * Refactor submenu: both items are in the context menu itself, the
     * project's first.
     */
    @Test
    void outsideTheBuildPathTheItemsAreInTheContextMenu() throws Exception {
        IFile loose = project.getProject().getFile("Loose.java");
        loose.create(new ByteArrayInputStream("public class Loose {}\n".getBytes(StandardCharsets.UTF_8)), true, null);
        ITextEditor editor = (ITextEditor) IDE.openEditor(page, loose, JavaUI.ID_CU_EDITOR);
        processEvents();
        ITextViewer viewer = (ITextViewer) editor.getAdapter(ITextOperationTarget.class);

        List<String> labels = labels(show(viewer.getTextWidget().getMenu()));
        assertTrue(!labels.contains("Refactor"), labels::toString);
        assertTrue(labels.contains(LABEL), labels::toString);
        assertEquals(labels.indexOf(LABEL) + 1, labels.indexOf(SELECTION_LABEL), labels::toString);
    }

    /** The Java editor's Refactor submenu, opened from its context menu as when the user clicks them. */
    private static Menu editorRefactorMenu(ITextViewer viewer) {
        return show(find(show(viewer.getTextWidget().getMenu()), "Refactor").getMenu());
    }

    private void runFromPackageExplorer() throws Exception {
        runFromPackageExplorer(project, LABEL);
    }

    /** Selects {@code element} in the Package Explorer and chooses Refactor > {@code label} in its context menu. */
    private void runFromPackageExplorer(Object element, String label) throws Exception {
        IPackagesViewPart explorer = (IPackagesViewPart) select(element);
        Menu context = show(explorer.getTreeViewer().getControl().getMenu());
        find(show(find(context, "Refactor").getMenu()), label).notifyListeners(SWT.Selection, new Event());
        processEvents();
    }

    /** Selects {@code element} in the Package Explorer and returns the view. */
    private IViewPart select(Object element) throws Exception {
        IViewPart explorer = page.showView(JavaUI.ID_PACKAGES);
        ((ISetSelectionTarget) explorer).selectReveal(new StructuredSelection(element));
        page.activate(explorer);
        processEvents();
        return explorer;
    }

    /** Opens {@code menu} as when the user clicks it, so its contents are filled in. */
    private static Menu show(Menu menu) {
        assertNotNull(menu);
        menu.notifyListeners(SWT.Show, new Event());
        processEvents();
        return menu;
    }

    /** The item of {@code menu} labeled {@code label}, without mnemonics and accelerators. */
    private static MenuItem find(Menu menu, String label) {
        for (MenuItem item : menu.getItems()) {
            if (label(item).equals(label)) {
                return item;
            }
        }
        return fail("no item " + label + " in " + labels(menu));
    }

    private static String label(MenuItem item) {
        return item.getText().replace("&", "").split("\t")[0];
    }

    private static List<String> labels(Menu menu) {
        List<String> labels = new ArrayList<>();
        for (MenuItem item : menu.getItems()) {
            labels.add(label(item));
        }
        return labels;
    }

    /**
     * The refactoring comes first in JDT's typeGroup3, before Generalize
     * Declared Type and Infer Generic Type Arguments (whichever apply); in
     * context menus, "...in Selection..." right after it.
     */
    private static void assertNextTo(Menu refactor, boolean withSelection) {
        List<String> labels = labels(refactor);
        int i = labels.indexOf(LABEL);
        assertEquals("", labels.get(i - 1), labels::toString);
        if (withSelection) {
            assertEquals(SELECTION_LABEL, labels.get(i + 1), labels::toString);
            i++;
        } else {
            assertTrue(!labels.contains(SELECTION_LABEL), labels::toString);
        }
        assertTrue(List.of("Generalize Declared Type...", "Infer Generic Type Arguments...")
                .contains(labels.get(i + 1)), labels::toString);
    }

    /**
     * Runs {@code driver} on the wizard's shell once it opens (the wizard is
     * modal, so the call that opens it returns only when it closes). Closes
     * the shell if {@code driver} fails, and keeps the failure.
     */
    private static void whenWizardOpens(AtomicReference<Throwable> failure, Consumer<Shell> driver) {
        whenDialogOpens(failure, null, driver);
    }

    /**
     * As {@link #whenWizardOpens}, for a shell with the wizard's title other
     * than {@code other} (LTK's status dialog has the wizard's title).
     */
    private static void whenDialogOpens(AtomicReference<Throwable> failure, Shell other, Consumer<Shell> driver) {
        Display display = Display.getCurrent();
        long deadline = System.currentTimeMillis() + 60_000;
        Runnable poll = new Runnable() {
            @Override
            public void run() {
                if (other != null && other.isDisposed()) {
                    return; // the wizard closed without this dialog
                }
                for (Shell shell : display.getShells()) {
                    if (shell != other && shell.isVisible() && TITLE.equals(shell.getText())) {
                        try {
                            driver.accept(shell);
                        } catch (Throwable t) {
                            failure.set(t);
                            if (!shell.isDisposed()) {
                                shell.close();
                            }
                        }
                        return;
                    }
                }
                if (System.currentTimeMillis() < deadline) {
                    display.timerExec(100, this);
                } else {
                    failure.set(new AssertionError("the wizard didn't open"));
                }
            }
        };
        display.timerExec(100, poll);
    }

    /** Presses the button labeled {@code label} in {@code shell}. */
    private static void press(Shell shell, String label) {
        Button button = button(shell, label);
        if (button == null) {
            throw new AssertionError("no button " + label);
        }
        assertTrue(button.isEnabled(), label + " is enabled");
        button.notifyListeners(SWT.Selection, new Event());
        processEvents();
    }

    private static Button button(Composite parent, String label) {
        for (Control c : parent.getChildren()) {
            if (c instanceof Button b && b.getText().replace("&", "").equals(label)) {
                return b;
            }
            if (c instanceof Composite child) {
                Button b = button(child, label);
                if (b != null) {
                    return b;
                }
            }
        }
        return null;
    }

    /** The texts of the visible labels, texts, tables and buttons in {@code parent}, as "button X" for buttons. */
    private static List<String> texts(Composite parent) {
        List<String> texts = new ArrayList<>();
        for (Control c : parent.getChildren()) {
            if (!c.isVisible()) {
                continue;
            }
            if (c instanceof Button b) {
                texts.add("button " + b.getText().replace("&", "") + (b.isEnabled() ? "" : " (disabled)"));
            } else if (c instanceof org.eclipse.swt.widgets.Label l) {
                texts.add(l.getText());
            } else if (c instanceof org.eclipse.swt.custom.CLabel l) {
                texts.add(l.getText());
            } else if (c instanceof org.eclipse.swt.widgets.Text t) {
                texts.add(t.getText());
            } else if (c instanceof org.eclipse.swt.widgets.Table t) {
                for (org.eclipse.swt.widgets.TableItem item : t.getItems()) {
                    texts.add(item.getText());
                }
            } else if (c instanceof Composite child) {
                texts.addAll(texts(child));
            }
        }
        return texts;
    }

    /** The texts of the tree items in {@code parent} (the preview's), expanded or not. */
    private static List<String> treeItems(Composite parent) {
        List<String> texts = new ArrayList<>();
        for (Control c : parent.getChildren()) {
            if (c instanceof Tree tree) {
                for (TreeItem item : tree.getItems()) {
                    collect(item, texts);
                }
            } else if (c instanceof Composite child) {
                texts.addAll(treeItems(child));
            }
        }
        return texts;
    }

    private static void collect(TreeItem item, List<String> texts) {
        texts.add(item.getText());
        for (TreeItem child : item.getItems()) {
            collect(child, texts);
        }
    }

    private static void processEvents() {
        Display display = Display.getCurrent();
        while (display.readAndDispatch()) {
            // keep going
        }
    }

    private static String text(IFile file) throws CoreException, IOException {
        try (InputStream in = file.getContents()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static IJavaProject createProject(String name, Map<String, String> files) throws CoreException {
        IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject(name);
        if (project.exists()) {
            project.delete(true, true, null);
        }
        project.create(null);
        project.open(null);
        IProjectDescription description = project.getDescription();
        description.setNatureIds(new String[] {JavaCore.NATURE_ID});
        project.setDescription(description, null);
        IJavaProject javaProject = JavaCore.create(project);
        IFolder src = project.getFolder("src");
        src.create(true, true, null);
        javaProject.setRawClasspath(new IClasspathEntry[] {JavaCore.newSourceEntry(src.getFullPath()),
                runningJre()}, project.getFolder("bin").getFullPath(), null);
        Map<String, String> options = javaProject.getOptions(false);
        JavaCore.setComplianceOptions("11", options);
        javaProject.setOptions(options);
        for (Map.Entry<String, String> f : files.entrySet()) {
            IFile file = src.getFile(f.getKey());
            if (!file.getParent().exists()) {
                ((IFolder) file.getParent()).create(true, true, null);
            }
            file.create(new ByteArrayInputStream(f.getValue().getBytes(StandardCharsets.UTF_8)), true, null);
            file.setCharset("UTF-8", null);
        }
        return javaProject;
    }

    /**
     * The JRE container entry for the running JDK, registered as the default
     * if there's none (Eclipse 2023-12's test runtime registers no JDK; as
     * the core tests' TestProjects.runningJre).
     */
    private static IClasspathEntry runningJre() throws CoreException {
        if (JavaRuntime.getDefaultVMInstall() == null) {
            org.eclipse.jdt.launching.VMStandin standin = new org.eclipse.jdt.launching.VMStandin(
                    JavaRuntime.getVMInstallType("org.eclipse.jdt.internal.debug.ui.launcher.StandardVMType"),
                    "wildj-tests-running-jdk");
            standin.setName("running JDK");
            standin.setInstallLocation(new java.io.File(System.getProperty("java.home")));
            JavaRuntime.setDefaultVMInstall(standin.convertToRealVM(), null);
        }
        return JavaRuntime.getDefaultJREContainerEntry();
    }
}
