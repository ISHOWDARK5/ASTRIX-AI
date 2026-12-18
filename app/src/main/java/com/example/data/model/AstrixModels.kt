package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val BOOTSTRAPPED_ADMIN_EMAIL = "suryanasha3@gmail.com"

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole { USER, ADMIN, SUPER_ADMIN }
enum class AccountStatus { ACTIVE, SUSPENDED }
enum class ThemePreference { DARK, LIGHT }
enum class TransactionType { WELCOME_BONUS, CHAT_USAGE, API_USAGE, ADMIN_GRANT, REFUND, PACKAGE_GRANT }
enum class ModelCategory { ASTRIX_ORIGINAL, CONNECTED, CUSTOM }
enum class ModelProvider { ASTRIX_CORE, OPENAI_COMPATIBLE, SELF_HOSTED }
enum class ModelStatus { ACTIVE, BETA, MAINTENANCE, DISABLED }
enum class ApiKeyStatus { ACTIVE, REVOKED }
enum class MessageStatus { COMPLETE, ERROR, STOPPED }
enum class TrainingStatus { DRAFT, QUEUED, TRAINING, DEPLOYED, FAILED }
enum class AlertChannel { IN_APP, EMAIL, BOTH }
enum class AlertEmailStatus { QUEUED, OPENED_IN_MAIL_APP, DISABLED }
enum class WebhookStatus { ACTIVE, PAUSED }
enum class DeliveryStatus { DELIVERED, FAILED }

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: default

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val username: String = "",
    val role: String = UserRole.USER.name,
    val status: String = AccountStatus.ACTIVE.name,
    val preferredTheme: String = ThemePreference.DARK.name,
    val notificationsEnabled: Boolean = true,
    val bio: String? = null,
    val photoUrl: String? = null,
    val lowBalanceThreshold: Long = 200L,
    val emailAlertsEnabled: Boolean = true,
    val inAppAlertsEnabled: Boolean = true,
    val alertEmail: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedRole: UserRole get() = safeEnum(role, UserRole.USER)
    val parsedStatus: AccountStatus get() = safeEnum(status, AccountStatus.ACTIVE)
    val parsedTheme: ThemePreference get() = safeEnum(preferredTheme, ThemePreference.DARK)
    val isAdminUser: Boolean get() = parsedRole == UserRole.ADMIN || parsedRole == UserRole.SUPER_ADMIN
    val effectiveAlertEmail: String get() = alertEmail?.takeIf { it.isNotBlank() } ?: email
}

@Keep
@IgnoreExtraProperties
data class CreditWallet(
    @DocumentId val id: String = "",
    val userId: String = "",
    val balance: Long = 0L,
    val totalConsumed: Long = 0L,
    val totalGranted: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CreditTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val amount: Long = 0L,
    val balanceAfter: Long = 0L,
    val transactionType: String = TransactionType.WELCOME_BONUS.name,
    val description: String = "",
    val referenceId: String? = null,
    val modelId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedType: TransactionType get() = safeEnum(transactionType, TransactionType.CHAT_USAGE)
}

@Keep
@IgnoreExtraProperties
data class AstrixModel(
    @DocumentId val id: String = "",
    val name: String = "",
    val modelIdentifier: String = "",
    val backendModelId: String = "",
    val category: String = ModelCategory.ASTRIX_ORIGINAL.name,
    val provider: String = ModelProvider.ASTRIX_CORE.name,
    val endpointUrl: String? = null,
    val description: String = "",
    val capabilities: List<String> = emptyList(),
    val contextWindow: Long = 128000L,
    val maxOutputTokens: Long = 8192L,
    val inputCreditRate: Long = 1L,
    val outputCreditRate: Long = 2L,
    val status: String = ModelStatus.ACTIVE.name,
    val version: String = "1.0.0",
    val ownerId: String = "system",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: ModelCategory get() = safeEnum(category, ModelCategory.ASTRIX_ORIGINAL)
    val parsedProvider: ModelProvider get() = safeEnum(provider, ModelProvider.ASTRIX_CORE)
    val parsedStatus: ModelStatus get() = safeEnum(status, ModelStatus.ACTIVE)

    fun estimateCredits(inputTokens: Long, outputTokens: Long): Long {
        val inCost = ((inputTokens.coerceAtLeast(1L) + 999L) / 1000L) * inputCreditRate
        val outCost = ((outputTokens.coerceAtLeast(0L) + 999L) / 1000L) * outputCreditRate
        return (inCost + outCost).coerceAtLeast(1L)
    }
}

