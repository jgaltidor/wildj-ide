package io.github.jgaltidor.wildj.ide.jdtls;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The parts of LSP's {@code WorkspaceEdit} the command returns, as plain
 * classes that Gson serializes to LSP's JSON. The plugin doesn't use lsp4j's
 * classes: their API changed in lsp4j 1.0 ({@code TextDocumentEdit}'s edits),
 * and the bundle should run in every jdt.ls that VS Code's Java extension
 * ships, whatever its lsp4j.
 */
public final class Lsp {

    private Lsp() {
    }

    /** A {@code WorkspaceEdit} with {@code documentChanges} and {@code changeAnnotations}. */
    public static final class WorkspaceEdit {
        public List<TextDocumentEdit> documentChanges = new ArrayList<>();
        public Map<String, ChangeAnnotation> changeAnnotations = new LinkedHashMap<>();
    }

    /** A {@code TextDocumentEdit}: a file's edits. */
    public static final class TextDocumentEdit {
        public TextDocumentIdentifier textDocument;
        public List<TextEdit> edits = new ArrayList<>();

        public TextDocumentEdit(String uri) {
            textDocument = new TextDocumentIdentifier(uri);
        }
    }

    /**
     * An {@code OptionalVersionedTextDocumentIdentifier} with no version (Gson
     * leaves out the null): jdt.ls doesn't tell its extensions the
     * documents' versions; the client checks the text instead
     * ({@link Response#analyzed}).
     */
    public static final class TextDocumentIdentifier {
        public String uri;
        public Integer version;

        public TextDocumentIdentifier(String uri) {
            this.uri = uri;
        }
    }

    /** An {@code AnnotatedTextEdit}: a replacement, with its annotation's ID. */
    public static final class TextEdit {
        public Range range;
        public String newText;
        public String annotationId;

        public TextEdit(Range range, String newText, String annotationId) {
            this.range = range;
            this.newText = newText;
            this.annotationId = annotationId;
        }
    }

    /** A {@code ChangeAnnotation}. */
    public static final class ChangeAnnotation {
        public String label;
        public boolean needsConfirmation;
        public String description;

        public ChangeAnnotation(String label, boolean needsConfirmation, String description) {
            this.label = label;
            this.needsConfirmation = needsConfirmation;
            this.description = description;
        }
    }

    /** A {@code Range}. */
    public static final class Range {
        public Position start;
        public Position end;

        public Range(Position start, Position end) {
            this.start = start;
            this.end = end;
        }
    }

    /** A {@code Position}: a zero-based line and UTF-16 character. */
    public static final class Position {
        public int line;
        public int character;

        public Position(int line, int character) {
            this.line = line;
            this.character = character;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Position p && p.line == line && p.character == character;
        }

        @Override
        public int hashCode() {
            return Objects.hash(line, character);
        }

        @Override
        public String toString() {
            return line + ":" + character;
        }
    }
}
