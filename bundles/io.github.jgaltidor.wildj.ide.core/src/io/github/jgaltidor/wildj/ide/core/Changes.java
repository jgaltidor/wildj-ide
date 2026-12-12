package io.github.jgaltidor.wildj.ide.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.eclipse.core.filebuffers.FileBuffers;
import org.eclipse.core.filebuffers.ITextFileBufferManager;
import org.eclipse.core.filebuffers.LocationKind;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.Status;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.ltk.core.refactoring.Change;
import org.eclipse.ltk.core.refactoring.ChangeDescriptor;
import org.eclipse.ltk.core.refactoring.CompositeChange;
import org.eclipse.ltk.core.refactoring.RefactoringChangeDescriptor;
import org.eclipse.ltk.core.refactoring.RefactoringDescriptor;
import org.eclipse.ltk.core.refactoring.RefactoringStatus;
import org.eclipse.ltk.core.refactoring.TextFileChange;
import org.eclipse.text.edits.MultiTextEdit;
import org.eclipse.text.edits.ReplaceEdit;
import org.eclipse.text.edits.TextEditGroup;

import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.api.Problem;
import io.github.jgaltidor.wildj.api.SelectedDeclaration;

/**
 * wildj's edits as Eclipse refactoring changes (LTK), and the analysis's
 * findings as a refactoring status.
 */
public final class Changes {

    /** The name of the change, as the preview and the undo menu show it. */
    public static final String NAME = "Generalize Types with Wildcards";

    private Changes() {
    }

    /**
     * One {@link TextFileChange} per file, with one {@link ReplaceEdit} per
     * edit, each in a group named by the edit's explanation, so the preview
     * lists every edit with why it is safe.
     *
     * @throws CoreException if a file's text changed since it was analyzed
     *                       (offsets would be stale), or can't be read
     */
    public static Change create(WorkspaceAnalysis.Result result) throws CoreException {
        return create(result, null);
    }

    /**
     * As {@link #create(WorkspaceAnalysis.Result)}, with the refactoring
     * history's record of the refactoring: the change returns it from
     * {@link Change#getDescriptor()}, which is what puts the refactoring in
     * the history.
     *
     * @param descriptor the refactoring's descriptor, or null for none
     */
    public static Change create(WorkspaceAnalysis.Result result, RefactoringDescriptor descriptor)
            throws CoreException {
        Map<Path, List<Edit>> byFile = new LinkedHashMap<>();
        for (Edit e : result.edits()) {
            byFile.computeIfAbsent(e.file(), f -> new ArrayList<>()).add(e);
        }
        CompositeChange change = new CompositeChange(NAME) {
            @Override
            public ChangeDescriptor getDescriptor() {
                return descriptor == null ? null : new RefactoringChangeDescriptor(descriptor);
            }
        };
        for (Map.Entry<Path, List<Edit>> entry : byFile.entrySet()) {
            Path file = entry.getKey();
            ICompilationUnit unit = result.unit(file);
            if (unit == null || !(unit.getResource() instanceof IFile resource)) {
                throw new CoreException(Status.error(file + " isn't a file of the workspace"));
            }
            TextFileChange fileChange = new TextFileChange(resource.getName(), resource);
            checkUnchanged(result, file, fileChange);
            MultiTextEdit root = new MultiTextEdit();
            fileChange.setEdit(root);
            fileChange.setTextType("java");
            for (Edit e : entry.getValue()) {
                ReplaceEdit replace = new ReplaceEdit(e.offset(), e.length(), e.replacement());
                root.addChild(replace);
                fileChange.addTextEditGroup(new TextEditGroup(e.explanation(), replace));
            }
            change.add(fileChange);
        }
        // Nothing to change: LTK performs no disabled change, so OK adds nothing
        // to the undo stack or the refactoring history.
        change.setEnabled(!byFile.isEmpty());
        return change;
    }

