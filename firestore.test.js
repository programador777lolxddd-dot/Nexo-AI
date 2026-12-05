const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "programador777lolxddd@gmail.com";
const ALICE_UID = "alice_123";
const ALICE_EMAIL = "alice@example.com";
const BOB_UID = "bob_456";
const BOB_EMAIL = "bob@example.com";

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function makeConversationPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    title: "Arquitectura en Kotlin",
    modeId: "code",
    lastMessagePreview: "Explicación de coroutines y StateFlow",
    messageCount: 2,
    pinned: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makeMessagePayload(uid, overrides = {}) {
  return {
    userId: uid,
    role: "user",
    text: "¿Cómo estructuro un ViewModel con StateFlow?",
    modeId: "code",
    hasAttachment: false,
    modelUsed: "",
    deepThinking: false,
    orderIndex: 0,
    createdAt: new Date(Date.now() - 1000),
    ...overrides,
  };
}

function makeAllowedUserPayload(email, addedBy, note = "Invitado") {
  return {
    email,
    addedBy,
    note,
    createdAt: new Date(Date.now() - 1000),
  };
}

async function seedAllowlist(email, addedBy = ADMIN_UID) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("allowed_users")
      .doc(email)
      .set(makeAllowedUserPayload(email, addedBy));
  });
}

test("Unauthenticated user: cannot read, list, or write anything", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("allowed_users").get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/conversations`).get());
  await assertFails(
    unauthDb
      .collection(`users/${ALICE_UID}/conversations`)
      .doc("conv_1")
      .set(makeConversationPayload(ALICE_UID))
  );
});

test("RLS Allowlist: non-allowlisted user and unverified email spoofers are denied", async () => {
  const strangerDb = testEnv
    .authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true })
    .firestore();

  // Stranger can check only their own allowlist doc (which does not exist), cannot list all
  await assertSucceeds(strangerDb.collection("allowed_users").doc(BOB_EMAIL).get());
  await assertFails(strangerDb.collection("allowed_users").get());
  await assertFails(strangerDb.collection("allowed_users").doc(ALICE_EMAIL).get());
  await assertFails(
    strangerDb.collection("allowed_users").doc(BOB_EMAIL).set(makeAllowedUserPayload(BOB_EMAIL, BOB_UID))
  );

  // Stranger cannot list, create, or read even their own conversations
  await assertFails(strangerDb.collection(`users/${BOB_UID}/conversations`).get());
  await assertFails(
    strangerDb
      .collection(`users/${BOB_UID}/conversations`)
      .doc("conv_1")
      .set(makeConversationPayload(BOB_UID))
  );

  // Spoofed admin email with email_verified: false MUST fail
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();
  await assertFails(spoofDb.collection("allowed_users").get());
  await assertFails(spoofDb.collection(`users/spoof_uid/conversations`).get());
  await assertFails(
    spoofDb
      .collection(`users/spoof_uid/conversations`)
      .doc("conv_1")
      .set(makeConversationPayload("spoof_uid"))
  );
});

test("RLS Admin: bootstrapped admin can manage allowed_users and use conversations", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();

  await assertSucceeds(
    adminDb
      .collection("allowed_users")
      .doc(ALICE_EMAIL)
      .set(makeAllowedUserPayload(ALICE_EMAIL, ADMIN_UID, "Equipo"))
  );
  await assertSucceeds(adminDb.collection("allowed_users").get());
  await assertSucceeds(
    adminDb
      .collection(`users/${ADMIN_UID}/conversations`)
      .doc("conv_admin")
      .set(makeConversationPayload(ADMIN_UID))
  );
  await assertSucceeds(adminDb.collection("allowed_users").doc(ALICE_EMAIL).delete());
});

test("Allowlisted owner: valid conversation create, list, partial update, and messages succeed", async () => {
  await seedAllowlist(ALICE_EMAIL);
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true })
    .firestore();
  const convRef = aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1");

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/conversations`).get());
  await assertSucceeds(convRef.set(makeConversationPayload(ALICE_UID)));

  const msgsRef = convRef.collection("messages");
  await assertSucceeds(msgsRef.doc("msg_0").set(makeMessagePayload(ALICE_UID, { orderIndex: 0 })));
  await assertSucceeds(
    msgsRef.doc("msg_1").set(
      makeMessagePayload(ALICE_UID, {
        role: "model",
        text: "Usa MutableStateFlow privado y StateFlow público.",
        modelUsed: "gemini-4-hydrogen",
        deepThinking: true,
        orderIndex: 1,
      })
    )
  );
  await assertSucceeds(msgsRef.orderBy("orderIndex", "asc").get());
  await assertSucceeds(
    convRef.update({
      title: "Coroutines en Kotlin",
      pinned: true,
      messageCount: 2,
      lastMessagePreview: "Usa MutableStateFlow privado...",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation: even allowlisted Bob cannot read or modify Alice's conversations", async () => {
  await seedAllowlist(ALICE_EMAIL);
  await seedAllowlist(BOB_EMAIL);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").set(makeConversationPayload(ALICE_UID));
    await db
      .collection(`users/${ALICE_UID}/conversations/conv_1/messages`)
      .doc("msg_0")
      .set(makeMessagePayload(ALICE_UID));
  });

  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true })
    .firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/conversations`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").update({ pinned: true })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).get());
});

test("Shadow updates, extra @DocumentId field, immutable fields, invalid enums, and future timestamps fail", async () => {
  await seedAllowlist(ALICE_EMAIL);
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true })
    .firestore();
  const convRef = aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1");

  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/conversations`)
      .doc("conv_bad_id")
      .set(makeConversationPayload(ALICE_UID, { id: "conv_bad_id" }))
  );
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/conversations`)
      .doc("conv_ghost")
      .set(makeConversationPayload(ALICE_UID, { isAdmin: true }))
  );
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/conversations`)
      .doc("conv_bad_mode")
      .set(makeConversationPayload(ALICE_UID, { modeId: "hack" }))
  );
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/conversations`)
      .doc("conv_future")
      .set(makeConversationPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  await assertSucceeds(convRef.set(makeConversationPayload(ALICE_UID)));
  await assertFails(
    convRef.update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    convRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/conversations/missing_conv/messages`)
      .doc("msg_0")
      .set(makeMessagePayload(ALICE_UID))
  );

  await assertSucceeds(convRef.collection("messages").doc("msg_0").set(makeMessagePayload(ALICE_UID)));
  await assertFails(convRef.collection("messages").doc("msg_0").update({ text: "Tampered" }));
});
