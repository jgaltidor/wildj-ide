// Copies the bundles the extension adds to the Java language server into
// server/, under the names package.json's javaExtensions lists: the jdtls and
// core bundles from the Maven build (mvn package, or verify, in the
// repository's root), and wildj from Maven local, in the version the target
// platform reads. Run it after each Maven build: npm run copy-server.

import { copyFileSync, existsSync, mkdirSync, readFileSync, readdirSync, rmSync } from 'node:fs';
import { homedir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const vscodeDir = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const repo = resolve(vscodeDir, '..');
const server = join(vscodeDir, 'server');

/** The bundle's jar in its module's target/ (not the sources jar). */
function built(module) {
    const target = join(repo, 'bundles', module, 'target');
    const jars = existsSync(target)
        ? readdirSync(target).filter(f => f.startsWith(`${module}-`) && f.endsWith('.jar') && !f.includes('-sources'))
        : [];
    if (jars.length !== 1) {
        throw new Error(`expected one jar of ${module} in ${target}, found ${jars.length}: run mvn package in ${repo} first`);
    }
    return join(target, jars[0]);
}

/** wildj's jar in Maven local, in the version the target platform reads. */
function wildj() {
    const target = readFileSync(join(repo, 'releng/io.github.jgaltidor.wildj.ide.target/io.github.jgaltidor.wildj.ide.target.target'), 'utf8');
    const version = /<artifactId>wildj<\/artifactId>\s*<version>([^<]+)<\/version>/.exec(target)?.[1];
    if (!version) {
        throw new Error('no wildj version in the target platform');
    }
    const local = process.env.MAVEN_REPO_LOCAL ?? join(homedir(), '.m2', 'repository');
    const jar = join(local, 'io/github/jgaltidor/wildj', version, `wildj-${version}.jar`);
    if (!existsSync(jar)) {
        throw new Error(`${jar} is missing: run ./gradlew publishToMavenLocal in ../wildj first`);
    }
    return jar;
}

// The extension and the Eclipse plugin are released together, with the same version.
const pom = readFileSync(join(repo, 'pom.xml'), 'utf8');
const mavenVersion = /<artifactId>wildj-ide-parent<\/artifactId>\s*<version>([^<]+)<\/version>/.exec(pom)?.[1];
const extensionVersion = JSON.parse(readFileSync(join(vscodeDir, 'package.json'), 'utf8')).version;
if (mavenVersion?.replace(/-SNAPSHOT$/, '') !== extensionVersion) {
    throw new Error(`package.json's version (${extensionVersion}) isn't the Maven build's (${mavenVersion}) without -SNAPSHOT`);
}

const jars = {
    'io.github.jgaltidor.wildj.jar': wildj(),
    'io.github.jgaltidor.wildj.ide.core.jar': built('io.github.jgaltidor.wildj.ide.core'),
    'io.github.jgaltidor.wildj.ide.jdtls.jar': built('io.github.jgaltidor.wildj.ide.jdtls'),
};
const declared = JSON.parse(readFileSync(join(vscodeDir, 'package.json'), 'utf8')).contributes.javaExtensions
    .map(p => p.replace(/^\.\/server\//, '')).sort();
if (JSON.stringify(declared) !== JSON.stringify(Object.keys(jars).sort())) {
    throw new Error(`package.json's javaExtensions (${declared}) aren't the jars copied (${Object.keys(jars)})`);
}
rmSync(server, { recursive: true, force: true });
mkdirSync(server);
for (const [name, from] of Object.entries(jars)) {
    copyFileSync(from, join(server, name));
    console.log(`server/${name} <- ${from}`);
}
