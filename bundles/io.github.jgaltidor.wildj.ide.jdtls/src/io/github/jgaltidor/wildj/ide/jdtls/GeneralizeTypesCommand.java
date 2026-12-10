package io.github.jgaltidor.wildj.ide.jdtls;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import org.eclipse.core.resources.IContainer;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.OperationCanceledException;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.Status;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.IMember;
import org.eclipse.jdt.core.IPackageFragmentRoot;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.ltk.core.refactoring.RefactoringStatus;
import org.eclipse.ltk.core.refactoring.RefactoringStatusEntry;

import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.ide.core.Changes;
import io.github.jgaltidor.wildj.ide.core.GeneralizeTypesRefactoring;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/**
 * "Generalize Types with Wildcards" for jdt.ls: a {@link Request} (files and
 * folders by URI, an optional cursor) → the selection's Java elements in
 * jdt.ls's workspace → {@link WorkspaceAnalysis}, as in Eclipse → a
 * {@link Response} with the edits as an LSP {@code WorkspaceEdit}. Nothing is
 * changed here: the client previews and applies the edits.
 *
 * <p>jdt.ls keeps each document open in the client as a working copy, so the
 * analysis reads unsaved text, as in Eclipse. The edits' positions are
 * computed in the text analyzed, and the response carries that text's hash
 * per file, so that the client applies them only to the same text (the
 * plugin's rule: edits apply only to what was analyzed). Eclipse's check
 * ({@link Changes#create}) reads file buffers, which jdt.ls doesn't use for
 * its documents, so it isn't used here.
 */
public final class GeneralizeTypesCommand {

    /** The command's ID, as jdt.ls's {@code workspace/executeCommand} takes it. */
    public static final String ID = "wildj.generalizeTypes";

    private GeneralizeTypesCommand() {
    }

    /**
     * Runs the analysis {@code request} asks for. A selection that can't be
     * analyzed, and an unexpected exception (logged), give a response with an
     * error and no edit.
     *
     * @throws OperationCanceledException if {@code monitor} is canceled
     */
    public static Response run(Request request, IProgressMonitor monitor) throws CoreException {
        try {
            return analyze(request, monitor);
        } catch (OperationCanceledException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            return Response.error("Can't generalize this selection: " + e.getMessage() + ".");
        } catch (RuntimeException | StackOverflowError | LinkageError e) {
            String what = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
            Platform.getLog(GeneralizeTypesCommand.class).log(
                    Status.error(Changes.NAME + " failed unexpectedly: " + what, e));
            return Response.error(Changes.NAME + " failed unexpectedly (" + what + "), so nothing was changed."
                    + " The details are in the Java language server's log (command \"Java: Open Java Language"
                    + " Server Log File\"). Please report it, with those details, at "
                    + GeneralizeTypesRefactoring.ISSUES + ".");
        }
    }

    private static Response analyze(Request request, IProgressMonitor monitor) throws CoreException {
        if (request.uris.isEmpty()) {
            return Response.error("Select a Java project, source folder, package or file.");
        }
        List<IJavaElement> elements = new ArrayList<>();
        for (String uri : request.uris) {
            elements.addAll(elements(uri));
        }
        int caret = -1;
        if (request.wholeProject()) {
            LinkedHashSet<IJavaElement> projects = new LinkedHashSet<>();
            elements.forEach(e -> projects.add(e.getJavaProject()));
            elements = new ArrayList<>(projects);
        } else if (request.position != null && elements.size() == 1
                && elements.get(0) instanceof ICompilationUnit unit) {
            // As Eclipse's Java editor: the declaration at the cursor, else the
            // member around it, else the file.
            if (unit.isWorkingCopy()) {
                unit.reconcile(ICompilationUnit.NO_AST, false, null, null);
            }
            caret = new Positions(unit.getSource()).offset(request.position.line, request.position.character);
            if (unit.getElementAt(caret) instanceof IMember member) {
                elements = List.of(member);
            }
        }
        Selection selection = Selection.of(elements, caret);
        if (selection.empty()) {
            return Response.error("The selection has no declarations to generalize.");
        }
        WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(selection, request.bodies, monitor);
        Response response = edits(result);
        result.projects().forEach(p -> response.projects.add(p.getElementName()));
        RefactoringStatus status = Changes.status(result, selection.declaration());
        for (RefactoringStatusEntry entry : status.getEntries()) {
            response.messages.add(new Response.Message(severity(entry), entry.getMessage()));
        }
        return response;
    }

    private static String severity(RefactoringStatusEntry entry) {
        return entry.isError() || entry.isFatalError() ? "error" : entry.isWarning() ? "warning" : "info";
    }

