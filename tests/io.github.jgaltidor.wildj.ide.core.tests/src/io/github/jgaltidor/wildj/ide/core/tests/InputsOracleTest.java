package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.core.runtime.NullProgressMonitor;

import org.eclipse.jdt.core.IJavaProject;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/**
 * wildj's and VarJ's test inputs imported as workspace projects: the plugin's
 * edits equal the command line's on the same files (wildj's CLI is the
 * oracle), from signatures and with method bodies, and the projects compile
 * as well after the edits as before.
 */
class InputsOracleTest {

    private static final String LISTS_93 = "Lists.java:93: The method idItr(Iterator<? extends T>) in the type IList "
            + "is not applicable for the arguments (Iterator<capture#6-of ? extends X>)";

    /**
     * Errors Eclipse's compiler (ECJ) reports after the edits that javac
     * doesn't: an ECJ bug with nested generic calls whose parameter is a
     * wildcard type (docs/ecj-differences.md). The rewritten code compiles
     * with javac 8 and with javac 21 at --release 11.
     */
    private static final Map<String, List<String>> ECJ_ONLY = Map.of(
            "varj-unittests", List.of(LISTS_93),
            "varj-unittests-bodies", List.of(LISTS_93));

    @ParameterizedTest(name = "{0}, bodies={2}")
    @CsvSource({
            "wildj-demo, src/test/resources/inputs/demo, false",
            "wildj-demo-bodies, src/test/resources/inputs/demo, true",
            "wildj-bodies, src/test/resources/inputs/bodies, false",
            "wildj-bodies-bodies, src/test/resources/inputs/bodies, true",
            "wildj-privatethis, src/test/resources/inputs/privatethis, false",
            "wildj-spike, src/test/resources/inputs/spike, false",
            "varj-unittests, varj/src/test/resources/unittests, false",
            "varj-unittests-bodies, varj/src/test/resources/unittests, true",
    })
    void editsEqualTheCommandLines(String name, String dir, boolean bodies) throws Exception {
        IJavaProject project = TestProjects.create(name, "11", TestProjects.javaFiles(TestProjects.wildj(dir)));
        TestProjects.build();
        List<String> errorsBefore = TestProjects.errors(project);

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), bodies, null);

        assertEquals(WorkspaceAnalysisTest.standalone(project, AnalysisOptions.DEFAULT.withBodies(bodies)).edits(),
                result.edits());
        Changes.create(result).perform(new NullProgressMonitor());
        TestProjects.build();
        List<String> expected = new ArrayList<>(errorsBefore);
        expected.addAll(ECJ_ONLY.getOrDefault(name, List.of()));
        expected.sort(null);
        assertEquals(expected, TestProjects.errors(project), "compile errors after the edits");
    }
}
