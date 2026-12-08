package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaCore;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.api.AnalysisRequest;
import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.ProjectSources;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;
import io.github.jgaltidor.wildj.jdt.JdtAnalyzer;

/**
 * wildj's Java 8+ libraries (its {@code NewerLibraries}, fetched into
 * {@code newer_libs/} by its {@code scripts/fetch-newer-libs.sh}) imported as
 * Eclipse projects, as wildj's compile check analyzes them: Guava at 1.8 and
 * JGraphT at 11 against the running JDK, Commons Collections 4 at 1.8 against
 * JDK 8's {@code rt.jar}. The plugin's edits equal the command line's on the
 * same files, except those Eclipse's compiler would reject, and the workspace
 * build (ECJ) has no new errors after the edits.
 *
 * <p>Slow and needs the libraries fetched (and {@code JDK8_HOME} or
 * {@code JAVA8_HOME} for Commons Collections; each case is skipped without
 * what it needs): tagged {@code libraries}, run with
 * {@code mvn verify -Plibraries}.
 */
@Tag("libraries")
class NewerLibrariesTest {

    /** The command line's edits the plugin gives up, by project: none so far. */
    private static final Map<String, List<String>> ECJ_GIVEN_UP = Map.of();

    /** The ECJ errors that made the plugin give them up. */
    private static final Map<String, List<String>> ECJ_ERRORS = Map.of();

    /** The cases: name, library, source level, bodies, analyzed against JDK 8's rt.jar. */
    private static final List<Arguments> CASES = List.of(
            Arguments.of("Guava", "guava-33.8.0-jre", "1.8", false, false),
            Arguments.of("Guava-bodies", "guava-33.8.0-jre", "1.8", true, false),
            Arguments.of("Collections4", "commons-collections4-4.6.0", "1.8", false, true),
            Arguments.of("Collections4-bodies", "commons-collections4-4.6.0", "1.8", true, true),
            Arguments.of("JGraphT", "jgrapht-core-1.5.3", "11", false, false),
            Arguments.of("JGraphT-bodies", "jgrapht-core-1.5.3", "11", true, false));

    /**
     * The cases of the shard {@code -Dwildj.libraryShard} names, for CI's
     * parallel jobs (the core tests' {@code pom.xml} passes it): {@code Guava}
     * or {@code Guava-bodies} runs that case alone, {@code others} every other
     * case, and none (the default) all of them. Guava 33's two cases take
     * the longest. CI runs the other library tests in a fourth job.
     * Filtered, not skipped, so CI's skip check still means something.
     */
    static Stream<Arguments> cases() {
        String shard = System.getProperty("wildj.libraryShard", "");
        List<String> alone = List.of("Guava", "Guava-bodies");
        if (!shard.isEmpty() && !shard.equals("others") && !alone.contains(shard)) {
            throw new IllegalArgumentException("wildj.libraryShard must be Guava, Guava-bodies or others, not " + shard);
        }
        return CASES.stream().filter(c -> {
            String name = (String) c.get()[0];
            return shard.isEmpty() || shard.equals(name) || shard.equals("others") && !alone.contains(name);
        });
    }

    @ParameterizedTest(name = "{0}, bodies={3}")
    @MethodSource("cases")
    void editsEqualTheCommandLines(String name, String library, String sourceLevel, boolean bodies,
            boolean java8) throws Exception {
        Path dir = TestProjects.wildj("newer_libs/" + library);
        assumeTrue(Files.isRegularFile(dir.resolve("src/.fetched")),
                library + " isn't fetched (wildj's scripts/fetch-newer-libs.sh)");
        Path jdk8 = java8 ? jdk8() : null;
        List<Path> classpath = jars(dir.resolve("lib"));
        IClasspathEntry classLibrary = java8
                ? JavaCore.newLibraryEntry(new org.eclipse.core.runtime.Path(rtJar(jdk8).toString()), null, null)
                : TestProjects.runningJre();
        Map<String, String> files = TestProjects.javaFiles(dir.resolve("src"));
        files.remove("module-info.java");
        IJavaProject project = TestProjects.create(name, sourceLevel, files, classLibrary, classpath);
        // The running JDK's whole class library, as the command line sees it,
        // not only the APIs of the source level (Guava uses Java 9+ APIs
        // behind run-time checks).
        project.setOption(JavaCore.COMPILER_RELEASE, JavaCore.DISABLED);
        System.out.println(name + " source level: " + project.getOption(JavaCore.COMPILER_SOURCE, true)
                + ", compliance: " + project.getOption(JavaCore.COMPILER_COMPLIANCE, true));
        TestProjects.build();
        List<String> errorsBefore = TestProjects.errors(project);
        System.out.println(name + " errors before: " + errorsBefore);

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

        List<Path> units = new ArrayList<>(ProjectSources.of(project).units().keySet());
        List<Edit> cli = new JdtAnalyzer().rewrite(new AnalysisRequest(units, classpath, jdk8, sourceLevel,
                AnalysisOptions.DEFAULT.withBodies(bodies))).edits();
        List<Edit> givenUp = cli.stream().filter(e -> !result.edits().contains(e)).toList();
        System.out.println(name + " command line: " + cli.size() + " edits; given up: "
                + LibrariesTest.describeWithLines(givenUp));
        System.out.println(name + " ECJ errors: " + EcjCheckTest.describe(result));
        assertEquals(cli.stream().filter(result.edits()::contains).toList(), result.edits(),
                "the plugin's edits are the command line's, in its order");
        assertEquals(ECJ_GIVEN_UP.getOrDefault(name, List.of()), LibrariesTest.describeWithLines(givenUp),
                "the command line's edits given up");
        assertEquals(ECJ_ERRORS.getOrDefault(name, List.of()), EcjCheckTest.describe(result));

        Changes.create(result).perform(new NullProgressMonitor());
        TestProjects.build();
        List<String> errorsAfter = TestProjects.errors(project);
        assertEquals(List.of(), errorsAfter.stream().filter(e -> !errorsBefore.contains(e)).toList(),
                "new compile errors after the edits");
        assertEquals(List.of(), errorsBefore.stream().filter(e -> !errorsAfter.contains(e)).toList(),
                "compile errors the edits remove");
        project.getProject().delete(true, true, null);
    }

    /** JDK 8's home: {@code JDK8_HOME}, else {@code JAVA8_HOME}; skips the case without one. */
    private static Path jdk8() {
        String home = System.getenv("JDK8_HOME");
        if (home == null) {
            home = System.getenv("JAVA8_HOME");
        }
        assumeTrue(home != null, "neither JDK8_HOME nor JAVA8_HOME is set");
        return Path.of(home);
    }

    private static Path rtJar(Path jdk8) {
        Path jre = jdk8.resolve("jre/lib/rt.jar");
        return Files.isRegularFile(jre) ? jre : jdk8.resolve("lib/rt.jar");
    }

    private static List<Path> jars(Path dir) throws IOException {
        try (Stream<Path> jars = Files.list(dir)) {
            return jars.filter(p -> p.toString().endsWith(".jar")).sorted().toList();
        }
    }
}
