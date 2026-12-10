package io.github.jgaltidor.wildj.ide.jdtls;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;

/**
 * What VS Code asks the command {@code wildj.generalizeTypes} to analyze, as
 * its one argument, a JSON object:
 *
 * <pre>
 * {"scope": "selection" | "project",
 *  "uris": ["file:///.../Shelter.java", ...],
 *  "position": {"line": 6, "character": 30},
 *  "bodies": false}
 * </pre>
 *
 * <ul>
 * <li>{@code scope}: {@code selection} generalizes what {@code uris} name (Java
 * files, packages, source folders, projects, or folders holding source
 * folders); {@code project}, their whole Java project. The default is
 * {@code selection}.
 * <li>{@code position}: the Java editor's cursor in the one file of
 * {@code uris}, for {@code selection}: the declaration there, else the
 * member around it, else the file (as Eclipse's Java editor). Optional.
 * <li>{@code bodies}: also analyze method bodies (wildj's {@code --bodies}).
 * </ul>
 */
public final class Request {

    /** {@code selection} or {@code project}. */
    public String scope = "selection";

    /** The files and folders, as {@code file:} URIs. */
    public List<String> uris = new ArrayList<>();

    /** The editor's cursor, or null. */
    public Cursor position;

    /** Whether to analyze method bodies too. */
    public boolean bodies;

    /** A zero-based line and UTF-16 character, as LSP's {@code Position}. */
    public static final class Cursor {
        public int line;
        public int character;

        public Cursor() {
        }

        public Cursor(int line, int character) {
            this.line = line;
            this.character = character;
        }
    }

    /** True for the whole project's scope. */
    public boolean wholeProject() {
        return "project".equals(scope);
    }

    /**
     * The request in {@code argument}: a JSON element, as jdt.ls passes
     * command arguments, or any object Gson can turn into one (a map, in
     * tests).
     *
     * @throws IllegalArgumentException if it isn't a request
     */
    public static Request of(Object argument) {
        Gson gson = new Gson();
        JsonElement json = argument instanceof JsonElement e ? e : gson.toJsonTree(argument);
        Request r;
        try {
            r = json == null || !json.isJsonObject() ? null : gson.fromJson(json, Request.class);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("not a request: " + e.getMessage(), e);
        }
        if (r == null) {
            throw new IllegalArgumentException("not a request: " + json);
        }
        if (r.scope == null) {
            r.scope = "selection";
        }
        if (!r.scope.equals("selection") && !r.scope.equals("project")) {
            throw new IllegalArgumentException("unknown scope: " + r.scope);
        }
        if (r.uris == null) {
            r.uris = new ArrayList<>();
        }
        return r;
    }
}