@Keep
@IgnoreExtraProperties
data class Project(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val systemPrompt: String = "",
    val defaultModelId: String = "astrix-pro",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Conversation",
    val selectedModelId: String = "astrix-pro",
    val projectId: String? = null,
    val totalTokens: Long = 0L,
    val totalCredits: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val content: String = "",
    val modelId: String = "astrix-pro",
    val modelName: String = "ASTRIX Pro",
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val creditsUsed: Long = 0L,
    val attachmentName: String? = null,
    val attachmentType: String? = null,
    val status: String = MessageStatus.COMPLETE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedStatus: MessageStatus get() = safeEnum(status, MessageStatus.COMPLETE)
}

@Keep
@IgnoreExtraProperties
data class ApiKeyRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val keyHash: String = "",
    val keyPrefix: String = "",
    val status: String = ApiKeyStatus.ACTIVE.name,
    val requestCount: Long = 0L,
    val creditsUsed: Long = 0L,
    val rateLimitRpm: Long = 60L,
    val monthlyCreditLimit: Long = 50000L,
    @ServerTimestamp val lastUsedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: ApiKeyStatus get() = safeEnum(status, ApiKeyStatus.ACTIVE)
}

@Keep
@IgnoreExtraProperties
data class ApiUsageRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val apiKeyId: String = "",
    val apiKeyName: String = "",
    val modelId: String = "",
    val endpoint: String = "/api/v1/chat/completions",
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val creditsUsed: Long = 0L,
    val latencyMs: Long = 0L,
    val requestStatus: String = "200_OK",
    val errorMessage: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ModelLabJob(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val modelName: String = "",
    val baseModelId: String = "gemini-4-hydrogen",
    val version: String = "1.0.0",
    val datasetName: String = "",
    val datasetSamples: Long = 0L,
    val trainingStatus: String = TrainingStatus.DRAFT.name,
    val endpointUrl: String? = null,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: TrainingStatus get() = safeEnum(trainingStatus, TrainingStatus.DRAFT)
}

@Keep
@IgnoreExtraProperties
data class PlatformConfig(
    @DocumentId val id: String = "settings",
    val freeWelcomeCredits: Long = 2500L,
    val defaultRateLimitRpm: Long = 60L,
    val maintenanceMode: Boolean = false,
    val packagesSummary: String = "Starter 5K ($5) • Pro 25K ($20) • Enterprise 150K ($99)",
    val updatedBy: String = "system",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorId: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CreditAlertRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val balanceAtTrigger: Long = 0L,
    val threshold: Long = 200L,
    val recipientEmail: String = "",
    val channel: String = AlertChannel.BOTH.name,
    val emailStatus: String = AlertEmailStatus.QUEUED.name,
    val subject: String = "",
    val message: String = "",
    val acknowledged: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedEmailStatus: AlertEmailStatus get() = safeEnum(emailStatus, AlertEmailStatus.QUEUED)
}

@Keep
@IgnoreExtraProperties
data class WebhookEndpointRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val url: String = "",
    val secretHash: String = "",
    val secretPrefix: String = "",
    val events: List<String> = emptyList(),
    val status: String = WebhookStatus.ACTIVE.name,
    val deliveryCount: Long = 0L,
    val failureCount: Long = 0L,
    val lastDeliveryStatus: String? = null,
    @ServerTimestamp val lastDeliveredAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: WebhookStatus get() = safeEnum(status, WebhookStatus.ACTIVE)
}

@Keep
@IgnoreExtraProperties
data class WebhookDeliveryRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val webhookId: String = "",
    val webhookName: String = "",
    val endpointUrl: String = "",
    val eventType: String = "",
    val payloadPreview: String = "",
    val signatureHeader: String = "",
    val signatureVerified: Boolean = false,
    val httpStatus: Int = 0,
    val deliveryStatus: String = DeliveryStatus.DELIVERED.name,
    val latencyMs: Long = 0L,
    val responseSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedDeliveryStatus: DeliveryStatus get() = safeEnum(deliveryStatus, DeliveryStatus.DELIVERED)
}

object AstrixWebhookEvents {
    val allEvents: List<String> = listOf(
        "credits.low_balance",
        "credits.allocated",
        "api.key.created",
        "api.request.completed",
        "chat.completion.finished",
        "model.deployed",
        "webhook.test",
    )
}

const val ASTRIX_WEB_APP_URL = "https://ais-pre-uytza62ydms3xz4tqgzn6b-505714752686.asia-southeast1.run.app"

enum class DownloadOsCategory { MOBILE, DESKTOP }

data class AstrixDownloadTarget(
    val id: String,
    val osName: String,
    val category: DownloadOsCategory,
    val subtitle: String,
    val version: String,
    val packageFormat: String,
    val architectures: String,
    val launcherFileName: String,
    val launcherMimeType: String,
    val launcherFileContent: String,
    val cliOrNotes: String,
    val launchUrl: String = ASTRIX_WEB_APP_URL,
)

