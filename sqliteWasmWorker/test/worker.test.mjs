import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';

const workerSource = readFileSync(new URL('../worker/worker.js', import.meta.url), 'utf8')
    .replace(/^import .*\n/, '');

async function startWorker({ opfs = true } = {}) {
    const messages = [];
    const finalized = [];
    const closed = [];
    const persisted = [];
    const created = [];
    class Database {
        constructor(name) {
            created.push(name);
        }
        prepare(sql) {
            return { columnCount: 0, finalize: () => finalized.push(sql) };
        }
        close() {
            closed.push(this);
        }
    }
    class OpfsDatabase extends Database {
        constructor(name) {
            if (!opfs) throw new Error('OPFS unavailable');
            super(name);
            persisted.push(name);
        }
    }
    const scope = {
        postMessage: message => messages.push(message),
        sqlite3InitModule: async () => ({
            oo1: { DB: Database, OpfsDb: OpfsDatabase },
            capi: { sqlite3_bind_parameter_count: () => 0 },
        }),
    };
    await runInNewContext(workerSource, scope);
    await Promise.resolve();
    return {
        messages, finalized, closed, persisted, created,
        send: (data, id = 1) => scope.onmessage({ data: { id, data } }),
        receive: data => scope.onmessage({ data }),
    };
}

test('closes database and statement ID zero and finalizes its remaining statements', async () => {
    const worker = await startWorker();
    worker.send({ cmd: 'open', fileName: 'demo.db' });
    assert.equal(worker.messages.at(-1).data.databaseId, 0);
    assert.deepEqual(worker.persisted, ['demo.db']);
    worker.send({ cmd: 'prepare', databaseId: 0, sql: 'SELECT 1' });
    assert.equal(worker.messages.at(-1).data.statementId, 0);
    worker.send({ cmd: 'close', statementId: 0 });
    worker.send({ cmd: 'step', statementId: 0, bindings: [] });
    assert.match(worker.messages.at(-1).error, /Invalid statement ID/);
    worker.send({ cmd: 'prepare', databaseId: 0, sql: 'SELECT 2' });
    worker.send({ cmd: 'close', databaseId: 0 });
    worker.send({ cmd: 'prepare', databaseId: 0, sql: 'SELECT 3' });
    assert.match(worker.messages.at(-1).error, /Invalid database ID/);
    assert.deepEqual(worker.finalized, ['SELECT 1', 'SELECT 2']);
    assert.equal(worker.closed.length, 1);
});

test('shares a disposable database for concurrent opens when OPFS is unavailable', async () => {
    const worker = await startWorker({ opfs: false });
    worker.send({ cmd: 'open', fileName: 'demo.db' });
    worker.send({ cmd: 'open', fileName: 'demo.db' });
    assert.deepEqual(worker.created, [':memory:']);
    worker.send({ cmd: 'close', databaseId: 0 });
    assert.equal(worker.closed.length, 0);
    worker.send({ cmd: 'close', databaseId: 1 });
    assert.equal(worker.closed.length, 1);
});

test('returns errors for malformed and unknown commands', async () => {
    const worker = await startWorker();
    worker.receive(null);
    assert.match(worker.messages.at(-1).error, /missing 'data'/);
    worker.send({ cmd: null });
    assert.match(worker.messages.at(-1).error, /missing 'cmd'/);
    worker.send({ cmd: 'constructor' });
    assert.match(worker.messages.at(-1).error, /unknown command/);
});
