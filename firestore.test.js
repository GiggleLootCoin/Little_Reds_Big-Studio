const { describe, it, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [EMULATOR_HOST, EMULATOR_PORT_STR] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const EMULATOR_PORT = parseInt(EMULATOR_PORT_STR, 10);

let testEnv;

function validProfile(uid, extra = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    displayName: "Little Red Big Smile",
    handle: "littleredbigsmile",
    stationName: "Little Red's Official Station",
    bio: "Independent creator music and visual worlds.",
    websiteUrl: "https://m.youtube.com/channel/UCESaIz5i9XJ1pGk7OV_l28g",
    publicVisible: true,
    createdAt: now,
    updatedAt: now,
    ...extra,
  };
}

function validProject(uid, extra = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    name: "Red's First Session",
    title: "Neon Crimson",
    brief: "Uplifting indie anthem about owning your voice.",
    direction: "Obsidian stage with crimson rim lighting.",
    lyrics: "[Verse 1]\nTurn the lights up low",
    storyboard: "Scene 1: wide shot",
    aspectRatio: "16:9",
    sceneCount: 10,
    bpm: 120,
    artifactCount: 2,
    youtubeTitle: "Neon Crimson - Official Audio",
    youtubeDescription: "Original song by Little Red Big Smile.",
    youtubeTags: "music,indie,littleredbigsmile",
    notes: "Keep vocal warmth high",
    createdAt: now,
    updatedAt: now,
    ...extra,
  };
}

function validStationItem(uid, extra = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    kind: "music",
    title: "Hello Original",
    description: "Official single release.",
    assetUrl: "https://example.com/hello.mp3",
    visibility: "public",
    createdAt: now,
    updatedAt: now,
    ...extra,
  };
}

