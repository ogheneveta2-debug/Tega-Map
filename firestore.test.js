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

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 3600000) {
  return new Date(Date.now() + offsetMs);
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

// --- 1. Unauthenticated Denials ---
test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").where("discoverable", "==", true).limit(10).get());
  await assertFails(unauthDb.collection("userDirectory").doc("TEGA_TM8K4P2X").get());
  await assertFails(unauthDb.collection("friendRequests").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("friendships").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("locationShares").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("conversations").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("calls").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("callHistory").where("participantUids", "array-contains", ALICE_UID).get());
});

// --- 2. User Profiles, PII Split Collection, & Directory Lookup ---
test("User profile & private PII split isolation and search rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  // Create Alice public profile (NO email, NO @DocumentId `id`)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      tegaId: "TM-ALICE1",
      username: "alice_explorer",
      displayName: "Alice Rivera",
      displayNameLower: "alice rivera",
      statusMessage: "Mapping coastal trails",
      presenceState: "ONLINE",
      shareLocationPrivacy: "FRIENDS_SELECTED",
      showOnlineStatus: true,
      discoverable: true,
      lastActive: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Reject immutable createdAt or tegaId modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      tegaId: "TM-HACKED",
      updatedAt: pastDate(1000),
    })
  );

  // Reject future timestamp forgery
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      statusMessage: "Future spoof",
      updatedAt: futureDate(60000),
    })
  );

  // Private PII doc: owner can create/read, Bob CANNOT read or write
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("info").set({
      uid: ALICE_UID,
      email: "alice@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("info").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("info").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").get()
  );

  // User Directory O(1) lookup
  await assertSucceeds(
    aliceDb.collection("userDirectory").doc("TEGA_TM_ALICE1").set({
      uid: ALICE_UID,
      tegaId: "TM-ALICE1",
      displayName: "Alice Rivera",
      lookupType: "TEGA_ID",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("userDirectory").doc("TEGA_TM_ALICE1").get()
  );
  await assertFails(bobDb.collection("userDirectory").get());

  // Query trust: discoverable + limit<=20 succeeds; unfiltered fails
  await assertSucceeds(
    bobDb.collection("users").where("discoverable", "==", true).limit(20).get()
  );
  await assertFails(bobDb.collection("users").get());

  // Bob cannot modify Alice's profile
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      displayNameLower: "hijacked",
      updatedAt: pastDate(1000),
    })
  );
});

