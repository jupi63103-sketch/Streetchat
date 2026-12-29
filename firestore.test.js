const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_leader";
const BOB = "bob_rider";
const CHARLIE = "charlie_outsider";
const GROUP_CODE = "KVN99X";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedGroupWithAliceAndBob() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(10000);
    await db.collection("groups").doc(GROUP_CODE).set({
      name: "Touring Bromo",
      code: GROUP_CODE,
      leaderId: ALICE,
      leaderName: "Alice",
      destinationName: "Penanjakan Bromo",
      destinationLat: -7.9425,
      destinationLng: 112.953,
      status: "ACTIVE",
      memberUids: [ALICE, BOB],
      memberCount: 2,
      createdAt: ts,
      updatedAt: ts,
    });
  });
}

test("Users: owner read/write succeeds, cross-user & list denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).set({
      displayName: "Alice Rider",
      phone: "+628123456789",
      vehicleLabel: "CB500X",
      avatarInitials: "AR",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).update({
      vehicleLabel: "Africa Twin",
      updatedAt: pastDate(500),
    })
  );

  // Cross-user read & list denied
  await assertFails(bobDb.collection("users").doc(ALICE).get());
  await assertFails(bobDb.collection("users").get());

  // Shadow ghost field denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
});

test("Groups: create, join, leave, leader update, and terminal state lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("groups").doc(GROUP_CODE).set({
      name: "Touring Puncak",
      code: GROUP_CODE,
      leaderId: ALICE,
      leaderName: "Alice",
      destinationName: "Rest Area Gunung Mas",
      destinationLat: -6.7012,
      destinationLng: 106.9685,
      status: "ACTIVE",
      memberUids: [ALICE],
      memberCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("groups").doc("FUT99X").set({
      name: "Future Group",
      code: "FUT99X",
      leaderId: ALICE,
      leaderName: "Alice",
      destinationName: "Test",
      destinationLat: -6.2,
      destinationLng: 106.8,
      status: "ACTIVE",
      memberUids: [ALICE],
      memberCount: 1,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Filtered list query aligned with rules
  await assertSucceeds(
    aliceDb.collection("groups").where("memberUids", "array-contains", ALICE).get()
  );
  // Unfiltered list denied
  await assertFails(aliceDb.collection("groups").get());

  // Bob joins with only his own UID
  await assertSucceeds(
    bobDb.collection("groups").doc(GROUP_CODE).update({
      memberUids: [ALICE, BOB],
      memberCount: 2,
      updatedAt: pastDate(1000),
    })
  );

  // Non-leader Bob cannot change destination
  await assertFails(
    bobDb.collection("groups").doc(GROUP_CODE).update({
      destinationName: "Hacked",
      updatedAt: pastDate(500),
    })
  );

  // Charlie cannot join with spoofed leaderId change
  await assertFails(
    charlieDb.collection("groups").doc(GROUP_CODE).update({
      leaderId: CHARLIE,
      memberUids: [ALICE, BOB, CHARLIE],
      memberCount: 3,
      updatedAt: pastDate(500),
    })
  );

  // Leader completes trip -> terminal lock blocks subsequent updates
  await assertSucceeds(
    aliceDb.collection("groups").doc(GROUP_CODE).update({
      status: "COMPLETED",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("groups").doc(GROUP_CODE).update({
      name: "Reopen",
      status: "ACTIVE",
      updatedAt: pastDate(200),
    })
  );
});

test("Members: live telemetry updates & anti self-promotion", async () => {
  await seedGroupWithAliceAndBob();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const ts = pastDate(2000);

  await assertSucceeds(
    bobDb.collection("groups").doc(GROUP_CODE).collection("members").doc(BOB).set({
      uid: BOB,
      displayName: "Bob",
      role: "MEMBER",
      phone: "+628111",
      vehicleLabel: "NMAX",
      latitude: -7.95,
      longitude: 112.95,
      speedKmh: 48.5,
      heading: 120.0,
      batteryPercent: 82,
      online: true,
      lastSeenAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot self-promote to LEADER
  await assertFails(
    bobDb.collection("groups").doc(GROUP_CODE).collection("members").doc(BOB).update({
      role: "LEADER",
      updatedAt: pastDate(500),
    })
  );

  // Outsider Charlie cannot list group members
  await assertFails(
    charlieDb.collection("groups").doc(GROUP_CODE).collection("members").get()
  );

  // Member Bob can list group members
  await assertSucceeds(
    bobDb.collection("groups").doc(GROUP_CODE).collection("members").get()
  );
});

test("Messages & DirectMessages: group access and strict DM isolation", async () => {
  await seedGroupWithAliceAndBob();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const ts = pastDate(1000);

  // Group chat message
  await assertSucceeds(
    aliceDb.collection("groups").doc(GROUP_CODE).collection("messages").doc("msg1").set({
      senderId: ALICE,
      senderName: "Alice",
      text: "Berangkat jam 06.00 ya!",
      kind: "TEXT",
      createdAt: ts,
    })
  );
  // Messages are immutable
  await assertFails(
    aliceDb.collection("groups").doc(GROUP_CODE).collection("messages").doc("msg1").update({
      text: "Edited",
    })
  );
  // Outsider denied
  await assertFails(
    charlieDb.collection("groups").doc(GROUP_CODE).collection("messages").get()
  );

  // Direct message between Alice & Bob
  await assertSucceeds(
    aliceDb.collection("groups").doc(GROUP_CODE).collection("directMessages").doc("dm1").set({
      senderId: ALICE,
      senderName: "Alice",
      recipientId: BOB,
      recipientName: "Bob",
      participantUids: [ALICE, BOB],
      text: "Bob, jaga belakang ya",
      createdAt: ts,
    })
  );
  // Bob queries his DMs
  await assertSucceeds(
    bobDb
      .collection("groups")
      .doc(GROUP_CODE)
      .collection("directMessages")
      .where("participantUids", "array-contains", BOB)
      .get()
  );
  // Charlie cannot read Alice-Bob DM
  await assertFails(
    charlieDb.collection("groups").doc(GROUP_CODE).collection("directMessages").doc("dm1").get()
  );
});

test("Alarms: create ACTIVE, resolve to terminal RESOLVED", async () => {
  await seedGroupWithAliceAndBob();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = pastDate(2000);

  await assertSucceeds(
    bobDb.collection("groups").doc(GROUP_CODE).collection("alarms").doc("al1").set({
      senderId: BOB,
      senderName: "Bob",
      reason: "TERTINGGAL",
      note: "Lampu merah di simpang",
      latitude: -7.95,
      longitude: 112.95,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice resolves the alarm
  await assertSucceeds(
    aliceDb.collection("groups").doc(GROUP_CODE).collection("alarms").doc("al1").update({
      status: "RESOLVED",
      resolvedByName: "Alice",
      updatedAt: pastDate(500),
    })
  );

  // Once RESOLVED, terminal lock rejects reopening
  await assertFails(
    bobDb.collection("groups").doc(GROUP_CODE).collection("alarms").doc("al1").update({
      status: "ACTIVE",
      updatedAt: pastDate(200),
    })
  );
});
