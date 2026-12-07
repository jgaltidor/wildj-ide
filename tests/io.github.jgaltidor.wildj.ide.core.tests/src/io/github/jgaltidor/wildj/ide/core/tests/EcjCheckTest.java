package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.ltk.core.refactoring.RefactoringStatus;
import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/**
 * Rewrites that Eclipse's compiler (ECJ) would reject are given up, though
 * javac accepts them (docs/ecj-differences.md), and the others are kept.
 */
class EcjCheckTest {

    /** The shape of VarJ's unittests/Lists.java that ECJ rejects once rewritten. */
    private static final String TWICE = """
            package ecj;

            import java.util.Iterator;
            import java.util.List;

            public class Twice<X> {
                private List<X> elems;

                public static <T> Iterator<T> id(Iterator<T> itr) {
                    return itr;
                }

                public Iterator<X> twice() {
                    return id(id(elems.iterator()));
                }
            }
            """;

    @Test
    void aRewriteEcjRejectsIsGivenUpAndTheOthersKept() throws Exception {
        Map<String, String> files = new HashMap<>(WorkspaceAnalysisTest.COVARIANT_SOURCE);
        files.put("ecj/Twice.java", TWICE);
        IJavaProject project = TestProjects.create("ecj-same-file", "11", files);

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);

        assertEquals(List.of(
                "Twice.java: Iterator<T> -> Iterator<? extends T>",
                "Twice.java: Iterator<T> -> Iterator<? extends T>",
                "Twice.java: Iterator<X> -> Iterator<? extends X>",
                "Use.java: Source<String> -> Source<? extends String>"),
                SampleProjectTest.describe(WorkspaceAnalysisTest.standalone(project, AnalysisOptions.DEFAULT)
                        .edits().stream().sorted((a, b) -> a.file().getFileName().compareTo(b.file().getFileName()))
                        .toList()),
                "the command line (checked with javac) makes the rewrite");
        assertEquals(List.of("Use.java: Source<String> -> Source<? extends String>"),
                SampleProjectTest.describe(result.edits()));
        assertEquals(List.of("ecj.Twice.twice"), result.excluded());
        assertEquals(List.of("Twice.java:14: The method id(Iterator<? extends T>) in the type Twice<X> is not "
                + "applicable for the arguments (Iterator<capture#2-of ? extends X>)"), describe(result));
        assertFalse(result.gaveUp());
        RefactoringStatus status = Changes.status(result);
        assertEquals(RefactoringStatus.INFO, status.getSeverity());
        DependentProjectsTest.assertCompilesAfter(result, project);
    }

    /** The error ECJ would report is in another file than the generalized method. */
    @Test
    void anErrorInACallersFileExcludesTheCaller() throws Exception {
        IJavaProject project = TestProjects.create("ecj-other-file", "11", Map.of(
                "ecj/Ids.java", """
                        package ecj;

                        import java.util.Iterator;

                        public class Ids {
                            public static <T> Iterator<T> id(Iterator<T> itr) {
                                return itr;
                            }
                        }
                        """,
                "ecj/Caller.java", """
                        package ecj;

                        import java.util.Iterator;
                        import java.util.List;

                        public class Caller {
                            public Iterator<String> twice(List<String> strings) {
                                return Ids.id(Ids.id(strings.iterator()));
                            }
                        }
                        """));

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);

        assertFalse(WorkspaceAnalysisTest.standalone(project, AnalysisOptions.DEFAULT).edits().isEmpty());
        assertEquals(List.of(), result.edits());
        assertEquals(List.of("ecj.Caller.twice"), result.excluded());
        assertEquals(1, result.ecjErrors().size(), result.ecjErrors()::toString);
        assertEquals("Caller.java", result.ecjErrors().get(0).file().getFileName().toString());
        DependentProjectsTest.assertCompilesAfter(result, project);
    }

    /** The ECJ errors of a result, as {@code File.java:line: message}. */
    static List<String> describe(WorkspaceAnalysis.Result result) {
        return result.ecjErrors().stream()
                .map(p -> p.file().getFileName() + ":" + p.line() + ": " + p.message())
                .toList();
    }
}
