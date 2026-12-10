package io.github.jgaltidor.wildj.ide.jdtls.tests;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.eclipse.core.resources.IContainer;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.launching.IVMInstall;
import org.eclipse.jdt.launching.IVMInstallType;
import org.eclipse.jdt.launching.JavaRuntime;
import org.eclipse.jdt.launching.VMStandin;

/** Java projects in the test workspace (a smaller copy of the core tests' {@code TestProjects}). */
final class Projects {

    private Projects() {
    }

    /**
     * A new Java project with the source folder {@code sourceFolder} (such as
     * {@code src/main/java}) holding {@code files} (path → contents), the
     * running JDK, and source level 11. Replaces a project of the same name.
     */
    static IJavaProject create(String name, String sourceFolder, Map<String, String> files) throws CoreException {
        IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject(name);
        if (project.exists()) {
            project.delete(true, true, null);
        }
        project.create(null);
        project.open(null);
        IProjectDescription description = project.getDescription();
        description.setNatureIds(new String[] {JavaCore.NATURE_ID});
        project.setDescription(description, null);

        IJavaProject javaProject = JavaCore.create(project);
        IFolder src = project.getFolder(sourceFolder);
        createParents(src);
        List<IClasspathEntry> classpath = new ArrayList<>();
        classpath.add(JavaCore.newSourceEntry(src.getFullPath()));
        classpath.add(runningJre());
        javaProject.setRawClasspath(classpath.toArray(new IClasspathEntry[0]),
                project.getFolder("bin").getFullPath(), null);
        Map<String, String> options = javaProject.getOptions(false);
        JavaCore.setComplianceOptions("11", options);
        javaProject.setOptions(options);
        for (Map.Entry<String, String> file : files.entrySet()) {
            IFile f = src.getFile(file.getKey());
            createParents(f.getParent());
            f.create(new ByteArrayInputStream(file.getValue().getBytes(StandardCharsets.UTF_8)), true, null);
            f.setCharset("UTF-8", null);
        }
        return javaProject;
    }

    /** The JRE container entry for the running JDK, registered as the default if there's none. */
    private static IClasspathEntry runningJre() throws CoreException {
        if (JavaRuntime.getDefaultVMInstall() == null) {
            IVMInstallType type = JavaRuntime.getVMInstallType("org.eclipse.jdt.internal.debug.ui.launcher.StandardVMType");
            VMStandin standin = new VMStandin(type, "wildj-tests-running-jdk");
            standin.setName("running JDK");
            standin.setInstallLocation(new java.io.File(System.getProperty("java.home")));
            IVMInstall vm = standin.convertToRealVM();
            JavaRuntime.setDefaultVMInstall(vm, null);
        }
        return JavaRuntime.getDefaultJREContainerEntry();
    }

    private static void createParents(IContainer container) throws CoreException {
        if (container.getType() == IResource.FOLDER && !container.exists()) {
            createParents(container.getParent());
            ((IFolder) container).create(true, true, null);
        }
    }

    /** The sample project's sources ({@code examples/sample-project/src/main/java}), by path. */
    static Map<String, String> sample() throws IOException {
        Path dir = Path.of(System.getProperty("wildj.examples")).resolve("sample-project/src/main/java");
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path f : (Iterable<Path>) walk.filter(f -> f.toString().endsWith(".java"))::iterator) {
                files.put(dir.relativize(f).toString().replace('\\', '/'), Files.readString(f));
            }
        }
        return files;
    }
}
