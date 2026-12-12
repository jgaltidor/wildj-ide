package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.ltk.core.refactoring.RefactoringContribution;
import org.eclipse.ltk.core.refactoring.RefactoringCore;
import org.eclipse.ltk.core.refactoring.RefactoringDescriptor;
import org.eclipse.ltk.core.refactoring.RefactoringStatus;
import org.eclipse.ltk.core.refactoring.RefactoringStatusEntry;
import org.eclipse.ltk.core.refactoring.RefactoringChangeDescriptor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.Declaration;
import io.github.jgaltidor.wildj.ide.core.GeneralizeTypesDescriptor;
import io.github.jgaltidor.wildj.ide.core.GeneralizeTypesRefactoring;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/**
 * In the Java editor, a caret on a declaration's name or in its type selects
 * that declaration alone, with the declarations its value flows to; anywhere
 * else, the member around it, as before.
 */
class DeclarationSelectionTest {

    private static final String OVERRIDE = """
            package o;

            import java.util.Collections;
            import java.util.Iterator;
            import java.util.List;

            public class Cats implements Iterable<String> {
                public Iterator<String> iterator() {
                    List<String> names = Collections.emptyList(), others = names;
                    return names.iterator();
                }
            }
            """;

    private static IJavaProject sample;
    private static ICompilationUnit shelter;
    private static String text;

    @BeforeAll
    static void createProjects() throws Exception {
        sample = TestProjects.create("declaration-selection", "11",
                TestProjects.javaFiles(TestProjects.examples("sample-project/src/main/java")));
        shelter = sample.findType("zoo.Shelter").getCompilationUnit();
        text = shelter.getSource();
    }

    /** The offset of {@code s} in Shelter.java, plus {@code shift}; {@code s} must occur once. */
    private static int at(String s, int shift) {
        int i = text.indexOf(s);
        assertTrue(i >= 0 && text.indexOf(s, i + 1) < 0, "not once: " + s);
        return i + shift;
    }

    private static Selection select(int caret) throws Exception {
        IJavaElement element = shelter.getElementAt(caret);
        return Selection.of(List.of(element == null ? shelter : element), caret);
    }

    @Test
    void aParameterChangesAloneWithWhatItFlowsTo() throws Exception {
        // In its type, on its name, and just after it, where a caret is after typing it.
        for (int caret : new int[] {at("Sink<Cat> to)", 0), at("Sink<Cat> to)", 6), at("to) {", 0),
                at("to) {", 2)}) {
            Selection selection = select(caret);
            assertNotNull(selection.declaration(), "at " + caret);
            assertEquals("`to` in `Shelter.move`", selection.declaration().describe());
            assertEquals(List.of(), selection.only());

            WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(selection, false, null);
            assertEquals(List.of("Shelter.java: Sink<Cat> -> Sink<? super Cat>"),
                    SampleProjectTest.describe(result.edits()));
            assertEquals(at("Sink<Cat> to)", 0), result.edits().get(0).offset(), "move's, not adopt's");
            assertEquals(1, result.selected().size());
            assertTrue(result.selected().get(0).rewritable());
        }
    }

    @Test
    void anywhereElseSelectsTheMemberAsBefore() throws Exception {
        // The method's name, its body, a type with no type arguments, a local of
        // a primitive type, and outside any member.
        for (int caret : new int[] {at("move(", 0), at("to.put(", 0), at("Cat cat)", 0), at("int n", 5),
                at("public class Shelter", 0)}) {
            Selection selection = select(caret);
            assertNull(selection.declaration(), "at " + caret);
            assertTrue(!selection.only().isEmpty(), "at " + caret);
        }
        assertEquals(List.of("zoo.Shelter.move"), select(at("to.put(", 0)).only());
    }

    @Test
    void aDeclarationAlreadyAsGeneralAsItCanBeSaysSo() throws Exception {
        Selection selection = select(at("Box<Animal> box", 0));
        assertEquals("`box` in `Shelter.swap`", selection.declaration().describe());

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(selection, false, null);

        assertEquals(List.of(), result.edits());
        assertEquals(List.of("`box` in `Shelter.swap` is already as general as it can be."),
                messages(Changes.status(result, selection.declaration())));
    }

    @Test
    void theSamplesFromSaysWhyItKeepsItsType() throws Exception {
        // The user guide quotes this message.
        Selection selection = select(at("from, Sink<Cat> to)", 0));
        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(selection, false, null);

        assertEquals(List.of(), result.edits());
        assertEquals(List.of("`from` in `Shelter.move` can't be generalized safely: its value flows to "
                + "zoo.Sink#put(java.lang.Object)#param0, which can't change: its type is a type variable: an "
                + "argument's new wildcards would land inside the types the variable appears in."),
                messages(Changes.status(result, selection.declaration())));
    }

