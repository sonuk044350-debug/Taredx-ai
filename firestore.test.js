const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_1";
const BOB_UID = "bob_trader_2";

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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/agents`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/reports`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/alerts`).doc("alert_1").set({
      userId: ALICE_UID,
      symbol: "BTC/USDT",
      targetPrice: 100000,
      condition: "ABOVE",
      active: true,
      triggered: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("AgentMemory: owner create, partial update, immutable guards, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/agents`).doc("agent_1").set({
      userId: ALICE_UID,
      agentId: "agent_1",
      agentNumber: 1,
      memorySummary: "Prefers London Killzone SMC setups on BTC/USDT",
      preferredLanguage: "EN",
      lastSymbol: "BTC/USDT",
      totalAnalyses: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/agents`).doc("agent_1").update({
      memorySummary: "Updated SMC note",
      totalAnalyses: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field (Shadow Update Test)
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/agents`).doc("agent_2").set({
      userId: ALICE_UID,
      agentId: "agent_2",
      agentNumber: 2,
      memorySummary: "ICT notes",
      preferredLanguage: "HI",
      totalAnalyses: 0,
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/agents`).doc("agent_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection(`users/${ALICE_UID}/agents`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/agents`).doc("agent_1").get());
});

test("AgentChatMessage: owner create, list, and reject invalid role or @DocumentId field", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1500);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/agents/agent_1/messages`).doc("msg_1").set({
      userId: ALICE_UID,
      agentId: "agent_1",
      role: "user",
      content: "Analyze BTC/USDT on 15m",
      language: "EN",
      symbol: "BTC/USDT",
      signalDecision: "NONE",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/agents/agent_1/messages`).orderBy("createdAt").get()
  );

  // Reject id field injection
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/agents/agent_1/messages`).doc("msg_2").set({
      id: "msg_2",
      userId: ALICE_UID,
      agentId: "agent_1",
      role: "agent",
      content: "Bullish OB",
      language: "EN",
      createdAt: now,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/agents/agent_1/messages`).doc("msg_3").set({
      userId: ALICE_UID,
      agentId: "agent_1",
      role: "user",
      content: "Hi",
      language: "EN",
      createdAt: new Date(Date.now() + 60000),
    })
  );
});

test("TradingReport, PriceAlert, and AuthorizedRecording parity tests", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/reports`).doc("rep_1").set({
      userId: ALICE_UID,
      symbol: "BTC/USDT",
      marketCategory: "Crypto",
      timeframe: "15m",
      decision: "BUY",
      confidence: 82,
      entryPrice: 96500.5,
      stopLoss: 95800.0,
      takeProfit1: 97900.0,
      takeProfit2: 99200.0,
      riskReward: "1:2.8",
      masterSummary: "All 9 agents lean bullish on liquidity sweep.",
      agentFindingsSummary: "VEXA: BOS confirmed; ORION: SSL swept.",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/alerts`).doc("al_1").set({
      userId: ALICE_UID,
      symbol: "ETH/USDT",
      targetPrice: 3800.0,
      condition: "ABOVE",
      active: true,
      triggered: false,
      note: "Breakout alert",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/alerts`).doc("al_1").update({
      triggered: true,
      active: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/recordings`).doc("rec_1").set({
      userId: ALICE_UID,
      title: "Boardroom BTC Call",
      agentId: "all_9",
      durationSec: 42,
      fileName: "rec_1700000.m4a",
      authorized: true,
      createdAt: now,
    })
  );

  // Must reject unauthorized recording
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/recordings`).doc("rec_2").set({
      userId: ALICE_UID,
      title: "Unauthorized",
      agentId: "agent_1",
      durationSec: 10,
      fileName: "bad.m4a",
      authorized: false,
      createdAt: now,
    })
  );

  // Bob cannot delete Alice's report
  await assertFails(bobDb.collection(`users/${ALICE_UID}/reports`).doc("rep_1").delete());
});
