const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("directory").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("conversations").get());
  await assertFails(unauthDb.collection("calls").get());
  await assertFails(unauthDb.collection("statuses").get());
  await assertFails(unauthDb.collection("channels").get());
  await assertFails(unauthDb.collection("communities").get());
});

test("Directory profile & privacy/social fields: owner create/update succeeds; cross-user & shadow fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      handle: "alice_rahman",
      bio: "Encrypted on ChatBee",
      avatarData: "",
      coverPhotoData: "",
      followingUids: [BOB_UID],
      lastSeenHiddenFromUids: [CHARLIE_UID],
      publicKey: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEtestKey",
      onlineStatus: "online",
      lastSeenAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE_UID).update({
      bio: "Available",
      onlineStatus: "offline",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(bobDb.collection("directory").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("directory").doc(ALICE_UID).update({
      bio: "Hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    bobDb.collection("directory").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      handle: "bob",
      bio: "",
      avatarData: "",
      publicKey: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEtestKey2",
      onlineStatus: "online",
      lastSeenAt: now,
      createdAt: now,
      updatedAt: now,
      isAdmin: true,
    })
  );
});

test("Private users PII, devices, backups, vault, scheduler & pay ledger: strict owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      twoFactorEnabled: true,
      twoFactorPinHash: "sha256_hash_value",
      biometricLockEnabled: true,
      screenshotProtectionEnabled: true,
      blockedUids: [],
      defaultDisappearingSeconds: 86400,
      notificationEnabled: true,
      readReceiptsEnabled: true,
      energySaverEnabled: true,
      themeMode: "amoled",
      languageCode: "en",
      backupMessageCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // File Vault
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("v1").set({
      title: "Passport.pdf",
      itemType: "file",
      mimeType: "application/pdf",
      sizeBytes: 12000,
      ciphertext: "encryptedVaultContent==",
      iv: "vaultIv==",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("vault").get());

  // Message Scheduler
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scheduled_messages").doc("s1").set({
      chatId: "dm_1",
      recipientName: "Bob",
      encryptedPayload: "encryptedScheduled==",
      iv: "schedIv==",
      scheduledFor: new Date(Date.now() + 60000),
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scheduled_messages").get());

  // ChatBee Pay Ledger
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("pay_ledger").doc("p1").set({
      counterpartyUid: BOB_UID,
      counterpartyName: "Bob",
      amountBdt: 550.0,
      direction: "request_in",
      status: "pending",
      note: "Lunch split",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("pay_ledger").get());
});

test("Conversations & E2EE messages: edit, delete, react, location, receipts & isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const chatId = "direct_alice_bob";

  await assertSucceeds(
    aliceDb.collection("conversations").doc(chatId).set({
      chatType: "direct",
      title: "",
      avatarData: "",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      lastMessageCipher: "initCipher",
      lastMessageIv: "initIv",
      lastMessageSenderId: ALICE_UID,
      lastMessageSenderKey: "pubKeyAlice",
      lastMessageType: "text",
      lastMessageAt: now,
      readByUids: [ALICE_UID],
      typingUids: [],
      disappearingSeconds: 86400,
      createdAt: now,
      updatedAt: now,
    })
  );

  const msgId = "msg_001";
  await assertSucceeds(
    aliceDb.collection("conversations").doc(chatId).collection("messages").doc(msgId).set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "text",
      ciphertext: "encryptedBase64Payload==",
      iv: "ivBase64==",
      encryptionAlgo: "ECDH-P256-AES256-GCM",
      senderPublicKey: "pubKeyAlice",
      mediaSizeBytes: 0,
      deliveredToUids: [ALICE_UID],
      readByUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can react
  await assertSucceeds(
    bobDb.collection("conversations").doc(chatId).collection("messages").doc(msgId).update({
      reactions: { [BOB_UID]: "👍" },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice can edit
  await assertSucceeds(
    aliceDb.collection("conversations").doc(chatId).collection("messages").doc(msgId).update({
      ciphertext: "editedCipher==",
      iv: "editedIv==",
      isEdited: true,
      editedAt: new Date(Date.now() - 800),
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Bob cannot edit or delete Alice's message
  await assertFails(
    bobDb.collection("conversations").doc(chatId).collection("messages").doc(msgId).update({
      isDeleted: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice can soft-delete her own message
  await assertSucceeds(
    aliceDb.collection("conversations").doc(chatId).collection("messages").doc(msgId).update({
      ciphertext: "deleted",
      iv: "",
      isDeleted: true,
      deletedAt: new Date(Date.now() - 400),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Non-member Charlie cannot read
  await assertFails(
    charlieDb.collection("conversations").doc(chatId).collection("messages").doc(msgId).get()
  );
});

test("Voice, Video & Group calls: signaling, screen sharing, terminal lock & call-list delete by either peer", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 3000);
  const callId = "call_001";

  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).set({
      chatId: "direct_alice_bob",
      callerId: ALICE_UID,
      callerName: "Alice",
      callerAvatar: "",
      calleeId: BOB_UID,
      calleeName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      status: "connected",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Screen sharing flag allowed during connected call
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).update({
      isScreenSharing: true,
      screenSharingUid: ALICE_UID,
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).update({
      status: "ended",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot reopen ended call
  await assertFails(
    bobDb.collection("calls").doc(callId).update({
      status: "connected",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Both Bob (callee) and Alice (caller) can hide/delete ended call from call history
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      deletedByUids: [BOB_UID],
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Non-member Charlie cannot delete
  await assertFails(charlieDb.collection("calls").doc(callId).delete());
});

test("Social Features: 24h Statuses (like & comment), Channels, Communities, and Reports", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const expiresAt = new Date(Date.now() + 86400000);

  // Status create, like, comment
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      userId: ALICE_UID,
      authorName: "Alice",
      authorAvatar: "",
      statusType: "text",
      textContent: "Hello ChatBee!",
      bgColorHex: "#065F46",
      privacyMode: "all",
      allowedUids: [],
      excludedUids: [],
      likedByUids: [],
      expiresAt,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").update({
      likedByUids: [BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").collection("comments").doc("c1").set({
      userId: BOB_UID,
      authorName: "Bob",
      text: "Great update!",
      createdAt: now,
    })
  );

  // Channel create, follow, post
  await assertSucceeds(
    aliceDb.collection("channels").doc("ch_1").set({
      name: "Tech Bangla",
      description: "Latest AI & Android tips",
      avatarData: "",
      ownerId: ALICE_UID,
      ownerName: "Alice",
      followerUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("channels").doc("ch_1").update({
      followerUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertFails(
    bobDb.collection("channels").doc("ch_1").collection("posts").doc("post_1").set({
      channelId: "ch_1",
      authorId: BOB_UID,
      text: "Unauthorized post",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("channels").doc("ch_1").collection("posts").doc("post_1").set({
      channelId: "ch_1",
      authorId: ALICE_UID,
      text: "Welcome to Tech Bangla!",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Community create, join, topic
  await assertSucceeds(
    aliceDb.collection("communities").doc("com_1").set({
      name: "Dhaka Developers",
      description: "Android & Cloud devs",
      category: "Technology",
      ownerId: ALICE_UID,
      ownerName: "Alice",
      memberUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("communities").doc("com_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 600),
    })
  );
  await assertSucceeds(
    bobDb.collection("communities").doc("com_1").collection("topics").doc("top_1").set({
      communityId: "com_1",
      authorId: BOB_UID,
      authorName: "Bob",
      title: "Compose Tips",
      body: "Sharing my favorite animations",
      createdAt: now,
    })
  );

  // Safety report
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      targetUserId: CHARLIE_UID,
      reason: "Spam",
      details: "Unsolicited messages",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("reports").doc("rep_1").get());
});

test("Regression: get() on non-existent DM conversation, create DM, send message/chunks, update typing/read, and enforce non-member isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const chatId = "dm_alice_bob";

  // 1. Non-existent DM doc get() must succeed and report exists === false (createOrGetDirectChat flow)
  const preSnap = await assertSucceeds(
    aliceDb.collection("conversations").doc(chatId).get()
  );
  if (preSnap.exists) {
    throw new Error("Expected dm_alice_bob not to exist before creation");
  }

  // Non-existent message/chunk/call get() must also succeed cleanly without crashing rule evaluation
  await assertSucceeds(
    aliceDb
      .collection("conversations")
      .doc(chatId)
      .collection("messages")
      .doc("nonexistent_msg")
      .get()
  );
  await assertSucceeds(
    aliceDb
      .collection("conversations")
      .doc(chatId)
      .collection("messages")
      .doc("nonexistent_msg")
      .collection("chunks")
      .doc("chunk_0000")
      .get()
  );
  await assertSucceeds(aliceDb.collection("calls").doc("nonexistent_call").get());

  // 2. Create DM conversation matching createOrGetDirectChat payload
  await assertSucceeds(
    aliceDb.collection("conversations").doc(chatId).set({
      chatType: "direct",
      title: "",
      avatarData: "",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      lastMessageCipher: "",
      lastMessageIv: "",
      lastMessageSenderId: ALICE_UID,
      lastMessageSenderKey: "pubKeyAlice",
      lastMessageType: "system",
      lastMessageAt: now,
      readByUids: [ALICE_UID],
      typingUids: [],
      disappearingSeconds: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 3. Once created, non-member Charlie is denied on get() and unfiltered list()
  await assertFails(charlieDb.collection("conversations").doc(chatId).get());
  await assertFails(charlieDb.collection("conversations").get());

  // 4. Alice sends a message & updates conversation summary + chunks
  const msgId = "msg_dm_001";
  await assertSucceeds(
    aliceDb
      .collection("conversations")
      .doc(chatId)
      .collection("messages")
      .doc(msgId)
      .set({
        chatId,
        senderId: ALICE_UID,
        senderName: "Alice",
        memberUids: [ALICE_UID, BOB_UID],
        messageType: "file",
        ciphertext: "encryptedMetaPayload==",
        iv: "ivMeta==",
        encryptionAlgo: "ECDH-P256-AES256-GCM",
        senderPublicKey: "pubKeyAlice",
        mediaName: "report.pdf",
        mediaMime: "application/pdf",
        mediaSizeBytes: 1024,
        hasChunkedPayload: true,
        totalChunks: 1,
        deliveredToUids: [ALICE_UID],
        readByUids: [ALICE_UID],
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("conversations")
      .doc(chatId)
      .collection("messages")
      .doc(msgId)
      .collection("chunks")
      .doc("chunk_0000")
      .set({
        senderId: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        chunkIndex: 0,
        totalChunks: 1,
        ciphertext: "chunkCipherPayload==",
        iv: "chunkIv==",
        createdAt: now,
      })
  );

  // Non-member Charlie cannot read existing message or chunk
  await assertFails(
    charlieDb
      .collection("conversations")
      .doc(chatId)
      .collection("messages")
      .doc(msgId)
      .get()
  );
  await assertFails(
    charlieDb
      .collection("conversations")
      .doc(chatId)
      .collection("messages")
      .doc(msgId)
      .collection("chunks")
      .doc("chunk_0000")
      .get()
  );

  // 5. Bob updates typingUids and readByUids
  await assertSucceeds(
    bobDb.collection("conversations").doc(chatId).update({
      typingUids: [BOB_UID],
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(chatId).update({
      readByUids: [ALICE_UID, BOB_UID],
      typingUids: [],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 6. Existing call cannot be fetched by non-member Charlie
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_active_1").set({
      chatId,
      callerId: ALICE_UID,
      callerName: "Alice",
      callerAvatar: "",
      calleeId: BOB_UID,
      calleeName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      callType: "voice",
      status: "ringing",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(charlieDb.collection("calls").doc("call_active_1").get());
});

