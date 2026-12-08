package io.github.jgaltidor.wildj.ide.core.tests;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.eclipse.core.resources.IContainer;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.IncrementalProjectBuilder;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.IJavaModelMarker;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.launching.IVMInstall;
import org.eclipse.jdt.launching.IVMInstallType;
import org.eclipse.jdt.launching.JavaRuntime;
import org.eclipse.jdt.launching.VMStandin;

/** Java projects in the test workspace. */
final class TestProjects {

    private static final Pattern PACKAGE = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;");

    private TestProjects() {
    }

    /**
     * The JRE container entry for the running JDK. Eclipse 2023-12's test
     * runtime registers no JDK (its search for JDKs fails there, and the
     * tests turn it off: DetectVMInstallationsJob.disabled), so the running
     * one is registered as the default if there's none.
     */
    static IClasspathEntry runningJre() throws CoreException {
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

    /**
     * A new Java project with a {@code src} folder holding {@code files} (path
     * under {@code src} → contents), the running JRE, source level
     * {@code sourceLevel}, and the projects {@code required} on its classpath.
     * Replaces a project of the same name.
     */
    static IJavaProject create(String name, String sourceLevel, Map<String, String> files,
            IJavaProject... required) throws CoreException {
        List<IClasspathEntry> classpath = new ArrayList<>();
        classpath.add(runningJre());
        for (IJavaProject r : required) {
            classpath.add(JavaCore.newProjectEntry(r.getPath()));
        }
        return create(name, sourceLevel, files, classpath);
    }

    /**
     * A new Java project with a {@code src} folder holding {@code files}, as
     * {@link #create(String, String, Map, IJavaProject...)} makes, with
     * {@code classLibrary} (a jar such as JDK 7's {@code rt.jar}, as wildj's
     * {@code --jdk} takes it) in place of the running JRE, and the jars
     * {@code libraries} on its classpath.
     */
    static IJavaProject create(String name, String sourceLevel, Map<String, String> files, Path classLibrary,
            List<Path> libraries) throws CoreException {
        return create(name, sourceLevel, files,
                JavaCore.newLibraryEntry(new org.eclipse.core.runtime.Path(classLibrary.toString()), null, null),
                libraries);
    }

    /**
     * A new Java project with a {@code src} folder holding {@code files}, the
     * class library {@code classLibrary} (a JRE container or a jar), and the
     * jars {@code libraries} before it on its classpath.
     */
    static IJavaProject create(String name, String sourceLevel, Map<String, String> files,
            IClasspathEntry classLibrary, List<Path> libraries) throws CoreException {
        List<IClasspathEntry> classpath = new ArrayList<>();
        for (Path jar : libraries) {
            classpath.add(JavaCore.newLibraryEntry(new org.eclipse.core.runtime.Path(jar.toString()), null, null));
        }
        classpath.add(classLibrary);
        return create(name, sourceLevel, files, classpath);
    }

    /** A new project with {@code src} first on its classpath, then {@code entries}. */
    private static IJavaProject create(String name, String sourceLevel, Map<String, String> files,
            List<IClasspathEntry> entries) throws CoreException {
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
        List<IClasspathEntry> classpath = new ArrayList<>();
        classpath.add(JavaCore.newSourceEntry(src.getFullPath()));
        classpath.addAll(entries);
        javaProject.setRawClasspath(classpath.toArray(new IClasspathEntry[0]),
                project.getFolder("bin").getFullPath(), null);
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

    private static void createParents(IContainer container) throws CoreException {
        if (container.getType() == IResource.FOLDER && !container.exists()) {
            createParents(container.getParent());
            ((IFolder) container).create(true, true, null);
        }
    }

    /**
     * The {@code .java} files under {@code dir}, each placed by its package
     * declaration ({@code package a.b;} → {@code a/b/Name.java}), as
     * {@link #create} takes them; some inputs aren't in their package's
     * directory.
     */
    static Map<String, String> javaFiles(Path dir) throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path file : (Iterable<Path>) walk.filter(f -> f.toString().endsWith(".java")).sorted()::iterator) {
                String text = Files.readString(file);
                Matcher m = PACKAGE.matcher(text);
                String folder = m.find() ? m.group(1).replace('.', '/') + "/" : "";
                files.put(folder + file.getFileName(), text);
            }
        }
        return files;
    }

    /** A path under the wildj repository, next to this one (the tests' {@code wildj.repo}). */
    static Path wildj(String path) {
        return Path.of(System.getProperty("wildj.repo")).resolve(path);
    }

    /** A path under this repository's {@code examples/}. */
    static Path examples(String path) {
        return Path.of(System.getProperty("wildj.examples")).resolve(path);
    }

    /** Builds the workspace in full and waits for it. */
    static void build() throws CoreException, InterruptedException {
        Job.getJobManager().join(ResourcesPlugin.FAMILY_AUTO_BUILD, null);
        ResourcesPlugin.getWorkspace().build(IncrementalProjectBuilder.FULL_BUILD, null);
        Job.getJobManager().join(ResourcesPlugin.FAMILY_AUTO_BUILD, null);
    }

    /** The Java compile errors in {@code project}, as {@code file:line: message}, sorted. */
    static List<String> errors(IJavaProject project) throws CoreException {
        List<String> errors = new ArrayList<>();
        for (IMarker m : project.getProject().findMarkers(IJavaModelMarker.JAVA_MODEL_PROBLEM_MARKER, true,
                IResource.DEPTH_INFINITE)) {
            if (m.getAttribute(IMarker.SEVERITY, -1) == IMarker.SEVERITY_ERROR) {
                errors.add(m.getResource().getName() + ":" + m.getAttribute(IMarker.LINE_NUMBER, -1) + ": "
                        + m.getAttribute(IMarker.MESSAGE, ""));
            }
        }
        errors.sort(null);
        return errors;
    }
}
