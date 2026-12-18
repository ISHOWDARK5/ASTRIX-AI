package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AstrixModel
import com.example.data.model.CreditAlertRecord
import com.example.data.model.CreditTransaction
import com.example.data.model.CreditWallet
import com.example.data.model.PlatformConfig
import com.example.data.model.Project
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.DownloadAppsSection
import com.example.ui.theme.AstrixTheme
import com.example.ui.theme.MonoFontFamily

@Composable
fun CreditsUsageScreen(
    walletState: UiState<CreditWallet?>,
    transactionsState: UiState<List<CreditTransaction>>,
    alertsState: UiState<List<CreditAlertRecord>>,
    lowBalanceThreshold: Long,
    models: List<AstrixModel>,
    platformConfig: PlatformConfig,
    showMenuButton: Boolean,
    onOpenDrawer: () -> Unit,
    onAcknowledgeAlert: (String) -> Unit,
    onMarkAlertOpenedInMail: (String) -> Unit,
    onOpenAlertSettings: () -> Unit,
) {
    val colors = AstrixTheme.colors
    val context = LocalContext.current
    val wallet = (walletState as? UiState.Success)?.data
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()
    val alerts = (alertsState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Surface(color = colors.sidebar, border = BorderStroke(1.dp, colors.border)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showMenuButton) {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Rounded.Menu, contentDescription = "Open sidebar", tint = colors.textPrimary)
                    }
                }
                Column(modifier = Modifier.padding(start = 6.dp)) {
                    Text("Usage & Independent Credits", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    Text("Atomic wallet ledger & model credit rates", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("ASTRIX Credit Wallet", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        }
                        Text(
                            text = "${wallet?.balance ?: 0} Credits",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Granted: ${wallet?.totalGranted ?: 0}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            Text("Consumed: ${wallet?.totalConsumed ?: 0}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
            }

            item {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Credit Packages & Free Tier", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary)
                        Text(platformConfig.packagesSummary, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        Text("Free welcome grant: ${platformConfig.freeWelcomeCredits} credits (admin-configurable)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            item {
                Text("Model Credit Rates (per 1K tokens)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
            items(models, key = { it.id }) { m ->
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
                        Column {
                            Text(m.name, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                            Text(m.modelIdentifier, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                        }
                        Text(
                            text = "In ${m.inputCreditRate} cr • Out ${m.outputCreditRate} cr",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            item {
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Automated Low-Balance Alerts", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary)
                            }
                            TextButton(onClick = onOpenAlertSettings) { Text("Configure") }
                        }
                        Text(
                            text = if (lowBalanceThreshold > 0L) {
                                "Active threshold: $lowBalanceThreshold credits (triggers in-app banner & email notification)"
                            } else {
                                "Threshold alerts paused (0 credits)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        if (alerts.isNotEmpty()) {
                            alerts.take(5).forEach { alert ->
                                Surface(
                                    color = colors.cardElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(alert.subject, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary, modifier = Modifier.weight(1f))
                                            Text(alert.emailStatus, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = colors.warning)
                                        }
                                        Text(alert.message, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (alert.recipientEmail.isNotBlank()) {
                                                OutlinedButton(
                                                    onClick = {
                                                        val intent = Intent(
                                                            Intent.ACTION_SENDTO,
                                                            Uri.parse("mailto:${alert.recipientEmail}?subject=${Uri.encode(alert.subject)}&body=${Uri.encode(alert.message)}")
                                                        )
                                                        runCatching { context.startActivity(intent) }
                                                            .onSuccess { onMarkAlertOpenedInMail(alert.id) }
                                                            .onFailure { Toast.makeText(context, "No email client found.", Toast.LENGTH_SHORT).show() }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                ) {
                                                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Send in Mail App")
                                                }
                                            }
                                            if (!alert.acknowledged) {
                                                TextButton(onClick = { onAcknowledgeAlert(alert.id) }) { Text("Acknowledge") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Credit Transaction History", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
            if (transactions.isEmpty()) {
                item {
                    Text("No credit transactions recorded yet.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            } else {
                items(transactions, key = { it.id }) { tx ->
                    val isCredit = tx.amount >= 0L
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
                                Text(tx.description, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                Text(
                                    text = "${tx.transactionType} • Balance after: ${tx.balanceAfter} cr",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                )
                            }
                            Text(
                                text = if (isCredit) "+${tx.amount}" else "${tx.amount}",
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isCredit) colors.success else colors.warning,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectsScreen(
    projectsState: UiState<List<Project>>,
    models: List<AstrixModel>,
    showMenuButton: Boolean,
    onOpenDrawer: () -> Unit,
    onCreateProject: (String, String, String, String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onStartChatInProject: (Project) -> Unit,
) {
    val colors = AstrixTheme.colors
    var showCreateDialog by remember { mutableStateOf(false) }
    val projects = (projectsState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Surface(color = colors.sidebar, border = BorderStroke(1.dp, colors.border)) {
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
                        Text("Projects", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Text("Custom system prompts & default models", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                }
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("new_project_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (projects.isEmpty()) {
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
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                            Text("No workspace projects yet", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("Create a project to pin system instructions and a default ASTRIX model.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            Button(onClick = { showCreateDialog = true }) { Text("Create Project") }
                        }
                    }
                }
            } else {
                items(projects, key = { it.id }) { proj ->
                    Surface(
                        color = colors.card,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(proj.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            if (proj.description.isNotBlank()) {
                                Text(proj.description, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            Text(
                                text = "Default Model: ${proj.defaultModelId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onStartChatInProject(proj) }) {
                                    Text("Open Chat")
                                }
                                OutlinedButton(onClick = { onDeleteProject(proj.id) }) {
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

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var sysPrompt by remember { mutableStateOf("") }
        val defaultModel = models.firstOrNull()?.id ?: "astrix-pro"
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = colors.card,
            title = { Text("Create Project", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 2)
                    OutlinedTextField(value = sysPrompt, onValueChange = { sysPrompt = it }, label = { Text("System Prompt") }, minLines = 2, maxLines = 4)
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onCreateProject(name, desc, sysPrompt, defaultModel)
                        showCreateDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    profile: UserProfile?,
    isDarkTheme: Boolean,
    showMenuButton: Boolean,
    onOpenDrawer: () -> Unit,
    onToggleTheme: (Boolean) -> Unit,
    onSaveProfile: (String, String?, Boolean, Boolean) -> Unit,
    onSaveAlertSettings: (Long, Boolean, Boolean, String) -> Unit,
    onSendTestAlert: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    val colors = AstrixTheme.colors
    var username by remember(profile?.username) { mutableStateOf(profile?.username.orEmpty()) }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio.orEmpty()) }
    var notifications by remember(profile?.notificationsEnabled) { mutableStateOf(profile?.notificationsEnabled ?: true) }
    var thresholdText by remember(profile?.lowBalanceThreshold) { mutableStateOf((profile?.lowBalanceThreshold ?: 200L).toString()) }
    var emailAlerts by remember(profile?.emailAlertsEnabled) { mutableStateOf(profile?.emailAlertsEnabled ?: true) }
    var inAppAlerts by remember(profile?.inAppAlertsEnabled) { mutableStateOf(profile?.inAppAlertsEnabled ?: true) }
    var alertEmail by remember(profile?.effectiveAlertEmail) { mutableStateOf(profile?.effectiveAlertEmail.orEmpty()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Surface(color = colors.sidebar, border = BorderStroke(1.dp, colors.border)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showMenuButton) {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Rounded.Menu, contentDescription = "Open sidebar", tint = colors.textPrimary)
                    }
                }
                Column(modifier = Modifier.padding(start = 6.dp)) {
                    Text("Settings & Account", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    Text(profile?.email ?: "", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Profile & Role", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(
                            text = "Role: ${profile?.role ?: "USER"} • Status: ${profile?.status ?: "ACTIVE"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Display Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it },
                            label = { Text("Bio / Team") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = { onSaveProfile(username, bio.takeIf { it.isNotBlank() }, notifications, isDarkTheme) },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Save Profile")
                        }
                    }
                }
            }

            item {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Appearance & Notifications", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("Dark Theme", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                                Text("Default obsidian aesthetic", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            Switch(
                                checked = isDarkTheme,
                                onCheckedChange = onToggleTheme,
                                modifier = Modifier.testTag("settings_theme_switch"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("Usage Alerts", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                                Text("Low-credit & API quota alerts", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            Switch(
                                checked = notifications,
                                onCheckedChange = {
                                    notifications = it
                                    onSaveProfile(username, bio.takeIf { b -> b.isNotBlank() }, it, isDarkTheme)
                                },
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Automated Low-Balance Alert System", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text("Trigger banners and email alerts when credits fall below your limit", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                        }

                        OutlinedTextField(
                            value = thresholdText,
                            onValueChange = { thresholdText = it.filter(Char::isDigit) },
                            label = { Text("Low-Balance Threshold (Credits)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("low_balance_threshold_input"),
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(100L, 250L, 500L, 1000L).forEach { preset ->
                                FilterChip(
                                    selected = thresholdText.toLongOrNull() == preset,
                                    onClick = { thresholdText = preset.toString() },
                                    label = { Text("$preset cr") },
                                )
                            }
                        }

                        OutlinedTextField(
                            value = alertEmail,
                            onValueChange = { alertEmail = it },
                            label = { Text("Notification Email Address") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("low_balance_email_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("In-App Warning Banners", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                                Text("Show persistent alert banner across workspace", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            Switch(
                                checked = inAppAlerts,
                                onCheckedChange = { inAppAlerts = it },
                                modifier = Modifier.testTag("in_app_alerts_switch"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Automated Email Notifications", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                                Text("Queue automated alert email on threshold breach", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            Switch(
                                checked = emailAlerts,
                                onCheckedChange = { emailAlerts = it },
                                modifier = Modifier.testTag("email_alerts_switch"),
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    onSaveAlertSettings(
                                        thresholdText.toLongOrNull() ?: 200L,
                                        emailAlerts,
                                        inAppAlerts,
                                        alertEmail,
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("save_alert_settings_button"),
                            ) {
                                Text("Save Alert Rules")
                            }
                            OutlinedButton(
                                onClick = onSendTestAlert,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.testTag("test_low_balance_alert_button"),
                            ) {
                                Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send Test Alert")
                            }
                        }
                    }
                }
            }

            item {
                DownloadAppsSection(
                    title = "Download ASTRIX AI Apps",
                    subtitle = "Install or launch ASTRIX AI on Android, iOS, Windows, macOS, and Linux.",
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Session & Privacy", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign Out")
                        }
                        Button(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Delete Account Data")
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.card,
            title = { Text("Delete Account Data?", color = colors.textPrimary) },
            text = {
                Text(
                    "This removes your conversations, projects, API keys, and profile from ASTRIX AI and signs you out.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                ) {
                    Text("Delete & Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
