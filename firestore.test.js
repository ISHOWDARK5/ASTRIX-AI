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
const ADMIN_UID = "admin_uid_789";
const ADMIN_EMAIL = "suryanasha3@gmail.com";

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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("creditWallets").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("models").get());
  await assertFails(unauthDb.collection("modelLabJobs").get());
});

test("User registration prevents self-assigned admin role and enforces ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  // Reject self-assigned ADMIN role
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      username: "Alice",
      role: "ADMIN",
      status: "ACTIVE",
      preferredTheme: "DARK",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid registration as USER succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      username: "Alice",
      role: "USER",
      status: "ACTIVE",
      preferredTheme: "DARK",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject role escalation via update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Valid preference update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredTheme: "LIGHT",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Credit wallet prevents negative balance, arbitrary minting, and cross-user tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Cannot create wallet with excessive balance (> 5000)
  await assertFails(
    aliceDb.collection("creditWallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      balance: 999999,
      totalConsumed: 0,
      totalGranted: 999999,
      updatedAt: now,
    })
  );

  // Valid welcome wallet creation
  await assertSucceeds(
    aliceDb.collection("creditWallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      balance: 2500,
      totalConsumed: 0,
      totalGranted: 2500,
      updatedAt: now,
    })
  );

  // Atomic deduction matching conservation invariant succeeds
  await assertSucceeds(
    aliceDb.collection("creditWallets").doc(ALICE_UID).update({
      balance: 2480,
      totalConsumed: 20,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot increase own balance
  await assertFails(
    aliceDb.collection("creditWallets").doc(ALICE_UID).update({
      balance: 3000,
      totalConsumed: 20,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cannot go negative
  await assertFails(
    aliceDb.collection("creditWallets").doc(ALICE_UID).update({
      balance: -10,
      totalConsumed: 2510,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot read or touch Alice's wallet
  await assertFails(bobDb.collection("creditWallets").doc(ALICE_UID).get());
});

test("Bootstrapped verified admin can allocate credits and manage models; spoofed unverified email fails", async () => {
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("creditWallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      balance: 100,
      totalConsumed: 0,
      totalGranted: 100,
      updatedAt: now,
    });
  });

  // Spoofed unverified email cannot grant credits
  await assertFails(
    spoofedAdminDb.collection("creditWallets").doc(ALICE_UID).update({
      balance: 1100,
      totalGranted: 1100,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified admin succeeds
  await assertSucceeds(
    realAdminDb.collection("creditWallets").doc(ALICE_UID).update({
      balance: 1100,
      totalGranted: 1100,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified admin can create an ASTRIX_ORIGINAL model
  await assertSucceeds(
    realAdminDb.collection("models").doc("astrix-flash").set({
      name: "ASTRIX Flash",
      modelIdentifier: "astrix-flash",
      backendModelId: "gemini-3.5-flash-lite",
      category: "ASTRIX_ORIGINAL",
      provider: "ASTRIX_CORE",
      description: "Ultra-fast everyday intelligence",
      capabilities: ["Chat", "Code", "JSON"],
      contextWindow: 1048576,
      maxOutputTokens: 8192,
      inputCreditRate: 1,
      outputCreditRate: 2,
      status: "ACTIVE",
      version: "1.0.0",
      ownerId: "system",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Conversations, messages, API keys, and Model Lab jobs enforce user isolation and query parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Alice creates a conversation and message
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set({
      userId: ALICE_UID,
      title: "Architecture Discussion",
      selectedModelId: "astrix-pro",
      totalTokens: 0,
      totalCredits: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1")
      .collection("messages").doc("msg_1").set({
        userId: ALICE_UID,
        conversationId: "conv_1",
        role: "user",
        content: "Design a distributed rate limiter",
        modelId: "astrix-pro",
        modelName: "ASTRIX Pro",
        inputTokens: 12,
        outputTokens: 0,
        creditsUsed: 0,
        status: "COMPLETE",
        createdAt: now,
      })
  );

  // Alice creates a hashed API key (no plaintext key stored)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("apiKeys").doc("key_1").set({
      userId: ALICE_UID,
      name: "Production Mobile Client",
      keyHash: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      keyPrefix: "astrix_live_e3b0",
      status: "ACTIVE",
      requestCount: 0,
      creditsUsed: 0,
      rateLimitRpm: 60,
      monthlyCreditLimit: 50000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice creates a Model Lab job
  await assertSucceeds(
    aliceDb.collection("modelLabJobs").doc("job_1").set({
      ownerId: ALICE_UID,
      modelName: "Astrix Legal v1",
      baseModelId: "gemini-4-hydrogen",
      version: "1.0.0",
      datasetName: "contracts_curated_v2.jsonl",
      datasetSamples: 4500,
      trainingStatus: "QUEUED",
      notes: "Fine-tuning for contract review",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds, unfiltered query on modelLabJobs fails for Bob
  await assertSucceeds(
    aliceDb.collection("modelLabJobs").where("ownerId", "==", ALICE_UID).get()
  );
  await assertFails(bobDb.collection("modelLabJobs").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
});

test("Automated low-balance credit alerts and mail queue enforce user ownership and validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("creditAlerts").doc("alert_1").set({
      userId: ALICE_UID,
      balanceAtTrigger: 150,
      threshold: 200,
      recipientEmail: "alice@example.com",
      channel: "BOTH",
      emailStatus: "QUEUED",
      subject: "ASTRIX AI Low Credit Balance Alert",
      message: "Your wallet dropped to 150 credits (threshold: 200).",
      acknowledged: false,
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("mail").doc("mail_1").set({
      userId: ALICE_UID,
      to: ["alice@example.com"],
      message: {
        subject: "ASTRIX AI Low Credit Balance Alert",
        text: "Your wallet dropped to 150 credits.",
      },
      createdAt: now,
    })
  );

  // Bob cannot read Alice's alerts or spoof mail as Alice
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("creditAlerts").get());
  await assertFails(
    bobDb.collection("mail").doc("mail_spoof").set({
      userId: ALICE_UID,
      to: ["alice@example.com"],
      message: { subject: "Spoof", text: "Blocked" },
      createdAt: now,
    })
  );
});

test("Developer webhooks and delivery logs enforce HTTPS/HTTP validation and user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Invalid non-HTTP URL rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("webhooks").doc("wh_bad").set({
      userId: ALICE_UID,
      name: "Bad Hook",
      url: "ftp://example.com/hook",
      secretHash: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      secretPrefix: "whsec_e3b0",
      events: ["webhook.test"],
      status: "ACTIVE",
      deliveryCount: 0,
      failureCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid webhook registration succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("webhooks").doc("wh_1").set({
      userId: ALICE_UID,
      name: "Billing & Usage Listener",
      url: "https://api.example.com/webhooks/astrix",
      secretHash: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      secretPrefix: "whsec_e3b0",
      events: ["credits.low_balance", "webhook.test"],
      status: "ACTIVE",
      deliveryCount: 0,
      failureCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Delivery log creation succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("webhookDeliveries").doc("del_1").set({
      userId: ALICE_UID,
      webhookId: "wh_1",
      webhookName: "Billing & Usage Listener",
      endpointUrl: "https://api.example.com/webhooks/astrix",
      eventType: "webhook.test",
      payloadPreview: "{\"event\":\"webhook.test\"}",
      signatureHeader: "t=1766000000,v1=abcdef1234567890",
      signatureVerified: true,
      httpStatus: 200,
      deliveryStatus: "DELIVERED",
      latencyMs: 112,
      responseSummary: "OK",
      createdAt: now,
    })
  );

  // Bob cannot inspect Alice's webhooks or delivery logs
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("webhooks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("webhookDeliveries").get());
});


