const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const CHARLIE_UID = "charlie_uid_003";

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

test("Unauthenticated user: denied all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("leaderboard").where("season", "==", "S1").get());
  await assertFails(unauthDb.collection("match_rooms").where("status", "==", "waiting").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "Rogue",
      preferredWeapon: "M416",
      sensitivity: 1.0,
      matchesPlayed: 0,
      wins: 0,
      kills: 0,
      totalDamage: 0,
      rankPoints: 1000,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("UserProfile: owner create/read/partial update succeeds, cross-user & ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "GhostWolf",
      preferredWeapon: "M416",
      sensitivity: 1.2,
      matchesPlayed: 0,
      wins: 0,
      kills: 0,
      totalDamage: 0,
      rankPoints: 1200,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      kills: 5,
      wins: 1,
      matchesPlayed: 1,
      totalDamage: 540,
      rankPoints: 1280,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      kills: 9,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      kills: 999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List on users denied
  await assertFails(aliceDb.collection("users").get());
});

test("Leaderboard: season S1 filtered query succeeds, unfiltered query fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "GhostWolf",
      season: "S1",
      wins: 2,
      kills: 14,
      matchesPlayed: 5,
      rankPoints: 1350,
      updatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("leaderboard").where("season", "==", "S1").get());
  await assertFails(bobDb.collection("leaderboard").get());
  await assertFails(
    bobDb.collection("leaderboard").doc(ALICE_UID).update({
      kills: 999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("MatchRooms: matchmaking lifecycle (create -> join -> start with bots -> finish) and terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const roomRef = "room_alpha_1";

  // Alice creates waiting room
  await assertSucceeds(
    aliceDb.collection("match_rooms").doc(roomRef).set({
      hostId: ALICE_UID,
      mode: "SOLO",
      mapName: "ERANGEL_OUTPOST",
      status: "waiting",
      memberUids: [ALICE_UID],
      humanCount: 1,
      botCount: 0,
      maxPlayers: 16,
      zoneSeed: 4242,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob queries waiting rooms (matches Kotlin query)
  await assertSucceeds(aliceDb.collection("match_rooms").where("status", "==", "waiting").get());
  await assertSucceeds(bobDb.collection("match_rooms").where("status", "==", "waiting").get());

  // Unfiltered list fails
  await assertFails(bobDb.collection("match_rooms").get());

  // Bob joins room
  await assertSucceeds(
    bobDb.collection("match_rooms").doc(roomRef).update({
      memberUids: [ALICE_UID, BOB_UID],
      humanCount: 2,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Alice starts match with 14 AI bots (2 humans + 14 bots = 16)
  await assertSucceeds(
    aliceDb.collection("match_rooms").doc(roomRef).update({
      status: "active",
      botCount: 14,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-member Charlie cannot read active match room
  await assertFails(charlieDb.collection("match_rooms").doc(roomRef).get());

  // Active players write their own MatchPlayerState
  await assertSucceeds(
    aliceDb.collection("match_rooms").doc(roomRef).collection("players").doc(ALICE_UID).set({
      userId: ALICE_UID,
      roomId: roomRef,
      callsign: "GhostWolf",
      memberUids: [ALICE_UID, BOB_UID],
      x: 12.5,
      y: 2.0,
      z: -8.0,
      yaw: 45.0,
      pitch: -5.0,
      hp: 100,
      armor: 50,
      kills: 0,
      alive: true,
      firing: false,
      crouching: false,
      weapon: "M416",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob queries players via memberUids filter
  await assertSucceeds(
    bobDb.collection("match_rooms").doc(roomRef).collection("players")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );

  // Bob cannot overwrite Alice's player doc
  await assertFails(
    bobDb.collection("match_rooms").doc(roomRef).collection("players").doc(ALICE_UID).update({
      hp: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob sends valid hit event targeting Alice
  await assertSucceeds(
    bobDb.collection("match_rooms").doc(roomRef).collection("hits").doc("hit_01").set({
      attackerId: BOB_UID,
      targetId: ALICE_UID,
      roomId: roomRef,
      memberUids: [ALICE_UID, BOB_UID],
      damage: 28,
      weapon: "AKM",
      headshot: false,
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Alice queries incoming hits targeting her
  await assertSucceeds(
    aliceDb.collection("match_rooms").doc(roomRef).collection("hits")
      .where("targetId", "==", ALICE_UID)
      .get()
  );

  // Finish match (terminal state)
  await assertSucceeds(
    aliceDb.collection("match_rooms").doc(roomRef).update({
      status: "finished",
      winnerId: ALICE_UID,
      winnerName: "GhostWolf",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Terminal state locking: no updates allowed after finished
  await assertFails(
    aliceDb.collection("match_rooms").doc(roomRef).update({
      status: "active",
      botCount: 14,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});
