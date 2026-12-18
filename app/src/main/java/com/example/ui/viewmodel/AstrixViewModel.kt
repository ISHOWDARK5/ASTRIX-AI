package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AstrixModelRouter
import com.example.data.ai.StreamEvent
import com.example.data.model.AccountStatus
import com.example.data.model.AlertEmailStatus
import com.example.data.model.ApiKeyRecord
import com.example.data.model.ApiUsageRecord
import com.example.data.model.AstrixModel
import com.example.data.model.AuditLog
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.CreditAlertRecord
import com.example.data.model.CreditTransaction
import com.example.data.model.CreditWallet
import com.example.data.model.DefaultAstrixCatalog
import com.example.data.model.MessageStatus
import com.example.data.model.ModelLabJob
import com.example.data.model.ModelStatus
import com.example.data.model.PlatformConfig
import com.example.data.model.Project
import com.example.data.model.ThemePreference
import com.example.data.model.TrainingStatus
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.WebhookDeliveryRecord
import com.example.data.model.WebhookEndpointRecord
import com.example.data.model.WebhookStatus
import com.example.data.preferences.LocalPreferencesStore
import com.example.data.repository.AstrixRepository
import com.example.util.CryptoUtils
import com.google.firebase.auth.FirebaseUser
import org.json.JSONObject
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "AstrixViewModel"
private const val STOP_TIMEOUT_MS = 5000L

data class ChatAttachment(
    val fileName: String,
    val mimeType: String,
    val bitmap: Bitmap? = null,
    val textContent: String? = null,
)

data class ChatSessionState(
    val isGenerating: Boolean = false,
    val streamingText: String = "",
    val activeModelId: String = "astrix-pro",
    val activeProjectId: String? = null,
    val attachment: ChatAttachment? = null,
    val errorBanner: String? = null,
)

data class LowBalanceBannerState(
    val balance: Long,
    val threshold: Long,
    val recipientEmail: String,
    val emailAlertsEnabled: Boolean,
    val latestAlertId: String? = null,
)

