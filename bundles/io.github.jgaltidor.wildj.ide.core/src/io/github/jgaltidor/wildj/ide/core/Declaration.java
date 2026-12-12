package io.github.jgaltidor.wildj.ide.core;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTNode;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.ASTVisitor;
import org.eclipse.jdt.core.dom.AbstractTypeDeclaration;
import org.eclipse.jdt.core.dom.CatchClause;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.EnhancedForStatement;
import org.eclipse.jdt.core.dom.FieldDeclaration;
import org.eclipse.jdt.core.dom.MethodDeclaration;
import org.eclipse.jdt.core.dom.Name;
import org.eclipse.jdt.core.dom.NodeFinder;
import org.eclipse.jdt.core.dom.ParameterizedType;
import org.eclipse.jdt.core.dom.SimpleName;
import org.eclipse.jdt.core.dom.SingleVariableDeclaration;
import org.eclipse.jdt.core.dom.Type;
import org.eclipse.jdt.core.dom.VariableDeclarationExpression;
import org.eclipse.jdt.core.dom.VariableDeclarationFragment;
import org.eclipse.jdt.core.dom.VariableDeclarationStatement;

/**
 * One declaration to generalize, chosen by a position in a file, as the Java
 * editor's caret gives it: a field, a parameter, a local variable or a
 * method's return type, whose written type contains a parameterized type.
 * wildj rewrites it with the declarations its value flows to (its
 * {@code AnalysisOptions.withPosition}).
 *
 * @param unit   the compilation unit
 * @param offset the position wildj selects it by: the variable's name, or the
 *               start of the type (for a return type, and for variables
 *               declared together, which share their type)
 * @param names  the variables' names (several when declared together:
 *               {@code List<T> a, b}), or none for a return type
 * @param member where it is declared, as the user reads it: the enclosing
 *               types' simple names and the method's name
 *               ({@code Shelter.count}), or the types' alone for a field
 *               ({@code Shelter})
 */
public record Declaration(ICompilationUnit unit, int offset, List<String> names, String member) {

    public Declaration {
        names = List.copyOf(names);
    }

    /** True for a method's return type. */
    public boolean isReturnType() {
        return names.isEmpty();
    }

    /**
     * What it is, for messages: {@code `to` in `Shelter.move`}, or
     * {@code the return type of `Shelter.source`}.
     */
    public String describe() {
        if (isReturnType()) {
            return "the return type of `" + member + "`";
        }
        return String.join(", ", names.stream().map(n -> "`" + n + "`").toList()) + " in `" + member + "`";
    }

    /**
     * The declaration at {@code offset} in {@code unit}: on a variable's name
     * (or just after it) or in its type, or in a method's return type; null
     * anywhere else, and for a type with no type arguments (wildj has nothing
     * to generalize there), a lambda's parameters and a resource. Reads the
     * unit's current text, without bindings.
     */
    public static Declaration at(ICompilationUnit unit, int offset) {
        ASTParser parser = ASTParser.newParser(AST.getJLSLatest());
        parser.setSource(unit);
        parser.setResolveBindings(false);
        parser.setFocalPosition(offset);
        CompilationUnit ast = (CompilationUnit) parser.createAST(null);
        ASTNode node = NodeFinder.perform(ast, offset, 0);
        if (node instanceof SimpleName name && (name.getLocationInParent() == VariableDeclarationFragment.NAME_PROPERTY
                || name.getLocationInParent() == SingleVariableDeclaration.NAME_PROPERTY)) {
            ASTNode variable = name.getParent();
            Type type = typeOf(variable);
            return type == null || !hasTypeArguments(type) ? null
                    : new Declaration(unit, name.getStartPosition(), List.of(name.getIdentifier()), member(variable));
        }
        // In a type: the outermost type around the position.
        ASTNode n = node;
        while (n != null && n.getParent() != null
                && (n.getParent() instanceof Type || n instanceof Name && n.getParent() instanceof Name)) {
            n = n.getParent();
        }
        if (!(n instanceof Type type) || !hasTypeArguments(type)) {
            return null;
        }
        ASTNode parent = type.getParent();
        if (type.getLocationInParent() == MethodDeclaration.RETURN_TYPE2_PROPERTY) {
            return new Declaration(unit, type.getStartPosition(), List.of(), member(parent));
        }
        List<String> names = new ArrayList<>();
        if (type.getLocationInParent() == SingleVariableDeclaration.TYPE_PROPERTY && typeOf(parent) == type) {
            names.add(((SingleVariableDeclaration) parent).getName().getIdentifier());
        } else if (type.getLocationInParent() == FieldDeclaration.TYPE_PROPERTY
                || type.getLocationInParent() == VariableDeclarationStatement.TYPE_PROPERTY
                || type.getLocationInParent() == VariableDeclarationExpression.TYPE_PROPERTY) {
            List<?> fragments = parent instanceof FieldDeclaration f ? f.fragments()
                    : parent instanceof VariableDeclarationStatement s ? s.fragments()
                    : ((VariableDeclarationExpression) parent).fragments();
            for (Object o : fragments) {
                names.add(((VariableDeclarationFragment) o).getName().getIdentifier());
            }
        }
        return names.isEmpty() ? null : new Declaration(unit, type.getStartPosition(), names, member(parent));
    }

    /**
     * The written type of a variable wildj takes as a declaration: a field, a
     * method's or constructor's parameter, a local variable (also in a
     * {@code for}, an enhanced {@code for} or a {@code catch}); else null.
     */
    private static Type typeOf(ASTNode variable) {
        ASTNode parent = variable.getParent();
        if (variable instanceof SingleVariableDeclaration d && (parent instanceof MethodDeclaration
                || parent instanceof CatchClause || parent instanceof EnhancedForStatement)) {
            return d.getType();
        } else if (variable instanceof VariableDeclarationFragment) {
            if (parent instanceof FieldDeclaration f) {
                return f.getType();
            } else if (parent instanceof VariableDeclarationStatement s) {
                return s.getType();
            } else if (parent instanceof VariableDeclarationExpression e) {
                return e.getType();
            }
        }
        return null;
    }

    private static boolean hasTypeArguments(Type type) {
        boolean[] found = {false};
        type.accept(new ASTVisitor() {
            @Override
            public boolean visit(ParameterizedType node) {
                found[0] = true;
                return false;
            }
        });
        return found[0];
    }

    /**
     * {@code Outer.Inner.method}, or {@code Outer.Inner} for a field or an
     * initializer. A member of an anonymous class is named by the member
     * around the class; a local class by the method around it too
     * ({@code Outer.run.Local.method}).
     */
    private static String member(ASTNode node) {
        String method = null;
        List<String> names = new ArrayList<>();
        boolean inLocalClass = false;
        for (ASTNode n = node; n != null; n = n.getParent()) {
            if (n instanceof MethodDeclaration m) {
                if (method == null && names.isEmpty()) {
                    method = m.getName().getIdentifier();
                } else if (inLocalClass) {
                    names.add(0, m.getName().getIdentifier());
                    inLocalClass = false;
                }
            } else if (n instanceof AbstractTypeDeclaration t) {
                names.add(0, t.getName().getIdentifier());
                inLocalClass = t.isLocalTypeDeclaration();
            } else if (n.getNodeType() == ASTNode.ANONYMOUS_CLASS_DECLARATION && names.isEmpty()) {
                method = null; // a member of an anonymous class: name the member around the class
            }
        }
        String type = String.join(".", names);
        return method == null ? type : type + "." + method;
    }
}
