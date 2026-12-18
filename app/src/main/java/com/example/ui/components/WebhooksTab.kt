package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Webhook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AstrixWebhookEvents
import com.example.data.model.DeliveryStatus
import com.example.data.model.WebhookDeliveryRecord
import com.example.data.model.WebhookEndpointRecord
import com.example.data.model.WebhookStatus
import com.example.ui.theme.AstrixTheme
import com.example.ui.theme.MonoFontFamily
import com.example.util.CryptoUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebhooksTab(
    webhooks: List<WebhookEndpointRecord>,
    deliveries: List<WebhookDeliveryRecord>,
    isTestingWebhook: Boolean,
    lastTestResult: WebhookDeliveryRecord?,
    onCreateWebhook: (String, String, List<String>) -> Unit,
    onToggleStatus: (WebhookEndpointRecord) -> Unit,
    onUpdateEvents: (WebhookEndpointRecord, List<String>) -> Unit,
    onDeleteWebhook: (String) -> Unit,
    onTestDelivery: (WebhookEndpointRecord, String, String, String?) -> Unit,
) {
    val colors = AstrixTheme.colors
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingEventsHook by remember { mutableStateOf<WebhookEndpointRecord?>(null) }
    var testingHook by remember { mutableStateOf<WebhookEndpointRecord?>(null) }

    // Interactive Signature Verifier State
    var verifierSecret by remember { mutableStateOf("") }
    var verifierPayload by remember { mutableStateOf(lastTestResult?.payloadPreview ?: "{\"event\":\"webhook.test\",\"ok\":true}") }
    var verifierSignature by remember { mutableStateOf(lastTestResult?.signatureHeader.orEmpty()) }
    val verifierValid = remember(verifierSecret, verifierPayload, verifierSignature) {
        if (verifierSecret.isBlank() || verifierSignature.isBlank()) null
        else CryptoUtils.verifyWebhookSignature(verifierSecret, verifierPayload, verifierSignature)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Webhook Endpoints", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Text("Signed HTTP POST notifications with X-Astrix-Signature (HMAC-SHA256)", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("register_webhook_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Register")
                }
            }
        }

        if (webhooks.isEmpty()) {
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
                        Icon(Icons.Rounded.Webhook, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Text("No webhook endpoints registered", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(
                            "Register an HTTPS endpoint to receive real-time signed events for credits, API usage, chat completions, and deployments.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Button(onClick = { showCreateDialog = true }) { Text("Add Webhook Endpoint") }
                    }
                }
            }
        } else {
            items(webhooks, key = { it.id }) { hook ->
                val isActive = hook.parsedStatus == WebhookStatus.ACTIVE
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(hook.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(hook.url, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Surface(
                                color = if (isActive) colors.success.copy(alpha = 0.15f) else colors.warning.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = hook.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isActive) colors.success else colors.warning,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Text(
                            text = "Signing Secret: ${hook.secretPrefix} • Deliveries: ${hook.deliveryCount} • Failures: ${hook.failureCount}" +
                                (hook.lastDeliveryStatus?.let { " • Last: $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            hook.events.forEach { ev ->
                                Surface(
                                    color = colors.cardElevated,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                ) {
                                    Text(
                                        text = ev,
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Button(
                                onClick = { testingHook = hook },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("test_webhook_${hook.id}"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Test Delivery")
                            }
                            OutlinedButton(
                                onClick = { editingEventsHook = hook },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Events")
                            }
                            OutlinedButton(
                                onClick = { onToggleStatus(hook) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(if (isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isActive) "Pause" else "Resume")
                            }
                            OutlinedButton(
                                onClick = { onDeleteWebhook(hook.id) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }

        // Signature Verification Inspector
        item {
            Surface(
                color = colors.card,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("HMAC-SHA256 Signature Verifier", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary)
                    }
                    Text(
                        "Verify incoming X-Astrix-Signature (t=<epoch>,v1=<hmac_sha256>) headers against the raw JSON body and whsec_ secret.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    OutlinedTextField(
                        value = verifierSecret,
                        onValueChange = { verifierSecret = it },
                        label = { Text("Signing Secret (whsec_...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = verifierSignature,
                        onValueChange = { verifierSignature = it },
                        label = { Text("X-Astrix-Signature Header") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = verifierPayload,
                        onValueChange = { verifierPayload = it },
                        label = { Text("Raw JSON Payload") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (verifierValid != null) {
                        Surface(
                            color = if (verifierValid) colors.success.copy(alpha = 0.14f) else MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (verifierValid) colors.success else MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (verifierValid) colors.success else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (verifierValid) "SIGNATURE VALID (HMAC-SHA256 constant-time match)" else "SIGNATURE MISMATCH",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (verifierValid) colors.success else MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Webhook Delivery Logs", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        }
        if (deliveries.isEmpty()) {
            item {
                Text("No webhook deliveries recorded yet. Tap Test Delivery on any registered endpoint.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
        } else {
            items(deliveries.take(30), key = { it.id }) { log ->
                val ok = log.parsedDeliveryStatus == DeliveryStatus.DELIVERED
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${log.eventType} -> ${log.webhookName}", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            Surface(
                                color = if (ok) colors.success.copy(alpha = 0.15f) else MaterialTheme.colorScheme.error.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = "${log.deliveryStatus} (${log.httpStatus}) • ${log.latencyMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ok) colors.success else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Text(
                            text = "X-Astrix-Signature: ${log.signatureHeader}" + if (log.signatureVerified) " [Verified]" else "",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Surface(
                            color = colors.codeBackground,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = log.payloadPreview,
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                        if (!log.responseSummary.isNullOrBlank()) {
                            Text("Response: ${log.responseSummary}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        WebhookEndpointDialog(
            title = "Register Webhook Endpoint",
            initialName = "",
            initialUrl = "https://",
            initialEvents = setOf("credits.low_balance", "webhook.test"),
            urlEditable = true,
            onDismiss = { showCreateDialog = false },
            onSave = { name, url, selectedEvents ->
                onCreateWebhook(name, url, selectedEvents)
                showCreateDialog = false
            },
        )
    }

    editingEventsHook?.let { hook ->
        WebhookEndpointDialog(
            title = "Edit Subscriptions: ${hook.name}",
            initialName = hook.name,
            initialUrl = hook.url,
            initialEvents = hook.events.toSet(),
            urlEditable = false,
            onDismiss = { editingEventsHook = null },
            onSave = { _, _, selectedEvents ->
                onUpdateEvents(hook, selectedEvents)
                editingEventsHook = null
            },
        )
    }

    testingHook?.let { hook ->
        TestWebhookDialog(
            webhook = hook,
            isTesting = isTestingWebhook,
            onDismiss = { testingHook = null },
            onSendTest = { ev, payload, overrideSecret ->
                onTestDelivery(hook, ev, payload, overrideSecret)
                testingHook = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WebhookEndpointDialog(
    title: String,
    initialName: String,
    initialUrl: String,
    initialEvents: Set<String>,
    urlEditable: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>) -> Unit,
) {
    val colors = AstrixTheme.colors
    var name by remember { mutableStateOf(initialName) }
    var url by remember { mutableStateOf(initialUrl) }
    var selectedEvents by remember { mutableStateOf(initialEvents) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text(title, color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (urlEditable) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Endpoint Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("webhook_name_input"),
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Payload URL (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("webhook_url_input"),
                    )
                }
                Text("Subscribed Events", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AstrixWebhookEvents.allEvents.forEach { ev ->
                        val checked = selectedEvents.contains(ev)
                        FilterChip(
                            selected = checked,
                            onClick = {
                                selectedEvents = if (checked && selectedEvents.size > 1) {
                                    selectedEvents - ev
                                } else {
                                    selectedEvents + ev
                                }
                            },
                            label = { Text(ev, fontFamily = MonoFontFamily) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = (!urlEditable || (name.isNotBlank() && (url.startsWith("https://") || url.startsWith("http://")))) && selectedEvents.isNotEmpty(),
                onClick = { onSave(name.trim(), url.trim(), selectedEvents.toList()) },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun TestWebhookDialog(
    webhook: WebhookEndpointRecord,
    isTesting: Boolean,
    onDismiss: () -> Unit,
    onSendTest: (String, String, String?) -> Unit,
) {
    val colors = AstrixTheme.colors
    var selectedEvent by remember { mutableStateOf(webhook.events.firstOrNull() ?: "webhook.test") }
    var payloadJson by remember {
        mutableStateOf("{\n  \"test\": true,\n  \"balance\": 180,\n  \"threshold\": 200\n}")
    }
    var overrideSecret by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("Test Webhook Delivery", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Target: ${webhook.url}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AstrixWebhookEvents.allEvents.forEach { ev ->
                        FilterChip(
                            selected = selectedEvent == ev,
                            onClick = { selectedEvent = ev },
                            label = { Text(ev, fontFamily = MonoFontFamily) },
                        )
                    }
                }
                OutlinedTextField(
                    value = payloadJson,
                    onValueChange = { payloadJson = it },
                    label = { Text("Event Data JSON") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = overrideSecret,
                    onValueChange = { overrideSecret = it },
                    label = { Text("Override Signing Secret (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isTesting,
                onClick = { onSendTest(selectedEvent, payloadJson, overrideSecret.takeIf { it.isNotBlank() }) },
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text("Send Signed POST")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
