// The VS Code extension: two commands, "Generalize Types in Project with
// Wildcards" and "Generalize Types in Selection with Wildcards", in the Java
// editor's and the Explorer's context menus and the Command Palette. Each
// runs the jdt.ls command wildj.generalizeTypes, which the bundles in
// server/ add to the Java language server of redhat.java (javaExtensions in
// package.json), and applies the edits it returns with VS Code's refactoring
// preview, one entry per edit with wildj's explanation.

import { realpathSync } from 'node:fs';
import { sep } from 'node:path';

import * as vscode from 'vscode';
import {
    COMMAND, Request, Response, changedFiles, checkResponse, countEdits, fileName, messages, plan,
} from './protocol';

const JAVA_EXTENSION = 'redhat.java';

let output: vscode.OutputChannel;

export function activate(context: vscode.ExtensionContext): void {
    output = vscode.window.createOutputChannel('wildj');
    context.subscriptions.push(
        output,
        vscode.commands.registerCommand('wildj.generalizeTypesInProject',
            (uri?: unknown, uris?: unknown) => generalize('project', uri, uris)),
        vscode.commands.registerCommand('wildj.generalizeTypesInSelection',
            (uri?: unknown, uris?: unknown) => generalize('selection', uri, uris)),
        // For the end-to-end test (not in package.json, so not in the Command
        // Palette): the analysis without applying, and applying without the preview.
        vscode.commands.registerCommand('wildj.internal.analyze', (request: Request) => analyze(request)),
        vscode.commands.registerCommand('wildj.internal.apply',
            (response: Response, confirm: boolean) => apply(response, confirm)),
    );
}

export function deactivate(): void {
    // Nothing to release: the subscriptions are disposed by VS Code.
}

/** What a command analyzes: files and folders, and in the Java editor its cursor. */
interface Target {
    uris: vscode.Uri[];
    position?: vscode.Position;
}

/**
 * The target of a command run from a menu or the Command Palette. VS Code
 * passes the Explorer's clicked resource and its whole selection; the Java
 * editor's context menu, the editor's resource alone; the Command Palette,
 * nothing (the active editor). In the editor, the cursor (the selection's
 * start) chooses the declaration, as in Eclipse.
 */
function target(uri: unknown, uris: unknown): Target {
    const editor = vscode.window.activeTextEditor;
    if (Array.isArray(uris) && uris.length > 0 && uris.every(u => u instanceof vscode.Uri)) {
        return { uris };
    }
    if (uri instanceof vscode.Uri) {
        if (editor && editor.document.uri.toString() === uri.toString()) {
            return { uris: [uri], position: editor.selection.start };
        }
        return { uris: [uri] };
    }
    if (editor) {
        return { uris: [editor.document.uri], position: editor.selection.start };
    }
    throw new Error('Open a Java file, or select Java files or folders in the Explorer.');
}

/** Waits for redhat.java's language server in its standard mode, where workspace commands run. */
async function javaReady(): Promise<void> {
    const java = vscode.extensions.getExtension(JAVA_EXTENSION);
    if (!java) {
        throw new Error('wildj needs the extension "Language Support for Java(TM) by Red Hat" (redhat.java).');
    }
    const api = await java.activate();
    if (api?.serverMode === 'LightWeight') {
        throw new Error('The Java language server is in its lightweight (syntax) mode, which can\'t analyze '
            + 'projects. Switch it to standard mode (the {} icon in the status bar, or the setting '
            + 'java.server.launchMode), then run the command again.');
    }
    await api?.serverReady?.();
}

/** Runs the jdt.ls command. */
async function analyze(request: Request): Promise<Response> {
    await javaReady();
    return checkResponse(await vscode.commands.executeCommand('java.execute.workspaceCommand', COMMAND, request));
}

/** A command: analyze the target, report, and apply the edits with the preview. */
async function generalize(scope: Request['scope'], uri: unknown, uris: unknown): Promise<void> {
    try {
        const t = target(uri, uris);
        const notFile = t.uris.find(u => u.scheme !== 'file');
        if (notFile) {
            throw new Error(`${notFile.toString()} isn't a file on disk: save it in a Java project first.`);
        }
        const request: Request = {
            scope,
            uris: t.uris.map(u => u.toString()),
            position: scope === 'selection' && t.position
                ? { line: t.position.line, character: t.position.character } : undefined,
            bodies: vscode.workspace.getConfiguration('wildj').get<boolean>('analyzeMethodBodies', false),
        };
        const response = await vscode.window.withProgress(
            { location: vscode.ProgressLocation.Notification, title: 'Generalizing types with wildcards' },
            () => analyze(request));
        log(request, response);
        await report(response);
    } catch (e) {
        vscode.window.showErrorMessage(`Generalize Types with Wildcards: ${e instanceof Error ? e.message : String(e)}`);
    }
}