describe("Little Red's Big Studio Firestore Rules", () => {
  before(async () => {
    const rules = fs.readFileSync("./firestore.rules", "utf8");
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        rules,
        host: EMULATOR_HOST,
        port: EMULATOR_PORT,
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

  it("denies unauthenticated reads and writes across all collections", async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore();
    await assertFails(anonDb.doc("users/alice/profile/main").get());
    await assertFails(anonDb.doc("users/alice/profile/main").set(validProfile("alice")));
    await assertFails(anonDb.collection("users/alice/projects").get());
    await assertFails(anonDb.doc("users/alice/projects/proj_1").set(validProject("alice")));
    await assertFails(anonDb.collection("users/alice/stationItems").get());
    await assertFails(anonDb.doc("users/alice/stationItems/item_1").set(validStationItem("alice")));
    await assertFails(anonDb.doc("arbitrary/secret").get());
  });

  it("allows owner CRUD on profile/main and blocks invalid mutations", async () => {
    const aliceDb = testEnv.authenticatedContext("alice").firestore();
    const bobDb = testEnv.authenticatedContext("bob").firestore();

    const ref = aliceDb.doc("users/alice/profile/main");
    await assertSucceeds(ref.set(validProfile("alice")));
    await assertSucceeds(ref.get());
    await assertFails(bobDb.doc("users/alice/profile/main").get());
    await assertFails(bobDb.doc("users/alice/profile/main").update({ displayName: "Hijacked" }));

    // Partial update succeeds
    await assertSucceeds(
      ref.update({
        displayName: "Red Updated",
        publicVisible: false,
        updatedAt: new Date(Date.now() - 500),
      }),
    );

    // Reject ghost "id" field
    await assertFails(
      aliceDb.doc("users/alice/profile/other").set(validProfile("alice", { id: "other" })),
    );
    await assertFails(ref.update({ id: "main" }));

    // Reject immutable userId / createdAt change
    await assertFails(ref.update({ userId: "bob", updatedAt: new Date(Date.now() - 500) }));
    await assertFails(ref.update({ createdAt: new Date(Date.now() - 50000), updatedAt: new Date(Date.now() - 500) }));

    // Reject future timestamp
    await assertFails(ref.update({ updatedAt: new Date(Date.now() + 3600_000) }));

    // Reject oversized string
    await assertFails(ref.update({ bio: "x".repeat(1001), updatedAt: new Date(Date.now() - 500) }));

    // Wrong docId rejected
    await assertFails(aliceDb.doc("users/alice/profile/not_main").set(validProfile("alice")));

    await assertSucceeds(ref.delete());
  });

  it("allows owner CRUD and list on projects while enforcing schema & isolation", async () => {
    const aliceDb = testEnv.authenticatedContext("alice").firestore();
    const bobDb = testEnv.authenticatedContext("bob").firestore();

    const projRef = aliceDb.doc("users/alice/projects/proj_alpha-1");
    await assertSucceeds(projRef.set(validProject("alice")));
    await assertSucceeds(projRef.get());
    await assertSucceeds(aliceDb.collection("users/alice/projects").get());

    // Cross-user isolation
    await assertFails(bobDb.collection("users/alice/projects").get());
    await assertFails(bobDb.doc("users/alice/projects/proj_alpha-1").get());
    await assertFails(bobDb.doc("users/alice/projects/proj_alpha-1").set(validProject("bob")));

    // Partial update mirrors Kotlin updateProjectFields()
    await assertSucceeds(
      projRef.update({
        title: "Crimson Echoes",
        lyrics: "[Chorus]\nHear it loud",
        aspectRatio: "9:16",
        sceneCount: 12,
        bpm: 128,
        updatedAt: new Date(Date.now() - 500),
      }),
    );

    // Invalid enum / bounds rejected
    await assertFails(projRef.update({ aspectRatio: "4:3", updatedAt: new Date(Date.now() - 500) }));
    await assertFails(projRef.update({ sceneCount: 99, updatedAt: new Date(Date.now() - 500) }));
    await assertFails(projRef.update({ bpm: 10, updatedAt: new Date(Date.now() - 500) }));
    await assertFails(projRef.update({ name: "", updatedAt: new Date(Date.now() - 500) }));
    await assertFails(projRef.update({ extraField: true }));
    await assertFails(projRef.update({ userId: "bob", updatedAt: new Date(Date.now() - 500) }));

    await assertSucceeds(projRef.delete());
  });

  it("allows owner CRUD and list on stationItems and validates asset URLs", async () => {
    const aliceDb = testEnv.authenticatedContext("alice").firestore();
    const bobDb = testEnv.authenticatedContext("bob").firestore();

    const ref = aliceDb.doc("users/alice/stationItems/item_1");
    await assertSucceeds(ref.set(validStationItem("alice")));
    await assertSucceeds(aliceDb.collection("users/alice/stationItems").get());
    await assertFails(bobDb.collection("users/alice/stationItems").get());
    await assertFails(bobDb.doc("users/alice/stationItems/item_1").delete());

    // Reject javascript: or invalid URL
    await assertFails(
      aliceDb.doc("users/alice/stationItems/item_bad").set(
        validStationItem("alice", { assetUrl: "javascript:alert(1)" }),
      ),
    );
    // Accept content:// URI
    await assertSucceeds(
      aliceDb.doc("users/alice/stationItems/item_local").set(
        validStationItem("alice", { assetUrl: "content://media/external/audio/12" }),
      ),
    );

    // Valid partial update
    await assertSucceeds(
      ref.update({
        visibility: "private",
        title: "Hello Original (Remix)",
        updatedAt: new Date(Date.now() - 500),
      }),
    );

    // Reject invalid kind / visibility
    await assertFails(ref.update({ kind: "podcast", updatedAt: new Date(Date.now() - 500) }));
    await assertFails(ref.update({ visibility: "unlisted", updatedAt: new Date(Date.now() - 500) }));

    await assertSucceeds(ref.delete());
  });
});
