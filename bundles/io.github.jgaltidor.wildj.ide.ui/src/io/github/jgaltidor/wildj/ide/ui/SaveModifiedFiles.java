package io.github.jgaltidor.wildj.ide.ui;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.Adapters;
import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;

import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/**
 * Before the wizard opens, offers to save the editors with unsaved changes
 * to Java files the analysis reads: those of the selection's project and of
 * the workspace projects that depend on it. The analysis reads an open
 * editor's text, saved or not, so without saving, its results can differ
 * from the files on disk (wildj-ide issue #12).
 */
final class SaveModifiedFiles {

    private SaveModifiedFiles() {
    }

    /** An editor with unsaved changes, and its page. */
    record Dirty(IWorkbenchPage page, IEditorPart editor, IFile file) {
    }

    /**
     * Asks to save the modified Java editors the analysis of {@code elements}
     * reads, and saves them: true to go on (nothing to save, or saved), false
     * if the user canceled or a save failed.
     */
    static boolean ask(Shell shell, List<IJavaElement> elements) {
        List<Dirty> dirty = dirtyEditors(elements);
        if (dirty.isEmpty()) {
            return true;
        }
        StringBuilder message = new StringBuilder("These files have unsaved changes:\n");
        for (Dirty d : dirty) {
            message.append("    ").append(d.file().getName()).append(" (").append(d.file().getProject().getName())
                    .append(")\n");
        }
        message.append("\nSave them before the analysis, so that it reads the same text as the files on disk?");
        MessageDialog dialog = new MessageDialog(shell, GeneralizeTypesWizard.TITLE, null, message.toString(),
                MessageDialog.QUESTION, 0, "Save", "Cancel");
        if (dialog.open() != 0) {
            return false;
        }
        for (Dirty d : dirty) {
            if (!d.page().saveEditor(d.editor(), false) || d.editor().isDirty()) {
                return false;
            }
        }
        return true;
    }

    /** The editors with unsaved changes to Java files the analysis of {@code elements} reads. */
    static List<Dirty> dirtyEditors(List<IJavaElement> elements) {
        if (elements.isEmpty() || elements.get(0).getJavaProject() == null) {
            return List.of();
        }
        IJavaProject project = elements.get(0).getJavaProject();
        Set<IProject> read = new LinkedHashSet<>();
        read.add(project.getProject());
        try {
            for (IJavaProject dependent : WorkspaceAnalysis.dependents(project)) {
                read.add(dependent.getProject());
            }
        } catch (JavaModelException e) {
            // the selection's project alone
        }
        List<Dirty> dirty = new ArrayList<>();
        for (IWorkbenchWindow window : PlatformUI.getWorkbench().getWorkbenchWindows()) {
            for (IWorkbenchPage page : window.getPages()) {
                for (IEditorPart editor : page.getDirtyEditors()) {
                    IFile file = Adapters.adapt(editor.getEditorInput(), IFile.class);
                    if (file != null && "java".equals(file.getFileExtension()) && read.contains(file.getProject())
                            && dirty.stream().noneMatch(d -> d.editor() == editor)) {
                        dirty.add(new Dirty(page, editor, file));
                    }
                }
            }
        }
        return dirty;
    }
}
