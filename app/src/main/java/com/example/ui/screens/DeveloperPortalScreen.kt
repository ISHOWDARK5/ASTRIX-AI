package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ApiKeyRecord
import com.example.data.model.ApiKeyStatus
import com.example.data.model.ApiUsageRecord
import com.example.data.model.AstrixModel
import com.example.data.model.UiState
import com.example.data.model.WebhookDeliveryRecord
import com.example.data.model.WebhookEndpointRecord
import com.example.ui.components.WebhooksTab
import com.example.ui.theme.AstrixTheme
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DeveloperPortalScreen(
    apiKeysState: UiState<List<ApiKeyRecord>>,
    apiUsageState: UiState<List<ApiUsageRecord>>,
    webhooksState: UiState<List<WebhookEndpointRecord>>,
    webhookDeliveriesState: UiState<List<WebhookDeliveryRecord>>,
    models: List<AstrixModel>,
    remainingCredits: Long,
    newlyGeneratedKey: String?,
    newlyGeneratedWebhookSecret: String?,
    gatewayResponseJson: String?,
    isRunningGateway: Boolean,
    isTestingWebhook: Boolean,
    lastWebhookTestResult: WebhookDeliveryRecord?,
    showMenuButton: Boolean,
    onOpenDrawer: () -> Unit,
    onGenerateApiKey: (String, Long, Long) -> Unit,
    onDismissGeneratedKey: () -> Unit,
    onDismissGeneratedWebhookSecret: () -> Unit,
    onRevokeApiKey: (String) -> Unit,
    onDeleteApiKey: (String) -> Unit,
    onRunGatewayTest: (String, String, String, String) -> Unit,
    onCreateWebhook: (String, String, List<String>) -> Unit,
    onToggleWebhookStatus: (WebhookEndpointRecord) -> Unit,
    onUpdateWebhookEvents: (WebhookEndpointRecord, List<String>) -> Unit,
    onDeleteWebhook: (String) -> Unit,
    onTestWebhookDelivery: (WebhookEndpointRecord, String, String, String?) -> Unit,
) {
    val colors = AstrixTheme.colors
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateKeyDialog by remember { mutableStateOf(false) }

    val keys = (apiKeysState as? UiState.Success)?.data.orEmpty()
    val usage = (apiUsageState as? UiState.Success)?.data.orEmpty()
    val webhooksList = (webhooksState as? UiState.Success)?.data.orEmpty()
    val deliveriesList = (webhookDeliveriesState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Surface(color = colors.sidebar, border = BorderStroke(1.dp, colors.border)) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (showMenuButton) {
                            IconButton(onClick = onOpenDrawer) {
                                Icon(Icons.Rounded.Menu, contentDescription = "Open sidebar", tint = colors.textPrimary)
                            }
                        }
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            Text("Developer Portal", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text("API Keys, Gateway Simulator & Telemetry", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                    Button(
                        onClick = { showCreateKeyDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("generate_api_key_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Key")
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = colors.sidebar,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Overview") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Keys") })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Gateway") })
                    Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Webhooks") })
                    Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Docs") })
                }
            }
        }

        when (selectedTab) {
            0 -> DeveloperOverviewTab(
                keys = keys,
                usage = usage,
                remainingCredits = remainingCredits,
            )
            1 -> ApiKeysTab(
                keys = keys,
                onCreateKey = { showCreateKeyDialog = true },
                onRevoke = onRevokeApiKey,
                onDelete = onDeleteApiKey,
            )
            2 -> GatewayPlaygroundTab(
                models = models,
                gatewayResponseJson = gatewayResponseJson,
                isRunning = isRunningGateway,
                onRun = onRunGatewayTest,
            )
            3 -> WebhooksTab(
                webhooks = webhooksList,
                deliveries = deliveriesList,
                isTestingWebhook = isTestingWebhook,
                lastTestResult = lastWebhookTestResult,
                onCreateWebhook = onCreateWebhook,
                onToggleStatus = onToggleWebhookStatus,
                onUpdateEvents = onUpdateWebhookEvents,
                onDeleteWebhook = onDeleteWebhook,
                onTestDelivery = onTestWebhookDelivery,
            )
            4 -> ApiDocsTab()
        }
    }

    if (showCreateKeyDialog) {
        CreateApiKeyDialog(
            onDismiss = { showCreateKeyDialog = false },
            onCreate = { name, rpm, cap ->
                onGenerateApiKey(name, rpm, cap)
                showCreateKeyDialog = false
            },
        )
    }

    if (!newlyGeneratedKey.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = onDismissGeneratedKey,
            containerColor = colors.card,
            title = { Text("Save Your ASTRIX API Key", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Copy this secret key now. For your security, ASTRIX AI stores only a SHA-256 hash and will never display this plaintext key again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warning,
                    )
                    Surface(
                        color = colors.codeBackground,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = newlyGeneratedKey,
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(newlyGeneratedKey))
                        onDismissGeneratedKey()
                    }
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy & Close")
                }
            },
        )
    }

    if (!newlyGeneratedWebhookSecret.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = onDismissGeneratedWebhookSecret,
            containerColor = colors.card,
            title = { Text("Save Webhook Signing Secret", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Use this whsec_ secret to verify X-Astrix-Signature HMAC-SHA256 headers on your server. Only a SHA-256 hash is stored in cloud metadata.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warning,
                    )
                    Surface(
                        color = colors.codeBackground,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = newlyGeneratedWebhookSecret,
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(newlyGeneratedWebhookSecret))
                        onDismissGeneratedWebhookSecret()
                    }
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Secret")
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeveloperOverviewTab(
    keys: List<ApiKeyRecord>,
    usage: List<ApiUsageRecord>,
    remainingCredits: Long,
) {
    val colors = AstrixTheme.colors
    val primary = MaterialTheme.colorScheme.primary
    val totalRequests = keys.sumOf { it.requestCount }
    val totalTokens = usage.sumOf { it.inputTokens + it.outputTokens }
    val activeKeys = keys.count { it.parsedStatus == ApiKeyStatus.ACTIVE }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                MetricTile("Total Requests", totalRequests.toString(), Modifier.weight(1f))
                MetricTile("Tokens Consumed", totalTokens.toString(), Modifier.weight(1f))
                MetricTile("Remaining Credits", "$remainingCredits", Modifier.weight(1f))
                MetricTile("Active Keys", activeKeys.toString(), Modifier.weight(1f))
            }
        }

        item {
            val byModel = remember(usage) {
                usage.groupBy { it.modelId }
                    .mapValues { entry -> entry.value.sumOf { it.creditsUsed.coerceAtLeast(1L) } }
                    .toList()
                    .sortedByDescending { it.second }
                    .take(5)
            }
            Surface(
                color = colors.card,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("API Credit Usage by Model", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    if (byModel.isEmpty()) {
                        Text(
                            "Run a request in the Gateway tab to see live per-model telemetry.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    } else {
                        val maxVal = byModel.maxOf { it.second }.coerceAtLeast(1L).toFloat()
                        Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                            val count = byModel.size
                            val barWidth = (size.width / (count * 2f)).coerceAtMost(48.dp.toPx())
                            val gap = (size.width - barWidth * count) / (count + 1)
                            byModel.forEachIndexed { idx, (_, value) ->
                                val ratio = value / maxVal
                                val barH = (size.height * 0.85f) * ratio.coerceAtLeast(0.08f)
                                val x = gap + idx * (barWidth + gap)
                                drawRoundRect(
                                    color = primary,
                                    topLeft = Offset(x, size.height - barH),
                                    size = Size(barWidth, barH),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        byModel.forEach { (model, cr) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(model, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                                Text("$cr cr", style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Recent API Requests", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        }
        if (usage.isEmpty()) {
            item {
                Text("No API requests logged yet.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
        } else {
            items(usage.take(20), key = { it.id }) { item ->
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.endpoint} • ${item.modelId}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                            Text(
                                text = "Key: ${item.apiKeyName} • ${item.inputTokens + item.outputTokens} tok • ${item.latencyMs}ms",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Surface(
                            color = if (item.requestStatus.startsWith("200")) colors.success.copy(alpha = 0.15f) else MaterialTheme.colorScheme.error.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = "${item.requestStatus} (${item.creditsUsed} cr)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.requestStatus.startsWith("200")) colors.success else MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = AstrixTheme.colors
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
        }
    }
}

@Composable
private fun ApiKeysTab(
    keys: List<ApiKeyRecord>,
    onCreateKey: () -> Unit,
    onRevoke: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = AstrixTheme.colors
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (keys.isEmpty()) {
            item {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Text("No API keys created", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text("Generate an astrix_live_ key to call the ASTRIX API Gateway.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        Button(onClick = onCreateKey) { Text("Generate Key") }
                    }
                }
            }
        } else {
            items(keys, key = { it.id }) { key ->
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(key.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(key.keyPrefix, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Surface(
                                color = if (key.parsedStatus == ApiKeyStatus.ACTIVE) colors.success.copy(alpha = 0.15f) else MaterialTheme.colorScheme.error.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = key.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (key.parsedStatus == ApiKeyStatus.ACTIVE) colors.success else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Text(
                            text = "Requests: ${key.requestCount} • Credits used: ${key.creditsUsed} • Limit: ${key.rateLimitRpm} RPM / ${key.monthlyCreditLimit} cr",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (key.parsedStatus == ApiKeyStatus.ACTIVE) {
                                OutlinedButton(onClick = { onRevoke(key.id) }) {
                                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Revoke")
                                }
                            }
                            OutlinedButton(onClick = { onDelete(key.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GatewayPlaygroundTab(
    models: List<AstrixModel>,
    gatewayResponseJson: String?,
    isRunning: Boolean,
    onRun: (String, String, String, String) -> Unit,
) {
    val colors = AstrixTheme.colors
    val endpoints = listOf(
        "POST /api/v1/chat/completions",
        "GET /api/v1/models",
        "GET /api/v1/credits",
        "GET /api/v1/usage",
        "GET /api/v1/keys",
    )
    var selectedEndpoint by remember { mutableStateOf(endpoints.first()) }
    var bearerKey by remember { mutableStateOf("") }
    var selectedModelId by remember { mutableStateOf(models.firstOrNull()?.modelIdentifier ?: "astrix-flash") }
    var prompt by remember { mutableStateOf("Hello ASTRIX AI. Give me a 2-sentence architecture tip.") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Text("Interactive API Gateway Executor", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(
                "Validates your astrix_live_ key hash against Firestore, enforces RPM & credit caps, routes to the real model, and returns JSON.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                endpoints.forEach { ep ->
                    FilterChip(
                        selected = selectedEndpoint == ep,
                        onClick = { selectedEndpoint = ep },
                        label = { Text(ep, fontFamily = MonoFontFamily) },
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = bearerKey,
                onValueChange = { bearerKey = it },
                label = { Text("Authorization Bearer Key (astrix_live_...)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("gateway_key_input"),
            )
        }
        if (selectedEndpoint == "POST /api/v1/chat/completions") {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    models.forEach { m ->
                        FilterChip(
                            selected = selectedModelId == m.modelIdentifier,
                            onClick = { selectedModelId = m.modelIdentifier },
                            label = { Text(m.modelIdentifier) },
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Message Content") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Button(
                onClick = { onRun(selectedEndpoint, bearerKey, selectedModelId, prompt) },
                enabled = !isRunning && bearerKey.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("gateway_execute_button"),
            ) {
                if (isRunning) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Executing...")
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Execute Request")
                }
            }
        }
        if (!gatewayResponseJson.isNullOrBlank()) {
            item {
                Surface(
                    color = colors.codeBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = gatewayResponseJson,
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ApiDocsTab() {
    val colors = AstrixTheme.colors
    val docSnippet = """
# Authentication
Authorization: Bearer astrix_live_YOUR_KEY

# Endpoints
POST /api/v1/chat/completions
GET  /api/v1/models
GET  /api/v1/credits
GET  /api/v1/usage
GET  /api/v1/keys

# Example Request
curl -X POST https://api.astrix.ai/api/v1/chat/completions \
  -H "Authorization: Bearer astrix_live_..." \
  -H "Content-Type: application/json" \
  -d '{
    "model": "astrix-flash",
    "messages": [{"role": "user", "content": "Hello ASTRIX AI"}]
  }'

# Error Codes
401 invalid_api_key / revoked_api_key
402 insufficient_credits / key_limit_exceeded
429 rate_limit_exceeded (RPM window)
400 invalid_request
500 inference_error
""".trimIndent()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Text("ASTRIX API v1 Reference", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
        }
        item {
            Surface(
                color = colors.codeBackground,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = docSnippet,
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
    }
}

@Composable
private fun CreateApiKeyDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Long, Long) -> Unit,
) {
    val colors = AstrixTheme.colors
    var name by remember { mutableStateOf("") }
    var rpm by remember { mutableStateOf("60") }
    var monthlyLimit by remember { mutableStateOf("25000") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("Generate API Key", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Key Name (e.g. Mobile Prod)") }, singleLine = true)
                OutlinedTextField(value = rpm, onValueChange = { rpm = it.filter(Char::isDigit) }, label = { Text("Rate Limit (RPM)") }, singleLine = true)
                OutlinedTextField(value = monthlyLimit, onValueChange = { monthlyLimit = it.filter(Char::isDigit) }, label = { Text("Monthly Credit Limit") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onCreate(
                        name.trim(),
                        rpm.toLongOrNull() ?: 60L,
                        monthlyLimit.toLongOrNull() ?: 25000L,
                    )
                },
            ) {
                Text("Generate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