    @Test
    void aDeclarationThatCantBeGeneralizedSaysWhy() throws Exception {
        IJavaProject project = TestProjects.create("declaration-selection-override", "11",
                Map.of("o/Cats.java", OVERRIDE));
        ICompilationUnit unit = project.findType("o.Cats").getCompilationUnit();
        int caret = OVERRIDE.indexOf("Iterator<String> iterator");
        Selection selection = Selection.of(List.of(unit.getElementAt(caret)), caret);
        assertEquals("the return type of `Cats.iterator`", selection.declaration().describe());

        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(selection, false, null);

        assertEquals(List.of(), result.edits());
        assertEquals(List.of("The return type of `Cats.iterator` can't be generalized safely: its value flows to "
                + "java.lang.Iterable#iterator()#return, which can't change: it's declared in the class library or "
                + "the classpath."), messages(Changes.status(result, selection.declaration())));
    }

    @Test
    void variablesDeclaredTogetherAreSelectedTogetherByTheirType() throws Exception {
        IJavaProject project = TestProjects.create("declaration-selection-together", "11",
                Map.of("o/Cats.java", OVERRIDE));
        ICompilationUnit unit = project.findType("o.Cats").getCompilationUnit();
        int caret = OVERRIDE.indexOf("List<String> names");
        Declaration d = Declaration.at(unit, caret);
        assertEquals("`names`, `others` in `Cats.iterator`", d.describe());
        assertEquals(caret, d.offset());
        assertEquals("`others` in `Cats.iterator`", Declaration.at(unit, OVERRIDE.indexOf("others")).describe());
    }

    /**
     * A member of a local class is named with the method around the class, as
     * a member of an anonymous class is named by the member around it
     * (issue #47: the method was left out).
     */
    @Test
    void localAndAnonymousClassMembersNameTheMethodAroundThem() throws Exception {
        String source = """
                package l;

                import java.util.List;

                public class Outer {
                    void run() {
                        class Local {
                            int size(List<String> local) { return local.size(); }
                        }
                        Runnable r = new Runnable() {
                            public void run() { }
                            int size(List<String> anonymous) { return anonymous.size(); }
                        };
                    }
                }
                """;
        IJavaProject project = TestProjects.create("declaration-selection-local", "11", Map.of("l/Outer.java", source));
        ICompilationUnit unit = project.findType("l.Outer").getCompilationUnit();
        assertEquals("`local` in `Outer.run.Local.size`",
                Declaration.at(unit, source.indexOf("local)")).describe());
        assertEquals("`anonymous` in `Outer.run`", Declaration.at(unit, source.indexOf("anonymous)")).describe());
    }

    @Test
    void theHistoryRecordsTheDeclarationAndRunsItAgain() throws Exception {
        int caret = at("to) {", 0);
        GeneralizeTypesRefactoring original = new GeneralizeTypesRefactoring(List.of(shelter.getElementAt(caret)),
                caret);
        assertTrue(original.checkAllConditions(new NullProgressMonitor()).isOK());
        GeneralizeTypesDescriptor recorded = (GeneralizeTypesDescriptor) ((RefactoringChangeDescriptor) original
                .createChange(new NullProgressMonitor()).getDescriptor()).getRefactoringDescriptor();
        assertEquals(Integer.toString(caret), recorded.arguments().get("caret"));
        assertEquals("`to` in `Shelter.move`", recorded.arguments().get("declaration"));
        assertEquals("Generalize with wildcards `to` in `Shelter.move` of 'Shelter.java'",
                recorded.getDescription());

        RefactoringContribution contribution = RefactoringCore.getRefactoringContribution(GeneralizeTypesRefactoring.ID);
        RefactoringDescriptor read = contribution.createDescriptor(recorded.getID(), recorded.getProject(),
                recorded.getDescription(), recorded.getComment(), contribution.retrieveArgumentMap(recorded),
                recorded.getFlags());
        RefactoringStatus status = new RefactoringStatus();
        GeneralizeTypesRefactoring again = (GeneralizeTypesRefactoring) read.createRefactoring(status);
        assertTrue(status.isOK(), status::toString);
        assertTrue(again.checkAllConditions(new NullProgressMonitor()).isOK());
        assertEquals(original.result().edits(), again.result().edits());

        // The caret no longer on that declaration (the file changed): a fatal error, nothing changed.
        Map<String, String> moved = new java.util.HashMap<>(recorded.arguments());
        moved.put("caret", Integer.toString(at("Sink<Cat> home", 0)));
        GeneralizeTypesRefactoring stale = (GeneralizeTypesRefactoring) new GeneralizeTypesDescriptor(
                recorded.getProject(), "d", "c", moved, RefactoringDescriptor.NONE).createRefactoring(status);
        RefactoringStatus checked = stale.checkInitialConditions(new NullProgressMonitor());
        assertTrue(checked.hasFatalError());
        assertEquals("The file has changed: `to` in `Shelter.move` is no longer where this refactoring found it.",
                checked.getMessageMatchingSeverity(RefactoringStatus.FATAL));
    }

    private static List<String> messages(RefactoringStatus status) {
        return Arrays.stream(status.getEntries()).map(RefactoringStatusEntry::getMessage).toList();
    }
}
