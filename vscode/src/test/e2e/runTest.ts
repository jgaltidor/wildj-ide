// The end-to-end test's launcher (npm run test:e2e): downloads VS Code
// (stable, or VSCODE_VERSION) into .vscode-test/, installs redhat.java in
// its own extensions folder there, copies examples/sample-project to a
// temporary folder, and opens it in VS Code with this extension, whose
// suite (suite.ts) then runs inside VS Code. Needs server/ (npm run
// copy-server) and a network connection: redhat.java and, for the sample's
// Maven import, Maven's plugins are downloaded.

import { spawnSync } from 'node:child_process';
import { cpSync, mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';

import { downloadAndUnzipVSCode, resolveCliArgsFromVSCodeExecutablePath, runTests } from '@vscode/test-electron';

/** The redhat.java the test runs in (it ships jdt.ls 1.63 and its own Java 25). */
const JAVA_EXTENSION = process.env.JAVA_EXTENSION ?? 'redhat.java@1.58.0';

async function main(): Promise<void> {
    const extension = resolve(__dirname, '../../..');
    const sample = resolve(extension, '../examples/sample-project');
    const vscodeExecutablePath = await downloadAndUnzipVSCode(process.env.VSCODE_VERSION ?? 'stable');
    const extensionsDir = join(extension, '.vscode-test', 'extensions');
    const userDataDir = join(extension, '.vscode-test', 'user-data');
    rmSync(userDataDir, { recursive: true, force: true });
    // Keep the redhat.java installed below: VS Code would update it.
    mkdirSync(join(userDataDir, 'User'), { recursive: true });
    writeFileSync(join(userDataDir, 'User', 'settings.json'), JSON.stringify({
        'extensions.autoUpdate': false,
        'extensions.autoCheckUpdates': false,
    }, null, 2));

    const [cli, ...cliArgs] = resolveCliArgsFromVSCodeExecutablePath(vscodeExecutablePath);
    const install = spawnSync(cli, [...cliArgs, '--extensions-dir', extensionsDir, '--install-extension', JAVA_EXTENSION],
        { stdio: 'inherit', shell: process.platform === 'win32' });
    if (install.status !== 0) {
        throw new Error(`installing ${JAVA_EXTENSION} failed`);
    }

    const workspace = mkdtempSync(join(tmpdir(), 'wildj-e2e-'));
    cpSync(sample, workspace, {
        recursive: true,
        filter: src => !/[\\/](target|\.settings|\.project|\.classpath)$/.test(src),
    });
    mkdirSync(join(workspace, '.vscode'));
    writeFileSync(join(workspace, '.vscode', 'settings.json'), JSON.stringify({
        'java.server.launchMode': 'Standard',
        'java.configuration.updateBuildConfiguration': 'automatic',
        'java.import.gradle.enabled': false,
        'files.refactoring.autoSave': false,
    }, null, 2));
    try {
        await runTests({
            vscodeExecutablePath,
            extensionDevelopmentPath: extension,
            extensionTestsPath: resolve(__dirname, 'suite'),
            launchArgs: [workspace, '--extensions-dir', extensionsDir, '--user-data-dir', userDataDir,
                '--disable-workspace-trust', '--skip-welcome', '--skip-release-notes'],
            extensionTestsEnv: { WILDJ_E2E_WORKSPACE: workspace },
        });
    } finally {
        rmSync(workspace, { recursive: true, force: true });
    }
}

main().catch(e => {
    console.error(e);
    process.exit(1);
});
