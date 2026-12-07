package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.OperationCanceledException;
import org.eclipse.jdt.core.IJavaProject;
import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.api.AnalysisRequest;
import io.github.jgaltidor.wildj.api.Analyzer.RewriteResult;
import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.ide.core.ProjectSources;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;
import io.github.jgaltidor.wildj.jdt.JdtAnalyzer;

/**
 * wildj runs inside Eclipse on the IDE's JDT, over a workspace project's
 * compilation units, and makes the same edits as on the same files read
 * standalone (what {@code wildj rewrite} does).
 */
class WorkspaceAnalysisTest {

    static final Map<String, String> COVARIANT_SOURCE = Map.of(
            "p/Source.java", """
                    package p;

                    public interface Source<T> {
                        T next();
                    }
                    """,
            "p/Use.java", """
                    package p;

                    public class Use {
                        public static Object first(Source<String> s) {
                            return s.next();
                        }
                    }
                    """);

    @Test
    void rewritesAProjectAsTheCommandLineDoes() throws Exception {
        IJavaProject project = TestProjects.create("covariant", "11", COVARIANT_SOURCE);

        WorkspaceAnalysis.Result inIde = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);

        assertEquals(List.of(), inIde.problems());
        assertEquals(List.of(project), inIde.projects());
        assertEquals(1, inIde.rounds());
        assertEquals(1, inIde.edits().size(), inIde.edits()::toString);
        Edit edit = inIde.edits().get(0);
        assertEquals(project.getProject().getFile("src/p/Use.java").getLocation().toPath(), edit.file());
        assertEquals("Source<String>", edit.oldType());
        assertEquals("Source<? extends String>", edit.replacement());

        assertEquals(standalone(project, AnalysisOptions.DEFAULT).edits(), inIde.edits());
    }

    @Test
    void anEmptyProjectHasNoEdits() throws Exception {
        IJavaProject project = TestProjects.create("empty", "11", Map.of());

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);

        assertEquals(List.of(), result.edits());
        assertEquals(List.of(), result.problems());
    }

    @Test
    void compileErrorsAreReported() throws Exception {
        IJavaProject project = TestProjects.create("broken", "11", Map.of("p/Broken.java", """
                package p;

                public class Broken {
                    Missing m;
                }
                """));

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);

        assertEquals(1, result.problems().size(), result.problems()::toString);
        assertTrue(result.problems().get(0).message().contains("Missing"), result.problems()::toString);
    }

    @Test
    void aCanceledMonitorStopsTheAnalysis() throws Exception {
        IJavaProject project = TestProjects.create("canceled", "11", COVARIANT_SOURCE);
        NullProgressMonitor monitor = new NullProgressMonitor();
        monitor.setCanceled(true);

        assertThrows(OperationCanceledException.class,
                () -> WorkspaceAnalysis.rewrite(Selection.of(project), false, monitor));
    }

    /** The CLI's analysis: the project's files, parsed standalone with the running JDK, at source level 11. */
    static RewriteResult standalone(IJavaProject project, AnalysisOptions options) throws Exception {
        List<Path> files = new ArrayList<>(ProjectSources.of(project).units().keySet());
        return new JdtAnalyzer().rewrite(new AnalysisRequest(files, List.of(), null, "11", options));
    }
}
