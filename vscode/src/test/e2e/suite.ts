// The end-to-end test, inside VS Code with redhat.java and this extension,
// on a copy of examples/sample-project (runTest.ts): the bundles load into
// redhat.java's jdt.ls, its command returns the edits the user guide
// describes (the core's, as Eclipse makes them), the cursor selects one
// declaration, a file changed after the analysis is refused, and the edits
// apply. It drives the extension's internal commands, which skip the
// refactoring preview (it waits for a click).

import { strict as assert } from 'node:assert';
import { join } from 'node:path';

import * as vscode from 'vscode';

import { Request, Response, sha256 } from '../../protocol';

const workspace = process.env.WILDJ_E2E_WORKSPACE as string;
const shelter = vscode.Uri.file(join(workspace, 'src/main/java/zoo/Shelter.java'));

async function analyze(request: Partial<Request>): Promise<Response> {
    return vscode.commands.executeCommand<Response>('wildj.internal.analyze',
        { scope: 'selection', uris: [shelter.toString()], bodies: false, ...request });
}

/** Each edit as `line: newText`, one-based. */
function describe(response: Response): string[] {
    return (response.edit?.documentChanges ?? []).flatMap(d => d.edits.map(e => `${e.range.start.line + 1}: ${e.newText}`));
}

/** Waits until jdt.ls has imported the sample (its first analyses fail: the file isn't in a project yet). */
async function waitForImport(): Promise<void> {
    // The internal commands aren't in package.json, so calling them doesn't activate the extension.
    const wildj = vscode.extensions.getExtension('jgaltidor.wildj');
    assert.ok(wildj, 'the extension is loaded');
    await wildj.activate();
    const java = vscode.extensions.getExtension('redhat.java');
    assert.ok(java, 'redhat.java is installed');
    const api = await java.activate();
    await api.serverReady();
    const deadline = Date.now() + 5 * 60_000;
    for (;;) {
        const response = await analyze({ scope: 'project' });
        if (!(response.messages ?? []).some(m => m.severity === 'error')) {
            return;
        }
        if (Date.now() > deadline) {
            assert.fail(`the sample wasn't imported: ${JSON.stringify(response.messages)}`);
        }
        await new Promise(r => setTimeout(r, 2000));
    }
}

const tests: [string, () => Promise<void>][] = [
    ['the whole project gets the three edits the user guide describes', async () => {
        const response = await analyze({ scope: 'project' });
        assert.deepEqual(response.messages, []);
        assert.deepEqual(describe(response), [
            '7: Source<? extends Animal>',
            '17: Sink<? super Cat>',
            '22: Sink<? super Cat>',
        ]);
        const doc = await vscode.workspace.openTextDocument(shelter);
        assert.deepEqual(Object.values(response.analyzed ?? {}), [sha256(doc.getText())]);
        const annotations = Object.values(response.edit?.changeAnnotations ?? {});
        assert.equal(annotations.length, 3);
        assert.ok(annotations.every(a => a.needsConfirmation));
        assert.match(annotations[0].label, /^Source<Animal> -> Source<\? extends Animal>/);
    }],
    ['the cursor on a parameter selects it alone', async () => {
        const doc = await vscode.workspace.openTextDocument(shelter);
        const line = 21;
        const character = doc.lineAt(line).text.indexOf('to)') + 1;
        assert.deepEqual(describe(await analyze({ position: { line, character } })), ['22: Sink<? super Cat>']);
    }],
    ['a file changed after the analysis is refused', async () => {
        const response = await analyze({ scope: 'project' });
        const editor = await vscode.window.showTextDocument(shelter);
        await editor.edit(b => b.insert(new vscode.Position(0, 0), '// changed\n'));
        try {
            const result = await vscode.commands.executeCommand<{ applied: boolean; error?: string }>(
                'wildj.internal.apply', response, false);
            assert.equal(result.applied, false);
            assert.match(result.error ?? '', /Shelter\.java changed after it was analyzed/);
        } finally {
            await vscode.commands.executeCommand('workbench.action.files.revert');
        }
    }],
    ['the edits apply, and a second run finds nothing more', async () => {
        const response = await analyze({ scope: 'project' });
        const result = await vscode.commands.executeCommand<{ applied: boolean; error?: string }>(
            'wildj.internal.apply', response, false);
        assert.deepEqual(result, { applied: true });
        const text = (await vscode.workspace.openTextDocument(shelter)).getText();
        assert.match(text, /count\(Source<\? extends Animal> animals\)/);
        assert.match(text, /adopt\(Sink<\? super Cat> home, Cat cat\)/);
        assert.match(text, /move\(Source<Cat> from, Sink<\? super Cat> to\)/);
        // jdt.ls reads the edited, unsaved document.
        const again = await analyze({ scope: 'project' });
        assert.equal(again.edit ?? null, null);
        assert.deepEqual(again.messages, [{ severity: 'info', message: 'No declaration in the selection can be generalized safely.' }]);
    }],
];

export async function run(): Promise<void> {
    await waitForImport();
    const failures: string[] = [];
    for (const [name, body] of tests) {
        try {
            await body();
            console.log(`  ✔ ${name}`);
        } catch (e) {
            console.log(`  ✘ ${name}\n${e instanceof Error ? e.stack : e}`);
            failures.push(name);
        }
    }
    console.log(`${tests.length - failures.length} passed, ${failures.length} failed`);
    if (failures.length > 0) {
        throw new Error(`failed: ${failures.join('; ')}`);
    }
}
