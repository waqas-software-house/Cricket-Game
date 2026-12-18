const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";
const CHARLIE_UID = "charlie_uid_303";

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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("career").doc("profile").get());
  await assertFails(unauthDb.collection("multiplayer_matches").where("status", "==", "WAITING").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("saved_matches").doc("m1").set({
      userId: ALICE_UID,
      title: "Unauth Match",
    })
  );
});

test("Owner can create, update, and read career profile; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const profileRef = aliceDb.collection("users").doc(ALICE_UID).collection("career").doc("profile");
  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      displayName: "Virat Striker",
      matchesPlayed: 1,
      matchesWon: 1,
      totalRuns: 84,
      totalWickets: 2,
      highScore: 84,
      sixesHit: 5,
      foursHit: 7,
      xp: 350,
      level: 2,
      skillBatting: 78,
      skillBowling: 65,
      skillFielding: 74,
      trophiesWon: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    profileRef.update({
      matchesPlayed: 2,
      totalRuns: 150,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    profileRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt edit
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read & write denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("career").doc("profile").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("career").doc("profile").update({
      totalRuns: 9999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can manage custom_teams, saved_matches, and tournaments with strict validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("custom_teams").doc("team_1").set({
      userId: ALICE_UID,
      name: "Mumbai Titans",
      shortCode: "MTB",
      primaryColorHex: 0xFF0077FF,
      secondaryColorHex: 0xFFFFD700,
      battingRating: 88,
      bowlingRating: 84,
      fieldingRating: 86,
      players: [{ name: "R. Sharma", role: "BAT", rating: 91 }],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_matches").doc("match_1").set({
      userId: ALICE_UID,
      title: "T20 Clash",
      format: "T20",
      homeTeamName: "Mumbai Titans",
      awayTeamName: "London Lions",
      innings: 1,
      runs: 142,
      wickets: 3,
      ballsBowled: 84,
      targetScore: 0,
      difficulty: "PRO",
      weather: "NIGHT_LIGHTS",
      stadiumName: "Wankhede Arena",
      completed: false,
      resultSummary: "In Progress",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tournaments").doc("wc_1").set({
      userId: ALICE_UID,
      name: "World Cup 2026",
      mode: "WORLD_CUP",
      userTeamName: "India",
      stage: "GROUP",
      matchesPlayed: 2,
      matchesWon: 2,
      points: 4,
      netRunRate: 1.45,
      createdAt: now,
      updatedAt: now,
    })
  );

  // List subcollections as owner succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("custom_teams").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("saved_matches").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tournaments").get());
});

test("Multiplayer room lifecycle: create, list WAITING, join, play turn, terminal lock, and outsider denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  const roomId = "APEX99";
  await assertSucceeds(
    aliceDb.collection("multiplayer_matches").doc(roomId).set({
      hostId: ALICE_UID,
      hostName: "Alice",
      hostTeam: "India",
      memberUids: [ALICE_UID],
      format: "QUICK_5",
      oversLimit: 5,
      status: "WAITING",
      battingUid: ALICE_UID,
      turnUid: ALICE_UID,
      innings: 1,
      runs: 0,
      wickets: 0,
      ballsBowled: 0,
      firstInningsScore: 0,
      targetScore: 0,
      lastDeliverySummary: "Waiting for challenger",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob queries waiting lobbies (aligned with allow list)
  await assertSucceeds(bobDb.collection("multiplayer_matches").where("status", "==", "WAITING").get());

  // Unfiltered list rejected
  await assertFails(bobDb.collection("multiplayer_matches").get());

  // Bob joins room
  await assertSucceeds(
    bobDb.collection("multiplayer_matches").doc(roomId).update({
      guestId: BOB_UID,
      guestName: "Bob",
      guestTeam: "Australia",
      memberUids: [ALICE_UID, BOB_UID],
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Charlie (outsider) cannot read or update active match
  await assertFails(charlieDb.collection("multiplayer_matches").doc(roomId).get());
  await assertFails(
    charlieDb.collection("multiplayer_matches").doc(roomId).update({
      runs: 200,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice plays a ball and completes match
  await assertSucceeds(
    aliceDb.collection("multiplayer_matches").doc(roomId).update({
      runs: 6,
      ballsBowled: 1,
      lastDeliverySummary: "SIX! Lofted over long-on",
      status: "COMPLETED",
      winnerId: ALICE_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: cannot update once COMPLETED
  await assertFails(
    bobDb.collection("multiplayer_matches").doc(roomId).update({
      runs: 12,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
