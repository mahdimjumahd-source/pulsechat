const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied everywhere", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("profiles").doc(ALICE_UID).get());
  await assertFails(unauth.collection("accountIds").doc("PX-123456").get());
  await assertFails(unauth.collection("friendRequests").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("conversations").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("calls").where("participantUids", "array-contains", ALICE_UID).get());
});

test("Private users/{uid} isolates PII strictly to owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      accountId: "PX-123456",
      displayName: "Alice",
      email: "alice@realmail.org",
      language: "ar",
      themeMode: "light",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountId: "PX-999999",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      language: "en",
      updatedAt: pastDate(1000),
    })
  );
});

test("Public profiles & accountIds allow exact lookup, bounded search, and owner-only writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      accountId: "PX-482917",
      displayName: "Alice",
      displayNameLower: "alice",
      online: true,
      lastSeen: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("accountIds").doc("PX-482917").set({
      accountId: "PX-482917",
      userId: ALICE_UID,
      displayName: "Alice",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can get exact accountId and search bounded profiles
  await assertSucceeds(bobDb.collection("accountIds").doc("PX-482917").get());
  await assertFails(bobDb.collection("accountIds").get());
  await assertSucceeds(
    bobDb.collection("profiles")
      .where("displayNameLower", ">=", "ali")
      .where("displayNameLower", "<=", "ali\uf8ff")
      .limit(10)
      .get()
  );
  await assertFails(
    bobDb.collection("profiles")
      .where("displayNameLower", ">=", "ali")
      .where("displayNameLower", "<=", "ali\uf8ff")
      .limit(50)
      .get()
  );
  await assertFails(
    bobDb.collection("profiles").doc(ALICE_UID).update({
      online: false,
      updatedAt: pastDate(500),
    })
  );
  // Reject future timestamp
  await assertFails(
    aliceDb.collection("profiles").doc(ALICE_UID).update({
      online: false,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Friend requests: create, accept by recipient, reject cross-user spoof", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate();
  const reqId = `${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("friendRequests").doc(reqId).set({
      fromUid: ALICE_UID,
      toUid: BOB_UID,
      fromAccountId: "PX-111111",
      fromName: "Alice",
      toAccountId: "PX-222222",
      toName: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unfiltered query rejected
  await assertFails(aliceDb.collection("friendRequests").get());
  // Aligned participantUids query succeeds
  await assertSucceeds(
    bobDb.collection("friendRequests").where("participantUids", "array-contains", BOB_UID).get()
  );
  // Charlie cannot read
  await assertFails(charlieDb.collection("friendRequests").doc(reqId).get());
  // Alice cannot self-accept
  await assertFails(
    aliceDb.collection("friendRequests").doc(reqId).update({
      status: "accepted",
      updatedAt: pastDate(1000),
    })
  );
  // Bob accepts
  await assertSucceeds(
    bobDb.collection("friendRequests").doc(reqId).update({
      status: "accepted",
      updatedAt: pastDate(1000),
    })
  );
  // Terminal state locked: cannot revert accepted -> rejected
  await assertFails(
    bobDb.collection("friendRequests").doc(reqId).update({
      status: "rejected",
      updatedAt: pastDate(500),
    })
  );
});

test("Conversations & messages: aligned memberUids, reply, delete for all, block outsiders", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate();
  const convId = `dm_${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      type: "direct",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      memberAccountIds: { [ALICE_UID]: "PX-111111", [BOB_UID]: "PX-222222" },
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      lastMessageSenderName: "Alice",
      lastMessageAt: now,
      unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 0 },
      typingUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(charlieDb.collection("conversations").doc(convId).get());
  await assertFails(aliceDb.collection("conversations").get());
  await assertSucceeds(
    bobDb.collection("conversations").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Send message
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").set({
      conversationId: convId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderAccountId: "PX-111111",
      type: "text",
      text: "Hello Bob!",
      deliveredToUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      deletedForAll: false,
      deletedForUids: [],
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Extra ghost field or @DocumentId 'id' rejected
  await assertFails(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_2").set({
      id: "msg_2",
      conversationId: convId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderAccountId: "PX-111111",
      type: "text",
      text: "Bad payload",
      deliveredToUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      deletedForAll: false,
      deletedForUids: [],
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob marks read & Charlie denied
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").get()
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveredToUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(500),
    })
  );
  // Bob cannot delete Alice's message for everyone
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      deletedForAll: true,
      text: "",
      updatedAt: pastDate(500),
    })
  );
  // Alice deletes her message for everyone
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      deletedForAll: true,
      text: "",
      updatedAt: pastDate(500),
    })
  );
});

test("Calls: ringing, accept, end, terminal state lock, outsider blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      conversationId: `dm_${ALICE_UID}_${BOB_UID}`,
      callerId: ALICE_UID,
      callerName: "Alice",
      callerAccountId: "PX-111111",
      calleeId: BOB_UID,
      calleeName: "Bob",
      calleeAccountId: "PX-222222",
      participantUids: [ALICE_UID, BOB_UID],
      type: "video",
      status: "ringing",
      callerCandidates: [],
      calleeCandidates: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(charlieDb.collection("calls").doc("call_1").get());
  await assertSucceeds(
    bobDb.collection("calls").where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "accepted",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      screenSharingUid: ALICE_UID,
      screenSharingName: "Alice",
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_1").update({
      screenSharingUid: CHARLIE_UID,
      screenSharingName: "Charlie",
      updatedAt: pastDate(350),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      screenSharingUid: "",
      screenSharingName: "",
      updatedAt: pastDate(300),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      status: "ended",
      updatedAt: pastDate(200),
    })
  );
  // Terminal state lock: cannot reopen ended call
  await assertFails(
    bobDb.collection("calls").doc("call_1").update({
      status: "accepted",
      updatedAt: pastDate(100),
    })
  );
});