    /**
     * The text the change will edit (the file's buffer: an open editor's
     * document, else the file) must be the text that was analyzed, or the
     * offsets are stale.
     */
    private static void checkUnchanged(WorkspaceAnalysis.Result result, Path file, TextFileChange change)
            throws CoreException {
        String analyzed = result.sources().get(file).analyzedText(file);
        ITextFileBufferManager buffers = FileBuffers.getTextFileBufferManager();
        IPath path = change.getFile().getFullPath();
        buffers.connect(path, LocationKind.IFILE, new NullProgressMonitor());
        try {
            String current = buffers.getTextFileBuffer(path, LocationKind.IFILE).getDocument().get();
            if (analyzed == null || !analyzed.equals(current)) {
                throw new CoreException(Status.error(change.getFile().getName()
                        + " changed after it was analyzed; run the refactoring again"));
            }
        } finally {
            buffers.disconnect(path, LocationKind.IFILE, new NullProgressMonitor());
        }
    }

    /**
     * What the user should know before applying the edits: a warning per
     * compile error (errors can hide uses from the analysis, as wildj's
     * command line warns; LTK's wizard shows warnings before applying, and
     * the user can continue), and information when nothing is to change: not
     * an error, since code that is already as general as it can be is a fine
     * result (the preview says the refactoring changes no source code).
     */
    public static RefactoringStatus status(WorkspaceAnalysis.Result result) {
        return status(result, null);
    }

    /**
     * {@link #status(WorkspaceAnalysis.Result)}, saying, for a selected
     * {@code declaration} with nothing to change, why: what wildj gives as the
     * reason it can't be generalized, or that it is already as general as it
     * can be.
     */
    public static RefactoringStatus status(WorkspaceAnalysis.Result result, Declaration declaration) {
        RefactoringStatus status = new RefactoringStatus();
        if (!result.problems().isEmpty()) {
            status.addWarning("The analyzed sources have " + result.problems().size()
                    + " compile error" + (result.problems().size() == 1 ? "" : "s")
                    + ", which can hide uses from the analysis. Fix them first for the most reliable result.");
            for (Problem p : result.problems()) {
                status.addWarning(p.file().getFileName() + ":" + p.line() + ": " + p.message());
            }
        }
        if (!result.closed().isEmpty()) {
            status.addWarning("Closed projects that use " + result.projects().get(0).getElementName()
                    + " weren't analyzed: " + String.join(", ", result.closed()) + ". A rewrite they use can keep"
                    + " them from compiling once they're opened. To include them, open them and run the"
                    + " refactoring again.");
        }
        if (result.gaveUp()) {
            status.addWarning("wildj gave up every rewrite: excluding the declarations it couldn't make safe"
                    + " didn't help.");
        }
        if (!result.ecjErrors().isEmpty()) {
            status.addInfo("Some rewrites were given up because Eclipse's compiler would reject the result"
                    + " (javac accepts it): " + result.ecjErrors().size() + " error"
                    + (result.ecjErrors().size() == 1 ? "" : "s") + ", for example "
                    + result.ecjErrors().get(0).file().getFileName() + ":" + result.ecjErrors().get(0).line()
                    + ": " + result.ecjErrors().get(0).message());
        }
        if (result.edits().isEmpty() && declaration != null) {
            String what = Character.toUpperCase(declaration.describe().charAt(0)) + declaration.describe().substring(1);
            String why = result.selected().stream().map(SelectedDeclaration::whyNotRewritable)
                    .filter(Objects::nonNull).findFirst().orElse(null);
            if (result.selected().isEmpty()) {
                status.addInfo(what + " can't be generalized: wildj found no declaration there to generalize.");
            } else if (why != null) {
                status.addInfo(what + " can't be generalized safely: " + why + ".");
            } else {
                status.addInfo(what + " is already as general as it can be.");
            }
        } else if (result.edits().isEmpty()) {
            status.addInfo("No declaration in the selection can be generalized safely.");
        }
        return status;
    }
}
