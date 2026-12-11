package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.ltk.core.refactoring.RefactoringStatus;
import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.api.Analyzer.RewriteResult;
import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/**
 * Rewrites that Eclipse's compiler (ECJ) would reject are given up, though
 * javac accepts them (docs/ecj-differences.md), and the others are kept.
 *
 * <p>wildj no longer makes the one rewrite known to trip ECJ, a nested generic
 * call on a wildcard type ({@code id(id(...))}): since its nested-inference
 * rule (VarJ's unsafe rewrite 14), the return of a generic method called as
 * an argument of a generic call keeps its type. So these tests run the check
 * with a {@link WorkspaceAnalysis.Rewriter} that adds the edits wildj made
 * before that rule, until the member around the nested call is excluded.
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

    /** An edit to add: the {@code occurrence}th {@code oldType} in {@code file} (from 0) becomes {@code replacement}. */
    private record Added(String file, String oldType, int occurrence, String replacement) {
    }

    /**
     * wildj's analysis, plus the edits {@code added} until {@code nestedCall},
     * the member with the nested call, is excluded: what wildj made before its
     * nested-inference rule. An added edit wildj also makes isn't added twice.
     */
    private static WorkspaceAnalysis.Rewriter beforeNestedInferenceRule(String nestedCall, Added... added) {
        return (batch, options, progress) -> {
            RewriteResult result = WorkspaceAnalysis.WILDJ.rewrite(batch, options, progress);
            if (options.exclude().contains(nestedCall)) {
                return result;
            }
            List<Edit> edits = new ArrayList<>(result.edits());
            for (Added a : added) {
                for (Path file : batch.units().keySet()) {
                    if (!file.getFileName().toString().equals(a.file())) {
                        continue;
                    }
                    String text = batch.analyzedText(file);
                    int offset = -1;
                    for (int i = 0; i <= a.occurrence(); i++) {
                        offset = text.indexOf(a.oldType(), offset + 1);
                    }
                    int at = offset;
                    if (edits.stream().noneMatch(e -> e.file().equals(file) && e.offset() == at)) {
                        edits.add(new Edit(file, at, a.oldType().length(), a.oldType(), a.replacement(),
                                a.oldType() + " -> " + a.replacement() + ": added by the test"));
                    }
                }
            }
            edits.sort(Comparator.comparing((Edit e) -> e.file().toString()).thenComparingInt(Edit::offset));
            return new RewriteResult(edits, result.problems());
        };
    }

    /** wildj keeps the return of {@code id}, whose call is an argument of {@code id}: nothing for ECJ to reject. */
    @Test
    void wildjKeepsTheReturnOfANestedGenericCall() throws Exception {
        Map<String, String> files = new HashMap<>(WorkspaceAnalysisTest.COVARIANT_SOURCE);
        files.put("ecj/Twice.java", TWICE);
        IJavaProject project = TestProjects.create("ecj-wildj", "11", files);

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);

        assertEquals(List.of(
                "Twice.java: Iterator<X> -> Iterator<? extends X>",
                "Use.java: Source<String> -> Source<? extends String>"),
                SampleProjectTest.describe(result.edits()));
        assertEquals(WorkspaceAnalysisTest.standalone(project, AnalysisOptions.DEFAULT).edits().size(),
                result.edits().size(), "the command line's edits");
        assertEquals(List.of(), result.excluded());
        assertEquals(List.of(), describe(result));
        DependentProjectsTest.assertCompilesAfter(result, project);
    }

    @Test
    void aRewriteEcjRejectsIsGivenUpAndTheOthersKept() throws Exception {
        Map<String, String> files = new HashMap<>(WorkspaceAnalysisTest.COVARIANT_SOURCE);
        files.put("ecj/Twice.java", TWICE);
        IJavaProject project = TestProjects.create("ecj-same-file", "11", files);

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null,
                beforeNestedInferenceRule("ecj.Twice.twice",
                        new Added("Twice.java", "Iterator<T>", 0, "Iterator<? extends T>"),
                        new Added("Twice.java", "Iterator<T>", 1, "Iterator<? extends T>")));
        assumeEcjRejects(result);

        assertEquals(List.of("Use.java: Source<String> -> Source<? extends String>"),
                SampleProjectTest.describe(result.edits()));
        assertEquals(List.of("ecj.Twice.twice"), result.excluded());
        assertEquals(List.of("Twice.java:14: The method id(Iterator<? extends T>) in the type Twice<X> is not "
                + "applicable for the arguments (Iterator<capture#2-of ? extends X>)"), describe(result));
        assertEquals(2, result.rounds());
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

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null,
                beforeNestedInferenceRule("ecj.Caller.twice",
                        new Added("Ids.java", "Iterator<T>", 0, "Iterator<? extends T>"),
                        new Added("Ids.java", "Iterator<T>", 1, "Iterator<? extends T>")));
        assumeEcjRejects(result);

        assertEquals(List.of(), result.edits());
        assertEquals(List.of("ecj.Caller.twice"), result.excluded());
        assertEquals(1, result.ecjErrors().size(), result.ecjErrors()::toString);
        assertEquals("Caller.java", result.ecjErrors().get(0).file().getFileName().toString());
        DependentProjectsTest.assertCompilesAfter(result, project);
    }

    /**
     * An error the edits add on a line that already had an error of the same
     * kind is new: errors are counted per file, line and kind, not only
     * matched (issue #47). Here {@code p} can't change ({@code q} is
     * invariant), and a forced rewrite of it adds a type mismatch next to the
     * line's existing one.
     */
    @Test
    void aSecondErrorOfAKindOnALineIsNew() throws Exception {
        IJavaProject project = TestProjects.create("ecj-same-line", "11", Map.of(
                "ecj/Same.java", """
                        package ecj;

                        import java.util.List;

                        public class Same {
                            void m(List<Number> p) {
                                String s = 1; List<Number> q = p; q.add(1);
                            }
                        }
                        """));

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null,
                beforeNestedInferenceRule("ecj.Same.m",
                        new Added("Same.java", "List<Number>", 0, "List<? extends Number>")));

        assertEquals(List.of(), result.edits());
        assertEquals(List.of("ecj.Same.m"), result.excluded());
        assertEquals(1, result.ecjErrors().size(), result.ecjErrors()::toString);
        assertEquals(7, result.ecjErrors().get(0).line());
        assertTrue(result.ecjErrors().get(0).message().contains("List<capture#"), result.ecjErrors()::toString);
    }

    /**
     * Edits to a file whose text couldn't be read when it was analyzed can't
     * be checked: the analysis fails with a message saying so (issue #47; it
     * failed with a NullPointerException), and nothing is changed.
     */
    @Test
    void editsToAFileThatCouldntBeReadFailWithAMessage() throws Exception {
        IJavaProject project = TestProjects.create("ecj-unreadable", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        WorkspaceAnalysis.Rewriter unreadable = (batch, options, progress) -> {
            List<Edit> edits = new ArrayList<>();
            try {
                for (Map.Entry<Path, ICompilationUnit> entry : batch.units().entrySet()) {
                    String text = entry.getValue().getSource();
                    int at = text.indexOf("Source<String>");
                    if (at >= 0) {
                        entry.getValue().getResource().delete(true, null);
                        edits.add(new Edit(entry.getKey(), at, "Source<String>".length(), "Source<String>",
                                "Source<? extends String>", "added by the test"));
                    }
                }
            } catch (CoreException e) {
                throw new IllegalStateException(e);
            }
            RewriteResult result = WorkspaceAnalysis.WILDJ.rewrite(batch, options, progress);
            for (Edit e : edits) {
                assertNull(batch.analyzedText(e.file()), "the deleted file's text can't be read");
            }
            return new RewriteResult(edits, result.problems());
        };

        CoreException e = assertThrows(CoreException.class,
                () -> WorkspaceAnalysis.rewrite(Selection.of(project), false, null, unreadable));
        assertTrue(e.getMessage().contains("Use.java couldn't be read"), e::getMessage);
    }

    /**
     * Skips a test whose added rewrite this Eclipse's compiler accepts: the
     * ECJ bug it relies on (docs/ecj-differences.md) is in Eclipse 2026-09's
     * compiler (ECJ 3.46.100 to 3.46.200), not in older ones such as Eclipse
     * 2023-12's, where nothing is given up, and is fixed in ECJ 3.47.0.
     */
    private static void assumeEcjRejects(WorkspaceAnalysis.Result result) {
        assumeFalse(result.ecjErrors().isEmpty(), "this Eclipse's compiler accepts the rewrite: nothing to give up");
    }

        /** The ECJ errors of a result, as {@code File.java:line: message}. */
    static List<String> describe(WorkspaceAnalysis.Result result) {
        return result.ecjErrors().stream()
                .map(p -> p.file().getFileName() + ":" + p.line() + ": " + p.message())
                .toList();
    }
}