/**
 * Shows the response, and applies its edits: an error stops; warnings
 * (compile errors) ask to continue, as Eclipse's wizard does; nothing to
 * change says why.
 */
async function report(response: Response): Promise<void> {
    const errors = messages(response, 'error');
    if (errors.length > 0) {
        vscode.window.showErrorMessage(`Generalize Types with Wildcards: ${errors[0]}`);
        return;
    }
    const warnings = messages(response, 'warning');
    const infos = messages(response, 'info');
    if (!response.edit || !response.edits) {
        const why = infos.join(' ') || 'Nothing to generalize.';
        const more = warnings.length > 0 ? ` ${warnings[0]} (Details: Output, wildj.)` : '';
        vscode.window.showInformationMessage(`Generalize Types with Wildcards: ${why}${more}`);
        return;
    }
    if (warnings.length > 0) {
        const choice = await vscode.window.showWarningMessage(warnings[0],
            { modal: true, detail: warnings.slice(1).join('\n') }, 'Continue');
        if (choice !== 'Continue') {
            return;
        }
    }
    const result = await apply(response, true);
    if (result.error) {
        vscode.window.showErrorMessage(`Generalize Types with Wildcards: ${result.error}`);
    } else if (result.applied && infos.length > 0) {
        vscode.window.showInformationMessage(`Generalize Types with Wildcards: ${infos.join(' ')}`);
    }
}

/**
 * A file of the response as VS Code names it. jdt.ls names files by their
 * real path: under a workspace folder reached through a symbolic link (on
 * macOS, /var is a link to /private/var), VS Code's document has the
 * folder's path, and an edit to the real path would open the file a second
 * time. So a path under a folder's real path is put back under the folder.
 * Uri.file also spells a Windows drive as VS Code does.
 */
function fileUri(uri: string): vscode.Uri {
    const path = vscode.Uri.parse(uri).fsPath;
    for (const folder of vscode.workspace.workspaceFolders ?? []) {
        const named = folder.uri.fsPath;
        let real: string;
        try {
            real = realpathSync.native(named);
        } catch {
            continue;
        }
        if (real !== named && (path === real || path.startsWith(real + sep))) {
            return vscode.Uri.file(named + path.substring(real.length));
        }
    }
    return vscode.Uri.file(path);
}

/**
 * Applies a response's edits, with the refactoring preview if confirm is
 * true, after checking that each file's text is the text analyzed (an open
 * document's, else the file's): a file that changed since is refused, since
 * the edits' positions are in the text analyzed.
 */
async function apply(response: Response, confirm: boolean): Promise<{ applied: boolean; error?: string }> {
    const texts = new Map<string, string>();
    for (const uri of Object.keys(response.analyzed ?? {})) {
        try {
            texts.set(uri, (await vscode.workspace.openTextDocument(fileUri(uri))).getText());
        } catch {
            // Unreadable: changedFiles reports it.
        }
    }
    const changed = changedFiles(response, uri => texts.get(uri));
    if (changed.length > 0) {
        return {
            applied: false,
            error: `${changed.map(fileName).join(', ')} changed after ${changed.length === 1 ? 'it was' : 'they were'}`
                + ' analyzed, so nothing was changed. Run the command again. If this happens again with no change'
                + ' in between, VS Code and the Java language server may be reading the file with different'
                + ' encodings: reopen it with its encoding (Reopen with Encoding, in the status bar), or save it'
                + ' as UTF-8.',
        };
    }
    const edit = new vscode.WorkspaceEdit();
    for (const file of plan(response)) {
        for (const e of file.edits) {
            edit.replace(fileUri(file.uri),
                new vscode.Range(e.range.start.line, e.range.start.character, e.range.end.line, e.range.end.character),
                e.newText, { needsConfirmation: confirm, label: e.label, description: e.description });
        }
    }
    const applied = await vscode.workspace.applyEdit(edit, { isRefactoring: true });
    output.appendLine(applied ? `Applied ${countEdits(response)}.` : 'Not applied (discarded in the preview).');
    return { applied };
}

function log(request: Request, response: Response): void {
    output.appendLine(`[${new Date().toLocaleTimeString()}] Generalize Types in ${request.scope === 'project'
        ? 'Project' : 'Selection'} with Wildcards: ${request.uris.map(fileName).join(', ')}`
        + (request.position ? ` at ${request.position.line + 1}:${request.position.character + 1}` : '')
        + (request.bodies ? ', with method bodies' : ''));
    if (response.projects && response.projects.length > 0) {
        output.appendLine(`  Projects analyzed: ${response.projects.join(', ')}`);
    }
    output.appendLine(`  ${countEdits(response)}`);
    for (const m of response.messages ?? []) {
        output.appendLine(`  ${m.severity}: ${m.message}`);
    }
}
