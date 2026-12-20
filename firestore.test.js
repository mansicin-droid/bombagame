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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validRoomPayload(hostId, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    hostId,
    hostName: "Alice",
    roomTitle: "Alice - KULE",
    mode: "TOWER",
    status: "WAITING",
    seed: 20261219,
    stage: 1,
    towerFloor: 1,
    bossEngaged: false,
    bossHp: 0,
    bossMaxHp: 1,
    memberUids: [hostId],
    maxPlayers: 4,
    testMode: false,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validPlayerPayload(uid, memberUids, overrides = {}) {
  const past = new Date(Date.now() - 3000);
  return {
    userId: uid,
    displayName: "Oyuncu",
    colorIndex: 0,
    posX: 0,
    posY: 0,
    hp: 100,
    maxHp: 100,
    level: 1,
    score: 0,
    kills: 0,
    pvpWins: 0,
    alive: true,
    ready: true,
    facingRight: true,
    attackPulse: 0,
    attackAngle: 0,
    memberUids,
    updatedAt: past,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write rooms, voice, records, or gear", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("rooms").where("status", "==", "WAITING").get());
  await assertFails(unauth.collection("rooms").doc("r1").set(validRoomPayload(ALICE_UID)));
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("records").doc("best").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("gear").get());
});

test("Signed-in users can create COOP/ARENA/TOWER open rooms and reject invalid modes", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(alice.collection("rooms").doc("room_1").set(validRoomPayload(ALICE_UID, { mode: "ARENA" })));
  await assertSucceeds(bob.collection("rooms").where("status", "==", "WAITING").get());
  await assertFails(bob.collection("rooms").get());
  await assertFails(alice.collection("rooms").doc("room_bad_mode").set(validRoomPayload(ALICE_UID, { mode: "CHEAT" })));
  await assertFails(
    alice.collection("rooms").doc("room_id_ghost").set({ ...validRoomPayload(ALICE_UID), id: "room_id_ghost" })
  );
});

test("Room membership, PvP/Tower updates, and in-room VoiceClip relay work securely", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(alice.collection("rooms").doc("room_1").set(validRoomPayload(ALICE_UID)));
  await assertSucceeds(
    alice.collection("rooms").doc("room_1").collection("players").doc(ALICE_UID)
      .set(validPlayerPayload(ALICE_UID, [ALICE_UID]))
  );

  await assertSucceeds(
    bob.collection("rooms").doc("room_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bob.collection("rooms").doc("room_1").collection("players").doc(BOB_UID)
      .set(validPlayerPayload(BOB_UID, [ALICE_UID, BOB_UID], { colorIndex: 1 }))
  );
  await assertSucceeds(
    alice.collection("rooms").doc("room_1").collection("players").doc(ALICE_UID).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: now,
    })
  );

  // Voice clip from member succeeds and is readable only by room members
  const validClip = {
    senderId: ALICE_UID,
    senderName: "Alice",
    audioBase64: "AAAAbbbbCCCCddddEEEEffff",
    durationMs: 1200,
    memberUids: [ALICE_UID, BOB_UID],
    createdAt: now,
  };
  await assertSucceeds(
    alice.collection("rooms").doc("room_1").collection("voice").doc("clip_1").set(validClip)
  );
  await assertSucceeds(
    bob.collection("rooms").doc("room_1").collection("voice")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  // Non-member Charlie cannot send or read voice clips
  await assertFails(
    charlie.collection("rooms").doc("room_1").collection("voice").doc("clip_bad")
      .set({ ...validClip, senderId: CHARLIE_UID, memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID] })
  );
  await assertFails(
    charlie.collection("rooms").doc("room_1").collection("voice").doc("clip_1").get()
  );
  // Oversized audio (>48KB) rejected
  await assertFails(
    alice.collection("rooms").doc("room_1").collection("voice").doc("clip_huge")
      .set({ ...validClip, audioBase64: "A".repeat(49000) })
  );

  // Host advances tower floor & boss
  await assertSucceeds(
    alice.collection("rooms").doc("room_1").update({
      status: "PLAYING",
      stage: 5,
      towerFloor: 2,
      bossEngaged: true,
      bossHp: 2000,
      bossMaxHp: 2000,
      updatedAt: now,
    })
  );
  await assertFails(charlie.collection("rooms").doc("room_1").get());
  await assertSucceeds(
    bob.collection("rooms").doc("room_1").update({ bossHp: 1500, updatedAt: now })
  );
  await assertFails(
    bob.collection("rooms").doc("room_1").update({ bossHp: 9999, updatedAt: now })
  );
  // Terminal FINISHED lock
  await assertSucceeds(
    alice.collection("rooms").doc("room_1").update({ status: "FINISHED", updatedAt: now })
  );
  await assertFails(
    alice.collection("rooms").doc("room_1").update({ towerFloor: 3, updatedAt: now })
  );
});

test("User RPG records and Boss Gear drops are strictly owner-isolated", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  const rec = {
    score: 4200,
    bestStage: 6,
    bestTowerFloor: 3,
    bestTimeSeconds: 112.5,
    bestKills: 88,
    bossesDefeated: 2,
    pvpWins: 4,
    accountLevel: 5,
    accountXp: 40,
    skillPoints: 2,
    skillHpLv: 1,
    skillDmgLv: 1,
    skillCritLv: 0,
    skillSpeedLv: 0,
    equippedWeaponId: "gear_1",
    equippedArmorId: "",
    equippedBootsId: "",
    updatedAt: now,
  };

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("records").doc("best").set(rec));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("records").doc("best").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("records").doc("best").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("records").doc("best").set(rec));

  const gear = {
    slot: "WEAPON",
    rarity: "EPIC",
    name: "Alev Kılıcı",
    attackBonus: 18,
    hpBonus: 30,
    speedBonus: 0,
    critBonus: 4,
    sourceBoss: "ALEV GOLEMİ",
    createdAt: now,
  };
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("gear").doc("gear_1").set(gear));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("gear").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("gear").doc("gear_1").get());
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("gear").doc("gear_bad").set({ ...gear, slot: "RING" })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("gear").doc("gear_cheat").set({ ...gear, attackBonus: 9999 })
  );
});
