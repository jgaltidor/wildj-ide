package io.github.jgaltidor.wildj.ide.ui;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.Adapters;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.IMember;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.jdt.ui.JavaUI;
import org.eclipse.jface.text.ITextSelection;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IWorkbenchPart;

/** The Java elements the user selected, in a view or in a Java editor. */
final class SelectedElements {

    private SelectedElements() {
    }

    /**
     * The Java elements of {@code selection} in {@code part}: in a view, each
     * selected element that is or adapts to a Java element (a Java project
     * selected as a resource included); in a Java editor, the member around
     * the caret, or the file if the caret is outside any member. Other
     * elements are left out.
     */
    static List<IJavaElement> of(IWorkbenchPart part, ISelection selection) throws JavaModelException {
        List<IJavaElement> elements = new ArrayList<>();
        if (selection instanceof IStructuredSelection structured && !structured.isEmpty()) {
            for (Object o : structured) {
                IJavaElement e = javaElement(o);
                if (e != null) {
                    elements.add(e);
                }
            }
        } else if (selection instanceof ITextSelection text && part instanceof IEditorPart editor) {
            IJavaElement e = atCaret(editor, text.getOffset());
            if (e != null) {
                elements.add(e);
            }
        }
        return elements;
    }

    /**
     * The Java projects of {@link #of}'s elements, each once, in the order of
     * the selection: what "Generalize Types in Project with Wildcards..." analyzes.
     */
    static List<IJavaElement> projects(IWorkbenchPart part, ISelection selection) throws JavaModelException {
        LinkedHashSet<IJavaElement> projects = new LinkedHashSet<>();
        for (IJavaElement e : of(part, selection)) {
            if (e.getJavaProject() != null) {
                projects.add(e.getJavaProject());
            }
        }
        return new ArrayList<>(projects);
    }

    /**
     * The Java editor's caret, for {@code selection} in {@code part}: the
     * offset of a text selection in an editor, else -1. With text selected,
     * its start.
     */
    static int caret(IWorkbenchPart part, ISelection selection) {
        return selection instanceof ITextSelection text && part instanceof IEditorPart ? text.getOffset() : -1;
    }

    private static IJavaElement javaElement(Object o) {
        IJavaElement e = Adapters.adapt(o, IJavaElement.class);
        if (e != null) {
            return e;
        }
        IResource resource = Adapters.adapt(o, IResource.class);
        if (resource instanceof IProject project) {
            return project.isOpen() && JavaCore.create(project).exists() ? JavaCore.create(project) : null;
        }
        return resource == null ? null : JavaCore.create(resource);
    }

    private static IJavaElement atCaret(IEditorPart editor, int offset) throws JavaModelException {
        if (!(JavaUI.getEditorInputJavaElement(editor.getEditorInput()) instanceof ICompilationUnit unit)) {
            return null;
        }
        if (unit.isWorkingCopy()) {
            unit.reconcile(ICompilationUnit.NO_AST, false, null, null);
        }
        return unit.getElementAt(offset) instanceof IMember member ? member : unit;
    }
}
