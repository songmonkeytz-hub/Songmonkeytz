const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const HOST_UID = "host_dj_101";
const LISTENER_UID = "listener_202";
const OTHER_UID = "other_303";
const STATION_ID = "station_main";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validStationPayload(overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    hostId: HOST_UID,
    hostName: "DJ Nova",
    name: "WaveDeck Night Shift",
    tagline: "Late-night indie and listener submissions.",
    genre: "Indie Electronic",
    frequency: "104.7 NET",
    visibility: "PUBLIC",
    onAir: true,
    nowPlayingTrackId: "",
    nowPlayingTitle: "",
    nowPlayingArtist: "",
    nowPlayingAudioUrl: "",
    nowPlayingSubmittedBy: "",
    nowPlayingNote: "",
    nowPlayingCoverTheme: "AMBER",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validTrackPayload(overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    stationId: STATION_ID,
    hostId: HOST_UID,
    visibility: "PUBLIC",
    title: "Midnight Signal",
    artist: "DJ Nova",
    genre: "Ambient",
    audioUrl: "https://example.com/audio/midnight.mp3",
    localSource: false,
    durationSec: 215,
    sourceType: "DJ_OWN",
    submittedByName: "DJ Nova",
    submittedByUid: HOST_UID,
    dedicationNote: "Opening cut for tonight.",
    queueStatus: "QUEUED",
    coverTheme: "AMBER",
    sortOrder: 100,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validRequestPayload(overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    stationId: STATION_ID,
    hostId: HOST_UID,
    requesterId: LISTENER_UID,
    requesterName: "Sam",
    title: "Starlight Tape",
    artist: "Cassette Club",
    genre: "Lo-Fi",
    audioUrl: "https://example.com/audio/starlight.mp3",
    requestType: "SONG_SUBMISSION",
    dedicationNote: "For everyone studying late!",
    status: "PENDING",
    coverTheme: "MIDNIGHT",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("stations").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauthDb.collection("stations").doc(STATION_ID).set(validStationPayload()));
  await assertFails(unauthDb.collection("users").doc(HOST_UID).get());
});

