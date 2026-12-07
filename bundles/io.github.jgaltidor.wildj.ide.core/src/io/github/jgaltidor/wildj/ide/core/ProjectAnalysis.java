package io.github.jgaltidor.wildj.ide.core;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.OperationCanceledException;
import org.eclipse.jdt.core.IJavaProject;

import io.github.jgaltidor.wildj.api.AnalysisCanceledException;
import io.github.jgaltidor.wildj.api.AnalysisOptions;
import io.github.jgaltidor.wildj.api.Analyzer.RewriteResult;
import io.github.jgaltidor.wildj.jdt.JdtAnalyzer;

/** Runs wildj on a Java project of the workspace. */
public final class ProjectAnalysis {

    private ProjectAnalysis() {
    }

    /**
     * The edits wildj would make to {@code project}'s sources, and the compile
     * errors it saw; nothing is changed.
     *
     * @param monitor progress and cancellation; may be null
     * @throws OperationCanceledException if {@code monitor} is canceled
     */
    public static RewriteResult rewrite(IJavaProject project, AnalysisOptions options, IProgressMonitor monitor)
            throws CoreException {
        ProjectSources sources = ProjectSources.of(project);
        try {
            return new JdtAnalyzer().rewrite(sources, options, new MonitorProgress(monitor));
        } catch (AnalysisCanceledException e) {
            throw new OperationCanceledException();
        }
    }
}
