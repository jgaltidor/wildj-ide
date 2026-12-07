package io.github.jgaltidor.wildj.ide.core.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.IPackageFragment;
import org.eclipse.jdt.core.IType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/** Selected elements become wildj's {@code only} names, and restrict the edits. */
class SelectionTest {

    private static IJavaProject project;
    private static IType shelter;

    @BeforeAll
    static void createProject() throws Exception {
        project = TestProjects.create("selection", "11",
                TestProjects.javaFiles(TestProjects.examples("sample-project/src/main/java")));
        shelter = project.findType("zoo.Shelter");
    }

    @Test
    void aMethodSelectsItsEditsOnly() throws Exception {
        Selection selection = Selection.of(List.of(shelter.getMethod("count", new String[] {"QSource<QAnimal;>;"})));

        assertEquals(List.of("zoo.Shelter.count"), selection.only());
        assertEquals(List.of("Shelter.java: Source<Animal> -> Source<? extends Animal>"),
                SampleProjectTest.describe(WorkspaceAnalysis.rewrite(selection, false, null).edits()));
    }

    @Test
    void anInvariantTypeHasNoEdits() throws Exception {
        Selection selection = Selection.of(List.of(project.findType("zoo.Box")));

        assertEquals(List.of("zoo.Box"), selection.only());
        assertFalse(selection.empty());
        assertEquals(List.of(), WorkspaceAnalysis.rewrite(selection, false, null).edits());
    }

    @Test
    void aPackageSelectsItsTypes() throws Exception {
        IPackageFragment zoo = shelter.getPackageFragment();

        Selection selection = Selection.of(List.of(zoo));

        assertEquals(List.of("zoo.Animal", "zoo.Box", "zoo.Cat", "zoo.Main", "zoo.Shelter", "zoo.Sink",
                "zoo.Source"), selection.only());
        assertEquals(3, WorkspaceAnalysis.rewrite(selection, false, null).edits().size());
    }

    @Test
    void aFileSelectsItsTypes() throws Exception {
        ICompilationUnit unit = shelter.getCompilationUnit();

        assertEquals(List.of("zoo.Shelter"), Selection.of(List.of(unit)).only());
    }

    @Test
    void aConstructorSelectsItsType() throws Exception {
        IType animal = project.findType("zoo.Animal");

        assertEquals(List.of("zoo.Animal"),
                Selection.of(List.of(animal.getMethod("Animal", new String[] {"QString;"}))).only());
    }

    @Test
    void theProjectSelectsEverything() throws Exception {
        Selection selection = Selection.of(List.of(shelter, project));

        assertEquals(List.of(), selection.only());
        assertFalse(selection.empty());
    }

    @Test
    void aPackageWithoutTypesIsAnEmptySelection() throws Exception {
        IJavaProject other = TestProjects.create("selection-empty", "11", Map.of("e/package-info.java",
                "package e;\n"));
        IPackageFragment e = other.findPackageFragment(other.getPath().append("src/e"));

        Selection selection = Selection.of(List.of(e));

        assertTrue(selection.empty());
        assertEquals(List.of(), WorkspaceAnalysis.rewrite(selection, false, null).edits());
    }

    @Test
    void aSelectionInTwoProjectsIsRefused() throws Exception {
        IJavaProject other = TestProjects.create("selection-other", "11", Map.of());

        assertThrows(IllegalArgumentException.class, () -> Selection.of(List.of(shelter, other)));
    }
}
