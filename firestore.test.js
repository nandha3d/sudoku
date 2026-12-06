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
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const SAMPLE_PUZZLE =
  "530070000600195000098000060800060003400803001700020006060000280000419005000080079";
const SAMPLE_SOLUTION =
  "534678912672195348198342567859761423426853791713924856961537284287419635345286179";

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate() {
  return new Date(Date.now() + 120000);
}

function makeRoomPayload(roomCode, hostUid, hostName, mode = "VERSUS", visibility = "PUBLIC") {
  const now = pastDate(5000);
  return {
    roomCode,
    hostUid,
    hostName,
    mode,
    difficulty: "EXPERT",
    visibility,
    openLobbyKey: visibility === "PUBLIC" ? "PUBLIC_WAITING" : "CLOSED",
    status: "WAITING",
    puzzle: SAMPLE_PUZZLE,
    solution: SAMPLE_SOLUTION,
    boardState: SAMPLE_PUZZLE,
    memberUids: [hostUid],
    playerNames: { [hostUid]: hostName },
    playerProgress: { [hostUid]: 30 },
    playerMistakes: { [hostUid]: 0 },
    playerHints: { [hostUid]: 0 },
    playerFinishSec: { [hostUid]: -1 },
    lastMoveBy: "",
    lastMoveIndex: -1,
    winnerUid: "",
    winnerName: "",
    createdAt: now,
    updatedAt: now,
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

// --- 1. USER PROFILE & SAVED GAMES ---

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("rooms").get());
  await assertFails(unauth.collection("leaderboards").doc("EXPERT").collection("entries").get());
  await assertFails(unauth.collection("chat_channels").doc("GLOBAL").collection("messages").get());
});

test("User profile: owner CRUD works, cross-user & ghost fields rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      gamesPlayed: 1,
      gamesWon: 1,
      multiplayerWins: 0,
      currentStreak: 1,
      bestStreak: 1,
      totalScore: 1200,
      hintsUsedTotal: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Pro",
      gamesWon: 2,
      updatedAt: pastDate(1000),
    })
  );

  // Reject cross-user read & write
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));

  // Reject ghost field (Shadow Update Test)
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: futureDate(),
    })
  );
});

test("Saved games: owner can create, list, update active game; cannot mutate completed game", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("saved_games").doc("game_1").set({
      userId: ALICE_UID,
      difficulty: "MASTER",
      puzzle: SAMPLE_PUZZLE,
      solution: SAMPLE_SOLUTION,
      boardState: SAMPLE_PUZZLE,
      notes: "",
      elapsedSec: 12,
      mistakes: 0,
      hintsUsed: 0,
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner list succeeds without extra filter
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("saved_games").get());
  // Cross-user list fails
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("saved_games").get());

  // Complete game
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("saved_games").doc("game_1").update({
      boardState: SAMPLE_SOLUTION,
      elapsedSec: 320,
      status: "COMPLETED",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock: cannot update once COMPLETED
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("saved_games").doc("game_1").update({
      elapsedSec: 10,
      updatedAt: pastDate(500),
    })
  );
});

// --- 2. MULTIPLAYER ROOMS ---