object AstrixDownloadCatalog {
    val targets: List<AstrixDownloadTarget> = listOf(
        AstrixDownloadTarget(
            id = "android",
            osName = "Android",
            category = DownloadOsCategory.MOBILE,
            subtitle = "Native Jetpack Compose app",
            version = "v4.0.0",
            packageFormat = "APK / Play Bundle",
            architectures = "arm64-v8a • x86_64",
            launcherFileName = "ASTRIX-AI-Android-Release.txt",
            launcherMimeType = "text/plain",
            launcherFileContent = """
                ASTRIX AI for Android (v4.0.0)
                Package ID: com.aistudio.astrixai.vqrztn
                Status: Active on this device
                Web Companion URL: $ASTRIX_WEB_APP_URL
            """.trimIndent(),
            cliOrNotes = "Running natively on Android • Share link or companion web portal",
        ),
        AstrixDownloadTarget(
            id = "ios",
            osName = "iOS & iPadOS",
            category = DownloadOsCategory.MOBILE,
            subtitle = "Mobile Web App & Safari PWA",
            version = "v4.0.0",
            packageFormat = "iOS Web Clip (.mobileconfig / PWA)",
            architectures = "iPhone & iPad (Universal)",
            launcherFileName = "ASTRIX-AI-iOS-Launcher.html",
            launcherMimeType = "text/html",
            launcherFileContent = """
                <!DOCTYPE html>
                <html><head><meta charset="utf-8"><meta name="apple-mobile-web-app-capable" content="yes"><title>ASTRIX AI</title><meta http-equiv="refresh" content="0; url=$ASTRIX_WEB_APP_URL"></head>
                <body><p>Launching <a href="$ASTRIX_WEB_APP_URL">ASTRIX AI</a>...</p></body></html>
            """.trimIndent(),
            cliOrNotes = "Open in Safari and tap Share -> Add to Home Screen",
        ),
        AstrixDownloadTarget(
            id = "windows",
            osName = "Windows",
            category = DownloadOsCategory.DESKTOP,
            subtitle = "Windows 10 / 11 Desktop Client",
            version = "v4.0.0",
            packageFormat = ".url / PowerShell App Launcher",
            architectures = "x64 & ARM64",
            launcherFileName = "ASTRIX-AI-Windows.ps1",
            launcherMimeType = "text/plain",
            launcherFileContent = """
                # ASTRIX AI Desktop App Launcher for Windows 10/11
                Write-Host "Launching ASTRIX AI Desktop Workspace..." -ForegroundColor Magenta
                Start-Process "msedge.exe" "--app=$ASTRIX_WEB_APP_URL"
            """.trimIndent(),
            cliOrNotes = "powershell -Command \"Start-Process msedge '--app=$ASTRIX_WEB_APP_URL'\"",
        ),
        AstrixDownloadTarget(
            id = "macos",
            osName = "macOS",
            category = DownloadOsCategory.DESKTOP,
            subtitle = "macOS 13+ Apple Silicon & Intel",
            version = "v4.0.0",
            packageFormat = ".command App Launcher",
            architectures = "Universal (arm64 + x86_64)",
            launcherFileName = "ASTRIX-AI-macOS.command",
            launcherMimeType = "text/plain",
            launcherFileContent = """
                #!/bin/bash
                # ASTRIX AI macOS Desktop Launcher (Apple Silicon & Intel)
                open "$ASTRIX_WEB_APP_URL"
            """.trimIndent(),
            cliOrNotes = "chmod +x ASTRIX-AI-macOS.command && open ASTRIX-AI-macOS.command",
        ),
        AstrixDownloadTarget(
            id = "linux",
            osName = "Linux",
            category = DownloadOsCategory.DESKTOP,
            subtitle = "Ubuntu, Debian, Fedora & Arch",
            version = "v4.0.0",
            packageFormat = ".desktop Entry",
            architectures = "x86_64 & aarch64",
            launcherFileName = "astrix-ai.desktop",
            launcherMimeType = "text/plain",
            launcherFileContent = """
                [Desktop Entry]
                Version=4.0
                Type=Application
                Name=ASTRIX AI
                Comment=One Intelligence. Infinite Possibilities.
                Exec=xdg-open $ASTRIX_WEB_APP_URL
                Terminal=false
                Categories=Development;Utility;
            """.trimIndent(),
            cliOrNotes = "xdg-open \"$ASTRIX_WEB_APP_URL\"",
        ),
    )
}

