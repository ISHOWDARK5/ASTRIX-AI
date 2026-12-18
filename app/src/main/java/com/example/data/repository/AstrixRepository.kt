package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.ai.AstrixModelRouter
import com.example.data.ai.StreamEvent
import com.example.data.model.AccountStatus
import com.example.data.model.AlertChannel
import com.example.data.model.AlertEmailStatus
import com.example.data.model.ApiKeyRecord
import com.example.data.model.ApiKeyStatus
import com.example.data.model.ApiUsageRecord
import com.example.data.model.AstrixModel
import com.example.data.model.AuditLog
import com.example.data.model.BOOTSTRAPPED_ADMIN_EMAIL
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.CreditAlertRecord
import com.example.data.model.CreditTransaction
import com.example.data.model.CreditWallet
import com.example.data.model.DefaultAstrixCatalog
import com.example.data.model.DeliveryStatus
import com.example.data.model.MessageStatus
import com.example.data.model.ModelCategory
import com.example.data.model.ModelLabJob
import com.example.data.model.ModelProvider
import com.example.data.model.ModelStatus
import com.example.data.model.PlatformConfig
import com.example.data.model.Project
import com.example.data.model.ThemePreference
import com.example.data.model.TrainingStatus
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.WebhookDeliveryRecord
import com.example.data.model.WebhookEndpointRecord
import com.example.data.model.WebhookStatus
import com.example.util.CryptoUtils
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "AstrixRepository"

class AstrixRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val rateLimitWindowTimestamps = ConcurrentHashMap<String, MutableList<Long>>()
    private val webhookHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing ASTRIX AI.")
    }

    private fun <T> safeSnapshotsFlow(
        path: String,
        uidGuard: String?,
        upstream: Flow<T>,
    ): Flow<T> = flow {
        emitAll(
            upstream.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && (uidGuard == null || auth.currentUser?.uid == uidGuard)) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    // --- SESSION INITIALIZATION ---

    suspend fun ensureUserAndWalletInitialized(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        return try {
            val userRef = db.collection("users").document(uid)
            val walletRef = db.collection("creditWallets").document(uid)
            val configSnap = try {
                db.collection("platformConfig").document("settings").get().await()
            } catch (_: Exception) {
                null
            }
            val welcomeCredits = (configSnap?.getLong("freeWelcomeCredits") ?: 2500L).coerceIn(0L, 5000L)

            val isBootstrappedAdmin = user.isEmailVerified &&
                user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)

            val existingProfile = userRef.get().await()
            if (!existingProfile.exists()) {
                val initialRole = if (isBootstrappedAdmin) UserRole.SUPER_ADMIN.name else UserRole.USER.name
                val profilePayload = mapOf(
                    "userId" to uid,
                    "email" to (user.email ?: ""),
                    "username" to (user.displayName?.takeIf { it.isNotBlank() }
                        ?: user.email?.substringBefore("@")
                        ?: "Astrix Builder"),
                    "role" to initialRole,
                    "status" to AccountStatus.ACTIVE.name,
                    "preferredTheme" to ThemePreference.DARK.name,
                    "notificationsEnabled" to true,
                    "lowBalanceThreshold" to 200L,
                    "emailAlertsEnabled" to true,
                    "inAppAlertsEnabled" to true,
                    "alertEmail" to (user.email ?: ""),
                    "photoUrl" to user.photoUrl?.toString(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                userRef.set(profilePayload).await()
            }

            val existingWallet = walletRef.get().await()
            if (!existingWallet.exists()) {
                val walletPayload = mapOf(
                    "userId" to uid,
                    "balance" to welcomeCredits,
                    "totalConsumed" to 0L,
                    "totalGranted" to welcomeCredits,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                walletRef.set(walletPayload).await()

                val txRef = userRef.collection("creditTransactions").document()
                val txPayload = mapOf(
                    "userId" to uid,
                    "amount" to welcomeCredits,
                    "balanceAfter" to welcomeCredits,
                    "transactionType" to TransactionType.WELCOME_BONUS.name,
                    "description" to "ASTRIX AI Welcome Grant ($welcomeCredits credits)",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                txRef.set(txPayload).await()
            }

            if (isBootstrappedAdmin) {
                seedDefaultModelsIfNeeded()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun seedDefaultModelsIfNeeded(): Result<Unit> {
        return try {
            val existing = db.collection("models").limit(1).get().await()
            if (existing.isEmpty) {
                val batch = db.batch()
                DefaultAstrixCatalog.models.forEach { model ->
                    val docRef = db.collection("models").document(model.id)
                    val payload = mapOf(
                        "name" to model.name,
                        "modelIdentifier" to model.modelIdentifier,
                        "backendModelId" to model.backendModelId,
                        "category" to model.category,
                        "provider" to model.provider,
                        "description" to model.description,
                        "capabilities" to model.capabilities,
                        "contextWindow" to model.contextWindow,
                        "maxOutputTokens" to model.maxOutputTokens,
                        "inputCreditRate" to model.inputCreditRate,
                        "outputCreditRate" to model.outputCreditRate,
                        "status" to model.status,
                        "version" to model.version,
                        "ownerId" to "system",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    batch.set(docRef, payload)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "models")
            Result.failure(e)
        }
    }

    // --- REALTIME STREAMS ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        safeSnapshotsFlow(
            path = "users/$userId",
            uidGuard = userId,
            upstream = db.collection("users").document(userId)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeWallet(userId: String): Flow<CreditWallet?> =
        safeSnapshotsFlow(
            path = "creditWallets/$userId",
            uidGuard = userId,
            upstream = db.collection("creditWallets").document(userId)
                .snapshots()
                .map { it.toObject(CreditWallet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeCreditTransactions(userId: String): Flow<List<CreditTransaction>> =
        safeSnapshotsFlow(
            path = "users/$userId/creditTransactions",
            uidGuard = userId,
            upstream = db.collection("users").document(userId)
                .collection("creditTransactions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { it.toObjects(CreditTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeModels(): Flow<List<AstrixModel>> =
        safeSnapshotsFlow(
            path = "models",
            uidGuard = null,
            upstream = db.collection("models")
                .snapshots()
                .map { snapshot ->
                    val remote = snapshot.toObjects(AstrixModel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    val remoteIds = remote.map { it.id }.toSet()
                    val merged = remote + DefaultAstrixCatalog.models.filter { it.id !in remoteIds }
                    merged.sortedWith(
                        compareBy<AstrixModel> { it.parsedCategory.ordinal }.thenBy { it.inputCreditRate }
                    )
                }
        )

    fun observeConversations(userId: String): Flow<List<Conversation>> =
        safeSnapshotsFlow(
            path = "users/$userId/conversations",
            uidGuard = userId,
            upstream = db.collection("users").document(userId)
                .collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> =
        safeSnapshotsFlow(
            path = "users/$userId/conversations/$conversationId/messages",
            uidGuard = userId,
            upstream = db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeProjects(userId: String): Flow<List<Project>> =
        safeSnapshotsFlow(
            path = "users/$userId/projects",
            uidGuard = userId,
            upstream = db.collection("users").document(userId)
                .collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(Project::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeApiKeys(userId: String): Flow<List<ApiKeyRecord>> =
        safeSnapshotsFlow(
            path = "users/$userId/apiKeys",
            uidGuard = userId,
            upstream = db.collection("users").document(userId)
                .collection("apiKeys")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(ApiKeyRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeApiUsage(userId: String): Flow<List<ApiUsageRecord>> =
        safeSnapshotsFlow(
            path = "users/$userId/apiUsage",
            uidGuard = userId,
            upstream = db.collection("users").document(userId)
                .collection("apiUsage")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { it.toObjects(ApiUsageRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeCreditAlerts(userId: String): Flow<List<CreditAlertRecord>> =
        safeSnapshotsFlow(
            path = "users/$userId/creditAlerts",
            uidGuard = userId,
            upstream = db.collection("users").document(userId)
                .collection("creditAlerts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { it.toObjects(CreditAlertRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeWebhooks(userId: String): Flow<List<WebhookEndpointRecord>> =
        safeSnapshotsFlow(
            path = "users/$userId/webhooks",
            uidGuard = userId,
            upstream = db.collection("users").document(userId)
                .collection("webhooks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(WebhookEndpointRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeWebhookDeliveries(userId: String): Flow<List<WebhookDeliveryRecord>> =
        safeSnapshotsFlow(
            path = "users/$userId/webhookDeliveries",
            uidGuard = userId,
            upstream = db.collection("users").document(userId)
                .collection("webhookDeliveries")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { it.toObjects(WebhookDeliveryRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeModelLabJobs(userId: String, isAdmin: Boolean): Flow<List<ModelLabJob>> {
        val query = if (isAdmin) {
            db.collection("modelLabJobs").orderBy("updatedAt", Query.Direction.DESCENDING)
        } else {
            db.collection("modelLabJobs")
                .whereEqualTo("ownerId", userId)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
        }
        return safeSnapshotsFlow(
            path = "modelLabJobs",
            uidGuard = userId,
            upstream = query.snapshots().map {
                it.toObjects(ModelLabJob::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        )
    }

    fun observePlatformConfig(): Flow<PlatformConfig> =
        safeSnapshotsFlow(
            path = "platformConfig/settings",
            uidGuard = null,
            upstream = db.collection("platformConfig").document("settings")
                .snapshots()
                .map { snap ->
                    snap.toObject(PlatformConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: PlatformConfig()
                }
        )

    // --- ADMIN REALTIME STREAMS ---

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> =
        safeSnapshotsFlow(
            path = "users",
            uidGuard = null,
            upstream = db.collection("users").snapshots().map {
                it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        )

    fun observeAllWalletsAdmin(): Flow<List<CreditWallet>> =
        safeSnapshotsFlow(
            path = "creditWallets",
            uidGuard = null,
            upstream = db.collection("creditWallets").snapshots().map {
                it.toObjects(CreditWallet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        )

    fun observeAuditLogsAdmin(): Flow<List<AuditLog>> =
        safeSnapshotsFlow(
            path = "auditLogs",
            uidGuard = null,
            upstream = db.collection("auditLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { it.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    // --- ATOMIC CREDIT METERING ---

    suspend fun verifySufficientCredits(userId: String, minRequired: Long = 1L): Result<Long> {
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Session mismatch" }
            val wallet = db.collection("creditWallets").document(uid).get().await()
            val balance = wallet.getLong("balance") ?: 0L
            if (balance < minRequired) {
                Result.failure(IllegalStateException("Insufficient ASTRIX credits ($balance remaining, need at least $minRequired)."))
            } else {
                Result.success(balance)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "creditWallets/$userId")
            Result.failure(e)
        }
    }

    suspend fun deductCreditsAtomically(
        userId: String,
        creditsToDeduct: Long,
        transactionType: TransactionType,
        description: String,
        referenceId: String? = null,
        modelId: String? = null,
    ): Result<Long> {
        val cost = creditsToDeduct.coerceAtLeast(1L)
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user billing rejected" }
            val walletRef = db.collection("creditWallets").document(uid)
            val txRef = db.collection("users").document(uid).collection("creditTransactions").document()

            val newBalance = db.runTransaction { transaction ->
                val snap = transaction.get(walletRef)
                val currentBalance = snap.getLong("balance") ?: 0L
                val currentConsumed = snap.getLong("totalConsumed") ?: 0L
                val actualDeduction = cost.coerceAtMost(currentBalance)
                val updatedBalance = (currentBalance - actualDeduction).coerceAtLeast(0L)
                val updatedConsumed = currentConsumed + actualDeduction

                transaction.update(
                    walletRef,
                    mapOf(
                        "balance" to updatedBalance,
                        "totalConsumed" to updatedConsumed,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )

                val txPayload = mapOf(
                    "userId" to uid,
                    "amount" to (-actualDeduction),
                    "balanceAfter" to updatedBalance,
                    "transactionType" to transactionType.name,
                    "description" to description.take(200),
                    "referenceId" to referenceId,
                    "modelId" to modelId,
                    "createdAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                transaction.set(txRef, txPayload)
                updatedBalance
            }.await()

            Result.success(newBalance)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "creditWallets/$userId")
            Result.failure(e)
        }
    }

    // --- CONVERSATIONS & MESSAGES ---

    suspend fun createConversation(
        title: String,
        selectedModelId: String,
        projectId: String? = null,
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("conversations").document()
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "New Conversation" }.take(120),
                "selectedModelId" to selectedModelId,
                "projectId" to projectId,
                "totalTokens" to 0L,
                "totalCredits" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations")
            Result.failure(e)
        }
    }

    suspend fun updateConversationModel(conversationId: String, modelId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "selectedModelId" to modelId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId")
            Result.failure(e)
        }
    }

    suspend fun renameConversation(conversationId: String, newTitle: String): Result<Unit> {
        val clean = newTitle.trim().take(120)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Title cannot be empty."))
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "title" to clean,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId")
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val messages = convRef.collection("messages").get().await()
            val batch = db.batch()
            messages.documents.forEach { batch.delete(it.reference) }
            batch.delete(convRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "conversations/$conversationId")
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        content: String,
        modelId: String,
        modelName: String,
        inputTokens: Long = 0L,
        outputTokens: Long = 0L,
        creditsUsed: Long = 0L,
        attachmentName: String? = null,
        attachmentType: String? = null,
        status: MessageStatus = MessageStatus.COMPLETE,
        updateConversationTitleIfDefault: String? = null,
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()

            val msgPayload = mapOf(
                "userId" to uid,
                "conversationId" to conversationId,
                "role" to role,
                "content" to content.take(100_000),
                "modelId" to modelId,
                "modelName" to modelName.take(80),
                "inputTokens" to inputTokens.coerceAtLeast(0L),
                "outputTokens" to outputTokens.coerceAtLeast(0L),
                "creditsUsed" to creditsUsed.coerceAtLeast(0L),
                "attachmentName" to attachmentName?.take(160),
                "attachmentType" to attachmentType?.take(80),
                "status" to status.name,
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            msgRef.set(msgPayload).await()

            val convUpdates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp(),
                "totalTokens" to FieldValue.increment(inputTokens + outputTokens),
                "totalCredits" to FieldValue.increment(creditsUsed),
            )
            if (!updateConversationTitleIfDefault.isNullOrBlank()) {
                convUpdates["title"] = updateConversationTitleIfDefault.take(64)
            }
            convRef.update(convUpdates).await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations/$conversationId/messages")
            Result.failure(e)
        }
    }

    suspend fun deleteMessagesAfter(conversationId: String, messageCreatedAtSeconds: Long, inclusiveMessageId: String? = null): Result<Unit> {
        return try {
            val uid = requireUserId()
            val msgColl = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .collection("messages")
            val docs = msgColl.orderBy("createdAt", Query.Direction.ASCENDING).get().await().documents
            val startIndex = if (inclusiveMessageId != null) {
                docs.indexOfFirst { it.id == inclusiveMessageId }
            } else {
                docs.indexOfFirst { (it.getTimestamp("createdAt")?.seconds ?: 0L) >= messageCreatedAtSeconds }
            }
            if (startIndex >= 0) {
                val batch = db.batch()
                docs.drop(startIndex).forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "conversations/$conversationId/messages")
            Result.failure(e)
        }
    }

    // --- PROJECTS ---

    suspend fun createProject(
        name: String,
        description: String,
        systemPrompt: String,
        defaultModelId: String,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("projects").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to name.trim().take(80),
                    "description" to description.trim().take(400),
                    "systemPrompt" to systemPrompt.trim().take(2000),
                    "defaultModelId" to defaultModelId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "projects")
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "projects/$projectId")
            Result.failure(e)
        }
    }

    // --- API KEY GENERATOR & MANAGEMENT ---

    suspend fun createApiKey(
        name: String,
        rateLimitRpm: Long,
        monthlyCreditLimit: Long,
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val generated = CryptoUtils.generateAstrixApiKey()
            val docRef = db.collection("users").document(uid).collection("apiKeys").document()
            val payload = mapOf(
                "userId" to uid,
                "name" to name.trim().take(80),
                "keyHash" to generated.keyHash,
                "keyPrefix" to generated.keyPrefix,
                "status" to ApiKeyStatus.ACTIVE.name,
                "requestCount" to 0L,
                "creditsUsed" to 0L,
                "rateLimitRpm" to rateLimitRpm.coerceIn(1L, 10000L),
                "monthlyCreditLimit" to monthlyCreditLimit.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            // Return plaintext key ONCE to the caller; only SHA-256 hash is persisted.
            Result.success(generated.plaintextKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "apiKeys")
            Result.failure(e)
        }
    }

    suspend fun revokeApiKey(keyId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid)
                .collection("apiKeys").document(keyId)
                .update(
                    mapOf(
                        "status" to ApiKeyStatus.REVOKED.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "apiKeys/$keyId")
            Result.failure(e)
        }
    }

    suspend fun deleteApiKey(keyId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid)
                .collection("apiKeys").document(keyId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "apiKeys/$keyId")
            Result.failure(e)
        }
    }

    // --- FUNCTIONAL ASTRIX API GATEWAY ---

    suspend fun executeApiGatewayRequest(
        endpoint: String,
        bearerKey: String,
        modelIdentifier: String,
        prompt: String,
        availableModels: List<AstrixModel>,
        router: AstrixModelRouter,
    ): String {
        val started = System.currentTimeMillis()
        val uid = auth.currentUser?.uid
            ?: return gatewayErrorJson(401, "unauthorized", "Authentication required.")

        val cleanKey = bearerKey.removePrefix("Bearer ").trim()
        if (!cleanKey.startsWith("astrix_live_")) {
            return gatewayErrorJson(401, "invalid_api_key", "Expected Authorization: Bearer astrix_live_...")
        }
        val keyHash = CryptoUtils.sha256Hex(cleanKey)
        val keysSnap = db.collection("users").document(uid)
            .collection("apiKeys")
            .whereEqualTo("keyHash", keyHash)
            .get().await()

        val keyDoc = keysSnap.documents.firstOrNull()
            ?: return gatewayErrorJson(401, "invalid_api_key", "API key not recognized for this account.")
        val keyRecord = keyDoc.toObject(ApiKeyRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: return gatewayErrorJson(401, "invalid_api_key", "Corrupt API key record.")

        if (keyRecord.parsedStatus != ApiKeyStatus.ACTIVE) {
            logApiUsage(uid, keyRecord.id, keyRecord.name, modelIdentifier, endpoint, 0, 0, 0, 5, "401_UNAUTHORIZED", "Key revoked")
            return gatewayErrorJson(401, "revoked_api_key", "This API key has been revoked.")
        }

        // Per-key sliding-window rate limiting
        val nowMs = System.currentTimeMillis()
        val timestamps = rateLimitWindowTimestamps.getOrPut(keyRecord.id) { mutableListOf() }
        synchronized(timestamps) {
            timestamps.removeAll { nowMs - it > 60_000L }
            if (timestamps.size >= keyRecord.rateLimitRpm) {
                return gatewayErrorJson(429, "rate_limit_exceeded", "Rate limit of ${keyRecord.rateLimitRpm} RPM exceeded.")
            }
            timestamps.add(nowMs)
        }

        // Handle GET endpoints
        when (endpoint) {
            "GET /api/v1/models" -> {
                val arr = JSONArray()
                availableModels.filter { it.parsedStatus != ModelStatus.DISABLED }.forEach { m ->
                    arr.put(
                        JSONObject().apply {
                            put("id", m.modelIdentifier)
                            put("name", m.name)
                            put("provider", m.provider)
                            put("category", m.category)
                            put("context_window", m.contextWindow)
                            put("input_credit_rate", m.inputCreditRate)
                            put("output_credit_rate", m.outputCreditRate)
                            put("status", m.status)
                        }
                    )
                }
                logApiUsage(uid, keyRecord.id, keyRecord.name, "system", endpoint, 0, 0, 0, System.currentTimeMillis() - started, "200_OK", null)
                return JSONObject().put("object", "list").put("data", arr).toString(2)
            }
            "GET /api/v1/credits" -> {
                val wallet = db.collection("creditWallets").document(uid).get().await()
                    .toObject(CreditWallet::class.java)
                logApiUsage(uid, keyRecord.id, keyRecord.name, "system", endpoint, 0, 0, 0, System.currentTimeMillis() - started, "200_OK", null)
                return JSONObject().apply {
                    put("user_id", uid)
                    put("balance", wallet?.balance ?: 0L)
                    put("total_consumed", wallet?.totalConsumed ?: 0L)
                    put("total_granted", wallet?.totalGranted ?: 0L)
                    put("currency", "ASTRIX_CREDITS")
                }.toString(2)
            }
            "GET /api/v1/usage" -> {
                val usageDocs = db.collection("users").document(uid)
                    .collection("apiUsage").orderBy("createdAt", Query.Direction.DESCENDING).limit(10).get().await()
                val arr = JSONArray()
                usageDocs.documents.forEach { d ->
                    arr.put(
                        JSONObject().apply {
                            put("endpoint", d.getString("endpoint"))
                            put("model", d.getString("modelId"))
                            put("input_tokens", d.getLong("inputTokens") ?: 0L)
                            put("output_tokens", d.getLong("outputTokens") ?: 0L)
                            put("credits_used", d.getLong("creditsUsed") ?: 0L)
                            put("status", d.getString("requestStatus"))
                        }
                    )
                }
                return JSONObject().put("object", "list").put("data", arr).toString(2)
            }
            "GET /api/v1/keys" -> {
                val keysDocs = db.collection("users").document(uid).collection("apiKeys").get().await()
                val arr = JSONArray()
                keysDocs.documents.forEach { d ->
                    arr.put(
                        JSONObject().apply {
                            put("id", d.id)
                            put("name", d.getString("name"))
                            put("prefix", d.getString("keyPrefix"))
                            put("status", d.getString("status"))
                            put("requests", d.getLong("requestCount") ?: 0L)
                            put("credits_used", d.getLong("creditsUsed") ?: 0L)
                        }
                    )
                }
                return JSONObject().put("object", "list").put("data", arr).toString(2)
            }
        }

        // POST /api/v1/chat/completions
        if (prompt.isBlank()) {
            return gatewayErrorJson(400, "invalid_request", "Prompt/messages content cannot be empty.")
        }

        val targetModel = availableModels.firstOrNull {
            it.modelIdentifier == modelIdentifier || it.id == modelIdentifier
        } ?: return gatewayErrorJson(404, "model_not_found", "Model '$modelIdentifier' is not registered.")

        if (targetModel.parsedStatus == ModelStatus.DISABLED) {
            return gatewayErrorJson(503, "model_unavailable", "Model '${targetModel.name}' is currently disabled.")
        }

        if (keyRecord.monthlyCreditLimit > 0L && keyRecord.creditsUsed >= keyRecord.monthlyCreditLimit) {
            logApiUsage(uid, keyRecord.id, keyRecord.name, targetModel.modelIdentifier, endpoint, 0, 0, 0, 10, "402_INSUFFICIENT_CREDITS", "Key credit cap reached")
            return gatewayErrorJson(402, "key_limit_exceeded", "Monthly credit limit for this API key has been reached.")
        }

        val walletCheck = verifySufficientCredits(uid, 1L)
        if (walletCheck.isFailure) {
            logApiUsage(uid, keyRecord.id, keyRecord.name, targetModel.modelIdentifier, endpoint, 0, 0, 0, 10, "402_INSUFFICIENT_CREDITS", "Insufficient wallet balance")
            return gatewayErrorJson(402, "insufficient_credits", walletCheck.exceptionOrNull()?.message ?: "Insufficient credits.")
        }

        return try {
            var completed: StreamEvent.Completed? = null
            router.streamCompletion(
                model = targetModel,
                history = emptyList(),
                userPrompt = prompt,
            ).collect { ev ->
                if (ev is StreamEvent.Completed) completed = ev
            }
            val finalResult = completed ?: throw IllegalStateException("No completion received")
            val creditsUsed = targetModel.estimateCredits(finalResult.inputTokens, finalResult.outputTokens)

            deductCreditsAtomically(
                userId = uid,
                creditsToDeduct = creditsUsed,
                transactionType = TransactionType.API_USAGE,
                description = "API ${targetModel.name} (${finalResult.inputTokens + finalResult.outputTokens} tok)",
                referenceId = keyRecord.id,
                modelId = targetModel.modelIdentifier,
            )

            db.collection("users").document(uid)
                .collection("apiKeys").document(keyRecord.id)
                .update(
                    mapOf(
                        "requestCount" to FieldValue.increment(1L),
                        "creditsUsed" to FieldValue.increment(creditsUsed),
                        "lastUsedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

            logApiUsage(
                uid = uid,
                apiKeyId = keyRecord.id,
                apiKeyName = keyRecord.name,
                modelId = targetModel.modelIdentifier,
                endpoint = endpoint,
                inputTokens = finalResult.inputTokens,
                outputTokens = finalResult.outputTokens,
                creditsUsed = creditsUsed,
                latencyMs = finalResult.latencyMs,
                status = "200_OK",
                errorMessage = null,
            )

            JSONObject().apply {
                put("id", "chatcmpl_${System.currentTimeMillis()}")
                put("object", "chat.completion")
                put("model", targetModel.modelIdentifier)
                put(
                    "choices",
                    JSONArray().put(
                        JSONObject().apply {
                            put("index", 0)
                            put(
                                "message",
                                JSONObject().apply {
                                    put("role", "assistant")
                                    put("content", finalResult.fullText)
                                }
                            )
                            put("finish_reason", "stop")
                        }
                    )
                )
                put(
                    "usage",
                    JSONObject().apply {
                        put("prompt_tokens", finalResult.inputTokens)
                        put("completion_tokens", finalResult.outputTokens)
                        put("total_tokens", finalResult.inputTokens + finalResult.outputTokens)
                        put("credits_used", creditsUsed)
                    }
                )
            }.toString(2)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - started
            logApiUsage(uid, keyRecord.id, keyRecord.name, targetModel.modelIdentifier, endpoint, 0, 0, 0, latency, "500_ERROR", e.localizedMessage)
            gatewayErrorJson(500, "inference_error", e.localizedMessage ?: "Model inference failed.")
        }
    }

    private suspend fun logApiUsage(
        uid: String,
        apiKeyId: String,
        apiKeyName: String,
        modelId: String,
        endpoint: String,
        inputTokens: Long,
        outputTokens: Long,
        creditsUsed: Long,
        latencyMs: Long,
        status: String,
        errorMessage: String?,
    ) {
        try {
            val payload = mapOf(
                "userId" to uid,
                "apiKeyId" to apiKeyId,
                "apiKeyName" to apiKeyName.take(80),
                "modelId" to modelId.take(128),
                "endpoint" to endpoint.take(120),
                "inputTokens" to inputTokens.coerceAtLeast(0L),
                "outputTokens" to outputTokens.coerceAtLeast(0L),
                "creditsUsed" to creditsUsed.coerceAtLeast(0L),
                "latencyMs" to latencyMs.coerceAtLeast(0L),
                "requestStatus" to status.take(40),
                "errorMessage" to errorMessage?.take(500),
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            db.collection("users").document(uid).collection("apiUsage").document().set(payload).await()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to log API usage", e)
        }
    }

    private fun gatewayErrorJson(code: Int, type: String, message: String): String =
        JSONObject().put(
            "error",
            JSONObject().apply {
                put("status", code)
                put("type", type)
                put("message", message)
            }
        ).toString(2)

    // --- CUSTOM MODELS & MODEL LAB ---

    suspend fun saveModel(model: AstrixModel, isCustomUserModel: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = if (model.id.isNotBlank()) {
                db.collection("models").document(model.id)
            } else {
                db.collection("models").document(
                    model.modelIdentifier.lowercase().replace(Regex("[^a-z0-9_\\-]"), "-")
                        .ifBlank { "model-${System.currentTimeMillis()}" }
                )
            }
            val existing = docRef.get().await()
            val payload = mutableMapOf<String, Any>(
                "name" to model.name.trim().take(80),
                "modelIdentifier" to model.modelIdentifier.trim().take(80),
                "backendModelId" to model.backendModelId.trim().take(120),
                "category" to if (isCustomUserModel) ModelCategory.CUSTOM.name else model.category,
                "provider" to model.provider,
                "description" to model.description.trim().take(500),
                "capabilities" to model.capabilities.take(10),
                "contextWindow" to model.contextWindow.coerceAtLeast(1024L),
                "maxOutputTokens" to model.maxOutputTokens.coerceAtLeast(256L),
                "inputCreditRate" to model.inputCreditRate.coerceAtLeast(0L),
                "outputCreditRate" to model.outputCreditRate.coerceAtLeast(0L),
                "status" to model.status,
                "version" to model.version.trim().ifBlank { "1.0.0" }.take(40),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!model.endpointUrl.isNullOrBlank()) {
                payload["endpointUrl"] = model.endpointUrl.trim().take(500)
            }
            if (!existing.exists()) {
                payload["ownerId"] = if (isCustomUserModel) uid else "system"
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                payload.remove("ownerId")
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "models")
            Result.failure(e)
        }
    }

    suspend fun createModelLabJob(
        modelName: String,
        baseModelId: String,
        version: String,
        datasetName: String,
        datasetSamples: Long,
        endpointUrl: String?,
        notes: String,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("modelLabJobs").document()
            val payload = mapOf(
                "ownerId" to uid,
                "modelName" to modelName.trim().take(80),
                "baseModelId" to baseModelId.trim().take(120),
                "version" to version.trim().ifBlank { "1.0.0" }.take(32),
                "datasetName" to datasetName.trim().take(120),
                "datasetSamples" to datasetSamples.coerceAtLeast(0L),
                "trainingStatus" to TrainingStatus.QUEUED.name,
                "endpointUrl" to endpointUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                "notes" to notes.trim().take(1000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "modelLabJobs")
            Result.failure(e)
        }
    }

    suspend fun advanceModelLabJobStatus(job: ModelLabJob, nextStatus: TrainingStatus): Result<Unit> {
        return try {
            requireUserId()
            db.collection("modelLabJobs").document(job.id)
                .update(
                    mapOf(
                        "trainingStatus" to nextStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "modelLabJobs/${job.id}")
            Result.failure(e)
        }
    }

    // --- USER SETTINGS & PROFILE ---

    suspend fun updateProfilePreferences(
        userId: String,
        username: String,
        bio: String?,
        theme: ThemePreference,
        notificationsEnabled: Boolean,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val updates = mutableMapOf<String, Any>(
                "username" to username.trim().ifBlank { "Astrix User" }.take(60),
                "preferredTheme" to theme.name,
                "notificationsEnabled" to notificationsEnabled,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!bio.isNullOrBlank()) {
                updates["bio"] = bio.trim().take(300)
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$userId")
            Result.failure(e)
        }
    }

    suspend fun deleteUserAccountData(userId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(uid)
            // Clean up user-owned subcollections cleanly
            listOf("conversations", "projects", "apiKeys", "creditAlerts", "webhooks", "creditTransactions", "apiUsage", "webhookDeliveries").forEach { sub ->
                val docs = userRef.collection(sub).get().await()
                docs.documents.forEach { d ->
                    if (sub == "conversations") {
                        val msgs = d.reference.collection("messages").get().await()
                        msgs.documents.forEach { m -> m.reference.delete().await() }
                    }
                    if (sub != "creditTransactions" && sub != "apiUsage" && sub != "webhookDeliveries") {
                        d.reference.delete().await()
                    }
                }
            }
            userRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$userId")
            Result.failure(e)
        }
    }

    // --- AUTOMATED LOW-BALANCE CREDIT ALERTS ---

    suspend fun updateLowBalanceAlertSettings(
        userId: String,
        threshold: Long,
        emailAlertsEnabled: Boolean,
        inAppAlertsEnabled: Boolean,
        alertEmail: String,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val updates = mutableMapOf<String, Any>(
                "lowBalanceThreshold" to threshold.coerceIn(0L, 1_000_000L),
                "emailAlertsEnabled" to emailAlertsEnabled,
                "inAppAlertsEnabled" to inAppAlertsEnabled,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (alertEmail.isNotBlank()) {
                updates["alertEmail"] = alertEmail.trim().take(200)
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$userId")
            Result.failure(e)
        }
    }

    suspend fun recordLowBalanceAlert(
        userId: String,
        balance: Long,
        threshold: Long,
        recipientEmail: String,
        emailAlertsEnabled: Boolean,
        inAppAlertsEnabled: Boolean,
        isTest: Boolean = false,
    ): Result<CreditAlertRecord> {
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val subject = if (isTest) {
                "[Test] ASTRIX AI Low-Balance Credit Alert"
            } else {
                "ASTRIX AI Low-Balance Credit Alert ($balance cr remaining)"
            }
            val bodyText = "Your ASTRIX AI credit wallet balance is $balance credits, which is at or below your configured alert threshold of $threshold credits. Top up or review usage in ASTRIX AI -> Usage & Credits."
            val channel = when {
                emailAlertsEnabled && inAppAlertsEnabled -> AlertChannel.BOTH
                emailAlertsEnabled -> AlertChannel.EMAIL
                else -> AlertChannel.IN_APP
            }
            val emailStatus = if (emailAlertsEnabled && recipientEmail.contains("@")) {
                AlertEmailStatus.QUEUED
            } else {
                AlertEmailStatus.DISABLED
            }

            val alertRef = db.collection("users").document(uid).collection("creditAlerts").document()
            val alertPayload = mapOf(
                "userId" to uid,
                "balanceAtTrigger" to balance.coerceAtLeast(0L),
                "threshold" to threshold.coerceAtLeast(0L),
                "recipientEmail" to recipientEmail.take(200),
                "channel" to channel.name,
                "emailStatus" to emailStatus.name,
                "subject" to subject.take(200),
                "message" to bodyText.take(1000),
                "acknowledged" to false,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            alertRef.set(alertPayload).await()

            // Also enqueue into Firebase Trigger Email extension collection (/mail)
            if (emailStatus == AlertEmailStatus.QUEUED) {
                db.collection("mail").document().set(
                    mapOf(
                        "userId" to uid,
                        "to" to listOf(recipientEmail.trim().take(200)),
                        "message" to mapOf(
                            "subject" to subject.take(200),
                            "text" to bodyText.take(4000),
                        ),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            Result.success(
                CreditAlertRecord(
                    id = alertRef.id,
                    userId = uid,
                    balanceAtTrigger = balance,
                    threshold = threshold,
                    recipientEmail = recipientEmail,
                    channel = channel.name,
                    emailStatus = emailStatus.name,
                    subject = subject,
                    message = bodyText,
                    acknowledged = false,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$userId/creditAlerts")
            Result.failure(e)
        }
    }

    suspend fun markAlertStatus(alertId: String, acknowledged: Boolean, emailStatus: AlertEmailStatus? = null): Result<Unit> {
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>("acknowledged" to acknowledged)
            if (emailStatus != null) {
                updates["emailStatus"] = emailStatus.name
            }
            db.collection("users").document(uid)
                .collection("creditAlerts").document(alertId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "creditAlerts/$alertId")
            Result.failure(e)
        }
    }

    // --- DEVELOPER WEBHOOK SYSTEM ---

    data class CreatedWebhookResult(
        val webhookId: String,
        val plaintextSecret: String,
    )

    suspend fun createWebhookEndpoint(
        name: String,
        url: String,
        events: List<String>,
    ): Result<CreatedWebhookResult> {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return Result.failure(IllegalArgumentException("Webhook URL must start with https:// or http://"))
        }
        val cleanEvents = events.distinct().take(20).ifEmpty { listOf("webhook.test") }
        return try {
            val uid = requireUserId()
            val generatedSecret = CryptoUtils.generateWebhookSecret()
            val docRef = db.collection("users").document(uid).collection("webhooks").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to name.trim().ifBlank { "ASTRIX Webhook" }.take(80),
                    "url" to cleanUrl.take(500),
                    "secretHash" to generatedSecret.secretHash,
                    "secretPrefix" to generatedSecret.secretPrefix,
                    "events" to cleanEvents,
                    "status" to WebhookStatus.ACTIVE.name,
                    "deliveryCount" to 0L,
                    "failureCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(CreatedWebhookResult(docRef.id, generatedSecret.plaintextSecret))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "webhooks")
            Result.failure(e)
        }
    }

    suspend fun updateWebhookEndpoint(
        webhookId: String,
        status: WebhookStatus,
        events: List<String>? = null,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!events.isNullOrEmpty()) {
                updates["events"] = events.distinct().take(20)
            }
            db.collection("users").document(uid)
                .collection("webhooks").document(webhookId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "webhooks/$webhookId")
            Result.failure(e)
        }
    }

    suspend fun deleteWebhookEndpoint(webhookId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid)
                .collection("webhooks").document(webhookId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "webhooks/$webhookId")
            Result.failure(e)
        }
    }

    suspend fun deliverSignedWebhook(
        webhook: WebhookEndpointRecord,
        signingSecret: String,
        eventType: String,
        dataJson: JSONObject,
    ): Result<WebhookDeliveryRecord> {
        return try {
            val uid = requireUserId()
            val deliveryRef = db.collection("users").document(uid).collection("webhookDeliveries").document()
            val deliveryId = deliveryRef.id
            val timestampSec = System.currentTimeMillis() / 1000L

            val envelope = JSONObject().apply {
                put("id", deliveryId)
                put("event", eventType)
                put("created", timestampSec)
                put("api_version", "2026-12-01")
                put("data", dataJson)
            }
            val payloadString = envelope.toString()
            val signatureHeader = CryptoUtils.buildWebhookSignatureHeader(
                secret = signingSecret,
                payload = payloadString,
                timestampSeconds = timestampSec,
            )
            val signatureVerified = CryptoUtils.verifyWebhookSignature(
                secret = signingSecret,
                payload = payloadString,
                signatureHeader = signatureHeader,
            )

            val started = System.currentTimeMillis()
            var httpStatus = 0
            var responseSummary: String
            var isSuccess = false

            withContext(Dispatchers.IO) {
                try {
                    val req = Request.Builder()
                        .url(webhook.url)
                        .post(payloadString.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .addHeader("Content-Type", "application/json")
                        .addHeader("User-Agent", "ASTRIX-AI-Webhook/4.0")
                        .addHeader("X-Astrix-Event", eventType)
                        .addHeader("X-Astrix-Delivery", deliveryId)
                        .addHeader("X-Astrix-Signature", signatureHeader)
                        .build()

                    webhookHttpClient.newCall(req).execute().use { resp ->
                        httpStatus = resp.code
                        isSuccess = resp.isSuccessful
                        val rawBody = resp.body?.string().orEmpty().trim()
                        responseSummary = if (rawBody.isNotBlank()) {
                            "HTTP $httpStatus: ${rawBody.take(360)}"
                        } else {
                            "HTTP $httpStatus ${resp.message}"
                        }
                    }
                } catch (e: Exception) {
                    httpStatus = 0
                    isSuccess = false
                    responseSummary = "Network error: ${e.localizedMessage ?: e.javaClass.simpleName}"
                }
            }

            val latencyMs = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val deliveryStatus = if (isSuccess) DeliveryStatus.DELIVERED else DeliveryStatus.FAILED

            deliveryRef.set(
                mapOf(
                    "userId" to uid,
                    "webhookId" to webhook.id,
                    "webhookName" to webhook.name.take(80),
                    "endpointUrl" to webhook.url.take(500),
                    "eventType" to eventType.take(80),
                    "payloadPreview" to payloadString.take(4000),
                    "signatureHeader" to signatureHeader.take(200),
                    "signatureVerified" to signatureVerified,
                    "httpStatus" to httpStatus.coerceIn(0, 599),
                    "deliveryStatus" to deliveryStatus.name,
                    "latencyMs" to latencyMs,
                    "responseSummary" to responseSummary.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            db.collection("users").document(uid)
                .collection("webhooks").document(webhook.id)
                .update(
                    mapOf(
                        "deliveryCount" to FieldValue.increment(1L),
                        "failureCount" to FieldValue.increment(if (isSuccess) 0L else 1L),
                        "lastDeliveryStatus" to "${deliveryStatus.name} ($httpStatus)",
                        "lastDeliveredAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

            Result.success(
                WebhookDeliveryRecord(
                    id = deliveryId,
                    userId = uid,
                    webhookId = webhook.id,
                    webhookName = webhook.name,
                    endpointUrl = webhook.url,
                    eventType = eventType,
                    payloadPreview = payloadString,
                    signatureHeader = signatureHeader,
                    signatureVerified = signatureVerified,
                    httpStatus = httpStatus,
                    deliveryStatus = deliveryStatus.name,
                    latencyMs = latencyMs,
                    responseSummary = responseSummary,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "webhookDeliveries")
            Result.failure(e)
        }
    }

    // --- ADMIN CONTROLS ---

    suspend fun adminAllocateOrRefundCredits(
        targetUserId: String,
        amount: Long,
        isRefund: Boolean,
        reason: String,
    ): Result<Unit> {
        if (amount <= 0L) return Result.failure(IllegalArgumentException("Credit amount must be positive."))
        return try {
            val actor = auth.currentUser ?: throw IllegalStateException("Not authenticated")
            val walletRef = db.collection("creditWallets").document(targetUserId)
            val txRef = db.collection("users").document(targetUserId).collection("creditTransactions").document()

            db.runTransaction { tx ->
                val snap = tx.get(walletRef)
                val currentBal = snap.getLong("balance") ?: 0L
                val currentGranted = snap.getLong("totalGranted") ?: 0L
                val currentConsumed = snap.getLong("totalConsumed") ?: 0L
                val newBal = currentBal + amount
                val newGranted = if (isRefund) currentGranted else currentGranted + amount
                val newConsumed = if (isRefund) (currentConsumed - amount).coerceAtLeast(0L) else currentConsumed

                if (snap.exists()) {
                    tx.update(
                        walletRef,
                        mapOf(
                            "balance" to newBal,
                            "totalGranted" to newGranted,
                            "totalConsumed" to newConsumed,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    tx.set(
                        walletRef,
                        mapOf(
                            "userId" to targetUserId,
                            "balance" to amount,
                            "totalConsumed" to 0L,
                            "totalGranted" to amount,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }

                tx.set(
                    txRef,
                    mapOf(
                        "userId" to targetUserId,
                        "amount" to amount,
                        "balanceAfter" to newBal,
                        "transactionType" to if (isRefund) TransactionType.REFUND.name else TransactionType.ADMIN_GRANT.name,
                        "description" to reason.trim().ifBlank {
                            if (isRefund) "Authorized Admin Refund" else "Admin Credit Allocation"
                        }.take(200),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()

            recordAuditLog(
                actorId = actor.uid,
                actorEmail = actor.email.orEmpty(),
                action = if (isRefund) "ADMIN_REFUND" else "ADMIN_CREDIT_GRANT",
                targetId = targetUserId,
                details = "${if (isRefund) "Refunded" else "Allocated"} $amount credits: $reason",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "creditWallets/$targetUserId")
            Result.failure(e)
        }
    }

    suspend fun adminUpdateUserRoleAndStatus(
        targetUserId: String,
        role: UserRole,
        status: AccountStatus,
        targetEmail: String,
    ): Result<Unit> {
        return try {
            val actor = auth.currentUser ?: throw IllegalStateException("Not authenticated")
            db.collection("users").document(targetUserId)
                .update(
                    mapOf(
                        "role" to role.name,
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

            val adminDoc = db.collection("admins").document(targetUserId)
            if (role == UserRole.ADMIN || role == UserRole.SUPER_ADMIN) {
                adminDoc.set(
                    mapOf(
                        "userId" to targetUserId,
                        "email" to targetEmail,
                        "grantedBy" to actor.uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                try { adminDoc.delete().await() } catch (_: Exception) {}
            }

            recordAuditLog(
                actorId = actor.uid,
                actorEmail = actor.email.orEmpty(),
                action = "UPDATE_USER_RBAC",
                targetId = targetUserId,
                details = "Role=${role.name}, Status=${status.name}",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUserId")
            Result.failure(e)
        }
    }

    suspend fun adminUpdatePlatformConfig(
        freeWelcomeCredits: Long,
        defaultRateLimitRpm: Long,
        maintenanceMode: Boolean,
        packagesSummary: String,
    ): Result<Unit> {
        return try {
            val actor = auth.currentUser ?: throw IllegalStateException("Not authenticated")
            db.collection("platformConfig").document("settings")
                .set(
                    mapOf(
                        "freeWelcomeCredits" to freeWelcomeCredits.coerceIn(0L, 100000L),
                        "defaultRateLimitRpm" to defaultRateLimitRpm.coerceIn(1L, 10000L),
                        "maintenanceMode" to maintenanceMode,
                        "packagesSummary" to packagesSummary.trim().take(1000),
                        "updatedBy" to actor.uid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            recordAuditLog(
                actorId = actor.uid,
                actorEmail = actor.email.orEmpty(),
                action = "UPDATE_PLATFORM_CONFIG",
                targetId = "settings",
                details = "welcomeCredits=$freeWelcomeCredits, rpm=$defaultRateLimitRpm, maintenance=$maintenanceMode",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "platformConfig/settings")
            Result.failure(e)
        }
    }

    private suspend fun recordAuditLog(
        actorId: String,
        actorEmail: String,
        action: String,
        targetId: String,
        details: String,
    ) {
        try {
            db.collection("auditLogs").document().set(
                mapOf(
                    "actorId" to actorId,
                    "actorEmail" to actorEmail.take(200),
                    "action" to action.take(80),
                    "targetId" to targetId.take(128),
                    "details" to details.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: Exception) {
            Log.w(TAG, "Audit log write skipped", e)
        }
    }
}
