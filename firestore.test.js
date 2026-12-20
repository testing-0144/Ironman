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

test("Unauthenticated users cannot read or write any sync collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").set({
      title: "Secret",
      content: "Should fail",
      category: "LONG_TERM",
      importance: 4,
      sourceDeviceId: "dev_1",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").get());
});

test("Cross-user access is strictly denied across all subcollections", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).collection("memories").doc("mem_bob").set({
      title: "Bob Note",
      content: "Private",
      category: "LONG_TERM",
      importance: 5,
      sourceDeviceId: "bob_dev",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("users").doc(BOB_UID).collection("devices").doc("dev_bob").set({
      deviceLabel: "Pixel 9",
      androidVersion: "Android 15",
      batteryPercent: 88,
      networkType: "Wi-Fi",
      appVersion: "1.0",
      activeAgentName: "Orchestrator",
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("memories").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("memories").doc("mem_bob").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("devices").doc("dev_bob").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("devices").doc("dev_hijack").set({
      deviceLabel: "Hijack",
      androidVersion: "Android 15",
      batteryPercent: 50,
      networkType: "Wi-Fi",
      appVersion: "1.0",
      activeAgentName: "Orchestrator",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, list, partially update, and delete synced memories without @DocumentId key", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("memories");

  await assertSucceeds(
    col.doc("mem_alpha").set({
      title: "Deploy Checklist",
      content: "Run all Robolectric tests before shipping.",
      category: "PROJECT",
      tags: "android,release",
      importance: 5,
      sourceDeviceId: "pixel_fold",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(col.get());

  await assertSucceeds(
    col.doc("mem_alpha").update({
      content: "Run all Robolectric and rule tests before shipping.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field ("Shadow Update") and @DocumentId `id` injection
  await assertFails(
    col.doc("mem_ghost").set({
      id: "mem_ghost",
      title: "Ghost",
      content: "Has id field",
      category: "LONG_TERM",
      importance: 3,
      sourceDeviceId: "dev_1",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    col.doc("mem_alpha").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid future timestamp
  await assertFails(
    col.doc("mem_future").set({
      title: "Future",
      content: "Tampered timestamp",
      category: "LONG_TERM",
      importance: 3,
      sourceDeviceId: "dev_1",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(col.doc("mem_alpha").delete());
});

test("Owner can sync agent_configs, task_runs, and devices while blocking invalid IDs & immutable fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const userDoc = aliceDb.collection("users").doc(ALICE_UID);

  // Agent config create & partial update
  await assertSucceeds(
    userDoc.collection("agent_configs").doc("cfg_coder_v1").set({
      agentId: "agent_coder",
      agentName: "Code Architect",
      version: 1,
      role: "Senior Kotlin Engineer",
      description: "Builds Compose UI",
      systemPrompt: "Write clean Kotlin and Jetpack Compose.",
      iconKey: "code",
      allowedToolsCsv: "coding,file_manager",
      temperature: 0.4,
      maxTokens: 4096,
      timeoutSeconds: 45,
      maxRetries: 2,
      streamingEnabled: true,
      pinnedOffline: true,
      checksumSha256: "abc123def456",
      sourceDeviceId: "dev_1",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    userDoc.collection("agent_configs").doc("cfg_coder_v1").update({
      pinnedOffline: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject changing immutable agentId on update
  await assertFails(
    userDoc.collection("agent_configs").doc("cfg_coder_v1").update({
      agentId: "agent_other",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Task run create & update
  await assertSucceeds(
    userDoc.collection("task_runs").doc("run_101").set({
      goal: "Audit project security",
      orchestratorMode: "MULTI_AGENT_DAG",
      status: "COMPLETED",
      planSummary: "Step 1: scan rules",
      synthesisOutput: "All rules verified.",
      stepsTotal: 3,
      stepsSucceeded: 3,
      durationMs: 1420,
      verified: true,
      sourceDeviceId: "dev_1",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Device heartbeat create & update
  await assertSucceeds(
    userDoc.collection("devices").doc("dev_pixel_1").set({
      deviceLabel: "Google Pixel 9",
      androidVersion: "Android 15 (SDK 35)",
      batteryPercent: 92,
      networkType: "Wi-Fi",
      appVersion: "1.0",
      activeAgentName: "Orchestrator",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid ID poisoning rejected
  await assertFails(
    userDoc.collection("devices").doc("bad id with spaces!").set({
      deviceLabel: "Bad",
      androidVersion: "Android 15",
      batteryPercent: 50,
      networkType: "Wi-Fi",
      appVersion: "1.0",
      activeAgentName: "Orchestrator",
      createdAt: created,
      updatedAt: created,
    })
  );
});
