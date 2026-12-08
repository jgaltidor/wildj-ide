package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.OperationCanceledException;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaCore;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.api.AnalysisRequest;
import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.ProjectSources;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;
import io.github.jgaltidor.wildj.jdt.JdtAnalyzer;

/**
 * The paper's five libraries (VarJ's analyzed_libs/) imported as Eclipse
 * projects, as wildj's library tests analyze them (its {@code Libraries}):
 * source level 7, JDK 7's {@code rt.jar} as the class library, the shared
 * classpath for all but Apache. The plugin's edits equal the command line's
 * on the same files, except those Eclipse's compiler would reject, and the
 * workspace build (ECJ) has no new errors after the edits.
 *
 * <p>Slow (minutes) and needs {@code JDK7_RT}: tagged {@code libraries}, run
 * with {@code mvn verify -Plibraries}.
 */
@Tag("libraries")
class LibrariesTest {

    private static final String LIBS = "varj/analyzed_libs/";

    private static final List<String> SHARED_CLASSPATH = List.of(LIBS + "trove-2.1.0/lib/junit.jar",
            LIBS + "jscience-4.3/lib/javolution.jar", LIBS + "jscience-4.3/lib/geoapi.jar",
            LIBS + "guava-libraries-read-only/lib/jsr305.jar");

    /** The command line's edits the plugin gives up, by project: none so far. */
    private static final Map<String, List<String>> ECJ_GIVEN_UP = Map.of();

    /** The ECJ errors that made the plugin give them up. */
    private static final Map<String, List<String>> ECJ_ERRORS = Map.of();

    private static final List<String> APACHE_FIXED = List.of(
            "SwitchClosure.java:71: Type mismatch: cannot convert from Closure<capture#4-of ? super T> to Closure<T>",
            "SwitchTransformer.java:108: Type mismatch: cannot convert from Transformer<capture#17-of ? super I,"
                    + "capture#18-of ? extends O> to Transformer<I,O>",
            "SwitchTransformer.java:71: Type mismatch: cannot convert from Transformer<capture#6-of ? super I,"
                    + "capture#7-of ? extends O> to Transformer<I,O>");

    /**
     * The library's own compile errors that the edits remove: Apache's
     * factories return a parameter of type {@code Closure<? super T>} as a
     * {@code Closure<T>}, an error for ECJ and javac alike, and wildj
     * generalizes their return types to the parameter's type.
     */
    private static final Map<String, List<String>> FIXED = Map.of(
            "Apache", APACHE_FIXED,
            "Apache-bodies", APACHE_FIXED);

