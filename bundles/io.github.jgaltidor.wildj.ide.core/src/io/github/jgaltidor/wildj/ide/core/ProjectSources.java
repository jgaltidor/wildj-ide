package io.github.jgaltidor.wildj.ide.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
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
 * Compilation units of the workspace, as wildj's {@link JdtSources}: the units
 * of one or more projects' source folders, parsed in one {@code createASTs}
 * call with one project's classpath and compiler settings (the
 * <em>parser project</em>), so the analysis sees what that project's build
 * sees.
 *
 * <p>Units come sorted by their workspace path, so results compare run to
 * run. Each unit's file is its location on disk, which is what wildj's edits
 * and problems name; {@link #unit} maps it back. The units are the model's
 * handles: a file open in an editor with unsaved changes is parsed with the
 * editor's text (its primary working copy). {@link #analyzedText} keeps the
 * text each unit had when it was parsed, so edits can be checked against it
 * before they are applied.
 */
public final class ProjectSources implements JdtSources {

    private final IJavaProject parserProject;
    private final Map<Path, ICompilationUnit> units;
    private final Map<Path, String> analyzedText = new HashMap<>();

    private ProjectSources(IJavaProject parserProject, Map<Path, ICompilationUnit> units) {
        this.parserProject = parserProject;
        this.units = units;
    }

    /** The compilation units in {@code project}'s own source folders, parsed with its classpath. */
    public static ProjectSources of(IJavaProject project) throws JavaModelException {
        return of(project, List.of(project));
    }

    /**
     * The compilation units in the source folders of {@code sourceProjects},
     * parsed with {@code parserProject}'s classpath and settings.
     */
    public static ProjectSources of(IJavaProject parserProject, Collection<IJavaProject> sourceProjects)
            throws JavaModelException {
        List<ICompilationUnit> found = new ArrayList<>();
        for (IJavaProject project : sourceProjects) {
            found.addAll(compilationUnits(project));
        }
        found.sort(Comparator.comparing(u -> u.getPath().toString()));
        Map<Path, ICompilationUnit> units = new LinkedHashMap<>();
        for (ICompilationUnit unit : found) {
            units.put(fileOf(unit), unit);
        }
        return new ProjectSources(parserProject, units);
    }

    /** The compilation units in {@code project}'s own source folders. */
    static List<ICompilationUnit> compilationUnits(IJavaProject project) throws JavaModelException {
        List<ICompilationUnit> found = new ArrayList<>();
        for (IPackageFragmentRoot root : project.getPackageFragmentRoots()) {
            if (root.getKind() != IPackageFragmentRoot.K_SOURCE || !project.equals(root.getJavaProject())) {
                continue;
            }
            for (IJavaElement child : root.getChildren()) {
                found.addAll(List.of(((IPackageFragment) child).getCompilationUnits()));
            }
        }
        return found;
    }

    /** The file wildj's edits and problems name for {@code unit}: its location on disk. */
    static Path fileOf(ICompilationUnit unit) {
        IPath location = unit.getResource().getLocation();
        if (location == null) {
            throw new IllegalArgumentException(unit.getPath() + " isn't stored on disk");
        }
        return location.toPath();
    }

    /** The project whose classpath and settings the units are parsed with. */
    public IJavaProject parserProject() {
        return parserProject;
    }

    /** The compilation units by file, in the order {@link #parse} delivers them. */
    public Map<Path, ICompilationUnit> units() {
        return Collections.unmodifiableMap(units);
    }

    /** The compilation unit whose file is {@code file}, or null. */
    public ICompilationUnit unit(Path file) {
        return units.get(file);
    }

    /** The text {@code file}'s unit had when {@link #parse} last parsed it, or null. */
    public String analyzedText(Path file) {
        return analyzedText.get(file);
    }

    @Override
    public int size() {
        return units.size();
    }

    @Override
    public void parse(String[] bindingKeys, Requestor requestor) {
        Map<ICompilationUnit, Path> files = new LinkedHashMap<>();
        units.forEach((file, unit) -> files.put(unit, file));
        analyzedText.clear();
        ASTParser parser = ASTParser.newParser(AST.getJLSLatest());
        parser.setProject(parserProject);
        parser.setResolveBindings(true);
        parser.setBindingsRecovery(true);
        parser.createASTs(files.keySet().toArray(new ICompilationUnit[0]), bindingKeys, new ASTRequestor() {
            @Override
            public void acceptAST(ICompilationUnit source, CompilationUnit ast) {
                Path file = files.get(source);
                try {
                    analyzedText.put(file, source.getSource());
                } catch (JavaModelException e) {
                    // No text to check edits against: Changes refuses to apply them.
                }
                requestor.acceptAST(ast, file);
            }

            @Override
            public void acceptBinding(String bindingKey, IBinding binding) {
                requestor.acceptBinding(bindingKey, binding);
            }
        }, null);
    }
}
