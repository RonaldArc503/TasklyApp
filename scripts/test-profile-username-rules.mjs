import { createRequire } from 'node:module';
import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';
import path from 'node:path';

const require = createRequire(path.join(process.env.TASKLY_RULES_DEPS || process.cwd(), 'package.json'));
const { initializeTestEnvironment, assertSucceeds, assertFails } = require('@firebase/rules-unit-testing');
const { doc, collection, getDocs, getDoc, setDoc, updateDoc, deleteDoc, writeBatch, setLogLevel } = require('firebase/firestore');
const host = process.env.FIRESTORE_EMULATOR_HOST;
assert(host && /^(127\.0\.0\.1|localhost):\d+$/.test(host), 'Local emulator required');
const [hostname, port] = host.split(':');
setLogLevel('silent');
const env = await initializeTestEnvironment({
  projectId: 'demo-taskly-profile',
  firestore: {
    host: hostname,
    port: Number(port),
    rules: await readFile(new URL('../firestore.rules', import.meta.url), 'utf8'),
  },
});

function reserve(db, uid, username, previous) {
  const batch = writeBatch(db);
  batch.set(doc(db, 'usernameIndex', username), { uid });
  batch.set(doc(db, 'profileUsernames', uid), { username });
  if (previous) batch.delete(doc(db, 'usernameIndex', previous));
  return batch.commit();
}

try {
  await env.clearFirestore();
  const alice = env.authenticatedContext('alice').firestore();
  const bob = env.authenticatedContext('bob').firestore();
  const guest = env.unauthenticatedContext().firestore();
  await setDoc(doc(alice, 'profiles/alice'), { displayName: 'Alice' });
  await setDoc(doc(bob, 'profiles/bob'), { displayName: 'Bob' });

  await assertFails(setDoc(doc(alice, 'usernameIndex/colibri'), { uid: 'alice' }));
  await assertFails(setDoc(doc(alice, 'profileUsernames/alice'), { username: 'colibri' }));
  await assertFails(reserve(alice, 'alice', 'Colibri'));
  await assertFails(reserve(alice, 'alice', 'ab'));
  await assertFails(reserve(alice, 'alice', '_colibri'));
  await assertFails(reserve(alice, 'bob', 'colibri'));

  const race = await Promise.allSettled([reserve(alice, 'alice', 'colibri'), reserve(bob, 'bob', 'colibri')]);
  assert.equal(race.filter(result => result.status === 'fulfilled').length, 1);
  const winner = race[0].status === 'fulfilled' ? 'alice' : 'bob';
  const [owner, other] = winner === 'alice' ? [alice, bob] : [bob, alice];
  const otherUid = winner === 'alice' ? 'bob' : 'alice';
  assert.deepEqual((await getDoc(doc(other, 'usernameIndex/colibri'))).data(), { uid: winner });
  await assertFails(getDoc(doc(guest, 'usernameIndex/colibri')));
  await assertFails(getDocs(collection(other, 'usernameIndex')));
  await assertFails(getDoc(doc(other, 'profileUsernames', winner)));
  await assertFails(updateDoc(doc(other, 'usernameIndex/colibri'), { uid: otherUid }));
  await assertFails(deleteDoc(doc(owner, 'usernameIndex/colibri')));
  await assertFails(reserve(owner, winner, 'nuevo'));
  await assertSucceeds(reserve(owner, winner, 'nuevo', 'colibri'));
  assert.equal((await getDoc(doc(other, 'usernameIndex/colibri'))).exists(), false);
  await assertSucceeds(reserve(other, otherUid, 'colibri'));
  await assertSucceeds(setDoc(doc(owner, 'profiles', winner), { displayName: 'Edición anterior' }));
  assert.equal((await getDoc(doc(owner, 'profileUsernames', winner))).data().username, 'nuevo');
  console.log('PASS: username format, atomic reservations, concurrent claims, rename and legacy profile writes.');
} finally {
  await env.cleanup();
}
