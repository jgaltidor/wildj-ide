package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.jdt.core.IJavaProject;
import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/**
 * The sample project the user guide walks through
 * ({@code examples/sample-project}): the edits it describes, the same as the
 * command line's, and Eclipse-compilable code before and after them (its
 * purpose is to try the refactoring in Eclipse, so it must stay clear of the
 * ECJ differences in {@code docs/ecj-differences.md}).
 */
class SampleProjectTest {

    @Test
    void theSampleProjectGetsTheEditsTheGuideDescribes() throws Exception {
        IJavaProject project = TestProjects.create("wildj-sample", "11",
                TestProjects.javaFiles(TestProjects.examples("sample-project/src/main/java")));

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);

        assertEquals(List.of(), result.problems());
        assertEquals(List.of(
                "Shelter.java: Source<Animal> -> Source<? extends Animal>",
                "Shelter.java: Sink<Cat> -> Sink<? super Cat>",
                "Shelter.java: Sink<Cat> -> Sink<? super Cat>"), describe(result.edits()));
        assertEquals(WorkspaceAnalysisTest.standalone(project, AnalysisOptions.DEFAULT).edits(), result.edits());
        DependentProjectsTest.assertCompilesAfter(result, project);
    }

    /** Each edit as {@code File.java: old -> new}. */
    static List<String> describe(List<Edit> edits) {
        List<String> lines = new ArrayList<>();
        for (Edit e : edits) {
            lines.add(e.file().getFileName() + ": " + e.oldType() + " -> " + e.replacement());
        }
        return lines;
    }
}
