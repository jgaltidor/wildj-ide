package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.ltk.core.refactoring.Change;
import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/**
 * The projects that depend on the selection's are analyzed too, one batch
 * each, and the batches agree before any edit is kept: after the edits, every
 * project still compiles.
 */
class DependentProjectsTest {

    /** A library: a covariant Source, a contravariant Sink, and a method taking a Source. */
    private static Map<String, String> library(String pkg) {
        return Map.of(
                pkg + "/Source.java", "package " + pkg + ";\n\npublic interface Source<T> {\n    T next();\n}\n",
                pkg + "/Sink.java", "package " + pkg + ";\n\npublic interface Sink<T> {\n    void put(T value);\n}\n",
                pkg + "/Shelter.java", """
                        package %s;

                        public class Shelter {
                            public int count(Source<Number> animals) {
                                animals.next();
                                return 1;
                            }
                        }
                        """.formatted(pkg));
    }

    /** A client: passes its own Source to the library's method, so its parameter changes with it. */
    private static Map<String, String> client(String pkg, String lib) {
        return Map.of(pkg + "/App.java", """
                package %s;

                import %s.Shelter;
                import %s.Source;

                public class App {
                    public int run(Shelter shelter, Source<Number> source) {
                        return shelter.count(source);
                    }
                }
                """.formatted(pkg, lib, lib));
    }

    @Test
    void editsCanSpanProjects() throws Exception {
        IJavaProject lib = TestProjects.create("span-lib", "11", library("spanlib"));
        IJavaProject app = TestProjects.create("span-app", "11", client("spanapp", "spanlib"), lib);

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(lib), false, null);

        assertEquals(List.of(lib, app), result.projects());
        assertEquals(List.of(
                "Shelter.java: Source<Number> -> Source<? extends Number>",
                "App.java: Source<Number> -> Source<? extends Number>"),
                SampleProjectTest.describe(sortedByProject(result)));
        assertEquals(1, result.rounds());
        assertCompilesAfter(result, lib, app);
    }

    /**
     * Keeper, in a project that app doesn't see, overrides Shelter.count and
     * stores its argument where its type can't change, so Shelter.count can't
     * change either. app's batch, which doesn't see Keeper, would change it,
     * and app's own parameter with it. Taking only the edits all batches make
     * in Shelter.java, but app's batch's edit in App.java, would break app.
     */
    @Test
    void batchesThatDisagreeExcludeTheDeclaration() throws Exception {
        IJavaProject lib = TestProjects.create("agree-lib", "11", library("agreelib"));
        IJavaProject app = TestProjects.create("agree-app", "11", client("agreeapp", "agreelib"), lib);
        IJavaProject keeper = TestProjects.create("agree-keeper", "11", Map.of("agreekeeper/Keeper.java", """
                package agreekeeper;

                import agreelib.Shelter;
                import agreelib.Sink;
                import agreelib.Source;

                public class Keeper extends Shelter {
                    private final Sink<Source<Number>> kept;

                    public Keeper(Sink<Source<Number>> kept) {
                        this.kept = kept;
                    }

                    @Override
                    public int count(Source<Number> animals) {
                        kept.put(animals);
                        return 0;
                    }
                }
                """), lib);

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(lib), false, null);

        assertEquals(List.of(lib, app, keeper), result.projects());
        assertEquals(List.of("agreelib.Shelter.count"), result.excluded());
        assertEquals(2, result.rounds());
        assertTrue(result.edits().stream().noneMatch(e -> e.file().toString().contains("agree-app")
                || e.file().toString().contains("agree-lib")), result.edits()::toString);
        assertCompilesAfter(result, lib, app, keeper);
    }

    @Test
    void aProjectWithoutDependentsIsOneBatch() throws Exception {
        IJavaProject alone = TestProjects.create("alone-lib", "11", library("alonelib"));

        assertEquals(List.of(), WorkspaceAnalysis.dependents(alone));
    }

    @Test
    void dependentsIncludeIndirectOnes() throws Exception {
        IJavaProject a = TestProjects.create("chain-a", "11", library("chaina"));
        IJavaProject b = TestProjects.create("chain-b", "11", client("chainb", "chaina"), a);
        IJavaProject c = TestProjects.create("chain-c", "11", Map.of(), b);

        assertEquals(List.of(b, c), WorkspaceAnalysis.dependents(a));
        assertEquals(List.of(c), WorkspaceAnalysis.dependents(b));
    }

    /** The edits, the selected project's first. */
    private static List<io.github.jgaltidor.wildj.api.Edit> sortedByProject(WorkspaceAnalysis.Result result) {
        return result.edits().stream()
                .sorted((x, y) -> Boolean.compare(x.file().toString().contains("-app"),
                        y.file().toString().contains("-app")))
                .toList();
    }

    /** The projects compile before the edits, and still compile after them. */
    static void assertCompilesAfter(WorkspaceAnalysis.Result result, IJavaProject... projects) throws Exception {
        TestProjects.build();
        for (IJavaProject p : projects) {
            assertEquals(List.of(), TestProjects.errors(p), "before the edits, " + p.getElementName());
        }
        Change change = Changes.create(result);
        change.initializeValidationData(new org.eclipse.core.runtime.NullProgressMonitor());
        assertTrue(change.isValid(new org.eclipse.core.runtime.NullProgressMonitor()).isOK());
        change.perform(new org.eclipse.core.runtime.NullProgressMonitor());
        TestProjects.build();
        for (IJavaProject p : projects) {
            assertEquals(List.of(), TestProjects.errors(p), "after the edits, " + p.getElementName());
        }
    }
}
