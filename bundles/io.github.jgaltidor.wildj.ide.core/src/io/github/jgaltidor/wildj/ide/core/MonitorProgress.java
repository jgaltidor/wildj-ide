package io.github.jgaltidor.wildj.ide.core;

import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.SubMonitor;

import io.github.jgaltidor.wildj.api.Progress;

/** wildj's {@link Progress} on an Eclipse {@link IProgressMonitor}. */
public final class MonitorProgress implements Progress {

    private final SubMonitor monitor;

    /** Reports to {@code monitor}, which may be null. */
    public MonitorProgress(IProgressMonitor monitor) {
        this.monitor = SubMonitor.convert(monitor);
    }

    @Override
    public void begin(String task, int totalWork) {
        monitor.setTaskName(task);
        monitor.setWorkRemaining(totalWork);
    }

    @Override
    public void subTask(String name) {
        monitor.subTask(name);
    }

    @Override
    public void worked(int work) {
        monitor.worked(work);
    }

    @Override
    public boolean isCanceled() {
        return monitor.isCanceled();
    }
}
