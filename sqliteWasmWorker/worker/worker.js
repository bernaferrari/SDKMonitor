import sqlite3InitModule from '@sqlite.org/sqlite-wasm';

let sqlite3 = null;
let initializationError = null;

// Maps to track of active database connections and prepared statements by their unique IDs.
const databases = new Map(); // stores databaseId -> SQLiteDbObject
const statements = new Map(); // stores statementId -> { databaseId, statement }
const memoryDatabases = new Map(); // stores fileName -> in-memory database

// Counters to generate unique IDs for new database connections and statements.
let nextDatabaseId = 0;
let nextStatementId = 0;

function openRequest(id, requestData) {
    try {
        const newDatabaseId = nextDatabaseId++;
        const { fileName } = requestData;
        if (typeof fileName !== 'string' || fileName.length === 0) {
            throw new Error("Missing database file name.");
        }
        let database = memoryDatabases.get(fileName);
        if (!database) {
            try {
                database = new sqlite3.oo1.OpfsDb(fileName);
            } catch {
                // The demo has disposable data and can run when OPFS is unavailable.
                database = new sqlite3.oo1.DB(':memory:', 'c');
                memoryDatabases.set(fileName, database);
            }
        }
        databases.set(newDatabaseId, { fileName, database });
        postMessage({'id': id, data: {'databaseId': newDatabaseId}});
    } catch (error) {
        postMessage({'id': id, error: error.message});
    }
}

function prepareRequest(id, requestData) {
    try {
        const newStatementId = nextStatementId++;
        const resultData = {
            'statementId': newStatementId,
            'parameterCount': 0,
            'columnNames': []
        };
        const database = databases.get(requestData.databaseId)?.database;
        if (!database) {
            postMessage({'id': id, error: "Invalid database ID: " + requestData.databaseId});
            return;
        }
        const statement = database.prepare(requestData.sql);
        resultData.parameterCount = sqlite3.capi.sqlite3_bind_parameter_count(statement);
        for (let i = 0; i < statement.columnCount; i++) {
            resultData.columnNames.push(sqlite3.capi.sqlite3_column_name(statement, i));
        }
        statements.set(newStatementId, { databaseId: requestData.databaseId, statement });
        postMessage({'id': id, data: resultData});
    } catch (error) {
        postMessage({'id': id, error: error.message});
    }
}

function stepRequest(id, requestData) {
    const statement = statements.get(requestData.statementId)?.statement;
    if (!statement) {
        postMessage({'id': id, error: "Invalid statement ID: " + requestData.statementId});
        return;
    }
    try {
        const resultData = {
            'rows': [],
            'columnTypes': []
        };
        statement.reset()
        statement.clearBindings()
        for (let i = 0; i < requestData.bindings.length; i++) {
            statement.bind(i + 1, requestData.bindings[i]);
        }
        while (statement.step()) {
            if (!resultData.columnTypes.length) {
                for (let i = 0; i < statement.columnCount; i++) {
                    resultData.columnTypes.push(sqlite3.capi.sqlite3_column_type(statement, i));
                }
            }
            resultData.rows.push(statement.get([]));
        }
        postMessage({'id': id, data: resultData});
    } catch (error) {
        postMessage({'id': id, error: error.message});
    }
}

function closeRequest(id, requestData) {
    try {
        if (requestData.statementId != null) {
            const entry = statements.get(requestData.statementId);
            if (!entry) throw new Error("Invalid statement ID: " + requestData.statementId);
            entry.statement.finalize();
            statements.delete(requestData.statementId);
        }

        if (requestData.databaseId != null) {
            const entry = databases.get(requestData.databaseId);
            if (!entry) throw new Error("Invalid database ID: " + requestData.databaseId);
            for (const [statementId, statementEntry] of statements) {
                if (statementEntry.databaseId === requestData.databaseId) {
                    statementEntry.statement.finalize();
                    statements.delete(statementId);
                }
            }

            const stillOpen = [...databases].some(([databaseId, other]) =>
                databaseId !== requestData.databaseId && other.database === entry.database
            );
            if (!stillOpen) {
                entry.database.close();
                if (memoryDatabases.get(entry.fileName) === entry.database) {
                    memoryDatabases.delete(entry.fileName);
                }
            }
            databases.delete(requestData.databaseId);
        }
    } catch (error) {
        postMessage({'id': id, error: error.message});
    }
}

// A map that links command names (strings) to their respective handler functions.
const commandMap = {
    'open': openRequest,
    'prepare': prepareRequest,
    'step': stepRequest,
    'close': closeRequest,
};

function handleMessage(e) {
    const requestMsg = e.data;
    const id = requestMsg?.id;
    if (!requestMsg?.data || typeof requestMsg.data !== 'object') {
        postMessage({ id, error: "Invalid request, missing 'data'." });
        return;
    }
    if (typeof requestMsg.data.cmd !== 'string') {
        postMessage({ id, error: "Invalid request, missing 'cmd'." });
        return;
    }
    if (initializationError) {
        postMessage({ id, error: initializationError });
        return;
    }
    const command = requestMsg.data.cmd;
    const requestHandler = Object.hasOwn(commandMap, command) ? commandMap[command] : null;
    if (requestHandler) {
        requestHandler(requestMsg.id, requestMsg.data);
    } else {
        postMessage(
            {'id': requestMsg.id, 'error': "Invalid request, unknown command: '" + command + "'."}
        );
    }
}

const messageQueue = [];
globalThis.onmessage = (e) => {
    if (sqlite3 || initializationError) {
        handleMessage(e);
    } else {
        messageQueue.push(e);
    }
};

sqlite3InitModule().then(instance => {
    sqlite3 = instance;
}, error => {
    initializationError = error?.message || "Could not initialize SQLite.";
}).then(() => {
    for (const message of messageQueue) handleMessage(message);
    messageQueue.length = 0;
});
