package io.github.jgaltidor.wildj.ide.jdtls;

import java.util.List;

import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.jdt.ls.core.internal.IDelegateCommandHandler;

/**
 * jdt.ls's entry point for the command {@code wildj.generalizeTypes}
 * ({@code plugin.xml}): VS Code's Java extension runs it through
 * {@code java.execute.workspaceCommand}, with one argument, a
 * {@link Request}, and gets a {@link Response}.
 *
 * <p>{@code IDelegateCommandHandler} is in an {@code internal} package of
 * jdt.ls, but it is how jdt.ls extensions add commands (vscode-java-debug's
 * and vscode-java-test's do too); this class is the plugin's only use of it,
 * kept apart so the rest runs without jdt.ls.
 */
public final class GeneralizeTypesHandler implements IDelegateCommandHandler {

    @Override
    public Object executeCommand(String commandId, List<Object> arguments, IProgressMonitor monitor)
            throws Exception {
        if (!GeneralizeTypesCommand.ID.equals(commandId)) {
            throw new UnsupportedOperationException("unknown command: " + commandId);
        }
        if (arguments == null || arguments.size() != 1) {
            return Response.error("Can't generalize this selection: the command takes one argument, the request.");
        }
        Request request;
        try {
            request = Request.of(arguments.get(0));
        } catch (IllegalArgumentException e) {
            return Response.error("Can't generalize this selection: " + e.getMessage() + ".");
        }
        return GeneralizeTypesCommand.run(request, monitor);
    }
}
