// The request and response of the jdt.ls command wildj.generalizeTypes
// (bundles/io.github.jgaltidor.wildj.ide.jdtls: Request, Response, Lsp), and
// what the extension does with them that needs no VS Code: so the unit tests
// run in Node alone. extension.ts turns the result into VS Code's types.

import { createHash } from 'node:crypto';

/** The command's ID in jdt.ls. */
export const COMMAND = 'wildj.generalizeTypes';

export interface Position {
    line: number;
    character: number;
}

export interface Range {
    start: Position;
    end: Position;
}

/** The command's one argument. */
export interface Request {
    scope: 'selection' | 'project';
    uris: string[];
    position?: Position;
    bodies: boolean;
}

export interface TextEdit {
    range: Range;
    newText: string;
    annotationId?: string;
}

export interface TextDocumentEdit {
    textDocument: { uri: string; version?: number | null };
    edits: TextEdit[];
}

export interface ChangeAnnotation {
    label: string;
    needsConfirmation?: boolean;
    description?: string;
}

export interface WorkspaceEdit {
    documentChanges?: TextDocumentEdit[];
    changeAnnotations?: Record<string, ChangeAnnotation>;
}

export interface Message {
    severity: 'error' | 'warning' | 'info';
    message: string;
}

/** What the command returns. */
export interface Response {
    edit?: WorkspaceEdit | null;
    analyzed?: Record<string, string>;
    messages?: Message[];
    edits?: number;
    files?: number;
    projects?: string[];
}

/** One edit, ready to become a VS Code edit with its metadata. */
export interface PlannedEdit {
    range: Range;
    newText: string;
    label: string;
    description?: string;
}

/** A file's edits. */
export interface FilePlan {
    uri: string;
    edits: PlannedEdit[];
}

/** The SHA-256 of text's UTF-8 bytes, in hexadecimal, as the jdt.ls bundle computes it. */
export function sha256(text: string): string {
    return createHash('sha256').update(text, 'utf8').digest('hex');
}

/**
 * Checks that a response is one: jdt.ls returns null for a command no
 * bundle handles, and anything else would be a version mismatch.
 */
export function checkResponse(value: unknown): Response {
    if (value === null || value === undefined) {
        throw new Error('The Java language server returned nothing for wildj\'s command. Reload the window '
            + '(Developer: Reload Window) so that the Java language server loads wildj; if it still fails, '
            + 'see the Java language server\'s log (Java: Open Java Language Server Log File).');
    }
    if (typeof value !== 'object' || Array.isArray(value)) {
        throw new Error(`The Java language server returned an unexpected result for wildj's command: ${JSON.stringify(value)}`);
    }
    return value as Response;
}

/** The response's edits, by file, each with its annotation's label and description. */
export function plan(response: Response): FilePlan[] {
    const annotations = response.edit?.changeAnnotations ?? {};
    return (response.edit?.documentChanges ?? []).map(doc => ({
        uri: doc.textDocument.uri,
        edits: doc.edits.map(e => {
            const a = e.annotationId === undefined ? undefined : annotations[e.annotationId];
            return {
                range: e.range,
                newText: e.newText,
                label: a?.label ?? 'Generalize Types with Wildcards',
                description: a?.description,
            };
        }),
    }));
}

/**
 * The files whose text isn't the text analyzed: textOf gives a file's
 * current text (its open document's, else the file's), or undefined if it
 * can't be read.
 */
export function changedFiles(response: Response, textOf: (uri: string) => string | undefined): string[] {
    return Object.entries(response.analyzed ?? {})
        .filter(([uri, hash]) => {
            const text = textOf(uri);
            return text === undefined || sha256(text) !== hash;
        })
        .map(([uri]) => uri);
}

/** The messages of one severity. */
export function messages(response: Response, severity: Message['severity']): string[] {
    return (response.messages ?? []).filter(m => m.severity === severity).map(m => m.message);
}

/** "3 edits in 1 file". */
export function countEdits(response: Response): string {
    const edits = response.edits ?? 0;
    const files = response.files ?? 0;
    return `${edits} edit${edits === 1 ? '' : 's'} in ${files} file${files === 1 ? '' : 's'}`;
}

/** The last segment of a URI's path, decoded: a file's name. */
export function fileName(uri: string): string {
    const path = uri.replace(/[?#].*$/, '').replace(/\/+$/, '');
    return decodeURIComponent(path.substring(path.lastIndexOf('/') + 1));
}
