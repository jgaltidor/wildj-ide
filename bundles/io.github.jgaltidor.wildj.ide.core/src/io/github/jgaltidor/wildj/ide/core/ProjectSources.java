package io.github.jgaltidor.wildj.ide.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.core.runtime.IPath;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.IPackageFragment;
import org.eclipse.jdt.core.IPackageFragmentRoot;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.ASTRequestor;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.IBinding;

import io.github.jgaltidor.wildj.jdt.JdtSources;

/**
 * The compilation units of a Java project's source folders, as wildj's
 * {@link JdtSources}: parsed in one {@code createASTs} call with the project's
 * classpath and compiler settings, so the analysis sees what the project's
 * build sees.
 *
 * <p>Units come sorted by their workspace path, so results compare run to
 * run. Each unit's file is its location on disk, which is what wildj's edits
 * and problems name; {@link #unit} maps it back.
 *
 * <p>Phase 1: one project's own units. They are the model's handles, which
 * read an open editor's unsaved text (its primary working copy). Dependent
 * projects and a test of unsaved editors come with the adapter (Phase 2,
 * {@code docs/roadmap.md}).
 */
public final class ProjectSources implements JdtSources {

    private final IJavaProject project;
    private final Map<Path, ICompilationUnit> units;

    private ProjectSources(IJavaProject project, Map<Path, ICompilationUnit> units) {
        this.project = project;
        this.units = units;
    }

    /** The compilation units in {@code project}'s own source folders. */
    public static ProjectSources of(IJavaProject project) throws JavaModelException {
        List<ICompilationUnit> found = new ArrayList<>();
        for (IPackageFragmentRoot root : project.getPackageFragmentRoots()) {
            if (root.getKind() != IPackageFragmentRoot.K_SOURCE || !project.equals(root.getJavaProject())) {
                continue;
            }
            for (IJavaElement child : root.getChildren()) {
                found.addAll(List.of(((IPackageFragment) child).getCompilationUnits()));
            }
        }
        found.sort(Comparator.comparing(u -> u.getPath().toString()));
        Map<Path, ICompilationUnit> units = new LinkedHashMap<>();
        for (ICompilationUnit unit : found) {
            units.put(fileOf(unit), unit);
        }
        return new ProjectSources(project, units);
    }

    private static Path fileOf(ICompilationUnit unit) {
        IPath location = unit.getResource().getLocation();
        if (location == null) {
            throw new IllegalArgumentException(unit.getPath() + " isn't stored on disk");
        }
        return location.toPath();
    }

    /** The project whose compilation units these are. */
    public IJavaProject project() {
        return project;
    }

    /** The compilation units by file, in the order {@link #parse} delivers them. */
    public Map<Path, ICompilationUnit> units() {
        return Collections.unmodifiableMap(units);
    }

    /** The compilation unit whose file is {@code file}, or null. */
    public ICompilationUnit unit(Path file) {
        return units.get(file);
    }

    @Override
    public int size() {
        return units.size();
    }

    @Override
    public void parse(String[] bindingKeys, Requestor requestor) {
        Map<ICompilationUnit, Path> files = new LinkedHashMap<>();
        units.forEach((file, unit) -> files.put(unit, file));
        ASTParser parser = ASTParser.newParser(AST.getJLSLatest());
        parser.setProject(project);
        parser.setResolveBindings(true);
        parser.setBindingsRecovery(true);
        parser.createASTs(files.keySet().toArray(new ICompilationUnit[0]), bindingKeys, new ASTRequestor() {
            @Override
            public void acceptAST(ICompilationUnit source, CompilationUnit ast) {
                requestor.acceptAST(ast, files.get(source));
            }

            @Override
            public void acceptBinding(String bindingKey, IBinding binding) {
                requestor.acceptBinding(bindingKey, binding);
            }
        }, null);
    }
}