// --- 3. Friend Requests & Friendships / Blocking ---
test("Friend requests, acceptance, blocking, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);
  const reqId = `${ALICE_UID}_${BOB_UID}`;
  const friendId = `${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("friendRequests").doc(reqId).set({
      senderUid: ALICE_UID,
      receiverUid: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      senderName: "Alice Rivera",
      senderTegaId: "TM-ALICE1",
      receiverName: "Bob Chen",
      receiverTegaId: "TM-BOB002",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Sender CANNOT self-accept
  await assertFails(
    aliceDb.collection("friendRequests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );

  // Outsider Charlie cannot read or list Alice<->Bob request
  await assertFails(charlieDb.collection("friendRequests").doc(reqId).get());
  await assertFails(charlieDb.collection("friendRequests").get());

  // Bob accepts
  await assertSucceeds(
    bobDb.collection("friendRequests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );

  // Create active friendship
  await assertSucceeds(
    bobDb.collection("friendships").doc(friendId).set({
      memberUids: [ALICE_UID, BOB_UID],
      userAUid: ALICE_UID,
      userBUid: BOB_UID,
      userAName: "Alice Rivera",
      userBName: "Bob Chen",
      userATegaId: "TM-ALICE1",
      userBTegaId: "TM-BOB002",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice blocks Bob
  await assertSucceeds(
    aliceDb.collection("friendships").doc(friendId).update({
      status: "BLOCKED",
      blockedByUid: ALICE_UID,
      updatedAt: pastDate(500),
    })
  );

  // Blocked Bob CANNOT unblock himself or delete the block doc
  await assertFails(
    bobDb.collection("friendships").doc(friendId).update({
      status: "ACTIVE",
      updatedAt: pastDate(200),
    })
  );
  await assertFails(bobDb.collection("friendships").doc(friendId).delete());
});

// --- 4. Live Location Sharing (Explicit Viewer ACL + Expiry Gate) ---
test("Live location sharing restricts reads to permitted viewers and enforces expiry", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("locationShares").doc(ALICE_UID).set({
      ownerUid: ALICE_UID,
      ownerName: "Alice Rivera",
      permittedViewerUids: [BOB_UID],
      activeSharing: true,
      latitude: 51.5074,
      longitude: -0.1278,
      accuracyMeters: 8.5,
      speedMps: 1.4,
      bearingDegrees: 90.0,
      durationLabel: "1 hour",
      expiresAt: futureDate(3600000),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Permitted friend Bob can read & run Kotlin-mirrored single-field list query
  await assertSucceeds(bobDb.collection("locationShares").doc(ALICE_UID).get());
  await assertSucceeds(
    bobDb
      .collection("locationShares")
      .where("permittedViewerUids", "array-contains", BOB_UID)
      .get()
  );

  // Unpermitted Charlie CANNOT read
  await assertFails(charlieDb.collection("locationShares").doc(ALICE_UID).get());
  // Bob CANNOT overwrite Alice's location
  await assertFails(
    bobDb.collection("locationShares").doc(ALICE_UID).update({
      latitude: 0,
      updatedAt: pastDate(500),
    })
  );

  // Expired location share cannot be read via direct get by Bob
  await assertSucceeds(
    aliceDb.collection("locationShares").doc(ALICE_UID).update({
      expiresAt: pastDate(10000),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(bobDb.collection("locationShares").doc(ALICE_UID).get());

  // Stopping sharing clears viewers and rejects Bob list/get
  await assertSucceeds(
    aliceDb.collection("locationShares").doc(ALICE_UID).update({
      activeSharing: false,
      permittedViewerUids: [],
      updatedAt: pastDate(200),
    })
  );
  await assertFails(bobDb.collection("locationShares").doc(ALICE_UID).get());
});

// --- 5. Conversations & Messages ---
test("Conversations and messages enforce participant membership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);
  const convId = `${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      memberUids: [ALICE_UID, BOB_UID],
      userAUid: ALICE_UID,
      userBUid: BOB_UID,
      userAName: "Alice Rivera",
      userBName: "Bob Chen",
      lastMessageText: "Meet at Tower Bridge!",
      lastMessageType: "LOCATION",
      lastSenderUid: ALICE_UID,
      typingUids: [],
      unreadUserA: 0,
      unreadUserB: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("conversations")
      .doc(convId)
      .collection("messages")
      .doc("msg_1")
      .set({
        senderUid: ALICE_UID,
        senderName: "Alice Rivera",
        memberUids: [ALICE_UID, BOB_UID],
        messageType: "LOCATION",
        text: "Meet at Tower Bridge!",
        locationLat: 51.5055,
        locationLng: -0.0754,
        locationLabel: "Tower Bridge",
        readByUids: [ALICE_UID],
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Bob can query messages in this conversation
  await assertSucceeds(
    bobDb
      .collection("conversations")
      .doc(convId)
      .collection("messages")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );

  // Charlie cannot read conversation or send a message
  await assertFails(charlieDb.collection("conversations").doc(convId).get());
  await assertFails(
    charlieDb
      .collection("conversations")
      .doc(convId)
      .collection("messages")
      .doc("msg_hack")
      .set({
        senderUid: CHARLIE_UID,
        senderName: "Charlie",
        memberUids: [ALICE_UID, BOB_UID],
        messageType: "TEXT",
        text: "Spam",
        readByUids: [CHARLIE_UID],
        createdAt: ts,
        updatedAt: ts,
      })
  );
});

// --- 6. WebRTC Calls & Call History ---
test("WebRTC calls enforce participant isolation and terminal state locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);
  const callId = "call_123";

  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).set({
      callerUid: ALICE_UID,
      receiverUid: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      callerName: "Alice Rivera",
      receiverName: "Bob Chen",
      callType: "VIDEO",
      callStatus: "RINGING",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("calls")
      .doc(callId)
      .collection("candidates")
      .doc("cand_1")
      .set({
        participantUids: [ALICE_UID, BOB_UID],
        senderUid: ALICE_UID,
        sdpMid: "0",
        sdpMLineIndex: 0,
        candidate: "candidate:1 1 UDP 2122252543 192.168.1.2 50000 typ host",
        createdAt: ts,
      })
  );

  await assertFails(charlieDb.collection("calls").doc(callId).get());
  await assertFails(
    charlieDb.collection("calls").doc(callId).collection("candidates").doc("cand_1").get()
  );

  // Bob answers call
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      callStatus: "ACTIVE",
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      updatedAt: pastDate(1000),
    })
  );

  // End call -> terminal state lock
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).update({
      callStatus: "ENDED",
      updatedAt: pastDate(500),
    })
  );

  // No further updates allowed once ENDED
  await assertFails(
    bobDb.collection("calls").doc(callId).update({
      callStatus: "ACTIVE",
      updatedAt: pastDate(100),
    })
  );

  // Call History entry
  await assertSucceeds(
    aliceDb.collection("callHistory").doc("hist_1").set({
      callId,
      callerUid: ALICE_UID,
      receiverUid: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      callerName: "Alice Rivera",
      receiverName: "Bob Chen",
      callType: "VIDEO",
      outcome: "COMPLETED",
      durationSeconds: 120,
      hiddenByUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(charlieDb.collection("callHistory").doc("hist_1").get());
});

// --- 7. Group Chats, Voice Messages (AUDIO), & Group Live Location Sharing ---
test("Group chats, audio voice messages, and group location sharing enforce member isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);
  const groupId = "group_hiking_1";

  await assertSucceeds(
    aliceDb.collection("conversations").doc(groupId).set({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      groupChat: true,
      groupName: "Weekend Ridge Hikers",
      adminUid: ALICE_UID,
      memberNames: {
        [ALICE_UID]: "Alice Rivera",
        [BOB_UID]: "Bob Chen",
        [CHARLIE_UID]: "Charlie Ray",
      },
      unreadCounts: {
        [ALICE_UID]: 0,
        [BOB_UID]: 0,
        [CHARLIE_UID]: 0,
      },
      lastMessageText: "",
      lastMessageType: "TEXT",
      typingUids: [],
      unreadUserA: 0,
      unreadUserB: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob sends a voice audio message to the 3-member group
  await assertSucceeds(
    bobDb.collection("conversations").doc(groupId).collection("messages").doc("voice_1").set({
      senderUid: BOB_UID,
      senderName: "Bob Chen",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      messageType: "AUDIO",
      text: "Voice message (0:06)",
      audioDataUrl: "data:audio/mp4;base64,AAAAIGZ0eXBtcDQy",
      audioDurationMs: 6000,
      readByUids: [BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Outsider Dave cannot read the group or post into it
  const daveDb = testEnv.authenticatedContext("dave_uid_4").firestore();
  await assertFails(daveDb.collection("conversations").doc(groupId).get());
  await assertFails(
    daveDb.collection("conversations").doc(groupId).collection("messages").doc("voice_1").get()
  );

  // Charlie shares live location with group members
  await assertSucceeds(
    charlieDb.collection("locationShares").doc(CHARLIE_UID).set({
      ownerUid: CHARLIE_UID,
      ownerName: "Charlie Ray",
      permittedViewerUids: [ALICE_UID, BOB_UID],
      sharedGroupId: groupId,
      sharedGroupName: "Weekend Ridge Hikers",
      activeSharing: true,
      latitude: 51.51,
      longitude: -0.11,
      accuracyMeters: 10.0,
      speedMps: 1.2,
      bearingDegrees: 45.0,
      durationLabel: "1 hour",
      expiresAt: futureDate(3600000),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("locationShares").doc(CHARLIE_UID).get());
  await assertFails(daveDb.collection("locationShares").doc(CHARLIE_UID).get());
});

// --- 8. Owner-Only Synced Saved Routes ---
test("Saved routes under users/{uid}/savedRoutes are strictly owner-only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);
  const routeId = "route_commute_1";

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedRoutes").doc(routeId).set({
      ownerUid: ALICE_UID,
      name: "Morning Scenic Bike Commute",
      originLabel: "Home",
      destinationLabel: "Studio",
      originLat: 51.501,
      originLng: -0.141,
      destLat: 51.515,
      destLng: -0.09,
      travelModeName: "CYCLING",
      distanceMeters: 4820.5,
      durationSeconds: 1020.0,
      geometryJson: "[[51.501,-0.141],[51.515,-0.09]]",
      pinnedQuickAccess: true,
      usageCount: 3,
      lastUsedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Rename & increment usage
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedRoutes").doc(routeId).update({
      name: "Fast Riverfront Commute",
      usageCount: 4,
      updatedAt: pastDate(1000),
    })
  );

  // Bob cannot read or overwrite Alice's saved routes
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("savedRoutes").doc(routeId).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("savedRoutes").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("savedRoutes").doc("bob_inject").set({
      ownerUid: ALICE_UID,
      name: "Fake Route",
      originLabel: "A",
      destinationLabel: "B",
      originLat: 0,
      originLng: 0,
      destLat: 1,
      destLng: 1,
      travelModeName: "DRIVING",
      distanceMeters: 1000,
      durationSeconds: 60,
      geometryJson: "[[0,0],[1,1]]",
      pinnedQuickAccess: false,
      usageCount: 0,
      lastUsedAtMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

// --- 9. Shared Journeys Unanimous Agreement ---
test("Shared journeys stay PROPOSED until every invited member agrees", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);
  const journeyId = "journey_coast_1";

  // Alice cannot bypass agreement and create directly as ACTIVE
  await assertFails(
    aliceDb.collection("sharedJourneys").doc(journeyId).set({
      creatorUid: ALICE_UID,
      creatorName: "Alice Rivera",
      title: "Brighton Day Trip",
      originLabel: "London Bridge",
      destinationLabel: "Brighton Pier",
      originLat: 51.505,
      originLng: -0.086,
      destLat: 50.816,
      destLng: -0.136,
      travelModeName: "DRIVING",
      invitedUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      acceptedUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      declinedUids: [],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice creates valid PROPOSED journey
  await assertSucceeds(
    aliceDb.collection("sharedJourneys").doc(journeyId).set({
      creatorUid: ALICE_UID,
      creatorName: "Alice Rivera",
      title: "Brighton Day Trip",
      originLabel: "London Bridge",
      destinationLabel: "Brighton Pier",
      originLat: 51.505,
      originLng: -0.086,
      destLat: 50.816,
      destLng: -0.136,
      travelModeName: "DRIVING",
      invitedUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      acceptedUids: [ALICE_UID],
      declinedUids: [],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      status: "PROPOSED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob tries to activate before Charlie agrees -> MUST FAIL
  await assertFails(
    bobDb.collection("sharedJourneys").doc(journeyId).update({
      acceptedUids: [ALICE_UID, BOB_UID],
      declinedUids: [],
      status: "ACTIVE",
      updatedAt: pastDate(2000),
    })
  );

  // Bob agrees -> stays PROPOSED (2 of 3)
  await assertSucceeds(
    bobDb.collection("sharedJourneys").doc(journeyId).update({
      acceptedUids: [ALICE_UID, BOB_UID],
      declinedUids: [],
      status: "PROPOSED",
      updatedAt: pastDate(1500),
    })
  );

  // Charlie agrees -> everyone agreed, transitions to ACTIVE
  await assertSucceeds(
    charlieDb.collection("sharedJourneys").doc(journeyId).update({
      acceptedUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      declinedUids: [],
      status: "ACTIVE",
      updatedAt: pastDate(1000),
    })
  );
});

