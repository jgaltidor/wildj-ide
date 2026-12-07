package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.eclipse.jdt.core.IJavaProject;
import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.api.AnalysisRequest;
import io.github.jgaltidor.wildj.api.Analyzer.RewriteResult;
import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.ide.core.ProjectAnalysis;
import io.github.jgaltidor.wildj.ide.core.ProjectSources;
import io.github.jgaltidor.wildj.jdt.JdtAnalyzer;

/**
 * The sample project the user guide walks through
 * ({@code examples/sample-project}): the edits it describes, and the same as
 * the command line's.
 */
class SampleProjectTest {

    @Test
    void theSampleProjectGetsTheEditsTheGuideDescribes() throws Exception {
        IJavaProject project = TestProjects.create("wildj-sample", "11", sources());

        RewriteResult result = ProjectAnalysis.rewrite(project, AnalysisOptions.DEFAULT, null);

        assertEquals(List.of(), result.problems());
        List<String> edits = new ArrayList<>();
        for (Edit e : result.edits()) {
            edits.add(e.file().getFileName() + ": " + e.oldType() + " -> " + e.replacement());
        }
        assertEquals(List.of(
                "Shelter.java: Source<Animal> -> Source<? extends Animal>",
                "Shelter.java: Sink<Cat> -> Sink<? super Cat>",
                "Shelter.java: Sink<Cat> -> Sink<? super Cat>"), edits);

        List<Path> files = new ArrayList<>(ProjectSources.of(project).units().keySet());
        RewriteResult standalone = new JdtAnalyzer().rewrite(
                new AnalysisRequest(files, List.of(), null, "11", AnalysisOptions.DEFAULT));
        assertEquals(standalone.edits(), result.edits());
    }

    /** The sample's sources, by path under {@code src/main/java}. */
    private static Map<String, String> sources() throws IOException {
        Path root = Path.of(System.getProperty("wildj.examples"), "sample-project", "src", "main", "java");
        Map<String, String> sources = new TreeMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
                sources.put(root.relativize(file).toString().replace('\\', '/'), Files.readString(file));
            }
        }
        return sources;
    }
}
