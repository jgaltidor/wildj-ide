package io.github.jgaltidor.wildj.ide.core;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.OperationCanceledException;
import org.eclipse.core.runtime.SubMonitor;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.IMember;
import org.eclipse.jdt.core.IType;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.JavaModelException;

import io.github.jgaltidor.wildj.api.AnalysisCanceledException;
import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.api.Analyzer.RewriteResult;
import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.api.Problem;
import io.github.jgaltidor.wildj.api.Progress;
import io.github.jgaltidor.wildj.api.SelectedDeclaration;
import io.github.jgaltidor.wildj.api.SourcePosition;
import io.github.jgaltidor.wildj.jdt.JdtAnalyzer;

/**
 * Runs wildj on a selection, covering every workspace project that can use
 * the code it rewrites.
 *
 * <p>Rewriting a declaration of project A can break a project B that depends
 * on A, so B's uses must be part of the analysis. wildj compares bindings,
 * which only one {@code createASTs} call shares, and projects B and C that both
 * depend on A but not on each other have no classpath that sees all three.
 * So the analysis runs in <em>batches</em> (decided in {@code docs/roadmap.md},
 * "Open", 1): one for A, with A's classpath, and one for each project P that
 * depends on A, directly or not, with P's classpath and the sources of P, A
 * and the projects between them.
 *
 * <p>The batches must agree. Each batch's edits are sound for what it sees,
 * but an edit kept from one batch may need another edit of that batch (a
 * declaration a selected one reaches, perhaps in another project), so the
 * edits can't just be intersected. Instead, wherever batches that see the
 * same file disagree on an edit there, the declaration around the edit is
 * excluded ({@code exclude}) and every batch runs again, until they agree.
 * Exclusions only take rewrites away, and every batch sees the same
 * exclusions, so this ends; then each batch's edits are exactly the union's
 * edits in the files it sees, and the union is the result.
 *
 * <p>Then Eclipse's compiler must accept the result ({@link EcjCheck};
 * {@code docs/roadmap.md}, "Open", 6). wildj checks rewrites with javac, and
 * ECJ rejects some valid code javac accepts. Each batch's sources are compiled
 * with the edits applied, and every error that wasn't there before excludes
 * the member around it, as a disagreement does; then everything runs again.
 * If an exclusion doesn't help (the names were already excluded), every edit
 * is given up.
 */
public final class WorkspaceAnalysis {

    /**
     * The edits, the compile errors seen, and how the analysis went.
     *
     * @param edits    the edits, in file order, then offset order
     * @param problems the compile errors any batch saw, without duplicates
     * @param sources  the sources of every batch's files, to map edits back
     *                 to compilation units and to the text analyzed
     * @param projects the projects analyzed: the selection's, then the
     *                 projects that depend on it
     * @param excluded  the declarations excluded because batches disagreed
     *                  or because ECJ rejected the edits around them
     * @param rounds    how many times the batches ran
     * @param ecjErrors the errors Eclipse's compiler reported in edited code
     *                  that wildj's edits had before the exclusions (an
     *                  earlier round's): the reason for some exclusions
     * @param gaveUp    true if no edit is kept because an exclusion didn't
     *                  help (the analysis couldn't be made safe otherwise)
     * @param selected  for a selection by declaration, what wildj selected at
     *                  its position (several variables declared together), with
     *                  why it can't be generalized if any batch says so; else
     *                  empty
     * @param closed    the names of the closed projects that require one of
     *                  {@code projects} ({@link #closedDependents}), sorted:
     *                  they aren't analyzed
     */
    public record Result(List<Edit> edits, List<Problem> problems, Map<Path, ProjectSources> sources,
            List<IJavaProject> projects, List<String> excluded, int rounds, List<Problem> ecjErrors,
            boolean gaveUp, List<SelectedDeclaration> selected, List<String> closed) {

        public Result {
            edits = List.copyOf(edits);
            problems = List.copyOf(problems);
            sources = Map.copyOf(sources);
            projects = List.copyOf(projects);
            excluded = List.copyOf(excluded);
            ecjErrors = List.copyOf(ecjErrors);
            selected = List.copyOf(selected);
            closed = List.copyOf(closed);
        }

        /** The compilation unit an edit's or problem's file comes from, or null. */
        public ICompilationUnit unit(Path file) {
            ProjectSources s = sources.get(file);
            return s == null ? null : s.unit(file);
        }
    }