object DefaultAstrixCatalog {
    val models: List<AstrixModel> = listOf(
        AstrixModel(
            id = "astrix-flash",
            name = "ASTRIX Flash",
            modelIdentifier = "astrix-flash",
            backendModelId = "gemini-3.5-flash-lite",
            category = ModelCategory.ASTRIX_ORIGINAL.name,
            provider = ModelProvider.ASTRIX_CORE.name,
            description = "Ultra-low-latency model built for instant answers, summarization, and high-throughput workflows.",
            capabilities = listOf("Streaming", "Fast Chat", "JSON", "Low Cost"),
            contextWindow = 1_048_576L,
            maxOutputTokens = 8192L,
            inputCreditRate = 1L,
            outputCreditRate = 2L,
            status = ModelStatus.ACTIVE.name,
            version = "2.1.0",
            ownerId = "system",
        ),
        AstrixModel(
            id = "astrix-pro",
            name = "ASTRIX Pro",
            modelIdentifier = "astrix-pro",
            backendModelId = "gemini-4-hydrogen",
            category = ModelCategory.ASTRIX_ORIGINAL.name,
            provider = ModelProvider.ASTRIX_CORE.name,
            description = "Flagship balanced intelligence for architecture, writing, analysis, and multimodal reasoning.",
            capabilities = listOf("Streaming", "Multimodal", "Code", "Structured JSON"),
            contextWindow = 1_048_576L,
            maxOutputTokens = 16384L,
            inputCreditRate = 3L,
            outputCreditRate = 6L,
            status = ModelStatus.ACTIVE.name,
            version = "4.0.0",
            ownerId = "system",
        ),
        AstrixModel(
            id = "astrix-ultra",
            name = "ASTRIX Ultra",
            modelIdentifier = "astrix-ultra",
            backendModelId = "gemini-4-argon",
            category = ModelCategory.ASTRIX_ORIGINAL.name,
            provider = ModelProvider.ASTRIX_CORE.name,
            description = "Maximum-depth frontier intelligence for complex systems design, research synthesis, and heavy synthesis.",
            capabilities = listOf("Deep Synthesis", "STEM", "Architecture", "Long Context"),
            contextWindow = 2_000_000L,
            maxOutputTokens = 32768L,
            inputCreditRate = 8L,
            outputCreditRate = 16L,
            status = ModelStatus.ACTIVE.name,
            version = "4.0.0",
            ownerId = "system",
        ),
        AstrixModel(
            id = "astrix-reasoning",
            name = "ASTRIX Reasoning",
            modelIdentifier = "astrix-reasoning",
            backendModelId = "gemini-4-hydrogen",
            category = ModelCategory.ASTRIX_ORIGINAL.name,
            provider = ModelProvider.ASTRIX_CORE.name,
            description = "Step-by-step analytical reasoning engine tuned for formal logic, math proofs, and strategy.",
            capabilities = listOf("Chain Reasoning", "Math", "Verification", "Logic"),
            contextWindow = 1_048_576L,
            maxOutputTokens = 16384L,
            inputCreditRate = 5L,
            outputCreditRate = 12L,
            status = ModelStatus.ACTIVE.name,
            version = "3.2.0",
            ownerId = "system",
        ),
        AstrixModel(
            id = "astrix-code",
            name = "ASTRIX Code",
            modelIdentifier = "astrix-code",
            backendModelId = "gemini-4-hydrogen",
            category = ModelCategory.ASTRIX_ORIGINAL.name,
            provider = ModelProvider.ASTRIX_CORE.name,
            description = "Precision software engineering model optimized for Kotlin, TypeScript, Rust, SQL, and code review.",
            capabilities = listOf("Code Gen", "Refactoring", "Debugging", "API Design"),
            contextWindow = 1_048_576L,
            maxOutputTokens = 16384L,
            inputCreditRate = 4L,
            outputCreditRate = 8L,
            status = ModelStatus.ACTIVE.name,
            version = "3.5.0",
            ownerId = "system",
        ),
        AstrixModel(
            id = "astrix-vision",
            name = "ASTRIX Vision",
            modelIdentifier = "astrix-vision",
            backendModelId = "gemini-4-hydrogen",
            category = ModelCategory.ASTRIX_ORIGINAL.name,
            provider = ModelProvider.ASTRIX_CORE.name,
            description = "Multimodal visual intelligence for UI screenshots, diagrams, documents, and image analysis.",
            capabilities = listOf("Vision", "UI Analysis", "OCR", "Diagrams"),
            contextWindow = 1_048_576L,
            maxOutputTokens = 8192L,
            inputCreditRate = 4L,
            outputCreditRate = 8L,
            status = ModelStatus.ACTIVE.name,
            version = "2.4.0",
            ownerId = "system",
        ),
    )
}
