const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

// --- MESSAGES COLLECTION TESTS ---

test("Unauthenticated user cannot read or write messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("messages").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        role: "user",
        text: "Salon ışıklarını aç",
        createdAt: new Date(Date.now() - 1000),
      })
  );
});

test("Authenticated owner can create, list, and delete messages mirroring Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 2000);

  // User message without optional actionSummary
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_user_1")
      .set({
        userId: ALICE_UID,
        role: "user",
        text: "Salon ışıklarını aç ve sıcaklığı 22 derece yap",
        createdAt: created,
      })
  );

  // Assistant message with optional actionSummary
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_asst_1")
      .set({
        userId: ALICE_UID,
        role: "assistant",
        text: "Salon ışıkları açıldı ve termostat 22°C olarak ayarlandı.",
        actionSummary: "light.salon -> Açıldı • climate.salon -> 22°C",
        createdAt: new Date(Date.now() - 1000),
      })
  );

  // List ordered by createdAt (mirrors ChatRepository.observeMessages)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .orderBy("createdAt", "asc")
      .get()
  );

  // Messages are immutable (updates rejected)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_user_1")
      .update({ text: "Edited" })
  );

  // Reject ghost field / @DocumentId 'id' field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_bad_id")
      .set({
        id: "msg_bad_id",
        userId: ALICE_UID,
        role: "user",
        text: "Test",
        createdAt: created,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_future")
      .set({
        userId: ALICE_UID,
        role: "user",
        text: "Future",
        createdAt: new Date(Date.now() + 60000),
      })
  );

  // Delete allowed by owner
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_user_1")
      .delete()
  );
});

test("Cross-user access to messages is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("messages")
      .doc("bob_msg")
      .set({
        userId: BOB_UID,
        role: "user",
        text: "Private message",
        createdAt: new Date(Date.now() - 5000),
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("messages").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("messages")
      .doc("bob_msg")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("messages")
      .doc("bob_msg")
      .delete()
  );
});

// --- ROUTINES COLLECTION TESTS ---

test("Authenticated owner can create, update, list, and delete smart routines", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("routines")
      .doc("routine_1")
      .set({
        userId: ALICE_UID,
        title: "Salon Işıklarını Aç",
        prompt: "Salon ışıklarını %80 parlaklıkta aç",
        category: "lighting",
        iconKey: "light",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Partial update preserving createdAt and userId
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("routines")
      .doc("routine_1")
      .update({
        title: "Salon Akşam Işıkları",
        prompt: "Salon ışıklarını %60 parlaklıkta aç",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("routines")
      .doc("routine_1")
      .update({
        createdAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject invalid category enum
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("routines")
      .doc("routine_bad_cat")
      .set({
        userId: ALICE_UID,
        title: "Bad",
        prompt: "Test",
        category: "invalid_category",
        iconKey: "light",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject shadow/ghost field on update
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("routines")
      .doc("routine_1")
      .update({
        isAdmin: true,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // List routines
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("routines")
      .orderBy("createdAt", "desc")
      .get()
  );

  // Delete routine
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("routines")
      .doc("routine_1")
      .delete()
  );
});

test("Cross-user access to routines is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("routines")
      .doc("bob_routine")
      .set({
        userId: BOB_UID,
        title: "Bob Termostat",
        prompt: "Sıcaklığı 21 derece yap",
        category: "climate",
        iconKey: "thermostat",
        createdAt: new Date(Date.now() - 5000),
        updatedAt: new Date(Date.now() - 5000),
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("routines").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("routines")
      .doc("bob_routine")
      .update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
});
