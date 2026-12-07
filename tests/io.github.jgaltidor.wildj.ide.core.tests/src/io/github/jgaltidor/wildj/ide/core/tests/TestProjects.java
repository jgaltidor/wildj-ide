package io.github.jgaltidor.wildj.ide.core.tests;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.launching.JavaRuntime;

/** Java projects in the test workspace. */
final class TestProjects {

    private TestProjects() {
    }

    /**
     * A new Java project with a {@code src} folder holding {@code files} (path
     * under {@code src} → contents), the running JRE, and source level
     * {@code sourceLevel}. Replaces a project of the same name.
     */
    static IJavaProject create(String name, String sourceLevel, Map<String, String> files) throws CoreException {
        IWorkspaceRoot root = ResourcesPlugin.getWorkspace().getRoot();
        IProject project = root.getProject(name);
        if (project.exists()) {
            project.delete(true, true, null);
        }
        project.create(null);
        project.open(null);
        IProjectDescription description = project.getDescription();
        description.setNatureIds(new String[] {JavaCore.NATURE_ID});
        project.setDescription(description, null);

        IJavaProject javaProject = JavaCore.create(project);
        IFolder src = project.getFolder("src");
        src.create(true, true, null);
        javaProject.setRawClasspath(new IClasspathEntry[] {
                JavaCore.newSourceEntry(src.getFullPath()),
                JavaRuntime.getDefaultJREContainerEntry(),
        }, project.getFolder("bin").getFullPath(), null);
        Map<String, String> options = javaProject.getOptions(false);
        JavaCore.setComplianceOptions(sourceLevel, options);
        javaProject.setOptions(options);

        for (Map.Entry<String, String> file : files.entrySet()) {
            IFile f = src.getFile(file.getKey());
            createParents(f.getParent());
            f.create(new ByteArrayInputStream(file.getValue().getBytes(StandardCharsets.UTF_8)), true, null);
            f.setCharset("UTF-8", null);
        }
        return javaProject;
    }

    private static void createParents(org.eclipse.core.resources.IContainer container) throws CoreException {
        if (container.getType() == IResource.FOLDER && !container.exists()) {
            createParents(container.getParent());
            ((IFolder) container).create(true, true, null);
        }
    }
}
