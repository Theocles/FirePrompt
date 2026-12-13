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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPromptPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    title: "Executive Strategy Brief",
    targetPlatformId: "claude",
    goalSummary: "Turn rough ideas into a crisp strategy memo",
    craftedPrompt: "<role>Executive strategist</role>\n<instructions>Draft a crisp memo.</instructions>",
    artisanNotes: ["Uses XML tags for strict instruction separation."],
    techniquesUsed: ["XML Architecture", "Role Anchoring"],
    favorite: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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

test("Unauthenticated user cannot read or write prompts", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("prompts").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("prompts")
      .doc("prompt_1")
      .set(validPromptPayload(ALICE_UID))
  );
});

test("Owner can create, list, get, toggle favorite, update content, and delete own prompt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const promptRef = aliceDb.collection("users").doc(ALICE_UID).collection("prompts").doc("prompt_1");

  // Empty subcollection list succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("prompts").get());

  // Create with exact Kotlin payload (NO @DocumentId `id` key)
  await assertSucceeds(promptRef.set(validPromptPayload(ALICE_UID)));

  // Get & list
  await assertSucceeds(promptRef.get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("prompts").get());

  // Action 1: Toggle favorite
  await assertSucceeds(
    promptRef.update({
      favorite: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Update sculpted prompt content (preserving userId & createdAt)
  await assertSucceeds(
    promptRef.update({
      title: "Refined AI Studio App Blueprint",
      targetPlatformId: "ai_studio",
      goalSummary: "Updated app specification goal",
      craftedPrompt: "# App Vision\nBuild a clean habit tracker...",
      artisanNotes: ["Structured for AI Studio full-stack app building."],
      techniquesUsed: ["5-Step App Architecture"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Create dedicated Google AI Studio app-building prompt
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("prompts")
      .doc("ai_studio_prompt")
      .set(validPromptPayload(ALICE_UID, { targetPlatformId: "ai_studio", title: "AI Studio App Spec" }))
  );

  // Delete
  await assertSucceeds(promptRef.delete());
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's prompts", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("prompts")
      .doc("alice_prompt")
      .set(validPromptPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const alicePromptRef = bobDb.collection("users").doc(ALICE_UID).collection("prompts").doc("alice_prompt");

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("prompts").get());
  await assertFails(alicePromptRef.get());
  await assertFails(alicePromptRef.update({ favorite: true, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(alicePromptRef.delete());
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("prompts")
      .doc("spoofed")
      .set(validPromptPayload(BOB_UID))
  );
});

test("Red team schema hardening: rejects ghost fields, id field, invalid platform, future timestamp, and immutable edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const promptsCol = aliceDb.collection("users").doc(ALICE_UID).collection("prompts");

  // Reject ghost field (shadow write)
  await assertFails(
    promptsCol.doc("ghost_1").set(validPromptPayload(ALICE_UID, { isVerified: true }))
  );

  // Reject redundant @DocumentId `id` field
  await assertFails(
    promptsCol.doc("with_id").set(validPromptPayload(ALICE_UID, { id: "with_id" }))
  );

  // Reject unknown AI platform enum
  await assertFails(
    promptsCol.doc("bad_platform").set(validPromptPayload(ALICE_UID, { targetPlatformId: "unknown_ai" }))
  );

  // Reject future tampered timestamp
  await assertFails(
    promptsCol
      .doc("future_ts")
      .set(validPromptPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Reject tampering with immutable createdAt on update
  await assertSucceeds(promptsCol.doc("immutable_check").set(validPromptPayload(ALICE_UID)));
  await assertFails(
    promptsCol.doc("immutable_check").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject oversized title
  await assertFails(
    promptsCol.doc("long_title").set(validPromptPayload(ALICE_UID, { title: "A".repeat(141) }))
  );
});
