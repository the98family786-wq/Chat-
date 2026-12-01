const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const CHARLIE_UID = "charlie_uid_3";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user cannot read or write any core collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").get());
  await assertFails(unauth.collection("chats").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("messages").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("calls").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice98",
      displayName: "Alice",
      the98Code: "T98-ALICE1",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Users and PII isolation: owner can write profile & PII, non-owner cannot read PII or edit profile", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice98",
      displayName: "Alice",
      the98Code: "T98-ALICE1",
      about: "Hey there! Using THE98 CHAT.",
      onlineStatus: "ONLINE",
      showOnlineStatus: true,
      showLastSeen: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("private").doc("pii").set({
      userId: ALICE_UID,
      phoneNumber: "+15551234567",
      email: "alice@example.com",
      updatedAt: past,
    })
  );

  // Bob can discover Alice's public profile but NEVER read her private PII
  await assertSucceeds(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("private").doc("pii").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: new Date(Date.now() - 1000) }));

  // Shadow update with ghost field must fail
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Chats and Messages: member-only access, Kotlin-aligned query, and immutable senderId", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("chats").doc("chat_ab").set({
      chatType: "DIRECT",
      title: "Alice & Bob",
      participantUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    alice.collection("messages").doc("msg_1").set({
      chatId: "chat_ab",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      text: "Hello Bob!",
      deliveryStatus: "SENT",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Filtered member queries succeed for Alice & Bob, fail for Charlie, fail unfiltered
  await assertSucceeds(bob.collection("chats").where("participantUids", "array-contains", BOB_UID).get());
  await assertSucceeds(
    bob.collection("messages")
      .where("chatId", "==", "chat_ab")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(bob.collection("messages").get());
  await assertFails(charlie.collection("chats").doc("chat_ab").get());
  await assertFails(charlie.collection("messages").doc("msg_1").get());

  // Bob can mark message read, but cannot edit Alice's text
  await assertSucceeds(
    bob.collection("messages").doc("msg_1").update({
      deliveryStatus: "READ",
      readByUids: [BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bob.collection("messages").doc("msg_1").update({
      text: "Tampered",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Calls, Groups, Communities, Statuses, Friend Requests, Notifications, Blocked Users & Settings", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Group & Community
  await assertSucceeds(
    alice.collection("groups").doc("grp_1").set({
      name: "THE98 Core",
      creatorId: ALICE_UID,
      adminUids: [ALICE_UID],
      memberUids: [ALICE_UID, BOB_UID],
      chatId: "grp_1",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(bob.collection("groups").doc("grp_1").update({ name: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));

  await assertSucceeds(
    alice.collection("communities").doc("comm_1").set({
      name: "THE98 Global",
      creatorId: ALICE_UID,
      adminUids: [ALICE_UID],
      memberUids: [ALICE_UID, BOB_UID],
      groupIds: ["grp_1"],
      announcementChatId: "comm_1_ann",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Status
  await assertSucceeds(
    alice.collection("statuses").doc("st_1").set({
      userId: ALICE_UID,
      authorName: "Alice",
      statusType: "TEXT",
      textContent: "Live on THE98 CHAT",
      backgroundHex: "#0B6E4F",
      privacy: "CONTACTS",
      visibleToUids: [ALICE_UID, BOB_UID],
      viewerUids: [],
      expiresAtEpochMillis: Date.now() + 86400000,
      createdAt: past,
    })
  );
  await assertFails(charlie.collection("statuses").doc("st_1").get());
  await assertSucceeds(bob.collection("statuses").doc("st_1").update({ viewerUids: [BOB_UID] }));

  // WebRTC Call + ICE candidates + terminal lock
  await assertSucceeds(
    alice.collection("calls").doc("call_1").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeId: BOB_UID,
      calleeName: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      callType: "VIDEO",
      status: "RINGING",
      offerSdp: "v=0...",
      durationSeconds: 0,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    bob.collection("calls").doc("call_1").collection("candidates").doc("cand_1").set({
      senderId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 udp 2122260223 192.0.2.1 54400 typ host",
      createdAt: past,
    })
  );
  await assertSucceeds(
    bob.collection("calls").doc("call_1").update({
      status: "ENDED",
      durationSeconds: 42,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Terminal state lock prevents modifying ENDED call
  await assertFails(
    alice.collection("calls").doc("call_1").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Friend request, Notification, Blocked user, User settings
  await assertSucceeds(
    alice.collection("friend_requests").doc("fr_1").set({
      fromUid: ALICE_UID,
      fromName: "Alice",
      toUid: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    bob.collection("friend_requests").doc("fr_1").update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    alice.collection("notifications").doc("n_1").set({
      recipientUid: BOB_UID,
      senderUid: ALICE_UID,
      senderName: "Alice",
      notificationType: "FRIEND_REQUEST",
      title: "New Request",
      body: "Alice sent a friend request",
      read: false,
      createdAt: past,
    })
  );
  await assertFails(charlie.collection("notifications").doc("n_1").get());

  await assertSucceeds(
    alice.collection("blocked_users").doc(`${ALICE_UID}_${CHARLIE_UID}`).set({
      blockerUid: ALICE_UID,
      blockedUid: CHARLIE_UID,
      blockedName: "Charlie",
      createdAt: past,
    })
  );
  await assertFails(bob.collection("blocked_users").doc(`${ALICE_UID}_${CHARLIE_UID}`).get());

  await assertSucceeds(
    alice.collection("user_settings").doc(ALICE_UID).set({
      userId: ALICE_UID,
      themeMode: "DARK",
      dataSaverEnabled: true,
      appLockEnabled: false,
      biometricEnabled: true,
      defaultDisappearingSeconds: 0,
      updatedAt: past,
    })
  );
  await assertFails(bob.collection("user_settings").doc(ALICE_UID).get());
});
