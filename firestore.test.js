const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_hr_01";
const BOB_UID = "bob_hr_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validSteps() {
  return [
    {
      stepOrder: 1,
      departmentName: "المدير المباشر",
      decision: "APPROVED",
      decidedBy: "أحمد علي",
      decisionDate: "2026-12-01",
      notes: "موافق",
    },
    {
      stepOrder: 2,
      departmentName: "مدير الإدارة",
      decision: "PENDING",
      decidedBy: "",
      decisionDate: "",
      notes: "",
    },
    {
      stepOrder: 3,
      departmentName: "إدارة الموارد البشرية",
      decision: "PENDING",
      decidedBy: "",
      decisionDate: "",
      notes: "",
    },
    {
      stepOrder: 4,
      departmentName: "الإدارة العامة",
      decision: "PENDING",
      decidedBy: "",
      decisionDate: "",
      notes: "",
    },
  ];
}

function validEmployee(userId) {
  const now = new Date(Date.now() - 5000);
  return {
    userId,
    code: "EMP-101",
    name: "محمد حسن إبراهيم",
    department: "الإنتاج",
    jobTitle: "مشرف خط",
    annualBalance: 21,
    createdAt: now,
    updatedAt: now,
  };
}

function validRequest(userId, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId,
    recordKind: "LEAVE",
    requestType: "إجازة سنوية",
    employeeCode: "EMP-101",
    employeeName: "محمد حسن إبراهيم",
    department: "الإنتاج",
    startDate: "2026-12-05",
    endDate: "2026-12-08",
    durationDays: 4,
    permitTimeFrom: "",
    permitTimeTo: "",
    permitHours: 0,
    reason: "ظروف عائلية",
    overallStatus: "PENDING",
    steps: validSteps(),
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated users cannot read or write employees or requests", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/employees`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/requests`).get());
  await assertFails(
    db.collection(`users/${ALICE_UID}/employees`).doc("emp_1").set(validEmployee(ALICE_UID))
  );
  await assertFails(
    db.collection(`users/${ALICE_UID}/requests`).doc("req_1").set(validRequest(ALICE_UID))
  );
});

test("Owner can create, read, list, update, and delete employee records", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection(`users/${ALICE_UID}/employees`).doc("emp_1");

  await assertSucceeds(ref.set(validEmployee(ALICE_UID)));
  await assertSucceeds(ref.get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/employees`).get());

  await assertSucceeds(
    ref.update({
      department: "الجودة",
      annualBalance: 18,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    ref.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject explicit id field on create
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/employees`)
      .doc("emp_2")
      .set({ ...validEmployee(ALICE_UID), id: "emp_2" })
  );

  await assertSucceeds(ref.delete());
});

test("Owner can create leave and permit requests and update department decisions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const leaveRef = aliceDb.collection(`users/${ALICE_UID}/requests`).doc("req_leave_1");
  const permitRef = aliceDb.collection(`users/${ALICE_UID}/requests`).doc("req_permit_1");

  await assertSucceeds(leaveRef.set(validRequest(ALICE_UID)));
  await assertSucceeds(
    permitRef.set(
      validRequest(ALICE_UID, {
        recordKind: "PERMIT",
        requestType: "تصريح خروج خاص",
        startDate: "2026-12-10",
        endDate: "2026-12-10",
        durationDays: 1,
        permitTimeFrom: "10:00",
        permitTimeTo: "12:30",
        permitHours: 2.5,
      })
    )
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/requests`).get());

  // Action 1: update step decisions and overallStatus
  const approvedSteps = validSteps().map((s) => ({
    ...s,
    decision: "APPROVED",
    decidedBy: "مدير النظام",
    decisionDate: "2026-12-02",
  }));
  await assertSucceeds(
    leaveRef.update({
      steps: approvedSteps,
      overallStatus: "APPROVED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid date order (endDate < startDate)
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/requests`)
      .doc("req_bad_date")
      .set(validRequest(ALICE_UID, { startDate: "2026-12-10", endDate: "2026-12-05" }))
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/requests`)
      .doc("req_future")
      .set(validRequest(ALICE_UID, { createdAt: new Date(Date.now() + 120000) }))
  );

  // Reject invalid decision enum
  const badSteps = validSteps();
  badSteps[0].decision = "MAYBE";
  await assertFails(
    leaveRef.update({
      steps: badSteps,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid document ID with spaces
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/requests`)
      .doc("bad id!")
      .set(validRequest(ALICE_UID))
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection(`users/${ALICE_UID}/employees`).doc("emp_1").set(validEmployee(ALICE_UID));
    await db.collection(`users/${ALICE_UID}/requests`).doc("req_1").set(validRequest(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/employees`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/employees`).doc("emp_1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/requests`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/requests`).doc("req_1").get());
  await assertFails(
    bobDb
      .collection(`users/${ALICE_UID}/requests`)
      .doc("req_1")
      .update({ overallStatus: "REJECTED", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/requests`).doc("req_1").delete());
});
