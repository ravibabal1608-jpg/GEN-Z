const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_1";
const BOB = "bob_uid_2";
const EVE = "eve_uid_3";
const ADMIN = "admin_uid_9";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

let testEnv;

const pastDate = (offsetMs = 5000) => new Date(Date.now() - offsetMs);
const futureDate = (offsetMs = 120000) => new Date(Date.now() + offsetMs);

const makeUser = (uid, username, fullName, overrides = {}) => ({
  uid,
  username,
  fullName,
  bio: "Visual creator",
  avatarUri: "res:img_post_studio",
  isVerified: false,
  isPrivate: false,
  isSuspended: false,
  isOnline: true,
  searchKeywords: [username, fullName.toLowerCase()],
  createdAt: pastDate(10000),
  ...overrides,
});

const convKey = (a, b) => (a < b ? `${a}__${b}` : `${b}__${a}`);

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

async function seedUsers() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE).set(makeUser(ALICE, "alice.lens", "Alice Chen"));
    await db.collection("users").doc(BOB).set(makeUser(BOB, "bob.studio", "Bob Lee"));
    await db.collection("users").doc(EVE).set(makeUser(EVE, "eve.roams", "Eve Park"));
    await db.collection("users").doc(ADMIN).set(makeUser(ADMIN, "vibe.mod", "Vibe Admin"));
    await db.collection("admins").doc(ADMIN).set({ role: "admin" });
  });
}

test("1. Unauthenticated requests are blocked everywhere", async () => {
  await seedUsers();
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").get());
  await assertFails(db.collection("posts").get());
  await assertFails(db.collection("stories").where("isPrivateOnly", "==", false).get());
  await assertFails(db.collection("messages").get());
});

test("2. User profile creation, regex username validation, email PII isolation & role lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();

  // Valid signup profile & private email doc
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).set(makeUser(ALICE, "alice.lens", "Alice Chen"))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("private").doc("info").set({
      uid: ALICE,
      email: "alice@example.com",
      createdAt: pastDate(5000),
    })
  );

  // Invalid username regex (spaces / uppercase) rejected
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(
    bobDb.collection("users").doc(BOB).set(makeUser(BOB, "Bad User!", "Bob Lee"))
  );

  // Self-assigning isVerified = true rejected
  await assertFails(
    bobDb.collection("users").doc(BOB).set(makeUser(BOB, "bob.ok", "Bob Lee", { isVerified: true }))
  );

  // Invalid avatar URI scheme (javascript:) rejected
  await assertFails(
    bobDb.collection("users").doc(BOB).set(makeUser(BOB, "bob.ok", "Bob Lee", { avatarUri: "javascript:alert(1)" }))
  );

  // Valid base64 data URI avatar allowed
  await assertSucceeds(
    bobDb.collection("users").doc(BOB).set(
      makeUser(BOB, "bob.ok", "Bob Lee", { avatarUri: "data:image/jpeg;base64,/9j/4AAQSkZJRg==" })
    )
  );

  // Invalid email format rejected
  await assertFails(
    bobDb.collection("users").doc(BOB).collection("private").doc("info").set({
      uid: BOB,
      email: "not-an-email",
      createdAt: pastDate(5000),
    })
  );

  // Cross-user PII read rejected; public profile search allowed
  await assertFails(
    bobDb.collection("users").doc(ALICE).collection("private").doc("info").get()
  );
  await assertSucceeds(bobDb.collection("users").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("private").doc("info").get());
});

test("3. Posts & Reels URL validation, active-user check, and admin-removal lock", async () => {
  await seedUsers();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();

  // Valid reel with HTTPS iTunes preview & artwork
  await assertSucceeds(
    aliceDb.collection("posts").doc("reel_1").set({
      authorId: ALICE,
      mediaType: "REEL",
      mediaUri: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      caption: "Golden hour",
      musicTitle: "Track",
      musicArtist: "Artist",
      musicPreviewUrl: "https://audio-ssl.itunes.apple.com/preview.m4a",
      musicArtworkUrl: "https://is1-ssl.mzstatic.com/art.jpg",
      hashtags: "#coast",
      location: "Goa",
      taggedUsernames: "",
      isRemoved: false,
      createdAt: pastDate(5000),
    })
  );

  // Insecure HTTP musicPreviewUrl rejected
  await assertFails(
    aliceDb.collection("posts").doc("reel_bad_http").set({
      authorId: ALICE,
      mediaType: "REEL",
      mediaUri: "res:img_post_city",
      musicPreviewUrl: "http://example.com/song.m4a",
      isRemoved: false,
      createdAt: pastDate(5000),
    })
  );

  // Bad mediaUri scheme rejected
  await assertFails(
    aliceDb.collection("posts").doc("post_bad_uri").set({
      authorId: ALICE,
      mediaType: "PHOTO",
      mediaUri: "javascript:alert(1)",
      isRemoved: false,
      createdAt: pastDate(5000),
    })
  );

  // Tampered future createdAt rejected
  await assertFails(
    aliceDb.collection("posts").doc("post_future").set({
      authorId: ALICE,
      mediaType: "PHOTO",
      mediaUri: "res:img_post_city",
      isRemoved: false,
      createdAt: futureDate(60000),
    })
  );

  // Admin removes post; author cannot un-remove it
  await assertSucceeds(adminDb.collection("posts").doc("reel_1").update({ isRemoved: true }));
  await assertFails(aliceDb.collection("posts").doc("reel_1").update({ isRemoved: false }));
  await assertFails(aliceDb.collection("posts").doc("reel_1").update({ caption: "edit removed" }));
  await assertSucceeds(adminDb.collection("posts").doc("reel_1").update({ isRemoved: false }));
});

