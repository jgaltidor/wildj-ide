package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.core.runtime.NullProgressMonitor;

import org.eclipse.jdt.core.IJavaProject;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/**
 * wildj's and VarJ's test inputs imported as workspace projects: the plugin's
 * edits equal the command line's on the same files (wildj's CLI is the
 * oracle), from signatures and with method bodies, except those Eclipse's
 * compiler would reject, and the projects compile as well after the edits as
 * before.
 */
class InputsOracleTest {

    private static final String LISTS_93 = "Lists.java:93: The method idItr(Iterator<? extends T>) in the type IList "
            + "is not applicable for the arguments (Iterator<capture#6-of ? extends X>)";

    private static final List<String> LISTS_GIVEN_UP = List.of(
            "Lists.java:86: Iterator<T> -> Iterator<? extends T>",
            "Lists.java:86: Iterator<T> -> Iterator<? extends T>",
            "Lists.java:90: Iterator<X> -> Iterator<? extends X>",
            "Lists.java:117: Iterator<E> -> Iterator<? extends E>");

    /**
     * The command line's edits the plugin gives up because Eclipse's
     * compiler (ECJ) would reject them, though javac accepts them: an ECJ bug
     * with nested generic calls on wildcard types (docs/ecj-differences.md),
     * found at Lists.java:93, which excludes IList.getIterator, its override
     * and what reaches it.
     */
    private static final Map<String, List<String>> ECJ_GIVEN_UP = Map.of(
            "varj-unittests", LISTS_GIVEN_UP,
            "varj-unittests-bodies", LISTS_GIVEN_UP);

    private static final Map<String, List<String>> ECJ_ERRORS = Map.of(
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

        List<Edit> cli = WorkspaceAnalysisTest.standalone(project, AnalysisOptions.DEFAULT.withBodies(bodies)).edits();
        List<Edit> givenUp = cli.stream().filter(e -> !result.edits().contains(e)).toList();
        assertEquals(cli.stream().filter(result.edits()::contains).toList(), result.edits(),
                "the plugin's edits are the command line's, in its order");
        assertEquals(ECJ_GIVEN_UP.getOrDefault(name, List.of()), describeWithLines(givenUp),
                "the command line's edits given up");
        assertEquals(ECJ_ERRORS.getOrDefault(name, List.of()), EcjCheckTest.describe(result));
        Changes.create(result).perform(new NullProgressMonitor());
        TestProjects.build();
        assertEquals(errorsBefore, TestProjects.errors(project), "compile errors after the edits");
    }

    /** Each edit as {@code File.java:line: old -> new}, its line in the file as it is on disk. */
    private static List<String> describeWithLines(List<Edit> edits) throws Exception {
        List<String> lines = new ArrayList<>();
        for (Edit e : edits) {
            String text = Files.readString(e.file());
            int line = 1 + (int) text.substring(0, e.offset()).chars().filter(c -> c == '\n').count();
            lines.add(e.file().getFileName() + ":" + line + ": " + e.oldType() + " -> " + e.replacement());
        }
        return lines;
    }
}