class AstrixViewModel(
    private val repository: AstrixRepository,
    private val modelRouter: AstrixModelRouter,
    private val preferencesStore: LocalPreferencesStore,
    private val currentUserId: String,
    firebaseUser: FirebaseUser?,
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Stream failure ($label)", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow("profile")

    val creditWallet: StateFlow<UiState<CreditWallet?>> =
        repository.observeWallet(currentUserId).toUiStateFlow("wallet")

    val creditTransactions: StateFlow<UiState<List<CreditTransaction>>> =
        repository.observeCreditTransactions(currentUserId).toUiStateFlow("transactions")

    val models: StateFlow<List<AstrixModel>> =
        repository.observeModels()
            .catch { e ->
                if (e is CancellationException) throw e
                Log.w(TAG, "Falling back to default catalog", e)
                emit(DefaultAstrixCatalog.models)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DefaultAstrixCatalog.models)

    val conversations: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId).toUiStateFlow("conversations")

    val projects: StateFlow<UiState<List<Project>>> =
        repository.observeProjects(currentUserId).toUiStateFlow("projects")

    val apiKeys: StateFlow<UiState<List<ApiKeyRecord>>> =
        repository.observeApiKeys(currentUserId).toUiStateFlow("API keys")

    val apiUsage: StateFlow<UiState<List<ApiUsageRecord>>> =
        repository.observeApiUsage(currentUserId).toUiStateFlow("API usage")

    val creditAlerts: StateFlow<UiState<List<CreditAlertRecord>>> =
        repository.observeCreditAlerts(currentUserId).toUiStateFlow("credit alerts")

    val webhooks: StateFlow<UiState<List<WebhookEndpointRecord>>> =
        repository.observeWebhooks(currentUserId).toUiStateFlow("webhooks")

    val webhookDeliveries: StateFlow<UiState<List<WebhookDeliveryRecord>>> =
        repository.observeWebhookDeliveries(currentUserId).toUiStateFlow("webhook deliveries")

    val platformConfig: StateFlow<PlatformConfig> =
        repository.observePlatformConfig()
            .catch { e ->
                if (e is CancellationException) throw e
                emit(PlatformConfig())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PlatformConfig())

    private val _selectedConversationId = MutableStateFlow<String?>(null)
    val selectedConversationId: StateFlow<String?> = _selectedConversationId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<UiState<List<ChatMessage>>> =
        _selectedConversationId
            .flatMapLatest { convId ->
                if (convId.isNullOrBlank()) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    repository.observeMessages(currentUserId, convId)
                        .toUiStateFlow("messages")
                }
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                UiState.Success(emptyList()),
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val modelLabJobs: StateFlow<UiState<List<ModelLabJob>>> =
        userProfile
            .flatMapLatest { state ->
                val isAdmin = (state as? UiState.Success)?.data?.isAdminUser == true
                repository.observeModelLabJobs(currentUserId, isAdmin)
                    .map<List<ModelLabJob>, UiState<List<ModelLabJob>>> { UiState.Success(it) }
                    .catch { e ->
                        if (e is CancellationException) throw e
                        emit(UiState.Error(e.localizedMessage ?: "Failed to load Model Lab jobs"))
                    }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val adminUsers: StateFlow<UiState<List<UserProfile>>> =
        userProfile
            .flatMapLatest { state ->
                if ((state as? UiState.Success)?.data?.isAdminUser == true) {
                    repository.observeAllUsersAdmin()
                        .map<List<UserProfile>, UiState<List<UserProfile>>> { UiState.Success(it) }
                        .catch { e ->
                            if (e is CancellationException) throw e
                            emit(UiState.Error(e.localizedMessage ?: "Failed to load users"))
                        }
                } else {
                    flowOf(UiState.Success(emptyList()))
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    @OptIn(ExperimentalCoroutinesApi::class)
    val adminWallets: StateFlow<UiState<List<CreditWallet>>> =
        userProfile
            .flatMapLatest { state ->
                if ((state as? UiState.Success)?.data?.isAdminUser == true) {
                    repository.observeAllWalletsAdmin()
                        .map<List<CreditWallet>, UiState<List<CreditWallet>>> { UiState.Success(it) }
                        .catch { e ->
                            if (e is CancellationException) throw e
                            emit(UiState.Error(e.localizedMessage ?: "Failed to load wallets"))
                        }
                } else {
                    flowOf(UiState.Success(emptyList()))
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    @OptIn(ExperimentalCoroutinesApi::class)
    val adminAuditLogs: StateFlow<UiState<List<AuditLog>>> =
        userProfile
            .flatMapLatest { state ->
                if ((state as? UiState.Success)?.data?.isAdminUser == true) {
                    repository.observeAuditLogsAdmin()
                        .map<List<AuditLog>, UiState<List<AuditLog>>> { UiState.Success(it) }
                        .catch { e ->
                            if (e is CancellationException) throw e
                            emit(UiState.Error(e.localizedMessage ?: "Failed to load audit logs"))
                        }
                } else {
                    flowOf(UiState.Success(emptyList()))
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    private val _chatSession = MutableStateFlow(ChatSessionState())
    val chatSession: StateFlow<ChatSessionState> = _chatSession.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _newlyGeneratedApiKey = MutableStateFlow<String?>(null)
    val newlyGeneratedApiKey: StateFlow<String?> = _newlyGeneratedApiKey.asStateFlow()

    private val _gatewayResponseJson = MutableStateFlow<String?>(null)
    val gatewayResponseJson: StateFlow<String?> = _gatewayResponseJson.asStateFlow()

    private val _isRunningGateway = MutableStateFlow(false)
    val isRunningGateway: StateFlow<Boolean> = _isRunningGateway.asStateFlow()

    private val _modelTestOutput = MutableStateFlow<String?>(null)
    val modelTestOutput: StateFlow<String?> = _modelTestOutput.asStateFlow()

    private val _newlyGeneratedWebhookSecret = MutableStateFlow<String?>(null)
    val newlyGeneratedWebhookSecret: StateFlow<String?> = _newlyGeneratedWebhookSecret.asStateFlow()

    private val _isTestingWebhook = MutableStateFlow(false)
    val isTestingWebhook: StateFlow<Boolean> = _isTestingWebhook.asStateFlow()

    private val _lastWebhookTestResult = MutableStateFlow<WebhookDeliveryRecord?>(null)
    val lastWebhookTestResult: StateFlow<WebhookDeliveryRecord?> = _lastWebhookTestResult.asStateFlow()

    private val _lowBalanceBanner = MutableStateFlow<LowBalanceBannerState?>(null)
    val lowBalanceBanner: StateFlow<LowBalanceBannerState?> = _lowBalanceBanner.asStateFlow()

    private var lowBalanceBannerDismissed = false
    private var activeGenerationJob: Job? = null

    init {
        if (firebaseUser != null) {
            viewModelScope.launch {
                repository.ensureUserAndWalletInitialized(firebaseUser)
                    .onFailure { e ->
                        _snackbarMessage.value = e.localizedMessage ?: "Account initialization failed."
                    }
            }
        }
        observeLowBalanceThreshold()
    }

    private fun observeLowBalanceThreshold() {
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                creditWallet,
                userProfile,
                creditAlerts,
            ) { walletState, profileState, alertsState ->
                Triple(
                    (walletState as? UiState.Success)?.data,
                    (profileState as? UiState.Success)?.data,
                    (alertsState as? UiState.Success)?.data.orEmpty(),
                )
            }.collect { (wallet, profile, alerts) ->
                if (wallet == null || profile == null) {
                    _lowBalanceBanner.value = null
                    return@collect
                }
                val threshold = profile.lowBalanceThreshold
                if (threshold <= 0L || wallet.balance > threshold) {
                    lowBalanceBannerDismissed = false
                    _lowBalanceBanner.value = null
                    if (preferencesStore.getLastAlertedThreshold(currentUserId) >= 0L) {
                        preferencesStore.setLastAlertedThreshold(currentUserId, -1L)
                    }
                    return@collect
                }

                // Balance is at or below threshold
                if (profile.inAppAlertsEnabled && !lowBalanceBannerDismissed) {
                    _lowBalanceBanner.value = LowBalanceBannerState(
                        balance = wallet.balance,
                        threshold = threshold,
                        recipientEmail = profile.effectiveAlertEmail,
                        emailAlertsEnabled = profile.emailAlertsEnabled,
                        latestAlertId = alerts.firstOrNull()?.id,
                    )
                } else {
                    _lowBalanceBanner.value = null
                }

                val lastAlerted = preferencesStore.getLastAlertedThreshold(currentUserId)
                if (lastAlerted != threshold) {
                    preferencesStore.setLastAlertedThreshold(currentUserId, threshold)
                    repository.recordLowBalanceAlert(
                        userId = currentUserId,
                        balance = wallet.balance,
                        threshold = threshold,
                        recipientEmail = profile.effectiveAlertEmail,
                        emailAlertsEnabled = profile.emailAlertsEnabled,
                        inAppAlertsEnabled = profile.inAppAlertsEnabled,
                        isTest = false,
                    )
                    dispatchEventToSubscribedWebhooks(
                        eventType = "credits.low_balance",
                        dataJson = JSONObject().apply {
                            put("user_id", currentUserId)
                            put("balance", wallet.balance)
                            put("threshold", threshold)
                            put("recipient_email", profile.effectiveAlertEmail)
                        },
                    )
                }
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissNewlyGeneratedApiKey() {
        _newlyGeneratedApiKey.value = null
    }

    fun dismissNewlyGeneratedWebhookSecret() {
        _newlyGeneratedWebhookSecret.value = null
    }

    fun dismissLowBalanceBanner() {
        lowBalanceBannerDismissed = true
        _lowBalanceBanner.value = null
    }

    fun clearChatError() {
        _chatSession.value = _chatSession.value.copy(errorBanner = null)
    }

    fun selectConversation(conversation: Conversation) {
        _selectedConversationId.value = conversation.id
        _chatSession.value = _chatSession.value.copy(
            activeModelId = conversation.selectedModelId,
            activeProjectId = conversation.projectId,
            errorBanner = null,
        )
    }

    fun startNewChat(projectId: String? = null, modelId: String? = null) {
        activeGenerationJob?.cancel()
        val chosenModel = modelId
            ?: projectsList().firstOrNull { it.id == projectId }?.defaultModelId
            ?: _chatSession.value.activeModelId
        _selectedConversationId.value = null
        _chatSession.value = ChatSessionState(
            activeModelId = chosenModel,
            activeProjectId = projectId,
        )
    }

    fun selectModel(modelId: String) {
        _chatSession.value = _chatSession.value.copy(activeModelId = modelId, errorBanner = null)
        val convId = _selectedConversationId.value ?: return
        viewModelScope.launch {
            repository.updateConversationModel(convId, modelId)
        }
    }

    fun setAttachment(attachment: ChatAttachment?) {
        _chatSession.value = _chatSession.value.copy(attachment = attachment)
    }

    private fun projectsList(): List<Project> =
        (projects.value as? UiState.Success)?.data ?: emptyList()

    private fun currentModel(): AstrixModel {
        val id = _chatSession.value.activeModelId
        return models.value.firstOrNull { it.id == id || it.modelIdentifier == id }
            ?: DefaultAstrixCatalog.models.first { it.id == "astrix-pro" }
    }

    fun estimatePromptCredits(promptText: String): Long {
        val model = currentModel()
        val inTok = AstrixModelRouter.estimateTokenCount(promptText) +
            (_chatSession.value.attachment?.textContent?.let { AstrixModelRouter.estimateTokenCount(it) } ?: 0L) +
            if (_chatSession.value.attachment?.bitmap != null) 258L else 0L
        return model.estimateCredits(inTok, 300L)
    }

    fun sendMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val attachment = _chatSession.value.attachment
        if (prompt.isBlank() && attachment == null) return

        val profile = (userProfile.value as? UiState.Success)?.data
        if (profile?.parsedStatus == AccountStatus.SUSPENDED) {
            _chatSession.value = _chatSession.value.copy(
                errorBanner = "Your account is currently suspended. Contact an ASTRIX administrator."
            )
            return
        }
        if (platformConfig.value.maintenanceMode && profile?.isAdminUser != true) {
            _chatSession.value = _chatSession.value.copy(
                errorBanner = "ASTRIX AI is temporarily in maintenance mode."
            )
            return
        }

        val selectedModel = currentModel()
        if (selectedModel.parsedStatus == ModelStatus.DISABLED || selectedModel.parsedStatus == ModelStatus.MAINTENANCE) {
            _chatSession.value = _chatSession.value.copy(
                errorBanner = "${selectedModel.name} is currently ${selectedModel.status.lowercase()}. Select another model."
            )
            return
        }

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _chatSession.value = _chatSession.value.copy(
                isGenerating = true,
                streamingText = "",
                errorBanner = null,
            )

            val creditCheck = repository.verifySufficientCredits(currentUserId, 1L)
            if (creditCheck.isFailure) {
                _chatSession.value = _chatSession.value.copy(
                    isGenerating = false,
                    errorBanner = creditCheck.exceptionOrNull()?.message ?: "Insufficient ASTRIX credits.",
                )
                return@launch
            }

            val existingHistory = (activeMessages.value as? UiState.Success)?.data ?: emptyList()
            val convId = _selectedConversationId.value ?: run {
                val initialTitle = prompt.ifBlank { attachment?.fileName ?: "New Conversation" }.take(52)
                val created = repository.createConversation(
                    title = initialTitle,
                    selectedModelId = selectedModel.id,
                    projectId = _chatSession.value.activeProjectId,
                )
                if (created.isFailure) {
                    _chatSession.value = _chatSession.value.copy(
                        isGenerating = false,
                        errorBanner = created.exceptionOrNull()?.localizedMessage ?: "Failed to create conversation.",
                    )
                    return@launch
                }
                created.getOrThrow().also { _selectedConversationId.value = it }
            }

            val userDisplayText = prompt.ifBlank { "Analyze the attached file: ${attachment?.fileName}" }
            val isFirstMessage = existingHistory.isEmpty()
            val userMsgInTokens = AstrixModelRouter.estimateTokenCount(userDisplayText)

            repository.addMessage(
                conversationId = convId,
                role = "user",
                content = userDisplayText,
                modelId = selectedModel.id,
                modelName = selectedModel.name,
                inputTokens = userMsgInTokens,
                attachmentName = attachment?.fileName,
                attachmentType = attachment?.mimeType,
                updateConversationTitleIfDefault = if (isFirstMessage) userDisplayText.take(52) else null,
            )
            _chatSession.value = _chatSession.value.copy(attachment = null)

            val projectPrompt = _chatSession.value.activeProjectId?.let { pid ->
                projectsList().firstOrNull { it.id == pid }?.systemPrompt
            }

            try {
                var finalEvent: StreamEvent.Completed? = null
                modelRouter.streamCompletion(
                    model = selectedModel,
                    history = existingHistory,
                    userPrompt = userDisplayText,
                    attachedImage = attachment?.bitmap,
                    attachedTextContent = attachment?.textContent,
                    attachedFileName = attachment?.fileName,
                    projectSystemPrompt = projectPrompt,
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> {
                            _chatSession.value = _chatSession.value.copy(streamingText = event.accumulatedText)
                        }
                        is StreamEvent.Completed -> {
                            finalEvent = event
                        }
                    }
                }

                val completed = finalEvent ?: throw IllegalStateException("Generation produced no output.")
                val creditsUsed = selectedModel.estimateCredits(completed.inputTokens, completed.outputTokens)

                repository.deductCreditsAtomically(
                    userId = currentUserId,
                    creditsToDeduct = creditsUsed,
                    transactionType = TransactionType.CHAT_USAGE,
                    description = "Chat • ${selectedModel.name} (${completed.inputTokens + completed.outputTokens} tokens)",
                    referenceId = convId,
                    modelId = selectedModel.id,
                )

                repository.addMessage(
                    conversationId = convId,
                    role = "assistant",
                    content = completed.fullText,
                    modelId = selectedModel.id,
                    modelName = if (completed.usedFallback) "${selectedModel.name} (Auto-Failover)" else selectedModel.name,
                    inputTokens = completed.inputTokens,
                    outputTokens = completed.outputTokens,
                    creditsUsed = creditsUsed,
                    status = MessageStatus.COMPLETE,
                )

                _chatSession.value = _chatSession.value.copy(
                    isGenerating = false,
                    streamingText = "",
                )
                dispatchEventToSubscribedWebhooks(
                    eventType = "chat.completion.finished",
                    dataJson = JSONObject().apply {
                        put("conversation_id", convId)
                        put("model_id", selectedModel.modelIdentifier)
                        put("input_tokens", completed.inputTokens)
                        put("output_tokens", completed.outputTokens)
                        put("credits_used", creditsUsed)
                    },
                )
            } catch (e: CancellationException) {
                val partial = _chatSession.value.streamingText
                if (partial.isNotBlank()) {
                    // Save partial response cleanly on user stop
                    viewModelScope.launch {
                        repository.addMessage(
                            conversationId = convId,
                            role = "assistant",
                            content = partial,
                            modelId = selectedModel.id,
                            modelName = selectedModel.name,
                            outputTokens = AstrixModelRouter.estimateTokenCount(partial),
                            creditsUsed = 1L,
                            status = MessageStatus.STOPPED,
                        )
                    }
                }
                _chatSession.value = _chatSession.value.copy(
                    isGenerating = false,
                    streamingText = "",
                )
                if (e is TimeoutCancellationException) {
                    _chatSession.value = _chatSession.value.copy(
                        errorBanner = "Response timed out after automatic failover. Please retry."
                    )
                } else {
                    throw e
                }
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation error", e)
                val msg = e.localizedMessage ?: "AI inference failed."
                _chatSession.value = _chatSession.value.copy(
                    isGenerating = false,
                    streamingText = "",
                    errorBanner = msg,
                )
            }
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        _chatSession.value = _chatSession.value.copy(isGenerating = false)
    }

    fun regenerateLastAssistantMessage(assistantMessage: ChatMessage) {
        val convId = _selectedConversationId.value ?: return
        val msgs = (activeMessages.value as? UiState.Success)?.data ?: return
        val idx = msgs.indexOfFirst { it.id == assistantMessage.id }
        if (idx <= 0) return
        val priorUserMsg = msgs.subList(0, idx).lastOrNull { it.role == "user" } ?: return

        viewModelScope.launch {
            repository.deleteMessagesAfter(
                conversationId = convId,
                messageCreatedAtSeconds = priorUserMsg.createdAt?.seconds ?: 0L,
                inclusiveMessageId = priorUserMsg.id,
            )
            sendMessage(priorUserMsg.content)
        }
    }

    fun editAndResendUserMessage(userMessage: ChatMessage, updatedContent: String) {
        val convId = _selectedConversationId.value ?: return
        if (updatedContent.isBlank()) return
        viewModelScope.launch {
            repository.deleteMessagesAfter(
                conversationId = convId,
                messageCreatedAtSeconds = userMessage.createdAt?.seconds ?: 0L,
                inclusiveMessageId = userMessage.id,
            )
            sendMessage(updatedContent)
        }
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameConversation(conversationId, newTitle)
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
                .onSuccess {
                    if (_selectedConversationId.value == conversationId) {
                        startNewChat()
                    }
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    // --- PROJECTS ---

    fun createProject(name: String, description: String, systemPrompt: String, defaultModelId: String) {
        viewModelScope.launch {
            repository.createProject(name, description, systemPrompt, defaultModelId)
                .onSuccess { _snackbarMessage.value = "Project '$name' created." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    // --- API KEYS & GATEWAY ---

    fun generateApiKey(name: String, rateLimitRpm: Long, monthlyCreditLimit: Long) {
        viewModelScope.launch {
            repository.createApiKey(name, rateLimitRpm, monthlyCreditLimit)
                .onSuccess { plaintext ->
                    _newlyGeneratedApiKey.value = plaintext
                    dispatchEventToSubscribedWebhooks(
                        eventType = "api.key.created",
                        dataJson = JSONObject().apply {
                            put("name", name)
                            put("rate_limit_rpm", rateLimitRpm)
                            put("monthly_credit_limit", monthlyCreditLimit)
                        },
                    )
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun revokeApiKey(keyId: String) {
        viewModelScope.launch {
            repository.revokeApiKey(keyId)
                .onSuccess { _snackbarMessage.value = "API key revoked." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun deleteApiKey(keyId: String) {
        viewModelScope.launch {
            repository.deleteApiKey(keyId)
                .onSuccess { _snackbarMessage.value = "API key deleted." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun runApiGatewayTest(endpoint: String, bearerKey: String, modelId: String, prompt: String) {
        viewModelScope.launch {
            _isRunningGateway.value = true
            _gatewayResponseJson.value = null
            val response = repository.executeApiGatewayRequest(
                endpoint = endpoint,
                bearerKey = bearerKey,
                modelIdentifier = modelId,
                prompt = prompt,
                availableModels = models.value,
                router = modelRouter,
            )
            _gatewayResponseJson.value = response
            _isRunningGateway.value = false
            if (!response.contains("\"error\"")) {
                dispatchEventToSubscribedWebhooks(
                    eventType = "api.request.completed",
                    dataJson = JSONObject().apply {
                        put("endpoint", endpoint)
                        put("model_id", modelId)
                    },
                )
            }
        }
    }

    // --- WEBHOOK NOTIFICATION SYSTEM ---

    fun createWebhook(name: String, url: String, events: List<String>) {
        viewModelScope.launch {
            repository.createWebhookEndpoint(name, url, events)
                .onSuccess { created ->
                    preferencesStore.saveWebhookSecret(created.webhookId, created.plaintextSecret)
                    _newlyGeneratedWebhookSecret.value = created.plaintextSecret
                    _snackbarMessage.value = "Webhook '$name' registered."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun toggleWebhookStatus(webhook: WebhookEndpointRecord) {
        val next = if (webhook.parsedStatus == WebhookStatus.ACTIVE) WebhookStatus.PAUSED else WebhookStatus.ACTIVE
        viewModelScope.launch {
            repository.updateWebhookEndpoint(webhook.id, next)
                .onSuccess { _snackbarMessage.value = "${webhook.name} is now ${next.name}." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun updateWebhookEvents(webhook: WebhookEndpointRecord, events: List<String>) {
        viewModelScope.launch {
            repository.updateWebhookEndpoint(webhook.id, webhook.parsedStatus, events)
                .onSuccess { _snackbarMessage.value = "Subscriptions updated for ${webhook.name}." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun deleteWebhook(webhookId: String) {
        viewModelScope.launch {
            repository.deleteWebhookEndpoint(webhookId)
                .onSuccess {
                    preferencesStore.deleteWebhookSecret(webhookId)
                    _snackbarMessage.value = "Webhook endpoint deleted."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun testWebhookDelivery(
        webhook: WebhookEndpointRecord,
        eventType: String,
        customPayloadJson: String,
        overrideSecret: String? = null,
    ) {
        viewModelScope.launch {
            _isTestingWebhook.value = true
            val secret = overrideSecret?.takeIf { it.isNotBlank() }
                ?: preferencesStore.getWebhookSecret(webhook.id)
                ?: CryptoUtils.generateWebhookSecret().plaintextSecret

            val dataJson = try {
                if (customPayloadJson.isBlank()) {
                    JSONObject().apply {
                        put("test", true)
                        put("webhook_id", webhook.id)
                        put("message", "ASTRIX AI signed webhook verification test")
                    }
                } else {
                    JSONObject(customPayloadJson)
                }
            } catch (_: Exception) {
                JSONObject().apply {
                    put("raw_payload", customPayloadJson)
                }
            }

            repository.deliverSignedWebhook(
                webhook = webhook,
                signingSecret = secret,
                eventType = eventType,
                dataJson = dataJson,
            )
                .onSuccess { record ->
                    _lastWebhookTestResult.value = record
                    _snackbarMessage.value = if (record.httpStatus in 200..299) {
                        "Webhook delivered (HTTP ${record.httpStatus}, ${record.latencyMs}ms)"
                    } else {
                        "Webhook delivery logged (${record.deliveryStatus}: ${record.responseSummary?.take(60)})"
                    }
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
            _isTestingWebhook.value = false
        }
    }

    private fun dispatchEventToSubscribedWebhooks(eventType: String, dataJson: JSONObject) {
        val activeHooks = (webhooks.value as? UiState.Success)?.data.orEmpty()
            .filter { it.parsedStatus == WebhookStatus.ACTIVE && it.events.contains(eventType) }
        if (activeHooks.isEmpty()) return

        viewModelScope.launch {
            activeHooks.forEach { hook ->
                val secret = preferencesStore.getWebhookSecret(hook.id) ?: return@forEach
                repository.deliverSignedWebhook(
                    webhook = hook,
                    signingSecret = secret,
                    eventType = eventType,
                    dataJson = dataJson,
                )
            }
        }
    }

    // --- AUTOMATED LOW-BALANCE CREDIT ALERTS ---

    fun saveLowBalanceAlertSettings(
        threshold: Long,
        emailAlertsEnabled: Boolean,
        inAppAlertsEnabled: Boolean,
        alertEmail: String,
    ) {
        viewModelScope.launch {
            preferencesStore.setLastAlertedThreshold(currentUserId, -1L)
            repository.updateLowBalanceAlertSettings(
                userId = currentUserId,
                threshold = threshold,
                emailAlertsEnabled = emailAlertsEnabled,
                inAppAlertsEnabled = inAppAlertsEnabled,
                alertEmail = alertEmail,
            )
                .onSuccess { _snackbarMessage.value = "Low-balance alert settings saved ($threshold cr threshold)." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun sendTestLowBalanceAlert() {
        val profile = (userProfile.value as? UiState.Success)?.data ?: return
        val balance = (creditWallet.value as? UiState.Success)?.data?.balance ?: 0L
        lowBalanceBannerDismissed = false
        viewModelScope.launch {
            repository.recordLowBalanceAlert(
                userId = currentUserId,
                balance = balance,
                threshold = profile.lowBalanceThreshold,
                recipientEmail = profile.effectiveAlertEmail,
                emailAlertsEnabled = profile.emailAlertsEnabled,
                inAppAlertsEnabled = profile.inAppAlertsEnabled,
                isTest = true,
            ).onSuccess {
                _lowBalanceBanner.value = LowBalanceBannerState(
                    balance = balance,
                    threshold = profile.lowBalanceThreshold,
                    recipientEmail = profile.effectiveAlertEmail,
                    emailAlertsEnabled = profile.emailAlertsEnabled,
                    latestAlertId = it.id,
                )
                _snackbarMessage.value = if (profile.emailAlertsEnabled) {
                    "Test alert triggered & email queued to ${profile.effectiveAlertEmail}"
                } else {
                    "In-app low-balance alert banner triggered."
                }
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage
            }
        }
    }

    fun markAlertOpenedInMail(alertId: String) {
        viewModelScope.launch {
            repository.markAlertStatus(alertId, acknowledged = true, emailStatus = AlertEmailStatus.OPENED_IN_MAIL_APP)
        }
    }

    fun acknowledgeAlert(alertId: String) {
        viewModelScope.launch {
            repository.markAlertStatus(alertId, acknowledged = true)
        }
    }

    // --- CUSTOM MODELS & MODEL LAB ---

    fun registerCustomModel(
        model: AstrixModel,
        endpointToken: String?,
        isCustomUserModel: Boolean,
    ) {
        viewModelScope.launch {
            val assignedId = model.id.ifBlank {
                model.modelIdentifier.lowercase().replace(Regex("[^a-z0-9_\\-]"), "-")
                    .ifBlank { "custom-${System.currentTimeMillis()}" }
            }
            val modelWithId = model.copy(id = assignedId)
            if (!endpointToken.isNullOrBlank()) {
                preferencesStore.saveCustomEndpointToken(assignedId, endpointToken)
            }
            repository.saveModel(modelWithId, isCustomUserModel = isCustomUserModel)
                .onSuccess { _snackbarMessage.value = "Model '${model.name}' saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun testModelConnection(model: AstrixModel) {
        viewModelScope.launch {
            _modelTestOutput.value = "Testing ${model.name}..."
            modelRouter.testModelConnection(model)
                .onSuccess { _modelTestOutput.value = it }
                .onFailure { _modelTestOutput.value = "Test failed: ${it.localizedMessage}" }
        }
    }

    fun createModelLabJob(
        modelName: String,
        baseModelId: String,
        version: String,
        datasetName: String,
        datasetSamples: Long,
        endpointUrl: String?,
        notes: String,
    ) {
        viewModelScope.launch {
            repository.createModelLabJob(modelName, baseModelId, version, datasetName, datasetSamples, endpointUrl, notes)
                .onSuccess { _snackbarMessage.value = "Model Lab job queued." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun advanceModelLabJob(job: ModelLabJob, nextStatus: TrainingStatus) {
        viewModelScope.launch {
            repository.advanceModelLabJobStatus(job, nextStatus)
                .onSuccess { _snackbarMessage.value = "${job.modelName} moved to ${nextStatus.name}." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    // --- SETTINGS ---

    fun toggleTheme(isDark: Boolean) {
        viewModelScope.launch {
            preferencesStore.setDarkTheme(isDark)
            val profile = (userProfile.value as? UiState.Success)?.data ?: return@launch
            repository.updateProfilePreferences(
                userId = currentUserId,
                username = profile.username,
                bio = profile.bio,
                theme = if (isDark) ThemePreference.DARK else ThemePreference.LIGHT,
                notificationsEnabled = profile.notificationsEnabled,
            )
        }
    }

    fun updateProfile(username: String, bio: String?, notificationsEnabled: Boolean, isDark: Boolean) {
        viewModelScope.launch {
            preferencesStore.setDarkTheme(isDark)
            repository.updateProfilePreferences(
                userId = currentUserId,
                username = username,
                bio = bio,
                theme = if (isDark) ThemePreference.DARK else ThemePreference.LIGHT,
                notificationsEnabled = notificationsEnabled,
            )
                .onSuccess { _snackbarMessage.value = "Profile settings saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun deleteAccountData(onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.deleteUserAccountData(currentUserId)
                .onSuccess { onComplete() }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    // --- ADMIN OPERATIONS ---

    fun adminAllocateOrRefundCredits(targetUserId: String, amount: Long, isRefund: Boolean, reason: String) {
        viewModelScope.launch {
            repository.adminAllocateOrRefundCredits(targetUserId, amount, isRefund, reason)
                .onSuccess { _snackbarMessage.value = if (isRefund) "Refund processed." else "Credits allocated." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun adminUpdateUserRoleAndStatus(targetUser: UserProfile, role: UserRole, status: AccountStatus) {
        viewModelScope.launch {
            repository.adminUpdateUserRoleAndStatus(targetUser.userId, role, status, targetUser.email)
                .onSuccess { _snackbarMessage.value = "Updated ${targetUser.username}." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun adminUpdatePlatformConfig(
        freeWelcomeCredits: Long,
        defaultRateLimitRpm: Long,
        maintenanceMode: Boolean,
        packagesSummary: String,
    ) {
        viewModelScope.launch {
            repository.adminUpdatePlatformConfig(freeWelcomeCredits, defaultRateLimitRpm, maintenanceMode, packagesSummary)
                .onSuccess { _snackbarMessage.value = "Platform settings updated." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun adminSyncDefaultModels() {
        viewModelScope.launch {
            repository.seedDefaultModelsIfNeeded()
                .onSuccess { _snackbarMessage.value = "Model catalog synced." }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }
}
