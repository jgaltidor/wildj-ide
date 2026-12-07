package io.github.jgaltidor.wildj.ide.core;

import java.util.Map;

import org.eclipse.ltk.core.refactoring.RefactoringContribution;
import org.eclipse.ltk.core.refactoring.RefactoringDescriptor;

/**
 * Lets the refactoring history store "Generalize Types with Wildcards" and
 * read it back ({@code org.eclipse.ltk.core.refactoring.refactoringContributions}
 * in {@code plugin.xml}).
 */
public final class GeneralizeTypesContribution extends RefactoringContribution {

    @Override
    public RefactoringDescriptor createDescriptor(String id, String project, String description, String comment,
            Map<String, String> arguments, int flags) {
        return new GeneralizeTypesDescriptor(project, description, comment, arguments, flags);
    }

    @Override
    public Map<String, String> retrieveArgumentMap(RefactoringDescriptor descriptor) {
        if (descriptor instanceof GeneralizeTypesDescriptor d) {
            return d.arguments();
        }
        return super.retrieveArgumentMap(descriptor);
    }
}
