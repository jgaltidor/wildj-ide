package io.github.jgaltidor.wildj.ide.jdtls;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the command {@code wildj.generalizeTypes} returns, as JSON (jdt.ls
 * serializes it with Gson):
 *
 * <ul>
 * <li>{@code edit}: wildj's edits, as an LSP {@code WorkspaceEdit} with
 * {@code documentChanges} (one {@code TextDocumentEdit} per file, with no
 * version) and one change annotation per edit, labeled by wildj's
 * explanation, which asks for confirmation (so VS Code shows its refactoring
 * preview); null when there is nothing to change or the request failed.
 * <li>{@code analyzed}: for each edited file's URI, the SHA-256 of the text
 * analyzed (UTF-8, in hexadecimal). The edits apply to that text only: the
 * client compares it with the document's text before applying, and refuses a
 * file that has changed.
 * <li>{@code messages}: what the user should know, each with a severity
 * ({@code error}, {@code warning} or {@code info}): an error when nothing
 * could be analyzed (and then no edit); warnings for compile errors; why
 * nothing changes.
 * <li>{@code edits}, {@code files}: how many edits, in how many files.
 * <li>{@code projects}: the names of the projects analyzed: the selection's,
 * then those that depend on it.
 * </ul>
 */
public final class Response {

    public Lsp.WorkspaceEdit edit;
    public Map<String, String> analyzed = new LinkedHashMap<>();
    public List<Message> messages = new ArrayList<>();
    public int edits;
    public int files;
    public List<String> projects = new ArrayList<>();

    /** A message for the user. */
    public static final class Message {
        public String severity;
        public String message;

        public Message(String severity, String message) {
            this.severity = severity;
            this.message = message;
        }

        @Override
        public String toString() {
            return severity + ": " + message;
        }
    }

    /** A response with one error and no edit. */
    static Response error(String message) {
        Response r = new Response();
        r.messages.add(new Message("error", message));
        return r;
    }

    /** True if a message is an error. */
    public boolean failed() {
        return messages.stream().anyMatch(m -> m.severity.equals("error"));
    }
}