    @ParameterizedTest(name = "{0}, bodies={2}")
    @CsvSource({
            "JScience, jscience-4.3/src, false",
            "JScience-bodies, jscience-4.3/src, true",
            "Apache, collections-generic-4.01/src/java, false",
            "Apache-bodies, collections-generic-4.01/src/java, true",
            "Guava, guava-libraries-read-only/src, false",
            "Guava-bodies, guava-libraries-read-only/src, true",
            "Trove, trove-2.1.0/src, false",
            "Trove-bodies, trove-2.1.0/src, true",
            "JPaul, jpaul-2.5.1/src, false",
            "JPaul-bodies, jpaul-2.5.1/src, true",
    })
    void editsEqualTheCommandLines(String name, String sources, boolean bodies) throws Exception {
        Path rt = rt();
        List<Path> classpath = classpath(name);
        IJavaProject project = library(name, sources);
        System.out.println(name + " source level: " + project.getOption(JavaCore.COMPILER_SOURCE, true)
                + ", compliance: " + project.getOption(JavaCore.COMPILER_COMPLIANCE, true));
        TestProjects.build();
        List<String> errorsBefore = TestProjects.errors(project);

        Runtime runtime = Runtime.getRuntime();
        System.gc();
        long usedBefore = runtime.totalMemory() - runtime.freeMemory();
        long start = System.nanoTime();
        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), bodies, null);
        long millis = (System.nanoTime() - start) / 1_000_000;
        long usedAfter = runtime.totalMemory() - runtime.freeMemory();
        System.out.printf("%s: %d files, %d edits, %d rounds, %d ms, heap %d MB -> %d MB (max %d MB)%n", name,
                ProjectSources.of(project).units().size(), result.edits().size(), result.rounds(), millis,
                usedBefore >> 20, usedAfter >> 20, runtime.maxMemory() >> 20);

        List<Path> files = new ArrayList<>(ProjectSources.of(project).units().keySet());
        List<Edit> cli = new JdtAnalyzer().rewrite(new AnalysisRequest(files, classpath, rt, "1.7",
                AnalysisOptions.DEFAULT.withBodies(bodies))).edits();
        List<Edit> givenUp = cli.stream().filter(e -> !result.edits().contains(e)).toList();
        System.out.println(name + " given up: " + describeWithLines(givenUp));
        System.out.println(name + " ECJ errors: " + EcjCheckTest.describe(result));
        assertEquals(cli.stream().filter(result.edits()::contains).toList(), result.edits(),
                "the plugin's edits are the command line's, in its order");
        assertEquals(ECJ_GIVEN_UP.getOrDefault(name, List.of()), describeWithLines(givenUp),
                "the command line's edits given up");
        assertEquals(ECJ_ERRORS.getOrDefault(name, List.of()), EcjCheckTest.describe(result));

        Changes.create(result).perform(new NullProgressMonitor());
        TestProjects.build();
        List<String> errorsAfter = TestProjects.errors(project);
        assertEquals(List.of(), errorsAfter.stream().filter(e -> !errorsBefore.contains(e)).toList(),
                "new compile errors after the edits");
        // Eclipse 2023-12's compiler doesn't report Apache's errors (javac and
        // newer ECJ do), so only the listed errors this ECJ reports are expected.
        assertEquals(FIXED.getOrDefault(name, List.of()).stream().filter(errorsBefore::contains).toList(),
                errorsBefore.stream().filter(e -> !errorsAfter.contains(e)).toList(),
                "compile errors the edits remove");
        project.getProject().delete(true, true, null);
    }

    /**
     * Canceling the analysis of Guava once its last file is parsed stops it
     * soon after. Most of wildj's work comes after the
     * last file, in one binding callback: before wildj checked for a cancel
     * there, Guava's analysis went on for 14 s after a cancel.
     */
    @Test
    void cancelingAfterTheLastFileStopsTheAnalysisSoon() throws Exception {
        IJavaProject project = library("Guava-canceled", "guava-libraries-read-only/src");
        TestProjects.build();
        int files = ProjectSources.of(project).units().size();
        long[] canceledAt = {0};
        NullProgressMonitor monitor = new NullProgressMonitor() {
            int parsed;

            @Override
            public void subTask(String name) {
                if (name.endsWith(".java") && ++parsed == files) {
                    canceledAt[0] = System.nanoTime();
                    setCanceled(true);
                }
            }
        };
        assertThrows(OperationCanceledException.class,
                () -> WorkspaceAnalysis.rewrite(Selection.of(project), true, monitor));
        long latency = (System.nanoTime() - canceledAt[0]) / 1_000_000;
        System.out.println("Guava canceled after its last file: stopped " + latency + " ms later");
        assertTrue(canceledAt[0] != 0, "canceled after the last file");
        assertTrue(latency < 1000, "stopped " + latency + " ms after the cancel");
        project.getProject().delete(true, true, null);
    }

    private static Path rt() {
        String rt = System.getenv("JDK7_RT");
        assumeTrue(rt != null, "JDK7_RT isn't set");
        return Path.of(rt);
    }

    /** The jars on a library's classpath: the shared classpath, but none for Apache. */
    private static List<Path> classpath(String name) {
        return name.startsWith("Apache") ? List.of() : SHARED_CLASSPATH.stream().map(TestProjects::wildj).toList();
    }

    /** A library imported as a project named {@code name}: source level 7 (Eclipse makes it 8), JDK 7's rt.jar. */
    private static IJavaProject library(String name, String sources) throws Exception {
        return TestProjects.create(name, "1.7", TestProjects.javaFiles(TestProjects.wildj(LIBS + sources)), rt(),
                classpath(name));
    }

    /** Each edit as {@code File.java:line: old -> new}, its line in the file as it is on disk. */
    static List<String> describeWithLines(List<Edit> edits) throws Exception {
        List<String> lines = new ArrayList<>();
        for (Edit e : edits) {
            String text = Files.readString(e.file());
            int line = 1 + (int) text.substring(0, e.offset()).chars().filter(c -> c == '\n').count();
            lines.add(e.file().getFileName() + ":" + line + ": " + e.oldType() + " -> " + e.replacement());
        }
        return lines;
    }
}
