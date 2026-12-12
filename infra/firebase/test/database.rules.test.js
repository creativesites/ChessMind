// Realtime Database rules tests (docs/DATA_MODEL.md §2).
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { ref, get, set } from 'firebase/database';

let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-chessmind',
    database: { rules: readFileSync(new URL('../database.rules.json', import.meta.url), 'utf8'), host: '127.0.0.1', port: 9000 },
  });
});
after(() => env.cleanup());

beforeEach(async () => {
  await env.clearDatabase();
  await env.withSecurityRulesDisabled(async (ctx) => {
    await set(ref(ctx.database(), 'live/g1'), { meta: { white: 'dana', black: 'kofi' }, state: { ply: 0 } });
  });
});

const db = (uid) => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).database();

test('live games are readable by their two players only', async () => {
  await assertSucceeds(get(ref(db('dana'), 'live/g1')));
  await assertSucceeds(get(ref(db('kofi'), 'live/g1')));
  await assertFails(get(ref(db('eve'), 'live/g1')));
  await assertFails(get(ref(db(null), 'live/g1')));
});

test('nobody writes live game state from a client (moves go through the API)', async () => {
  await assertFails(set(ref(db('dana'), 'live/g1/state/ply'), 1));
  await assertFails(set(ref(db('dana'), 'live/g1/moves/0'), 'e2e4'));
  await assertFails(set(ref(db('dana'), 'live/g2'), { meta: { white: 'dana', black: 'eve' } }));
});

test('players write only their own presence, in the expected shape', async () => {
  await assertSucceeds(set(ref(db('dana'), 'presence/dana'), { online: true, lastSeen: 1 }));
  await assertFails(set(ref(db('dana'), 'presence/kofi'), { online: false, lastSeen: 1 }));
  await assertFails(set(ref(db('dana'), 'presence/dana'), { online: 'yes', lastSeen: 1 }));
  await assertFails(set(ref(db('dana'), 'presence/dana'), { online: true, lastSeen: 1, admin: true }));
});

test('root is closed', async () => {
  await assertFails(get(ref(db('dana'), '/')));
  await assertFails(set(ref(db('dana'), 'anything'), 1));
});