test("4. Stories public + Close Friends queries and strict StoryViews privacy", async () => {
  await seedUsers();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const eveDb = testEnv.authenticatedContext(EVE).firestore();
  const expires24h = Date.now() + 24 * 60 * 60 * 1000;

  // Bob follows Alice
  await assertSucceeds(
    bobDb.collection("follows").doc(`${BOB}_${ALICE}`).set({
      followerId: BOB,
      followingId: ALICE,
      createdAt: pastDate(5000),
    })
  );

  // Public story
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_pub").set({
      authorId: ALICE,
      mediaType: "PHOTO",
      mediaUri: "res:img_post_city",
      caption: "Hello world",
      musicTitle: "Track",
      musicArtist: "Artist",
      musicPreviewUrl: "https://audio-ssl.itunes.apple.com/preview.m4a",
      musicArtworkUrl: "https://is1-ssl.mzstatic.com/art.jpg",
      isPrivateOnly: false,
      allowedViewerIds: [],
      expiresAtMs: expires24h,
      createdAt: pastDate(5000),
    })
  );

  // Close Friends story shared with Bob only
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_cf").set({
      authorId: ALICE,
      mediaType: "PHOTO",
      mediaUri: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      caption: "Secret story",
      musicTitle: "",
      musicArtist: "",
      musicPreviewUrl: "",
      musicArtworkUrl: "",
      isPrivateOnly: true,
      allowedViewerIds: [BOB],
      expiresAtMs: expires24h,
      createdAt: pastDate(4000),
    })
  );

  // Story > 26h expiry rejected
  await assertFails(
    aliceDb.collection("stories").doc("story_too_long").set({
      authorId: ALICE,
      mediaType: "PHOTO",
      mediaUri: "res:img_post_city",
      isPrivateOnly: false,
      allowedViewerIds: [],
      expiresAtMs: Date.now() + 48 * 60 * 60 * 1000,
      createdAt: pastDate(3000),
    })
  );

  // Exact 3 Kotlin story queries succeed
  await assertSucceeds(eveDb.collection("stories").where("isPrivateOnly", "==", false).get());
  await assertSucceeds(aliceDb.collection("stories").where("authorId", "==", ALICE).get());
  await assertSucceeds(bobDb.collection("stories").where("allowedViewerIds", "array-contains", BOB).get());

  // Unfiltered story list & Eve reading Close Friends story rejected
  await assertFails(eveDb.collection("stories").get());
  await assertFails(eveDb.collection("stories").doc("story_cf").get());
  await assertFails(bobDb.collection("stories").where("authorId", "==", ALICE).get());

  // StoryView receipt: Bob marks Alice's public story viewed
  await assertSucceeds(
    bobDb.collection("storyViews").doc(`story_pub_${BOB}`).set({
      storyId: "story_pub",
      storyAuthorId: ALICE,
      viewerId: BOB,
      viewedAt: pastDate(2000),
    })
  );

  // Bob sees his own receipt; Alice sees her story viewers; Eve cannot scrape either!
  await assertSucceeds(bobDb.collection("storyViews").where("viewerId", "==", BOB).get());
  await assertSucceeds(aliceDb.collection("storyViews").where("storyAuthorId", "==", ALICE).get());
  await assertFails(eveDb.collection("storyViews").doc(`story_pub_${BOB}`).get());
  await assertFails(eveDb.collection("storyViews").where("storyAuthorId", "==", ALICE).get());
});

