const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_artist_123";
const BOB_UID = "bob_artist_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, now = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    stageName: "Bingwa",
    bio: "Auteur-compositeur Afro-Acoustic",
    defaultShareTagline: "Écoute mon nouveau titre sur Bingwa Musika !",
    avatarUri: "",
    createdAt: now,
    updatedAt: now,
  };
}

function validSongPayload(uid, now = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    title: "Ndoto Ya Leo",
    artistName: "Bingwa",
    genre: "Afro-Acoustic",
    promoMessage: "Mon nouveau single enregistré en studio ce soir !",
    shareLink: "https://bingwamusika.app/ndoto",
    coverPreset: "acoustic",
    localCoverUri: "",
    localAudioUri: "content://media/audio/123",
    audioFileName: "ndoto_master.mp3",
    durationMs: 214000,
    shareCount: 0,
    playCount: 0,
    status: "draft",
    createdAt: now,
    updatedAt: now,
  };
}

function validFeedbackPayload(uid, songId, now = new Date(Date.now() - 3000)) {
  return {
    userId: uid,
    songId: songId,
    listenerName: "Amina K.",
    channel: "WhatsApp",
    reaction: "fire",
    comment: "Le refrain à la guitare est incroyable !",
    rating: 5,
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

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("songs").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("songs").doc("song_1").set(validSongPayload(ALICE_UID))
  );
});

test("ArtistProfile: owner create, partial update, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      stageName: "Bingwa Official",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      stageName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Song: owner create, list, partial updates, and validation bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const songsCol = aliceDb.collection("users").doc(ALICE_UID).collection("songs");

  // List empty subcollection succeeds
  await assertSucceeds(songsCol.get());

  // Create valid song without @DocumentId `id` field
  await assertSucceeds(songsCol.doc("song_1").set(validSongPayload(ALICE_UID)));

  // Partial update: edit metadata
  await assertSucceeds(
    songsCol.doc("song_1").update({
      title: "Ndoto Ya Leo (Acoustique)",
      promoMessage: "Version finale prête à partager !",
      status: "shared",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update: shareCount + status
  await assertSucceeds(
    songsCol.doc("song_1").update({
      shareCount: 1,
      status: "shared",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Partial update: playCount
  await assertSucceeds(
    songsCol.doc("song_1").update({
      playCount: 3,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject ghost `id` field on create
  await assertFails(
    songsCol.doc("song_2").set({
      ...validSongPayload(ALICE_UID),
      id: "song_2",
    })
  );

  // Reject invalid coverPreset
  await assertFails(
    songsCol.doc("song_3").set({
      ...validSongPayload(ALICE_UID),
      coverPreset: "invalid_theme",
    })
  );

  // Reject future timestamp
  await assertFails(
    songsCol.doc("song_4").set(validSongPayload(ALICE_UID, new Date(Date.now() + 120000)))
  );

  // Reject immutable createdAt mutation
  await assertFails(
    songsCol.doc("song_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Song & Feedback: cross-user isolation and parent existence check", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceSongRef = aliceDb.collection("users").doc(ALICE_UID).collection("songs").doc("song_1");
  await assertSucceeds(aliceSongRef.set(validSongPayload(ALICE_UID)));

  // Orphaned feedback for non-existent song must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("songs")
      .doc("missing_song")
      .collection("feedback")
      .doc("fb_1")
      .set(validFeedbackPayload(ALICE_UID, "missing_song"))
  );

  // Valid feedback for existing song succeeds
  await assertSucceeds(
    aliceSongRef.collection("feedback").doc("fb_1").set(validFeedbackPayload(ALICE_UID, "song_1"))
  );

  // List feedback succeeds for owner
  await assertSucceeds(aliceSongRef.collection("feedback").get());

  // Bob cannot read or write Alice's songs or feedback
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("songs").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("songs").doc("song_1").collection("feedback").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("songs")
      .doc("song_1")
      .collection("feedback")
      .doc("fb_2")
      .set(validFeedbackPayload(BOB_UID, "song_1"))
  );
});