test("Host can create, query, and update own station; listeners cannot hijack", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const listenerDb = testEnv.authenticatedContext(LISTENER_UID).firestore();

  await assertSucceeds(hostDb.collection("stations").doc(STATION_ID).set(validStationPayload()));

  // Public filtered query succeeds; unfiltered query fails
  await assertSucceeds(listenerDb.collection("stations").where("visibility", "==", "PUBLIC").get());
  await assertFails(listenerDb.collection("stations").get());

  // Host can update now playing fields
  await assertSucceeds(
    hostDb.collection("stations").doc(STATION_ID).update({
      onAir: true,
      nowPlayingTrackId: "track_1",
      nowPlayingTitle: "Midnight Signal",
      nowPlayingArtist: "DJ Nova",
      nowPlayingAudioUrl: "https://example.com/audio/midnight.mp3",
      nowPlayingSubmittedBy: "DJ Nova",
      nowPlayingNote: "Welcome listeners",
      nowPlayingCoverTheme: "MIDNIGHT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject listener modifying host station
  await assertFails(
    listenerDb.collection("stations").doc(STATION_ID).update({
      nowPlayingTitle: "Hijacked Track",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject insecure http:// URL
  await assertFails(
    hostDb.collection("stations").doc(STATION_ID).update({
      nowPlayingAudioUrl: "http://example.com/insecure.mp3",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Host can save optional HTTPS APK download link; reject http:// link
  await assertSucceeds(
    hostDb.collection("stations").doc(STATION_ID).update({
      apkDownloadUrl: "https://github.com/songmonkeytz/app/releases/latest/download/songmonkeytz.apk",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    hostDb.collection("stations").doc(STATION_ID).update({
      apkDownloadUrl: "http://example.com/app.apk",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Host manages tracks queue; non-host cannot modify or inject tracks", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const listenerDb = testEnv.authenticatedContext(LISTENER_UID).firestore();

  await assertSucceeds(hostDb.collection("stations").doc(STATION_ID).set(validStationPayload()));
  await assertSucceeds(
    hostDb.collection("stations").doc(STATION_ID).collection("tracks").doc("track_1").set(validTrackPayload())
  );

  // Reject extra @DocumentId 'id' field
  await assertFails(
    hostDb
      .collection("stations")
      .doc(STATION_ID)
      .collection("tracks")
      .doc("track_bad")
      .set(validTrackPayload({ id: "track_bad" }))
  );

  // Reject listener creating track directly in queue
  await assertFails(
    listenerDb
      .collection("stations")
      .doc(STATION_ID)
      .collection("tracks")
      .doc("track_2")
      .set(validTrackPayload({ hostId: LISTENER_UID }))
  );

  // Public filtered track query succeeds
  await assertSucceeds(
    listenerDb
      .collection("stations")
      .doc(STATION_ID)
      .collection("tracks")
      .where("visibility", "==", "PUBLIC")
      .get()
  );

  // Host can update queueStatus to ON_AIR
  await assertSucceeds(
    hostDb
      .collection("stations")
      .doc(STATION_ID)
      .collection("tracks")
      .doc("track_1")
      .update({
        queueStatus: "ON_AIR",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject future timestamp
  await assertFails(
    hostDb
      .collection("stations")
      .doc(STATION_ID)
      .collection("tracks")
      .doc("track_1")
      .update({
        queueStatus: "PLAYED",
        updatedAt: new Date(Date.now() + 60000),
      })
  );
});

test("Listener song requests: submit, host moderate, terminal lock, cross-user isolation", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const listenerDb = testEnv.authenticatedContext(LISTENER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  await assertSucceeds(hostDb.collection("stations").doc(STATION_ID).set(validStationPayload()));

  const reqRef = listenerDb
    .collection("stations")
    .doc(STATION_ID)
    .collection("requests")
    .doc("req_1");

  // Reject forging APPROVED status on create
  await assertFails(reqRef.set(validRequestPayload({ status: "APPROVED" })));

  // Valid listener song submission succeeds
  await assertSucceeds(reqRef.set(validRequestPayload()));

  // Third party cannot read listener's request
  await assertFails(
    otherDb.collection("stations").doc(STATION_ID).collection("requests").doc("req_1").get()
  );

  // Host sees all station requests via hostId filter
  await assertSucceeds(
    hostDb
      .collection("stations")
      .doc(STATION_ID)
      .collection("requests")
      .where("hostId", "==", HOST_UID)
      .get()
  );

  // Listener sees own submissions via requesterId filter
  await assertSucceeds(
    listenerDb
      .collection("stations")
      .doc(STATION_ID)
      .collection("requests")
      .where("requesterId", "==", LISTENER_UID)
      .get()
  );

  // Requester can edit own PENDING request
  await assertSucceeds(
    reqRef.update({
      dedicationNote: "Updated shout-out!",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Host approves and then airs request
  const hostReqRef = hostDb
    .collection("stations")
    .doc(STATION_ID)
    .collection("requests")
    .doc("req_1");

  await assertSucceeds(
    hostReqRef.update({ status: "APPROVED", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertSucceeds(
    hostReqRef.update({ status: "AIRED", updatedAt: new Date(Date.now() - 1000) })
  );

  // Terminal state lock: AIRED cannot be reverted
  await assertFails(
    hostReqRef.update({ status: "PENDING", updatedAt: new Date(Date.now() - 1000) })
  );
});

test("User profiles are strictly owner-isolated", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const listenerDb = testEnv.authenticatedContext(LISTENER_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    hostDb.collection("users").doc(HOST_UID).set({
      userId: HOST_UID,
      displayName: "DJ Nova",
      activeStationId: STATION_ID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(listenerDb.collection("users").doc(HOST_UID).get());
  await assertFails(
    listenerDb.collection("users").doc(HOST_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Listener presence: heartbeat create/update, host list, anti-spoofing, cross-user isolation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const listenerDb = testEnv.authenticatedContext(LISTENER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(hostDb.collection("stations").doc(STATION_ID).set(validStationPayload()));

  const hostPresenceRef = hostDb
    .collection("stations")
    .doc(STATION_ID)
    .collection("listeners")
    .doc(HOST_UID);
  const listenerPresenceRef = listenerDb
    .collection("stations")
    .doc(STATION_ID)
    .collection("listeners")
    .doc(LISTENER_UID);

  // Unauthenticated cannot read or write listeners
  await assertFails(
    unauthDb.collection("stations").doc(STATION_ID).collection("listeners").get()
  );

  // Host registers own live presence
  await assertSucceeds(
    hostPresenceRef.set({
      stationId: STATION_ID,
      hostId: HOST_UID,
      userId: HOST_UID,
      displayName: "Songmonkeytz DJ",
      hostSession: true,
      listening: true,
      joinedAt: ts,
      lastSeenAt: ts,
    })
  );

  // Listener cannot spoof hostSession = true
  await assertFails(
    listenerPresenceRef.set({
      stationId: STATION_ID,
      hostId: HOST_UID,
      userId: LISTENER_UID,
      displayName: "Listener Sam",
      hostSession: true,
      listening: true,
      joinedAt: ts,
      lastSeenAt: ts,
    })
  );

  // Listener registers valid presence on PUBLIC station
  await assertSucceeds(
    listenerPresenceRef.set({
      stationId: STATION_ID,
      hostId: HOST_UID,
      userId: LISTENER_UID,
      displayName: "Listener Sam",
      hostSession: false,
      listening: true,
      joinedAt: ts,
      lastSeenAt: ts,
    })
  );

  // Listener updates own heartbeat
  await assertSucceeds(
    listenerPresenceRef.update({
      displayName: "Sam VIP",
      listening: false,
      lastSeenAt: new Date(Date.now() - 1000),
    })
  );

  // Listener cannot forge future lastSeenAt
  await assertFails(
    listenerPresenceRef.update({
      lastSeenAt: new Date(Date.now() + 60000),
    })
  );

  // Listener cannot mutate joinedAt or hostSession
  await assertFails(
    listenerPresenceRef.update({
      joinedAt: new Date(Date.now() - 500),
      lastSeenAt: new Date(Date.now() - 500),
    })
  );

  // Host can list all listeners via hostId filter
  await assertSucceeds(
    hostDb
      .collection("stations")
      .doc(STATION_ID)
      .collection("listeners")
      .where("hostId", "==", HOST_UID)
      .get()
  );

  // Third party cannot list all listeners or read listener doc
  await assertFails(
    otherDb
      .collection("stations")
      .doc(STATION_ID)
      .collection("listeners")
      .where("hostId", "==", HOST_UID)
      .get()
  );
  await assertFails(
    otherDb
      .collection("stations")
      .doc(STATION_ID)
      .collection("listeners")
      .doc(LISTENER_UID)
      .get()
  );

  // Listener cannot join a PRIVATE station they do not own
  await assertSucceeds(
    hostDb.collection("stations").doc("station_priv").set(
      validStationPayload({ visibility: "PRIVATE" })
    )
  );
  await assertFails(
    listenerDb
      .collection("stations")
      .doc("station_priv")
      .collection("listeners")
      .doc(LISTENER_UID)
      .set({
        stationId: "station_priv",
        hostId: HOST_UID,
        userId: LISTENER_UID,
        displayName: "Intruder",
        hostSession: false,
        listening: true,
        joinedAt: ts,
        lastSeenAt: ts,
      })
  );

  // Host can still register own presence on PRIVATE station
  await assertSucceeds(
    hostDb
      .collection("stations")
      .doc("station_priv")
      .collection("listeners")
      .doc(HOST_UID)
      .set({
        stationId: "station_priv",
        hostId: HOST_UID,
        userId: HOST_UID,
        displayName: "Songmonkeytz DJ",
        hostSession: true,
        listening: true,
        joinedAt: ts,
        lastSeenAt: ts,
      })
  );
});

test("Live chat: broadcaster & listeners interact, anti-spoofing, immutable, moderation delete", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const listenerDb = testEnv.authenticatedContext(LISTENER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(hostDb.collection("stations").doc(STATION_ID).set(validStationPayload()));

  const hostChatCol = hostDb.collection("stations").doc(STATION_ID).collection("chatMessages");
  const listenerChatCol = listenerDb.collection("stations").doc(STATION_ID).collection("chatMessages");
  const otherChatCol = otherDb.collection("stations").doc(STATION_ID).collection("chatMessages");

  // Unauthenticated cannot read or send chat messages
  await assertFails(
    unauthDb.collection("stations").doc(STATION_ID).collection("chatMessages").where("visibility", "==", "PUBLIC").get()
  );

  // Broadcaster posts a message
  await assertSucceeds(
    hostChatCol.doc("msg_host_1").set({
      stationId: STATION_ID,
      hostId: HOST_UID,
      visibility: "PUBLIC",
      senderId: HOST_UID,
      senderName: "Songmonkeytz DJ",
      hostMessage: true,
      messageText: "Welcome to Songmonkeytz Radio Station!",
      createdAt: ts,
    })
  );

  // Listener cannot spoof hostMessage = true
  await assertFails(
    listenerChatCol.doc("msg_spoof").set({
      stationId: STATION_ID,
      hostId: HOST_UID,
      visibility: "PUBLIC",
      senderId: LISTENER_UID,
      senderName: "Fake DJ",
      hostMessage: true,
      messageText: "Pretending to be the host",
      createdAt: ts,
    })
  );

  // Listener posts a valid chat message
  await assertSucceeds(
    listenerChatCol.doc("msg_listener_1").set({
      stationId: STATION_ID,
      hostId: HOST_UID,
      visibility: "PUBLIC",
      senderId: LISTENER_UID,
      senderName: "Sam",
      hostMessage: false,
      messageText: "This track slaps!",
      createdAt: ts,
    })
  );

  // Empty or oversized messages are rejected
  await assertFails(
    listenerChatCol.doc("msg_empty").set({
      stationId: STATION_ID,
      hostId: HOST_UID,
      visibility: "PUBLIC",
      senderId: LISTENER_UID,
      senderName: "Sam",
      hostMessage: false,
      messageText: "",
      createdAt: ts,
    })
  );

  // Host reads all messages via hostId filter
  await assertSucceeds(hostChatCol.where("hostId", "==", HOST_UID).get());

  // Public listener reads messages via visibility filter
  await assertSucceeds(otherChatCol.where("visibility", "==", "PUBLIC").get());

  // Messages are immutable (no updates allowed)
  await assertFails(
    listenerChatCol.doc("msg_listener_1").update({ messageText: "Edited!" })
  );

  // Third party cannot delete another user's message
  await assertFails(otherChatCol.doc("msg_listener_1").delete());

  // Host can moderate/delete any message in their station
  await assertSucceeds(hostChatCol.doc("msg_listener_1").delete());

  // Private station chat blocks outside listeners
  await assertSucceeds(
    hostDb.collection("stations").doc("station_priv").set(
      validStationPayload({ visibility: "PRIVATE" })
    )
  );
  await assertFails(
    listenerDb.collection("stations").doc("station_priv").collection("chatMessages").doc("msg_int").set({
      stationId: "station_priv",
      hostId: HOST_UID,
      visibility: "PRIVATE",
      senderId: LISTENER_UID,
      senderName: "Intruder",
      hostMessage: false,
      messageText: "Sneaking in",
      createdAt: ts,
    })
  );
});


