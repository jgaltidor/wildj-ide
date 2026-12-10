// Unit tests of protocol.ts, in Node alone (node --test): what the extension
// does with the jdt.ls command's response before VS Code's types.

import { strict as assert } from 'node:assert';
import { test } from 'node:test';

import {
    Response, changedFiles, checkResponse, countEdits, fileName, messages, plan, sha256,
} from '../../protocol';

const SHELTER = 'file:///work/zoo/src/main/java/zoo/Shelter.java';

/** A response as the jdt.ls bundle writes it for the sample project (two of its edits). */
const response: Response = {
    edit: {
        documentChanges: [{
            textDocument: { uri: SHELTER },
            edits: [
                {
                    range: { start: { line: 6, character: 28 }, end: { line: 6, character: 42 } },
                    newText: 'Source<? extends Animal>',
                    annotationId: 'wildj-1',
                },
                {
                    range: { start: { line: 16, character: 29 }, end: { line: 16, character: 38 } },
                    newText: 'Sink<? super Cat>',
                    annotationId: 'wildj-2',
                },
            ],
        }],
        changeAnnotations: {
            'wildj-1': { label: 'Source<Animal> -> Source<? extends Animal>: Source\'s T is covariant.', needsConfirmation: true, description: 'Shelter.java:7' },
            'wildj-2': { label: 'Sink<Cat> -> Sink<? super Cat>: Sink\'s T is contravariant.', needsConfirmation: true, description: 'Shelter.java:17' },
        },
    },
    analyzed: { [SHELTER]: sha256('class Shelter {}\n') },
    messages: [
        { severity: 'warning', message: 'The analyzed sources have 1 compile error.' },
        { severity: 'info', message: 'Some rewrites were given up.' },
    ],
    edits: 2,
    files: 1,
    projects: ['zoo'],
};

test('sha256 is the hexadecimal SHA-256 of the UTF-8 bytes', () => {
    assert.equal(sha256(''), 'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855');
    // As the bundle's Java: UTF-8, so a non-ASCII character counts its bytes.
    assert.equal(sha256('é'), sha256(Buffer.from([0xc3, 0xa9]).toString('utf8')));
    assert.notEqual(sha256('a\r\n'), sha256('a\n'));
});

test('plan gives each edit with its annotation', () => {
    const files = plan(response);
    assert.equal(files.length, 1);
    assert.equal(files[0].uri, SHELTER);
    assert.deepEqual(files[0].edits.map(e => [e.range.start.line, e.newText, e.description]), [
        [6, 'Source<? extends Animal>', 'Shelter.java:7'],
        [16, 'Sink<? super Cat>', 'Shelter.java:17'],
    ]);
    assert.match(files[0].edits[0].label, /covariant/);
});

test('plan names an edit without an annotation after the refactoring', () => {
    const files = plan({ edit: { documentChanges: [{ textDocument: { uri: SHELTER }, edits: [
        { range: { start: { line: 0, character: 0 }, end: { line: 0, character: 1 } }, newText: 'x' },
    ] }] } });
    assert.equal(files[0].edits[0].label, 'Generalize Types with Wildcards');
    assert.deepEqual(plan({ messages: [] }), []);
});

test('changedFiles refuses a file whose text isn\'t the text analyzed', () => {
    assert.deepEqual(changedFiles(response, () => 'class Shelter {}\n'), []);
    assert.deepEqual(changedFiles(response, () => 'class Shelter { }\n'), [SHELTER]);
    assert.deepEqual(changedFiles(response, () => undefined), [SHELTER]);
});

test('messages, counts and file names', () => {
    assert.deepEqual(messages(response, 'warning'), ['The analyzed sources have 1 compile error.']);
    assert.deepEqual(messages(response, 'error'), []);
    assert.equal(countEdits(response), '2 edits in 1 file');
    assert.equal(countEdits({ edits: 1, files: 1 }), '1 edit in 1 file');
    assert.equal(countEdits({}), '0 edits in 0 files');
    assert.equal(fileName(SHELTER), 'Shelter.java');
    assert.equal(fileName('file:///work/My%20Zoo/'), 'My Zoo');
});

test('checkResponse refuses what isn\'t a response', () => {
    assert.throws(() => checkResponse(null), /returned nothing/);
    assert.throws(() => checkResponse(undefined), /Reload the window/);
    assert.throws(() => checkResponse('done'), /unexpected result/);
    assert.throws(() => checkResponse([]), /unexpected result/);
    assert.equal(checkResponse(response), response);
});