    /**
     * The analysis run on each batch: wildj's ({@link #WILDJ}), or, in tests,
     * one that makes edits wildj no longer makes, such as a rewrite Eclipse's
     * compiler rejects, to check what the plugin does with them.
     */
    @FunctionalInterface
    public interface Rewriter {
        RewriteResult rewrite(ProjectSources batch, AnalysisOptions options, Progress progress);
    }

    /** wildj's analysis. */
    public static final Rewriter WILDJ = new JdtAnalyzer()::rewrite;

    /** An edit as batches are compared on it: its place and its new text. */
    private record Key(Path file, int offset, int length, String replacement) {
        static Key of(Edit e) {
            return new Key(e.file(), e.offset(), e.length(), e.replacement());
        }
    }

    private WorkspaceAnalysis() {
    }

    /**
     * The edits wildj would make for {@code selection}, in its project and in
     * the projects that depend on it; nothing is changed.
     *
     * @param bodies  also analyze method bodies (wildj's {@code --bodies})
     * @param monitor progress and cancellation; may be null
     * @throws OperationCanceledException if {@code monitor} is canceled
     */
    public static Result rewrite(Selection selection, boolean bodies, IProgressMonitor monitor)
            throws CoreException {
        return rewrite(selection, bodies, monitor, WILDJ);
    }

    /**
     * {@link #rewrite(Selection, boolean, IProgressMonitor)} with
     * {@code rewriter} as the analysis of each batch.
     */
    public static Result rewrite(Selection selection, boolean bodies, IProgressMonitor monitor, Rewriter rewriter)
            throws CoreException {
        SubMonitor progress = SubMonitor.convert(monitor, "Generalizing types with wildcards", 100);
        IJavaProject project = selection.project();
        List<IJavaProject> dependents = dependents(project);
        List<IJavaProject> projects = new ArrayList<>();
        projects.add(project);
        projects.addAll(dependents);
        if (selection.empty()) {
            return new Result(List.of(), List.of(), Map.of(), projects, List.of(), 0, List.of(), false, List.of(),
                    closedDependents(projects));
        }

        List<ProjectSources> batches = new ArrayList<>();
        batches.add(ProjectSources.of(project));
        for (IJavaProject dependent : dependents) {
            batches.add(ProjectSources.of(dependent, between(project, dependent)));
        }

        TreeSet<String> excluded = new TreeSet<>();
        Set<Problem> ecjErrors = new LinkedHashSet<>();
        Map<ProjectSources, List<EcjCheck.Error>> before = new HashMap<>();
        for (int round = 1;; round++) {
            progress.setWorkRemaining(batches.size() * 20 + 10);
            List<RewriteResult> results = new ArrayList<>();
            for (ProjectSources batch : batches) {
                progress.subTask(batch.parserProject().getElementName());
                AnalysisOptions options = AnalysisOptions.DEFAULT.withBodies(bodies);
                options = selection.declaration() == null
                        ? options.withSelection(selection.only(), List.copyOf(excluded))
                        : options.withPosition(new SourcePosition(ProjectSources.fileOf(selection.declaration().unit()),
                                selection.declaration().offset()), List.copyOf(excluded));
                try {
                    results.add(rewriter.rewrite(batch, options, new MonitorProgress(progress.split(10))));
                } catch (AnalysisCanceledException e) {
                    throw new OperationCanceledException();
                }
            }
            Set<String> names = new TreeSet<>();
            Set<Key> disagreements = disagreements(batches, results);
            for (Key k : disagreements) {
                names.add(declarationAt(sourcesOf(batches, k.file()).unit(k.file()), k.offset()));
            }
            if (disagreements.isEmpty()) {
                Result agreed = result(batches, results, projects, excluded, round, ecjErrors);
                List<EcjCheck.Error> added = new ArrayList<>();
                for (ProjectSources batch : batches) {
                    progress.subTask("Checking " + batch.parserProject().getElementName()
                            + " with Eclipse's compiler");
                    if (agreed.edits().stream().noneMatch(e -> batch.unit(e.file()) != null)) {
                        progress.worked(10);
                        continue;
                    }
                    if (!before.containsKey(batch)) {
                        before.put(batch, EcjCheck.errors(batch, progress.split(5)));
                    }
                    added.addAll(EcjCheck.added(before.get(batch),
                            EcjCheck.errors(batch, agreed.edits(), progress.split(5))));
                }
                if (added.isEmpty()) {
                    return agreed;
                }
                for (EcjCheck.Error e : added) {
                    ecjErrors.add(new Problem(e.file(), e.line(), e.message()));
                    names.add(declarationAt(sourcesOf(batches, e.file()).unit(e.file()), e.offset()));
                }
            }
            if (!excluded.addAll(names)) {
                // No progress: a name doesn't select the declarations as wildj
                // names them. Give up every edit rather than risk an unsound one.
                return new Result(List.of(), problems(results), sources(batches), projects,
                        List.copyOf(excluded), round, List.copyOf(ecjErrors), true, selected(results),
                        closedDependents(projects));
            }
        }
    }