    /** The result's edits as a workspace edit, with the analyzed text's hash for each file. */
    static Response edits(WorkspaceAnalysis.Result result) throws CoreException {
        Response response = new Response();
        Map<Path, List<Edit>> byFile = new LinkedHashMap<>();
        for (Edit e : result.edits()) {
            byFile.computeIfAbsent(e.file(), f -> new ArrayList<>()).add(e);
        }
        if (byFile.isEmpty()) {
            return response;
        }
        Lsp.WorkspaceEdit edit = new Lsp.WorkspaceEdit();
        Map<String, Lsp.ChangeAnnotation> annotations = edit.changeAnnotations;
        for (Map.Entry<Path, List<Edit>> entry : byFile.entrySet()) {
            Path file = entry.getKey();
            ICompilationUnit unit = result.unit(file);
            String text = result.sources().get(file).analyzedText(file);
            String uri = unit == null ? null : uri(unit.getResource());
            if (uri == null || text == null) {
                throw new CoreException(Status.error(file + " isn't a file of the workspace"));
            }
            Positions positions = new Positions(text);
            Lsp.TextDocumentEdit document = new Lsp.TextDocumentEdit(uri);
            for (Edit e : entry.getValue()) {
                String id = "wildj-" + (annotations.size() + 1);
                Lsp.Range range = new Lsp.Range(positions.position(e.offset()),
                        positions.position(e.offset() + e.length()));
                annotations.put(id, new Lsp.ChangeAnnotation(e.explanation(), true,
                        file.getFileName() + ":" + (range.start.line + 1)));
                document.edits.add(new Lsp.TextEdit(range, e.replacement(), id));
            }
            edit.documentChanges.add(document);
            response.analyzed.put(uri, sha256(text));
            response.edits += document.edits.size();
        }
        response.edit = edit;
        response.files = byFile.size();
        return response;
    }

    /**
     * The Java elements {@code uri} names in the workspace: a Java file's
     * compilation unit; a folder's project, source folder or package; else
     * the source folders under the folder.
     *
     * @throws IllegalArgumentException if it names none
     */
    static List<IJavaElement> elements(String uri) throws JavaModelException {
        URI location = location(uri);
        IWorkspaceRoot root = ResourcesPlugin.getWorkspace().getRoot();
        // A file or folder can be in several projects (a Maven module's, and its
        // parent's): the one with the shortest workspace path is the module's.
        for (IFile file : shortestFirst(root.findFilesForLocationURI(location))) {
            if (JavaCore.create(file) instanceof ICompilationUnit unit && unit.exists()
                    && unit.getJavaProject().isOnClasspath(unit)) {
                return List.of(unit);
            }
        }
        IContainer[] containers = shortestFirst(root.findContainersForLocationURI(location));
        for (IContainer container : containers) {
            IJavaElement e = JavaCore.create(container);
            if (e != null && e.exists() && (e instanceof IJavaProject || e.getJavaProject().isOnClasspath(e))) {
                return List.of(e);
            }
        }
        for (IContainer container : containers) {
            IJavaProject project = JavaCore.create(container.getProject());
            if (!project.exists()) {
                continue;
            }
            List<IJavaElement> roots = new ArrayList<>();
            for (IPackageFragmentRoot r : project.getPackageFragmentRoots()) {
                if (r.getKind() == IPackageFragmentRoot.K_SOURCE && r.getResource() != null
                        && container.getFullPath().isPrefixOf(r.getResource().getFullPath())) {
                    roots.add(r);
                }
            }
            if (!roots.isEmpty()) {
                return roots;
            }
        }
        throw new IllegalArgumentException(Paths.get(location).getFileName()
                + " isn't in the sources of a Java project the Java language server has imported");
    }

    private static <T extends IResource> T[] shortestFirst(T[] resources) {
        T[] sorted = resources.clone();
        Arrays.sort(sorted, Comparator.comparingInt((T r) -> r.getFullPath().segmentCount()));
        return sorted;
    }

    /**
     * {@code uri} as the workspace's resources are located: VS Code escapes
     * characters Java doesn't ({@code file:///c%3A/...} on Windows), so it is
     * read as a path and turned back into a URI.
     */
    private static URI location(String uri) {
        try {
            return Paths.get(new URI(uri)).toUri();
        } catch (URISyntaxException | IllegalArgumentException | java.nio.file.FileSystemNotFoundException e) {
            throw new IllegalArgumentException("not a file URI: " + uri, e);
        }
    }

    /**
     * A resource's location as a {@code file:///} URI, as VS Code writes them
     * (Java writes {@code file:/...}); null if it has none.
     */
    static String uri(IResource resource) {
        URI location = resource == null ? null : resource.getLocationURI();
        return location == null ? null : location.toString().replaceFirst("^file:/([^/])", "file:///$1");
    }

    /** The SHA-256 of {@code text}'s UTF-8 bytes, in hexadecimal. */
    public static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
