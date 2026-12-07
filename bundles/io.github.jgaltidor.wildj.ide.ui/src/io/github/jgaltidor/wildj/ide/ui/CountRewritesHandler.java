package io.github.jgaltidor.wildj.ide.ui;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.Adapters;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.handlers.HandlerUtil;

import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;

/**
 * Runs wildj on the selected Java project (and the projects that depend on
 * it) in a job and reports how many edits it would make; changes nothing. Phase 1's command, which shows that
 * wildj runs inside Eclipse on the IDE's JDT.
 */
public final class CountRewritesHandler extends AbstractHandler {

    private static final String TITLE = "Count Wildcard Rewrites";

    @Override
    public Object execute(ExecutionEvent event) {
        IJavaProject project = javaProject(HandlerUtil.getCurrentStructuredSelection(event));
        if (project == null) {
            return null;
        }
        Job job = Job.create("wildj: analyzing " + project.getElementName(), monitor -> {
            try {
                WorkspaceAnalysis.Result result = WorkspaceAnalysis.rewrite(Selection.of(project), false, monitor);
                show(message(project, result));
                return Status.OK_STATUS;
            } catch (CoreException e) {
                return Status.error("wildj couldn't analyze " + project.getElementName(), e);
            }
        });
        job.setUser(true);
        job.schedule();
        return null;
    }

    private static IJavaProject javaProject(IStructuredSelection selection) {
        if (selection.size() != 1) {
            return null;
        }
        Object element = selection.getFirstElement();
        IJavaProject javaProject = Adapters.adapt(element, IJavaProject.class);
        if (javaProject != null) {
            return javaProject;
        }
        IProject project = Adapters.adapt(element, IProject.class);
        return project != null ? JavaCore.create(project) : null;
    }

    static String message(IJavaProject project, WorkspaceAnalysis.Result result) {
        long files = result.edits().stream().map(e -> e.file()).distinct().count();
        StringBuilder message = new StringBuilder();
        message.append(project.getElementName()).append(": wildj would make ")
                .append(plural(result.edits().size(), "edit")).append(" in ")
                .append(plural(files, "file")).append(", from signatures only. Nothing was changed.");
        int dependents = result.projects().size() - 1;
        if (dependents > 0) {
            message.append("\n\nThe analysis covered ").append(plural(dependents, "project"))
                    .append(" that depend").append(dependents == 1 ? "s" : "").append(" on it.");
        }
        if (!result.ecjErrors().isEmpty()) {
            message.append("\n\nSome rewrites were given up because Eclipse's compiler would reject the result.");
        }
        if (!result.problems().isEmpty()) {
            message.append("\n\nThe project has ").append(plural(result.problems().size(), "compile error"))
                    .append(", which can make the analysis miss uses.");
        }
        return message.toString();
    }

    private static String plural(long n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }

    private static void show(String message) {
        PlatformUI.getWorkbench().getDisplay().asyncExec(() -> MessageDialog.openInformation(
                PlatformUI.getWorkbench().getModalDialogShellProvider().getShell(), TITLE, message));
    }
}