test("Multiplayer rooms: create, join, start, versus progress, terminal lock, and query alignment", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const roomCode = "K7M9P2";
  await assertSucceeds(
    alice.collection("rooms").doc(roomCode).set(makeRoomPayload(roomCode, ALICE_UID, "Alice", "VERSUS", "PUBLIC"))
  );

  // Filtered queries match Kotlin repository
  await assertSucceeds(alice.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get());
  await assertSucceeds(bob.collection("rooms").where("openLobbyKey", "==", "PUBLIC_WAITING").get());
  // Unfiltered query must fail
  await assertFails(bob.collection("rooms").get());

  // Bob joins room
  await assertSucceeds(
    bob.collection("rooms").doc(roomCode).update({
      memberUids: [ALICE_UID, BOB_UID],
      [`playerNames.${BOB_UID}`]: "Bob",
      [`playerProgress.${BOB_UID}`]: 30,
      [`playerMistakes.${BOB_UID}`]: 0,
      [`playerHints.${BOB_UID}`]: 0,
      [`playerFinishSec.${BOB_UID}`]: -1,
      updatedAt: pastDate(3000),
    })
  );

  // Non-host cannot start match
  await assertFails(
    bob.collection("rooms").doc(roomCode).update({
      status: "PLAYING",
      openLobbyKey: "CLOSED",
      updatedAt: pastDate(2500),
    })
  );

  // Host starts match
  await assertSucceeds(
    alice.collection("rooms").doc(roomCode).update({
      status: "PLAYING",
      openLobbyKey: "CLOSED",
      updatedAt: pastDate(2000),
    })
  );

  // Bob updates his own progress
  await assertSucceeds(
    bob.collection("rooms").doc(roomCode).update({
      [`playerProgress.${BOB_UID}`]: 45,
      updatedAt: pastDate(1500),
    })
  );

  // Bob CANNOT tamper with Alice's progress
  await assertFails(
    bob.collection("rooms").doc(roomCode).update({
      [`playerProgress.${ALICE_UID}`]: 0,
      updatedAt: pastDate(1400),
    })
  );

  // Non-member Charlie cannot update active match
  await assertFails(
    charlie.collection("rooms").doc(roomCode).update({
      [`playerProgress.${CHARLIE_UID}`]: 81,
      updatedAt: pastDate(1300),
    })
  );

  // Alice finishes match
  await assertSucceeds(
    alice.collection("rooms").doc(roomCode).update({
      [`playerProgress.${ALICE_UID}`]: 81,
      [`playerFinishSec.${ALICE_UID}`]: 240,
      status: "FINISHED",
      winnerUid: ALICE_UID,
      winnerName: "Alice",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock: once FINISHED, nobody can update
  await assertFails(
    bob.collection("rooms").doc(roomCode).update({
      winnerUid: BOB_UID,
      winnerName: "Bob",
      updatedAt: pastDate(500),
    })
  );
});

test("Multiplayer COOP room: members can place moves on shared boardState", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const roomCode = "C00P88";

  await assertSucceeds(
    alice.collection("rooms").doc(roomCode).set(makeRoomPayload(roomCode, ALICE_UID, "Alice", "COOP", "PRIVATE"))
  );

  await assertSucceeds(
    bob.collection("rooms").doc(roomCode).update({
      memberUids: [ALICE_UID, BOB_UID],
      [`playerNames.${BOB_UID}`]: "Bob",
      [`playerProgress.${BOB_UID}`]: 0,
      [`playerMistakes.${BOB_UID}`]: 0,
      [`playerHints.${BOB_UID}`]: 0,
      [`playerFinishSec.${BOB_UID}`]: -1,
      updatedAt: pastDate(3000),
    })
  );

  await assertSucceeds(
    alice.collection("rooms").doc(roomCode).update({
      status: "PLAYING",
      openLobbyKey: "CLOSED",
      updatedAt: pastDate(2000),
    })
  );

  const nextBoard = "534" + SAMPLE_PUZZLE.substring(3);
  await assertSucceeds(
    bob.collection("rooms").doc(roomCode).update({
      boardState: nextBoard,
      [`playerProgress.${BOB_UID}`]: 1,
      lastMoveBy: "Bob",
      lastMoveIndex: 2,
      updatedAt: pastDate(1000),
    })
  );
});

// --- 3. LEADERBOARDS ---

test("Leaderboards: owner can upsert own entry, anyone signed-in can list tier, cross-user write rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(4000);

  await assertSucceeds(
    alice.collection("leaderboards").doc("EXTREME").collection("entries").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      difficulty: "EXTREME",
      score: 4850,
      bestTimeSec: 412,
      gamesWon: 3,
      multiplayerWins: 2,
      bestStreak: 3,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Signed-in Bob can query EXTREME leaderboard ordered by score
  await assertSucceeds(
    bob.collection("leaderboards").doc("EXTREME").collection("entries").orderBy("score", "desc").limit(50).get()
  );

  // Bob cannot overwrite Alice's leaderboard entry
  await assertFails(
    bob.collection("leaderboards").doc("EXTREME").collection("entries").doc(ALICE_UID).update({
      score: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Invalid tier rejected
  await assertFails(
    bob.collection("leaderboards").doc("INVALID_TIER").collection("entries").get()
  );
});

// --- 4. GLOBAL CHAT ---

test("Global chat: signed-in users can post, list channel, delete own; cannot spoof or update", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    alice.collection("chat_channels").doc("GLOBAL").collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      displayName: "Alice",
      channel: "GLOBAL",
      text: "Anyone up for an Extreme Sudoku race? Code K7M9P2!",
      roomCode: "K7M9P2",
      createdAt: pastDate(2000),
    })
  );

  // List channel ordered by createdAt desc
  await assertSucceeds(
    bob.collection("chat_channels").doc("GLOBAL").collection("messages").orderBy("createdAt", "desc").limit(60).get()
  );

  // Bob cannot spoof Alice's userId
  await assertFails(
    bob.collection("chat_channels").doc("GLOBAL").collection("messages").doc("msg_spoof").set({
      userId: ALICE_UID,
      displayName: "Alice",
      channel: "GLOBAL",
      text: "Spoofed!",
      roomCode: "",
      createdAt: pastDate(1000),
    })
  );

  // Messages are immutable
  await assertFails(
    alice.collection("chat_channels").doc("GLOBAL").collection("messages").doc("msg_1").update({
      text: "Edited",
    })
  );

  // Bob cannot delete Alice's message; Alice can delete her own
  await assertFails(bob.collection("chat_channels").doc("GLOBAL").collection("messages").doc("msg_1").delete());
  await assertSucceeds(alice.collection("chat_channels").doc("GLOBAL").collection("messages").doc("msg_1").delete());
});
