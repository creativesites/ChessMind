// Firestore rules tests (docs/FIREBASE_GCP_ARCHITECTURE.md §6). Run with `npm test` (starts the emulators).
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc, updateDoc, deleteDoc } from 'firebase/firestore';

let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-chessmind',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8'), host: '127.0.0.1', port: 8081 },
  });
});
after(() => env.cleanup());

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'users/dana'), { displayName: 'Dana', avatarHue: 40, seedRating: 1150, status: 'active' });
    await setDoc(doc(db, 'games/g1'), { participants: ['dana', 'kofi'], moves: ['e2e4'] });
    await setDoc(doc(db, 'games/g1/review/main'), { summary: 'x' });
    await setDoc(doc(db, 'ratings/dana/pools/ai_rapid'), { rating: 1184 });
    await setDoc(doc(db, 'entitlements/dana'), { tier: 'free' });
    await setDoc(doc(db, 'opponentMemory/marco_dana'), { games: 5 });
    await setDoc(doc(db, 'opponents/marco'), { name: 'Marco Reyes' });
    await setDoc(doc(db, 'opponents/marco/versions/v1'), { engine: 'secret-config' });
    await setDoc(doc(db, 'users/dana/drills/d1'), { fen: 'x', attempts: 1 });
    await setDoc(doc(db, 'idempotency/k1'), { body: '{}' });
  });
});

const dana = () => env.authenticatedContext('dana').firestore();
const eve = () => env.authenticatedContext('eve').firestore();
const anon = () => env.unauthenticatedContext().firestore();

test('owner reads own profile; others and signed-out cannot', async () => {
  await assertSucceeds(getDoc(doc(dana(), 'users/dana')));
  await assertFails(getDoc(doc(eve(), 'users/dana')));
  await assertFails(getDoc(doc(anon(), 'users/dana')));
});

test('owner may change only displayName and avatarHue, with validation', async () => {
  await assertSucceeds(updateDoc(doc(dana(), 'users/dana'), { displayName: 'Dana K', avatarHue: 200 }));
  await assertFails(updateDoc(doc(dana(), 'users/dana'), { seedRating: 2800 }));
  await assertFails(updateDoc(doc(dana(), 'users/dana'), { displayName: '' }));
  await assertFails(updateDoc(doc(dana(), 'users/dana'), { avatarHue: 999 }));
  await assertFails(updateDoc(doc(eve(), 'users/dana'), { displayName: 'Hacked' }));
  await assertFails(deleteDoc(doc(dana(), 'users/dana')));
  await assertFails(setDoc(doc(eve(), 'users/eve'), { displayName: 'Eve', avatarHue: 1 }));
});

test('settings are validated', async () => {
  const ref = doc(dana(), 'users/dana/private/settings');
  await assertSucceeds(setDoc(ref, { board: '2d', theme: 'walnut', coachLevel: 'direct', cloudExplanations: false }));
  await assertFails(setDoc(ref, { board: '4d' }));
  await assertFails(setDoc(ref, { coachLevel: 'shouty' }));
  await assertFails(setDoc(ref, { isAdmin: true }));
  await assertFails(setDoc(doc(eve(), 'users/dana/private/settings'), { board: '2d' }));
});

test('ratings, entitlements and games are server-written', async () => {
  await assertSucceeds(getDoc(doc(dana(), 'ratings/dana/pools/ai_rapid')));
  await assertFails(setDoc(doc(dana(), 'ratings/dana/pools/ai_rapid'), { rating: 2900 }));
  await assertFails(getDoc(doc(eve(), 'ratings/dana/pools/ai_rapid')));
  await assertSucceeds(getDoc(doc(dana(), 'entitlements/dana')));
  await assertFails(setDoc(doc(dana(), 'entitlements/dana'), { tier: 'pro' }));
  await assertFails(setDoc(doc(dana(), 'games/g2'), { participants: ['dana'], result: '1-0' }));
  await assertFails(updateDoc(doc(dana(), 'games/g1'), { result: '1-0' }));
});

test('games and reviews are readable by participants only', async () => {
  await assertSucceeds(getDoc(doc(dana(), 'games/g1')));
  await assertSucceeds(getDoc(doc(dana(), 'games/g1/review/main')));
  await assertFails(getDoc(doc(eve(), 'games/g1')));
  await assertFails(getDoc(doc(eve(), 'games/g1/review/main')));
});

test('opponent memory is private to the player it describes', async () => {
  await assertSucceeds(getDoc(doc(dana(), 'opponentMemory/marco_dana')));
  await assertFails(getDoc(doc(eve(), 'opponentMemory/marco_dana')));
});

test('opponent profiles are public to players; engine versions are not', async () => {
  await assertSucceeds(getDoc(doc(eve(), 'opponents/marco')));
  await assertFails(getDoc(doc(anon(), 'opponents/marco')));
  await assertFails(getDoc(doc(dana(), 'opponents/marco/versions/v1')));
});

test('drill attempts can only go up', async () => {
  const ref = doc(dana(), 'users/dana/drills/d1');
  await assertSucceeds(updateDoc(ref, { attempts: 2 }));
  await assertFails(updateDoc(ref, { attempts: 0 }));
  await assertFails(updateDoc(ref, { fen: 'changed' }));
});

test('operational collections are closed', async () => {
  await assertFails(getDoc(doc(dana(), 'idempotency/k1')));
  await assertFails(setDoc(doc(dana(), 'deletionJobs/dana'), { status: 'done' }));
});
