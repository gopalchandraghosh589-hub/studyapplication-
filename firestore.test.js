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

test("Unauthenticated user cannot read or write any StudyPulse collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("concepts").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("timetable_slots").doc("slot_1").set({
      userId: ALICE_UID,
      title: "Morning Math",
      subject: "Math",
      notes: "",
      dayOfWeek: 1,
      hour: 9,
      minute: 0,
      durationMinutes: 45,
      reminderEnabled: true,
      completedToday: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: valid concept create, partial update, and rejection of ghost/future/id fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("concepts").doc("concept_1").set({
      userId: ALICE_UID,
      title: "Photosynthesis",
      subject: "Biology",
      difficulty: "Intermediate",
      summary: "Conversion of light energy into chemical energy.",
      analogy: "Like solar panels charging batteries.",
      keyPoints: ["Light reactions", "Calvin cycle"],
      pitfalls: ["Confusing respiration with photosynthesis"],
      visualNodes: [{ id: "n1", label: "Chloroplast", role: "Core", detail: "Site of reaction", tier: 0 }],
      visualEdges: [{ fromId: "n1", toId: "n1", relation: "self" }],
      masteryPercent: 40,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update on masteryPercent
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("concepts").doc("concept_1").update({
      masteryPercent: 85,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List concepts succeeds on owner's subcollection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("concepts").get()
  );

  // Reject ghost `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("concepts").doc("concept_2").set({
      id: "concept_2",
      userId: ALICE_UID,
      title: "Mitosis",
      subject: "Biology",
      difficulty: "Beginner",
      summary: "Cell division.",
      analogy: "",
      keyPoints: [],
      pitfalls: [],
      visualNodes: [],
      visualEdges: [],
      masteryPercent: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("concepts").doc("concept_3").set({
      userId: ALICE_UID,
      title: "Meiosis",
      subject: "Biology",
      difficulty: "Beginner",
      summary: "Reduction division.",
      analogy: "",
      keyPoints: [],
      pitfalls: [],
      visualNodes: [],
      visualEdges: [],
      masteryPercent: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("concepts").doc("concept_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated owner: decks, cards, quiz attempts, timetable slots, and study sessions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      dailyGoalMinutes: 60,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1").set({
      userId: ALICE_UID,
      title: "Organic Chem",
      subject: "Chemistry",
      description: "Functional groups",
      cardCount: 1,
      masteredCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1").collection("cards").doc("card_1").set({
      userId: ALICE_UID,
      deckId: "deck_1",
      front: "Hydroxyl group",
      back: "-OH",
      hint: "Alcohols",
      mastered: false,
      reviewCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1").collection("cards").doc("card_1").update({
      mastered: true,
      reviewCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quiz_attempts").doc("quiz_1").set({
      userId: ALICE_UID,
      topic: "Kinematics",
      subject: "Physics",
      difficulty: "Medium",
      totalQuestions: 5,
      correctCount: 4,
      scorePercent: 80,
      durationSeconds: 120,
      createdAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("timetable_slots").doc("slot_1").set({
      userId: ALICE_UID,
      title: "Calculus Practice",
      subject: "Mathematics",
      notes: "Integration by parts",
      dayOfWeek: 2,
      hour: 18,
      minute: 30,
      durationMinutes: 45,
      reminderEnabled: true,
      completedToday: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("study_sessions").doc("sess_1").set({
      userId: ALICE_UID,
      subject: "Physics",
      activityType: "QUIZ",
      durationMinutes: 15,
      dateKey: "2026-12-11",
      createdAt: created,
    })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("users").doc(ALICE_UID).collection("timetable_slots").doc("slot_alice").set({
      userId: ALICE_UID,
      title: "Secret Plan",
      subject: "History",
      notes: "",
      dayOfWeek: 1,
      hour: 8,
      minute: 0,
      durationMinutes: 30,
      reminderEnabled: false,
      completedToday: false,
      createdAt: new Date(Date.now() - 10000),
      updatedAt: new Date(Date.now() - 10000),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("timetable_slots").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("timetable_slots").doc("slot_alice").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("timetable_slots").doc("slot_alice").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("timetable_slots").doc("slot_alice").delete());
});
