package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.IType;
import org.eclipse.ltk.core.refactoring.Change;
import org.eclipse.ltk.core.refactoring.CheckConditionsOperation;
import org.eclipse.ltk.core.refactoring.PerformRefactoringOperation;
import org.eclipse.ltk.core.refactoring.RefactoringContribution;
import org.eclipse.ltk.core.refactoring.RefactoringCore;
import org.eclipse.ltk.core.refactoring.RefactoringChangeDescriptor;
import org.eclipse.ltk.core.refactoring.RefactoringDescriptor;
import org.eclipse.ltk.core.refactoring.RefactoringDescriptorProxy;
import org.eclipse.ltk.core.refactoring.RefactoringStatus;
import org.eclipse.ltk.core.refactoring.history.IRefactoringHistoryService;
import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.ide.core.GeneralizeTypesDescriptor;
import io.github.jgaltidor.wildj.ide.core.GeneralizeTypesRefactoring;

/**
 * The refactoring as Eclipse runs it (LTK): conditions, the change, undo,
 * and the refactoring history.
 */
class GeneralizeTypesRefactoringTest {

    private static final String USE_BEFORE = WorkspaceAnalysisTest.COVARIANT_SOURCE.get("p/Use.java");

    /**
     * An unexpected exception in the analysis becomes a fatal error that asks
     * to report it, and is logged; no file changes.
     */
    @Test
    void anUnexpectedFailureIsAFatalErrorAndChangesNothing() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-failure", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        IFile use = project.getProject().getFile("src/p/Use.java");
        GeneralizeTypesRefactoring refactoring = new GeneralizeTypesRefactoring(List.of(project));
        refactoring.setRewriter((batch, options, progress) -> {
            throw new IllegalStateException("a bug");
        });
        List<org.eclipse.core.runtime.IStatus> logged = new java.util.ArrayList<>();
        org.eclipse.core.runtime.ILogListener listener = (status, plugin) -> logged.add(status);
        org.eclipse.core.runtime.Platform.addLogListener(listener);
        try {
            PerformRefactoringOperation op = new PerformRefactoringOperation(refactoring,
                    CheckConditionsOperation.ALL_CONDITIONS);
            op.run(new NullProgressMonitor());

            RefactoringStatus status = op.getConditionStatus();
            assertTrue(status.hasFatalError(), status::toString);
            String message = status.getMessageMatchingSeverity(RefactoringStatus.FATAL);
            assertTrue(message.contains("failed unexpectedly (IllegalStateException: a bug)"), message);
            assertTrue(message.contains(GeneralizeTypesRefactoring.ISSUES), message);
            assertEquals(USE_BEFORE, text(use));
            assertTrue(logged.stream().anyMatch(l -> l.getException() instanceof IllegalStateException),
                    logged::toString);
        } finally {
            org.eclipse.core.runtime.Platform.removeLogListener(listener);
        }
    }

    @Test
    void performingAndUndoingChangesTheFilesAndBack() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-undo", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        IFile use = project.getProject().getFile("src/p/Use.java");

        PerformRefactoringOperation op = new PerformRefactoringOperation(
                new GeneralizeTypesRefactoring(List.of(project)), CheckConditionsOperation.ALL_CONDITIONS);
        op.run(null);

        assertTrue(op.getConditionStatus().isOK(), op.getConditionStatus()::toString);
        assertTrue(op.getValidationStatus().isOK(), op.getValidationStatus()::toString);
        assertEquals(USE_BEFORE.replace("Source<String> s", "Source<? extends String> s"), text(use));

        RefactoringCore.getUndoManager().performUndo(null, null);
        assertEquals(USE_BEFORE, text(use));
        RefactoringCore.getUndoManager().performRedo(null, null);
        assertEquals(USE_BEFORE.replace("Source<String> s", "Source<? extends String> s"), text(use));
    }

    @Test
    void afterAnUndoTheRefactoringFindsTheEditsAgain() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-undo-again", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        IFile use = project.getProject().getFile("src/p/Use.java");
        String after = USE_BEFORE.replace("Source<String> s", "Source<? extends String> s");

        perform(project);
        assertEquals(after, text(use));
        RefactoringCore.getUndoManager().performUndo(null, null);
        assertEquals(USE_BEFORE, text(use));

        perform(project);
        assertEquals(after, text(use));
    }

    private static void perform(IJavaProject project) throws CoreException {
        PerformRefactoringOperation op = new PerformRefactoringOperation(
                new GeneralizeTypesRefactoring(List.of(project)), CheckConditionsOperation.ALL_CONDITIONS);
        op.run(null);
        assertTrue(op.getConditionStatus().isOK(), op.getConditionStatus()::toString);
        assertTrue(op.getValidationStatus().isOK(), op.getValidationStatus()::toString);
    }

    @Test
    void analyzingBodiesIsAnOption() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-bodies", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        GeneralizeTypesRefactoring refactoring = new GeneralizeTypesRefactoring(List.of(project));
        assertFalse(refactoring.bodies());
        refactoring.setBodies(true);

        assertTrue(refactoring.checkAllConditions(new NullProgressMonitor()).isOK());

        GeneralizeTypesDescriptor descriptor = descriptor(refactoring.createChange(new NullProgressMonitor()));
        assertEquals("true", descriptor.arguments().get("bodies"));
    }

    @Test
    void theChangeRecordsTheRefactoringForTheHistory() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-descriptor", "11",
                TestProjects.javaFiles(TestProjects.examples("sample-project/src/main/java")));
        IType shelter = project.findType("zoo.Shelter");
        IType sink = project.findType("zoo.Sink");
        GeneralizeTypesRefactoring refactoring = new GeneralizeTypesRefactoring(List.of(shelter, sink));
        assertTrue(refactoring.checkAllConditions(new NullProgressMonitor()).isOK());

        GeneralizeTypesDescriptor descriptor = descriptor(refactoring.createChange(new NullProgressMonitor()));

        assertEquals(GeneralizeTypesRefactoring.ID, descriptor.getID());
        assertEquals("refactoring-descriptor", descriptor.getProject());
        assertEquals("Generalize types with wildcards in 2 elements of 'refactoring-descriptor'",
                descriptor.getDescription());
        assertEquals("""
                Generalize types with wildcards in:
                - zoo.Shelter
                - zoo.Sink
                Analyze method bodies: no""", descriptor.getComment());
        assertEquals(Map.of("element1", shelter.getHandleIdentifier(), "element2", sink.getHandleIdentifier(),
                "bodies", "false"), descriptor.arguments());
    }

    /**
     * What the refactoring history stores reads back, through the
     * contribution in {@code plugin.xml}, as the same refactoring: the same
     * elements, options and edits.
     */
    @Test
    void theDescriptorReadsBackAsTheSameRefactoring() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-roundtrip", "11",
                TestProjects.javaFiles(TestProjects.examples("sample-project/src/main/java")));
        GeneralizeTypesRefactoring original = new GeneralizeTypesRefactoring(
                List.of(project.findType("zoo.Shelter")));
        original.setBodies(true);
        assertTrue(original.checkAllConditions(new NullProgressMonitor()).isOK());
        GeneralizeTypesDescriptor recorded = descriptor(original.createChange(new NullProgressMonitor()));

        RefactoringContribution contribution = RefactoringCore.getRefactoringContribution(GeneralizeTypesRefactoring.ID);
        assertNotNull(contribution, "plugin.xml registers the contribution");
        RefactoringDescriptor read = contribution.createDescriptor(recorded.getID(), recorded.getProject(),
                recorded.getDescription(), recorded.getComment(), contribution.retrieveArgumentMap(recorded),
                recorded.getFlags());
        RefactoringStatus status = new RefactoringStatus();
        GeneralizeTypesRefactoring again = (GeneralizeTypesRefactoring) read.createRefactoring(status);

        assertTrue(status.isOK(), status::toString);
        assertEquals(original.elements(), again.elements());
        assertTrue(again.bodies());
        assertTrue(again.checkAllConditions(new NullProgressMonitor()).isOK());
        assertEquals(original.result().edits(), again.result().edits());
    }

    @Test
    void aDescriptorWhoseElementIsGoneCreatesNoRefactoring() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-gone", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        String handle = project.findType("p.Use").getHandleIdentifier();
        project.findType("p.Use").getCompilationUnit().delete(true, null);
        GeneralizeTypesDescriptor descriptor = new GeneralizeTypesDescriptor("refactoring-gone", "d", "c",
                Map.of("element1", handle, "bodies", "false"), RefactoringDescriptor.NONE);

        RefactoringStatus status = new RefactoringStatus();
        assertNull(descriptor.createRefactoring(status));
        assertTrue(status.hasFatalError());
    }

    /**
     * A history entry without an element, or with an argument this version
     * doesn't take (one from a later version), is read, and refused when run
     * again (issue #47: reading it threw).
     */
    @Test
    void aDescriptorNeedsAnElementAndKnownArguments() {
        for (Map<String, String> arguments : List.of(Map.of("bodies", "true"),
                Map.of("element1", "=p", "allPrivate", "true"))) {
            GeneralizeTypesDescriptor descriptor = new GeneralizeTypesDescriptor("p", "d", "c", arguments,
                    RefactoringDescriptor.NONE);
            RefactoringStatus status = new RefactoringStatus();
            assertNull(descriptor.createRefactoring(status));
            assertTrue(status.hasFatalError());
            assertTrue(status.getEntryWithHighestSeverity().getMessage().contains("can't be run again"),
                    status::toString);
        }
    }

    /** Performing the refactoring puts it in the workspace's refactoring history. */
    @Test
    void performingTheRefactoringAddsItToTheHistory() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-history", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        IRefactoringHistoryService history = RefactoringCore.getHistoryService();
        history.connect();
        try {
            long start = System.currentTimeMillis();
            new PerformRefactoringOperation(new GeneralizeTypesRefactoring(List.of(project.findType("p.Use"))),
                    CheckConditionsOperation.ALL_CONDITIONS).run(null);

            RefactoringDescriptorProxy[] proxies = history.getWorkspaceHistory(start, Long.MAX_VALUE, null)
                    .getDescriptors();
            assertEquals(1, proxies.length);
            assertEquals("Generalize types with wildcards in 'p.Use'", proxies[0].getDescription());
            RefactoringDescriptor stored = proxies[0].requestDescriptor(null);
            assertTrue(stored instanceof GeneralizeTypesDescriptor, () -> String.valueOf(stored));
            assertEquals(project.findType("p.Use").getHandleIdentifier(),
                    ((GeneralizeTypesDescriptor) stored).arguments().get("element1"));
        } finally {
            history.disconnect();
        }
    }

    @Test
    void aSelectionThatNoLongerExistsIsRejected() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-stale", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        IType use = project.findType("p.Use");
        GeneralizeTypesRefactoring refactoring = new GeneralizeTypesRefactoring(List.of(use));
        assertTrue(refactoring.checkInitialConditions(new NullProgressMonitor()).isOK());

        use.getCompilationUnit().delete(true, null);

        RefactoringStatus status = refactoring.checkFinalConditions(new NullProgressMonitor());
        assertTrue(status.hasFatalError());
        assertEquals("'Use' no longer exists. Select what to generalize again.",
                status.getEntryWithHighestSeverity().getMessage());
    }

    @Test
    void aSelectionWithNoDeclarationsIsRejected() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-empty", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        IJavaElement emptyPackage = project.getPackageFragmentRoot(project.getProject().getFolder("src"))
                .createPackageFragment("q", true, null);

        RefactoringStatus status = new GeneralizeTypesRefactoring(List.of(emptyPackage))
                .checkInitialConditions(new NullProgressMonitor());

        assertEquals("The selection has no declarations to generalize.",
                status.getEntryMatchingSeverity(RefactoringStatus.FATAL).getMessage());
    }

    @Test
    void aSelectionInTwoProjectsIsRejected() throws Exception {
        IJavaProject a = TestProjects.create("refactoring-a", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        IJavaProject b = TestProjects.create("refactoring-b", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);

        RefactoringStatus status = new GeneralizeTypesRefactoring(List.of(a.findType("p.Use"), b.findType("p.Use")))
                .checkInitialConditions(new NullProgressMonitor());

        assertTrue(status.hasFatalError());
        assertTrue(status.getEntryWithHighestSeverity().getMessage().contains("the selection is in several projects"),
                status::toString);
    }

    /**
     * Nothing to generalize is a fine result, not an error: information, and
     * a disabled change that LTK doesn't perform, so nothing is undoable.
     */
    @Test
    void nothingToGeneralizeIsInformation() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-nothing", "11", Map.of("p/Plain.java", """
                package p;

                public class Plain {
                    int size() {
                        return 0;
                    }
                }
                """));
        GeneralizeTypesRefactoring refactoring = new GeneralizeTypesRefactoring(List.of(project));

        RefactoringStatus status = refactoring.checkAllConditions(new NullProgressMonitor());

        assertEquals(RefactoringStatus.INFO, status.getSeverity(), status::toString);
        assertEquals("No declaration in the selection can be generalized safely.",
                status.getEntryMatchingSeverity(RefactoringStatus.INFO).getMessage());
        assertFalse(refactoring.createChange(new NullProgressMonitor()).isEnabled());

        RefactoringCore.getUndoManager().flush();
        PerformRefactoringOperation op = new PerformRefactoringOperation(
                new GeneralizeTypesRefactoring(List.of(project)), CheckConditionsOperation.ALL_CONDITIONS);
        op.run(null);
        assertFalse(op.getConditionStatus().hasError(), op.getConditionStatus()::toString);
        assertFalse(RefactoringCore.getUndoManager().anythingToUndo());
    }

    /** A file edited after the refactoring's change was created: LTK's validation refuses the change. */
    @Test
    void aFileChangedBeforeApplyingIsRefused() throws Exception {
        IJavaProject project = TestProjects.create("refactoring-changed", "11", WorkspaceAnalysisTest.COVARIANT_SOURCE);
        GeneralizeTypesRefactoring refactoring = new GeneralizeTypesRefactoring(List.of(project));
        assertTrue(refactoring.checkAllConditions(new NullProgressMonitor()).isOK());
        Change change = refactoring.createChange(new NullProgressMonitor());
        change.initializeValidationData(new NullProgressMonitor());

        IFile use = project.getProject().getFile("src/p/Use.java");
        use.setContents(new ByteArrayInputStream(("// edited\n" + USE_BEFORE).getBytes(StandardCharsets.UTF_8)),
                true, false, null);

        assertTrue(change.isValid(new NullProgressMonitor()).hasFatalError());
    }

    private static GeneralizeTypesDescriptor descriptor(Change change) {
        return (GeneralizeTypesDescriptor) ((RefactoringChangeDescriptor) change.getDescriptor())
                .getRefactoringDescriptor();
    }

    private static String text(IFile file) throws CoreException {
        try (var in = file.getContents()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }
}