    /** The edits some batch makes in a file that another batch sees, and doesn't make. */
    private static Set<Key> disagreements(List<ProjectSources> batches, List<RewriteResult> results) {
        List<Set<Key>> keys = new ArrayList<>();
        for (RewriteResult r : results) {
            Set<Key> k = new LinkedHashSet<>();
            r.edits().forEach(e -> k.add(Key.of(e)));
            keys.add(k);
        }
        Set<Key> disagreements = new LinkedHashSet<>();
        for (int i = 0; i < batches.size(); i++) {
            for (Key k : keys.get(i)) {
                for (int j = 0; j < batches.size(); j++) {
                    if (batches.get(j).unit(k.file()) != null && !keys.get(j).contains(k)) {
                        disagreements.add(k);
                    }
                }
            }
        }
        return disagreements;
    }

    private static Result result(List<ProjectSources> batches, List<RewriteResult> results,
            List<IJavaProject> projects, Set<String> excluded, int rounds, Set<Problem> ecjErrors) {
        Map<Key, Edit> edits = new LinkedHashMap<>();
        for (RewriteResult r : results) {
            r.edits().forEach(e -> edits.putIfAbsent(Key.of(e), e));
        }
        List<Edit> sorted = new ArrayList<>(edits.values());
        sorted.sort(Comparator.comparing((Edit e) -> e.file().toString()).thenComparingInt(Edit::offset));
        return new Result(sorted, problems(results), sources(batches), projects, List.copyOf(excluded), rounds,
                List.copyOf(ecjErrors), false, selected(results), closedDependents(projects));
    }

    /**
     * What the batches selected at the position, each declaration once, with
     * the first reason a batch gives for not generalizing it.
     */
    private static List<SelectedDeclaration> selected(List<RewriteResult> results) {
        Map<String, SelectedDeclaration> byId = new LinkedHashMap<>();
        for (RewriteResult r : results) {
            for (SelectedDeclaration s : r.selected()) {
                byId.merge(s.id(), s, (a, b) -> a.rewritable() ? b : a);
            }
        }
        return List.copyOf(byId.values());
    }

    private static List<Problem> problems(List<RewriteResult> results) {
        Set<Problem> problems = new LinkedHashSet<>();
        results.forEach(r -> problems.addAll(r.problems()));
        return List.copyOf(problems);
    }

    /** For each file, the first batch that sees it. */
    private static Map<Path, ProjectSources> sources(List<ProjectSources> batches) {
        Map<Path, ProjectSources> sources = new HashMap<>();
        for (ProjectSources b : batches) {
            b.units().keySet().forEach(f -> sources.putIfAbsent(f, b));
        }
        return sources;
    }

    private static ProjectSources sourcesOf(List<ProjectSources> batches, Path file) {
        return batches.stream().filter(b -> b.unit(file) != null).findFirst().orElseThrow();
    }

    /**
     * The name wildj excludes the declaration at {@code offset} by: the
     * member around it ({@link Selection#name}), or, outside any member, the
     * file's top-level types.
     */
    static String declarationAt(ICompilationUnit unit, int offset) throws JavaModelException {
        IJavaElement element = unit.getElementAt(offset);
        while (element != null && !(element instanceof IMember)) {
            element = element.getParent();
        }
        if (element instanceof IMember member) {
            return Selection.name(member);
        }
        IType[] types = unit.getTypes();
        return types.length > 0 ? types[0].getFullyQualifiedName('.') : unit.getElementName();
    }

