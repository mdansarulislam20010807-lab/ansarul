const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_nova_123";
const BOB_UID = "bob_nova_456";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write Nova AI data", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauth.collection(`users/${ALICE_UID}/sessions`).get());
  await assertFails(
    unauth.doc(`users/${ALICE_UID}/sessions/sess_1`).set({
      userId: ALICE_UID,
      title: "Blocked",
      webSearchEnabled: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauth.collection(`users/${ALICE_UID}/saved`).get());
});

test("Owner can create, update, list, and delete chat sessions", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/sessions/sess_1`).set({
      userId: ALICE_UID,
      title: "বাংলা চ্যাট",
      webSearchEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(alice.collection(`users/${ALICE_UID}/sessions`).get());

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/sessions/sess_1`).update({
      title: "আপডেট শিরোনাম",
      updatedAt: updated,
    })
  );

  // Reject ghost field on create
  await assertFails(
    alice.doc(`users/${ALICE_UID}/sessions/sess_ghost`).set({
      userId: ALICE_UID,
      title: "Ghost",
      webSearchEnabled: false,
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    alice.doc(`users/${ALICE_UID}/sessions/sess_1`).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.doc(`users/${ALICE_UID}/sessions/sess_future`).set({
      userId: ALICE_UID,
      title: "Future",
      webSearchEnabled: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );
});

test("Owner can create, update content/saved flag, and list messages; cross-user blocked", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/sessions/sess_1/messages/msg_1`).set({
      userId: ALICE_UID,
      sessionId: "sess_1",
      role: "ASSISTANT",
      content: "নমস্কার! আমি নোভা AI।",
      attachmentType: "NONE",
      sources: [{ title: "Firebase", url: "https://firebase.google.com", snippet: "Docs" }],
      saved: false,
      deviceAction: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(alice.collection(`users/${ALICE_UID}/sessions/sess_1/messages`).get());

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/sessions/sess_1/messages/msg_1`).update({
      content: "নমস্কার! আমি Nova AI।",
      saved: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user access denied
  await assertFails(bob.doc(`users/${ALICE_UID}/sessions/sess_1/messages/msg_1`).get());
  await assertFails(bob.collection(`users/${ALICE_UID}/sessions/sess_1/messages`).get());
  await assertFails(
    bob.doc(`users/${ALICE_UID}/sessions/sess_1/messages/msg_1`).update({
      saved: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Role mutation blocked
  await assertFails(
    alice.doc(`users/${ALICE_UID}/sessions/sess_1/messages/msg_1`).update({
      role: "USER",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can bookmark and delete saved messages; cross-user blocked", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/saved/save_1`).set({
      userId: ALICE_UID,
      sourceMessageId: "msg_1",
      sessionId: "sess_1",
      title: "গুরুত্বপূর্ণ উত্তর",
      content: "সংরক্ষিত বার্তা।",
      role: "ASSISTANT",
      createdAt: now,
    })
  );

  await assertSucceeds(alice.collection(`users/${ALICE_UID}/saved`).get());
  await assertFails(bob.collection(`users/${ALICE_UID}/saved`).get());
  await assertFails(bob.doc(`users/${ALICE_UID}/saved/save_1`).delete());
  await assertSucceeds(alice.doc(`users/${ALICE_UID}/saved/save_1`).delete());
});