test("5. Follows, likes, saves, comments deterministic IDs & orphan prevention", async () => {
  await seedUsers();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(
    aliceDb.collection("posts").doc("post_1").set({
      authorId: ALICE,
      mediaType: "PHOTO",
      mediaUri: "res:img_post_coffee",
      isRemoved: false,
      createdAt: pastDate(5000),
    })
  );

  // Valid follow/like/save/comment
  await assertSucceeds(
    bobDb.collection("follows").doc(`${BOB}_${ALICE}`).set({
      followerId: BOB,
      followingId: ALICE,
      createdAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    bobDb.collection("likes").doc(`post_1_${BOB}`).set({
      postId: "post_1",
      userId: BOB,
      createdAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    bobDb.collection("saves").doc(`post_1_${BOB}`).set({
      postId: "post_1",
      userId: BOB,
      createdAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    bobDb.collection("comments").doc("cmt_1").set({
      postId: "post_1",
      authorId: BOB,
      text: "Clean shot!",
      createdAt: pastDate(2000),
    })
  );

  // Random doc ID for duplicate like/follow rejected
  await assertFails(
    bobDb.collection("likes").doc("random_like_id").set({
      postId: "post_1",
      userId: BOB,
      createdAt: pastDate(3000),
    })
  );
  await assertFails(
    bobDb.collection("follows").doc("random_follow_id").set({
      followerId: BOB,
      followingId: ALICE,
      createdAt: pastDate(3000),
    })
  );
  // Like on non-existent post rejected
  await assertFails(
    bobDb.collection("likes").doc(`missing_${BOB}`).set({
      postId: "missing",
      userId: BOB,
      createdAt: pastDate(3000),
    })
  );
  // Alice cannot read Bob's private saves
  await assertFails(aliceDb.collection("saves").where("userId", "==", BOB).get());
  await assertSucceeds(bobDb.collection("saves").where("userId", "==", BOB).get());
});

test("6. 1:1 Direct Messages participant isolation, key integrity, react & terminal delete", async () => {
  await seedUsers();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const eveDb = testEnv.authenticatedContext(EVE).firestore();
  const key = convKey(ALICE, BOB);

  // Alice sends message to Bob
  await assertSucceeds(
    aliceDb.collection("messages").doc("msg_1").set({
      conversationKey: key,
      participantIds: [ALICE, BOB],
      senderId: ALICE,
      receiverId: BOB,
      messageType: "TEXT",
      content: "Hey Bob!",
      mediaUri: "",
      durationSec: 0,
      reactionEmoji: "",
      isSeen: false,
      isDeleted: false,
      createdAt: pastDate(5000),
    })
  );

  // Wrong conversationKey rejected
  await assertFails(
    aliceDb.collection("messages").doc("msg_bad_key").set({
      conversationKey: `${BOB}__${ALICE}`,
      participantIds: [ALICE, BOB],
      senderId: ALICE,
      receiverId: BOB,
      messageType: "TEXT",
      content: "Spoofed key",
      isSeen: false,
      isDeleted: false,
      createdAt: pastDate(5000),
    })
  );

  // Forging isSeen: true on create rejected
  await assertFails(
    aliceDb.collection("messages").doc("msg_fake_seen").set({
      conversationKey: key,
      participantIds: [ALICE, BOB],
      senderId: ALICE,
      receiverId: BOB,
      messageType: "TEXT",
      content: "Fake seen",
      isSeen: true,
      isDeleted: false,
      createdAt: pastDate(5000),
    })
  );

  // Self-message with victim in participantIds rejected
  await assertFails(
    aliceDb.collection("messages").doc("msg_spoof_self").set({
      conversationKey: convKey(ALICE, ALICE),
      participantIds: [ALICE, BOB],
      senderId: ALICE,
      receiverId: ALICE,
      messageType: "TEXT",
      content: "Injected",
      isSeen: false,
      isDeleted: false,
      createdAt: pastDate(5000),
    })
  );

  // Eve cannot read or query Alice-Bob chat
  await assertFails(eveDb.collection("messages").doc("msg_1").get());
  await assertFails(eveDb.collection("messages").where("participantIds", "array-contains", ALICE).get());
  await assertSucceeds(bobDb.collection("messages").where("participantIds", "array-contains", BOB).get());

  // Bob marks seen & reacts; Alice cannot silently edit text without soft-deleting
  await assertSucceeds(bobDb.collection("messages").doc("msg_1").update({ isSeen: true }));
  await assertSucceeds(bobDb.collection("messages").doc("msg_1").update({ reactionEmoji: "🔥" }));
  await assertFails(aliceDb.collection("messages").doc("msg_1").update({ content: "Tampered" }));
  await assertSucceeds(
    aliceDb.collection("messages").doc("msg_1").update({ isDeleted: true, content: "", mediaUri: "" })
  );
  // Reacting after deletion rejected
  await assertFails(bobDb.collection("messages").doc("msg_1").update({ reactionEmoji: "❤️" }));
});

test("7. Notifications, Reports, PlatformSettings & Admins access control", async () => {
  await seedUsers();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();

  // Notification: Alice notifies Bob; Alice cannot read Bob's inbox; Bob marks read
  await assertSucceeds(
    aliceDb.collection("notifications").doc("n_1").set({
      recipientId: BOB,
      actorId: ALICE,
      type: "FOLLOW",
      targetId: "",
      previewText: "started following you",
      isRead: false,
      createdAt: pastDate(4000),
    })
  );
  await assertFails(aliceDb.collection("notifications").where("recipientId", "==", BOB).get());
  await assertSucceeds(bobDb.collection("notifications").where("recipientId", "==", BOB).get());
  await assertSucceeds(bobDb.collection("notifications").doc("n_1").update({ isRead: true }));

  // Report: Bob reports Alice; Bob sees own report; Admin sees all & resolves
  await assertSucceeds(
    bobDb.collection("reports").doc("rep_1").set({
      reporterId: BOB,
      targetType: "USER",
      targetId: ALICE,
      reason: "Spam check",
      status: "OPEN",
      createdAt: pastDate(3000),
    })
  );
  await assertFails(aliceDb.collection("reports").get());
  await assertSucceeds(bobDb.collection("reports").where("reporterId", "==", BOB).get());
  await assertSucceeds(adminDb.collection("reports").get());
  await assertSucceeds(adminDb.collection("reports").doc("rep_1").update({ status: "RESOLVED" }));

  // Platform settings: any user can read; only admin can write
  await assertFails(bobDb.collection("platformSettings").doc("allow_video_uploads").set({ key: "allow_video_uploads", value: "false" }));
  await assertSucceeds(adminDb.collection("platformSettings").doc("allow_video_uploads").set({ key: "allow_video_uploads", value: "true" }));
  await assertSucceeds(aliceDb.collection("platformSettings").get());

  // Admins collection: cannot be listed or written by clients
  await assertSucceeds(adminDb.collection("admins").doc(ADMIN).get());
  await assertFails(aliceDb.collection("admins").doc(ADMIN).get());
  await assertFails(aliceDb.collection("admins").doc(ALICE).set({ role: "admin" }));
  await assertFails(adminDb.collection("admins").get());
});

test("8. Suspended user blocked from editing profile or creating posts/stories/comments/messages", async () => {
  await seedUsers();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN).firestore();

  // Admin suspends Alice
  await assertSucceeds(adminDb.collection("users").doc(ALICE).update({ isSuspended: true }));

  // Alice cannot edit profile, post, story, or send DM while suspended
  await assertFails(aliceDb.collection("users").doc(ALICE).update({ bio: "Bypass" }));
  await assertFails(
    aliceDb.collection("posts").doc("post_susp").set({
      authorId: ALICE,
      mediaType: "PHOTO",
      mediaUri: "res:img_post_city",
      isRemoved: false,
      createdAt: pastDate(2000),
    })
  );
  await assertFails(
    aliceDb.collection("stories").doc("story_susp").set({
      authorId: ALICE,
      mediaType: "PHOTO",
      mediaUri: "res:img_post_city",
      isPrivateOnly: false,
      allowedViewerIds: [],
      expiresAtMs: Date.now() + 24 * 60 * 60 * 1000,
      createdAt: pastDate(2000),
    })
  );
  await assertFails(
    aliceDb.collection("messages").doc("msg_susp").set({
      conversationKey: convKey(ALICE, BOB),
      participantIds: [ALICE, BOB],
      senderId: ALICE,
      receiverId: BOB,
      messageType: "TEXT",
      content: "Blocked",
      isSeen: false,
      isDeleted: false,
      createdAt: pastDate(2000),
    })
  );

  // Admin restores Alice -> profile edit works again
  await assertSucceeds(adminDb.collection("users").doc(ALICE).update({ isSuspended: false }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE).update({ bio: "Restored" }));

  // Close Friends story with 0 followers (empty allowedViewerIds) works
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_cf_empty").set({
      authorId: ALICE,
      mediaType: "PHOTO",
      mediaUri: "res:img_post_studio",
      isPrivateOnly: true,
      allowedViewerIds: [],
      expiresAtMs: Date.now() + 24 * 60 * 60 * 1000,
      createdAt: pastDate(1000),
    })
  );
});

