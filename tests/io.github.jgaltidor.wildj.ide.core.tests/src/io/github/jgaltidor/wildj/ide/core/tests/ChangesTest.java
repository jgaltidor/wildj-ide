package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.core.filebuffers.FileBuffers;
import org.eclipse.core.filebuffers.ITextFileBufferManager;
import org.eclipse.core.filebuffers.LocationKind;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.ltk.core.refactoring.CompositeChange;
import org.eclipse.ltk.core.refactoring.RefactoringStatus;
import org.eclipse.ltk.core.refactoring.TextEditBasedChangeGroup;
import org.eclipse.ltk.core.refactoring.TextFileChange;
import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/** wildj's edits as LTK changes, checked against the text that was analyzed. */
class ChangesTest {

    @Test
    void oneTextFileChangePerFileAndAGroupPerEdit() throws Exception {
        IJavaProject project = TestProjects.create("changes", "11",
                TestProjects.javaFiles(TestProjects.examples("sample-project/src/main/java")));
        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);

        CompositeChange change = (CompositeChange) Changes.create(result);

        assertEquals(Changes.NAME, change.getName());
        assertEquals(1, change.getChildren().length);
        TextFileChange shelter = (TextFileChange) change.getChildren()[0];
        assertEquals("Shelter.java", shelter.getName());
        List<String> groups = new ArrayList<>();
        for (TextEditBasedChangeGroup g : shelter.getChangeGroups()) {
            groups.add(g.getName());
        }
        assertEquals(List.of(
                "Source<Animal> -> Source<? extends Animal>: zoo.Source's T is covariant.",
                "Sink<Cat> -> Sink<? super Cat>: zoo.Sink's T is contravariant.",
                "Sink<Cat> -> Sink<? super Cat>: zoo.Sink's T is contravariant."), groups);
        assertTrue(shelter.getPreviewContent(new NullProgressMonitor()).contains("count(Source<? extends Animal> animals)"));

        RefactoringStatus status = Changes.status(result);
        assertTrue(status.isOK(), status::toString);
    }

    @Test
    void aFileChangedAfterTheAnalysisIsRefused() throws Exception {
        IJavaProject project = TestProjects.create("changes-stale", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);
        IFile use = project.getProject().getFile("src/p/Use.java");
        String text = new String(use.getContents().readAllBytes(), StandardCharsets.UTF_8);
        use.setContents(new ByteArrayInputStream(("// a new first line\n" + text).getBytes(StandardCharsets.UTF_8)),
                true, false, null);

        CoreException e = assertThrows(CoreException.class, () -> Changes.create(result));
        assertTrue(e.getMessage().contains("Use.java changed after it was analyzed"), e::getMessage);
    }

    private static final String UNSAVED = """
            package p;

            public class Use {
                public static Object first(Source<String> s) {
                    return s.next();
                }

                public static Object second(Source<Integer> s) {
                    return s.next();
                }
            }
            """;

    /**
     * As in a Java editor with unsaved changes: the file's buffer (the
     * editor's document) and JDT's working copy have the same new text. The
     * analysis reads it, and the change edits it.
     */
    @Test
    void anUnsavedEditorIsWhatIsAnalyzedAndChanged() throws Exception {
        IJavaProject project = TestProjects.create("changes-unsaved", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        ICompilationUnit use = project.findType("p.Use").getCompilationUnit();
        ITextFileBufferManager buffers = FileBuffers.getTextFileBufferManager();
        IPath path = use.getResource().getFullPath();
        buffers.connect(path, LocationKind.IFILE, null);
        use.becomeWorkingCopy(null);
        try {
            buffers.getTextFileBuffer(path, LocationKind.IFILE).getDocument().set(UNSAVED);
            use.getBuffer().setContents(UNSAVED);

            WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);

            assertEquals(List.of(
                    "Use.java: Source<String> -> Source<? extends String>",
                    "Use.java: Source<Integer> -> Source<? extends Integer>"),
                    SampleProjectTest.describe(result.edits()));
            TextFileChange change = (TextFileChange) ((CompositeChange) Changes.create(result)).getChildren()[0];
            assertTrue(change.getPreviewContent(new NullProgressMonitor())
                    .contains("second(Source<? extends Integer> s)"));
        } finally {
            use.discardWorkingCopy();
            buffers.disconnect(path, LocationKind.IFILE, null);
        }
    }

    /**
     * A working copy whose text isn't the file buffer's: the change would
     * edit other text than was analyzed, so it is refused.
     */
    @Test
    void aWorkingCopyThatIsntTheBuffersTextIsRefused() throws Exception {
        IJavaProject project = TestProjects.create("changes-wc", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        ICompilationUnit use = project.findType("p.Use").getCompilationUnit();
        use.becomeWorkingCopy(null);
        try {
            use.getBuffer().setContents(UNSAVED);
            WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);
            assertEquals(2, result.edits().size());

            assertThrows(CoreException.class, () -> Changes.create(result));
        } finally {
            use.discardWorkingCopy();
        }
    }

    @Test
    void compileErrorsAreWarnings() throws Exception {
        IJavaProject project = TestProjects.create("changes-errors", "11", Map.of("p/Broken.java", """
                package p;

                public class Broken {
                    Missing m;
                }
                """));
        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, null);

        RefactoringStatus status = Changes.status(result);

        assertEquals(RefactoringStatus.WARNING, status.getEntries()[0].getSeverity());
        assertTrue(status.getEntries()[1].getMessage().startsWith("Broken.java:4: "), status::toString);
    }
}
