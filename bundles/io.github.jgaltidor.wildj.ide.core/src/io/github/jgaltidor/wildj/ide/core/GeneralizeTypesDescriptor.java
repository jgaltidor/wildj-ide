package io.github.jgaltidor.wildj.ide.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.IMember;
import org.eclipse.jdt.core.IMethod;
import org.eclipse.jdt.core.IPackageFragment;
import org.eclipse.jdt.core.IType;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.ltk.core.refactoring.Refactoring;
import org.eclipse.ltk.core.refactoring.RefactoringDescriptor;
import org.eclipse.ltk.core.refactoring.RefactoringStatus;

/**
 * "Generalize Types with Wildcards" as the refactoring history records it,
 * to show it and to run it again (for example from a refactoring script).
 *
 * <p>Its arguments: {@code element1}, {@code element2}, ... are the selected
 * elements' JDT handle identifiers ({@link IJavaElement#getHandleIdentifier}),
 * and {@code bodies} is {@code true} or {@code false}. For one declaration
 * selected in the Java editor, {@code caret} is the caret's offset in the
 * element's file and {@code declaration} the declaration it selected
 * ({@link Declaration#describe}): run again, the caret must still select it.
 */
public final class GeneralizeTypesDescriptor extends RefactoringDescriptor {

    static final String ELEMENT = "element";
    static final String BODIES = "bodies";
    static final String CARET = "caret";
    static final String DECLARATION = "declaration";

    private final Map<String, String> arguments;

    /** Why the arguments can't be run again, or null. */
    private final String invalid;

    /**
     * A descriptor as the refactoring history reads it back. Arguments it
     * can't run again (no element, or one this refactoring doesn't take, as
     * from a later version) are kept, to show the entry, and
     * {@link #createRefactoring} refuses them with a fatal error.
     */
    public GeneralizeTypesDescriptor(String project, String description, String comment,
            Map<String, String> arguments, int flags) {
        super(GeneralizeTypesRefactoring.ID, project, description, comment, flags);
        this.arguments = Collections.unmodifiableMap(new TreeMap<>(arguments));
        String why = this.arguments.containsKey(ELEMENT + 1) ? null : "it has no " + ELEMENT + "1 argument";
        for (String key : this.arguments.keySet()) {
            if (why == null && !key.equals(BODIES) && !key.equals(CARET) && !key.equals(DECLARATION)
                    && !key.matches(ELEMENT + "[1-9][0-9]*")) {
                why = "it has an argument this version doesn't take, " + key;
            }
        }
        this.invalid = why;
    }

    /** The descriptor of {@code refactoring}, whose selection was accepted. */
    static GeneralizeTypesDescriptor of(GeneralizeTypesRefactoring refactoring) {
        Map<String, String> arguments = new TreeMap<>();
        List<IJavaElement> elements = refactoring.elements();
        for (int i = 0; i < elements.size(); i++) {
            arguments.put(ELEMENT + (i + 1), elements.get(i).getHandleIdentifier());
        }
        arguments.put(BODIES, Boolean.toString(refactoring.bodies()));
        String project = refactoring.selection().project().getElementName();
        Declaration declaration = refactoring.selection().declaration();
        if (declaration != null) {
            arguments.put(CARET, Integer.toString(refactoring.caret()));
            arguments.put(DECLARATION, declaration.describe());
            String what = declaration.describe() + " of '" + declaration.unit().getElementName() + "'";
            return new GeneralizeTypesDescriptor(project, "Generalize with wildcards " + what,
                    "Generalize with wildcards " + what + ", and the declarations its value flows to\n"
                            + "Analyze method bodies: " + (refactoring.bodies() ? "yes" : "no"),
                    arguments, STRUCTURAL_CHANGE | MULTI_CHANGE);
        }
        String what = elements.size() == 1 ? "'" + label(elements.get(0)) + "'"
                : elements.size() + " elements of '" + project + "'";
        StringBuilder comment = new StringBuilder("Generalize types with wildcards in:");
        for (IJavaElement e : elements) {
            comment.append("\n- ").append(label(e));
        }
        comment.append("\nAnalyze method bodies: ").append(refactoring.bodies() ? "yes" : "no");
        return new GeneralizeTypesDescriptor(project, "Generalize types with wildcards in " + what,
                comment.toString(), arguments, STRUCTURAL_CHANGE | MULTI_CHANGE);
    }

    /** A type's qualified name, a member's type and name, else the element's name. */
    static String label(IJavaElement e) {
        if (e instanceof IType t) {
            return t.getFullyQualifiedName('.');
        } else if (e instanceof IMethod m) {
            return label(m.getDeclaringType()) + "." + m.getElementName() + "()";
        } else if (e instanceof IMember m && m.getDeclaringType() != null) {
            return label(m.getDeclaringType()) + "." + m.getElementName();
        } else if (e instanceof IPackageFragment p && p.isDefaultPackage()) {
            return "(default package)";
        }
        return e.getElementName();
    }

    /** The arguments, as the refactoring history stores them. */
    public Map<String, String> arguments() {
        return arguments;
    }

    /**
     * The refactoring this descriptor records, with the same elements and
     * options; null, with a fatal error in {@code status}, if its arguments
     * can't be run again or an element no longer exists.
     */
    @Override
    public Refactoring createRefactoring(RefactoringStatus status) {
        if (invalid != null) {
            status.addFatalError("This " + Changes.NAME + " entry of the refactoring history can't be run again: "
                    + invalid + ". It may come from a later version of the plugin.");
            return null;
        }
        List<IJavaElement> elements = new ArrayList<>();
        for (int i = 1; arguments.containsKey(ELEMENT + i); i++) {
            IJavaElement e = JavaCore.create(arguments.get(ELEMENT + i));
            if (e == null || !e.exists()) {
                status.addFatalError("An element this refactoring changed no longer exists: "
                        + arguments.get(ELEMENT + i));
                return null;
            }
            elements.add(e);
        }
        GeneralizeTypesRefactoring refactoring;
        if (arguments.containsKey(CARET)) {
            int caret;
            try {
                caret = Integer.parseInt(arguments.get(CARET));
            } catch (NumberFormatException e) {
                status.addFatalError("The caret argument isn't an offset: " + arguments.get(CARET));
                return null;
            }
            refactoring = new GeneralizeTypesRefactoring(elements, caret);
            refactoring.expectDeclaration(arguments.get(DECLARATION));
        } else {
            refactoring = new GeneralizeTypesRefactoring(elements);
        }
        refactoring.setBodies(Boolean.parseBoolean(arguments.get(BODIES)));
        return refactoring;
    }
}