    /**
     * The open Java projects of the workspace that depend on {@code project},
     * directly or through other projects, sorted by name.
     */
    public static List<IJavaProject> dependents(IJavaProject project) throws JavaModelException {
        Map<String, List<IJavaProject>> requiredBy = new HashMap<>();
        for (IJavaProject p : javaProjects()) {
            for (String required : p.getRequiredProjectNames()) {
                requiredBy.computeIfAbsent(required, k -> new ArrayList<>()).add(p);
            }
        }
        Set<IJavaProject> found = new LinkedHashSet<>();
        Deque<IJavaProject> work = new ArrayDeque<>(List.of(project));
        while (!work.isEmpty()) {
            for (IJavaProject p : requiredBy.getOrDefault(work.pop().getElementName(), List.of())) {
                if (!p.equals(project) && found.add(p)) {
                    work.push(p);
                }
            }
        }
        List<IJavaProject> sorted = new ArrayList<>(found);
        sorted.sort(Comparator.comparing(IJavaProject::getElementName));
        return sorted;
    }

    /**
     * {@code project}, {@code dependent}, and the projects between them: those
     * {@code dependent} requires, directly or not, that depend on
     * {@code project}.
     */
    static List<IJavaProject> between(IJavaProject project, IJavaProject dependent) throws JavaModelException {
        Set<IJavaProject> dependents = new LinkedHashSet<>(dependents(project));
        Map<String, IJavaProject> byName = new HashMap<>();
        for (IJavaProject p : javaProjects()) {
            byName.put(p.getElementName(), p);
        }
        Set<IJavaProject> found = new LinkedHashSet<>(List.of(project, dependent));
        Deque<IJavaProject> work = new ArrayDeque<>(List.of(dependent));
        while (!work.isEmpty()) {
            for (String name : work.pop().getRequiredProjectNames()) {
                IJavaProject p = byName.get(name);
                if (p != null && dependents.contains(p) && found.add(p)) {
                    work.push(p);
                }
            }
        }
        return List.copyOf(found);
    }

    /**
     * The closed projects of the workspace that require one of
     * {@code projects}, directly or through other closed projects, by name,
     * sorted. A closed project's Java model can't be read, so it isn't
     * analyzed, and a rewrite it uses can keep it from compiling once it's
     * reopened. Its {@code .classpath} is read from disk instead (JDT's
     * {@link IJavaProject#readRawClasspath()} does for a closed project); a
     * closed project without one isn't a Java project.
     */
    public static List<String> closedDependents(List<IJavaProject> projects) {
        Set<String> analyzed = new HashSet<>();
        projects.forEach(p -> analyzed.add(p.getElementName()));
        Map<String, Set<String>> requires = new HashMap<>();
        for (IProject p : ResourcesPlugin.getWorkspace().getRoot().getProjects()) {
            if (!p.isOpen()) {
                requires.put(p.getName(), requiredProjects(JavaCore.create(p)));
            }
        }
        Set<String> found = new TreeSet<>();
        for (boolean grew = true; grew;) {
            grew = false;
            for (Map.Entry<String, Set<String>> e : requires.entrySet()) {
                if (!found.contains(e.getKey())
                        && e.getValue().stream().anyMatch(n -> analyzed.contains(n) || found.contains(n))) {
                    grew = found.add(e.getKey());
                }
            }
        }
        return List.copyOf(found);
    }

    /** The projects a project's {@code .classpath} names, as read from disk; none if it has none. */
    private static Set<String> requiredProjects(IJavaProject project) {
        IClasspathEntry[] entries = project.readRawClasspath();
        Set<String> names = new HashSet<>();
        if (entries != null) {
            for (IClasspathEntry e : entries) {
                if (e.getEntryKind() == IClasspathEntry.CPE_PROJECT) {
                    names.add(e.getPath().lastSegment());
                }
            }
        }
        return names;
    }

    private static List<IJavaProject> javaProjects() throws JavaModelException {
        List<IJavaProject> projects = new ArrayList<>();
        for (IJavaProject p : JavaCore.create(ResourcesPlugin.getWorkspace().getRoot()).getJavaProjects()) {
            if (p.getProject().isOpen()) {
                projects.add(p);
            }
        }
        return projects;
    }
}
