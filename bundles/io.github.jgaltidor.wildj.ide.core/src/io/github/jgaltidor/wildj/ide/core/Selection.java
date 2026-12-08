package io.github.jgaltidor.wildj.ide.core;

import java.util.List;
import java.util.TreeSet;

import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IField;
import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.IMember;
import org.eclipse.jdt.core.IMethod;
import org.eclipse.jdt.core.IPackageFragment;
import org.eclipse.jdt.core.IPackageFragmentRoot;
import org.eclipse.jdt.core.IType;
import org.eclipse.jdt.core.JavaModelException;

/**
 * What to generalize: a Java project, or declarations in it, as wildj's
 * {@code only} names ({@code io.github.jgaltidor.wildj.api.DeclarationFilter}).
 *
 * <p>Each selected element becomes names wildj selects declarations by: a
 * project, everything (no names); a source folder, package or file, its
 * top-level types (a package doesn't include its subpackages, as in Eclipse);
 * a type, itself with its members and nested types; a method, every method
 * of that name in its type (wildj selects all overloads); a field, itself; a
 * constructor or initializer, its whole type (wildj selects them through
 * their type). Members of local and anonymous classes select the named member
 * around them. wildj also rewrites the declarations a selected one reaches,
 * which can be outside the selection.
 *
 * <p>In the Java editor, a caret on a declaration ({@link Declaration#at})
 * selects that declaration alone, by its position, with the declarations its
 * value flows to.
 *
 * @param project     the project the elements are in
 * @param only        the names to rewrite; empty for the whole project, or
 *                    for a declaration
 * @param empty       true if the selection has no declarations (a package with
 *                    no types, for example): nothing to rewrite
 * @param declaration the one declaration to rewrite, or null
 */
public record Selection(IJavaProject project, List<String> only, boolean empty, Declaration declaration) {

    public Selection {
        only = List.copyOf(only);
    }

    /** A selection by names. */
    public Selection(IJavaProject project, List<String> only, boolean empty) {
        this(project, only, empty, null);
    }

    /** The whole project. */
    public static Selection of(IJavaProject project) {
        return new Selection(project, List.of(), false);
    }

    /**
     * The elements selected in the Java editor, with its caret: the declaration
     * at the caret if there is one ({@link Declaration#at}), else
     * {@link #of(List)}. {@code caret} is ignored (-1: none) unless there is
     * one element, in a compilation unit.
     */
    public static Selection of(List<? extends IJavaElement> elements, int caret) throws JavaModelException {
        if (caret >= 0 && elements.size() == 1) {
            ICompilationUnit unit = elements.get(0) instanceof ICompilationUnit u ? u
                    : elements.get(0) instanceof IMember m ? m.getCompilationUnit() : null;
            Declaration d = unit == null ? null : Declaration.at(unit, caret);
            if (d != null) {
                return new Selection(unit.getJavaProject(), List.of(), false, d);
            }
        }
        return of(elements);
    }

    /**
     * The selected elements, all in one Java project.
     *
     * @throws IllegalArgumentException if there are none, if they are in
     *                                  several projects, or if one is not
     *                                  in a project's sources
     */
    public static Selection of(List<? extends IJavaElement> elements) throws JavaModelException {
        if (elements.isEmpty()) {
            throw new IllegalArgumentException("nothing is selected");
        }
        IJavaProject project = elements.get(0).getJavaProject();
        TreeSet<String> names = new TreeSet<>();
        for (IJavaElement element : elements) {
            if (!project.equals(element.getJavaProject())) {
                throw new IllegalArgumentException("the selection is in several projects: "
                        + project.getElementName() + " and " + element.getJavaProject().getElementName());
            }
            if (element instanceof IJavaProject) {
                return of(project);
            }
            names.addAll(names(element));
        }
        return new Selection(project, List.copyOf(names), names.isEmpty());
    }

    private static List<String> names(IJavaElement element) throws JavaModelException {
        TreeSet<String> names = new TreeSet<>();
        if (element instanceof IPackageFragmentRoot root) {
            requireSource(root.getKind() == IPackageFragmentRoot.K_SOURCE, element);
            for (IJavaElement child : root.getChildren()) {
                names.addAll(names(child));
            }
        } else if (element instanceof IPackageFragment pkg) {
            requireSource(pkg.getKind() == IPackageFragmentRoot.K_SOURCE, element);
            for (ICompilationUnit unit : pkg.getCompilationUnits()) {
                names.addAll(names(unit));
            }
        } else if (element instanceof ICompilationUnit unit) {
            for (IType type : unit.getTypes()) {
                names.add(type.getFullyQualifiedName('.'));
            }
        } else if (element instanceof IMember member) {
            requireSource(member.getCompilationUnit() != null, element);
            names.add(name(member));
        } else {
            throw new IllegalArgumentException(element.getElementName()
                    + " isn't a project, source folder, package, file, type or member");
        }
        return List.copyOf(names);
    }

    private static void requireSource(boolean isSource, IJavaElement element) {
        if (!isSource) {
            throw new IllegalArgumentException(element.getElementName() + " isn't in a project's sources");
        }
    }

    /**
     * The name wildj selects {@code member} by, and every declaration in it:
     * a type's qualified name; a method's or field's type and name; a
     * constructor's or initializer's type. A member of a local or anonymous
     * class is named by the named member around the class.
     */
    static String name(IMember member) throws JavaModelException {
        IMember named = member;
        for (IJavaElement e = member; e != null; e = e.getParent()) {
            if (e instanceof IType t && (t.isAnonymous() || t.isLocal())) {
                named = (IMember) t.getParent();
            }
        }
        if (named != member) {
            return name(named);
        }
        if (member instanceof IType type) {
            return type.getFullyQualifiedName('.');
        } else if (member instanceof IMethod method && method.isConstructor()) {
            return method.getDeclaringType().getFullyQualifiedName('.');
        } else if (member instanceof IMethod method) {
            return method.getDeclaringType().getFullyQualifiedName('.') + "." + method.getElementName();
        } else if (member instanceof IField field) {
            return field.getDeclaringType().getFullyQualifiedName('.') + "." + field.getElementName();
        }
        return member.getDeclaringType().getFullyQualifiedName('.');
    }
}
