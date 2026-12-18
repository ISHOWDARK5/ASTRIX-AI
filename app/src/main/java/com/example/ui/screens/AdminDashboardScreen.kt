package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatus
import com.example.data.model.AstrixModel
import com.example.data.model.AuditLog
import com.example.data.model.CreditWallet
import com.example.data.model.ModelStatus
import com.example.data.model.PlatformConfig
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.theme.AstrixTheme
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    currentUserProfile: UserProfile?,
    usersState: UiState<List<UserProfile>>,
    walletsState: UiState<List<CreditWallet>>,
    models: List<AstrixModel>,
    auditLogsState: UiState<List<AuditLog>>,
    platformConfig: PlatformConfig,
    showMenuButton: Boolean,
    onOpenDrawer: () -> Unit,
    onAllocateOrRefundCredits: (String, Long, Boolean, String) -> Unit,
    onUpdateUserRoleAndStatus: (UserProfile, UserRole, AccountStatus) -> Unit,
    onSaveModel: (AstrixModel) -> Unit,
    onSyncDefaultModels: () -> Unit,
    onUpdatePlatformConfig: (Long, Long, Boolean, String) -> Unit,
) {
    val colors = AstrixTheme.colors
    var selectedTab by remember { mutableIntStateOf(0) }
    var creditTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var editingModel by remember { mutableStateOf<AstrixModel?>(null) }

    if (currentUserProfile?.isAdminUser != true) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text("Administrator Authorization Required", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            Text("This panel is restricted to verified ADMIN and SUPER_ADMIN roles.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        return
    }

    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val wallets = (walletsState as? UiState.Success)?.data.orEmpty()
    val auditLogs = (auditLogsState as? UiState.Success)?.data.orEmpty()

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
                            Text("Admin Control Center", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text("RBAC • Credit Economy • Model Pricing", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                    OutlinedButton(onClick = onSyncDefaultModels) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sync")
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = colors.sidebar,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Overview") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Users") })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Models") })
                    Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Platform") })
                }
            }
        }

        when (selectedTab) {
            0 -> {
                val activeUsers = users.count { it.parsedStatus == AccountStatus.ACTIVE }
                val totalConsumed = wallets.sumOf { it.totalConsumed }
                val totalCirculating = wallets.sumOf { it.balance }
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
                            AdminStatCard("Total Users", users.size.toString(), Modifier.weight(1f))
                            AdminStatCard("Active Users", activeUsers.toString(), Modifier.weight(1f))
                            AdminStatCard("Credits Consumed", totalConsumed.toString(), Modifier.weight(1f))
                            AdminStatCard("Circulating Cr", totalCirculating.toString(), Modifier.weight(1f))
                        }
                    }
                    item {
                        Text("Security & Credit Audit Logs", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    }
                    if (auditLogs.isEmpty()) {
                        item { Text("No audit events yet.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary) }
                    } else {
                        items(auditLogs, key = { it.id }) { log ->
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("${log.action} • ${log.actorEmail}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(log.details, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                val walletByUid = remember(wallets) { wallets.associateBy { it.userId } }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(users, key = { it.userId }) { user ->
                        val wallet = walletByUid[user.userId]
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
                                        Text(user.username, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                        Text(user.email, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                    }
                                    Text(
                                        text = "${wallet?.balance ?: 0} cr",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    UserRole.entries.forEach { role ->
                                        FilterChip(
                                            selected = user.parsedRole == role,
                                            onClick = { onUpdateUserRoleAndStatus(user, role, user.parsedStatus) },
                                            label = { Text(role.name) },
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { creditTargetUser = user },
                                        modifier = Modifier.testTag("admin_credits_button_${user.userId}"),
                                    ) {
                                        Text("Credits / Refund")
                                    }
                                    val nextStatus = if (user.parsedStatus == AccountStatus.ACTIVE) AccountStatus.SUSPENDED else AccountStatus.ACTIVE
                                    OutlinedButton(onClick = { onUpdateUserRoleAndStatus(user, user.parsedRole, nextStatus) }) {
                                        Text(if (user.parsedStatus == AccountStatus.ACTIVE) "Suspend" else "Activate")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(models, key = { it.id }) { model ->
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
                                        Text(model.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                        Text("${model.modelIdentifier} -> ${model.backendModelId}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                                    }
                                    Text("${model.inputCreditRate}/${model.outputCreditRate} cr/1K", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { editingModel = model }) {
                                        Text("Edit Pricing & Status")
                                    }
                                    val toggledStatus = if (model.parsedStatus == ModelStatus.ACTIVE) ModelStatus.DISABLED else ModelStatus.ACTIVE
                                    OutlinedButton(onClick = { onSaveModel(model.copy(status = toggledStatus.name)) }) {
                                        Text(if (model.parsedStatus == ModelStatus.ACTIVE) "Disable" else "Enable")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                var welcomeCredits by remember(platformConfig.freeWelcomeCredits) { mutableStateOf(platformConfig.freeWelcomeCredits.toString()) }
                var defaultRpm by remember(platformConfig.defaultRateLimitRpm) { mutableStateOf(platformConfig.defaultRateLimitRpm.toString()) }
                var maintenance by remember(platformConfig.maintenanceMode) { mutableStateOf(platformConfig.maintenanceMode) }
                var packagesSummary by remember(platformConfig.packagesSummary) { mutableStateOf(platformConfig.packagesSummary) }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                Text("Global Economy & Rate Limits", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                OutlinedTextField(
                                    value = welcomeCredits,
                                    onValueChange = { welcomeCredits = it.filter(Char::isDigit) },
                                    label = { Text("Free Welcome Credits") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = defaultRpm,
                                    onValueChange = { defaultRpm = it.filter(Char::isDigit) },
                                    label = { Text("Default API Rate Limit (RPM)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = packagesSummary,
                                    onValueChange = { packagesSummary = it },
                                    label = { Text("Credit Packages Summary") },
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Maintenance Mode", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                                    Switch(checked = maintenance, onCheckedChange = { maintenance = it })
                                }
                                Button(
                                    onClick = {
                                        onUpdatePlatformConfig(
                                            welcomeCredits.toLongOrNull() ?: 2500L,
                                            defaultRpm.toLongOrNull() ?: 60L,
                                            maintenance,
                                            packagesSummary,
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Save Platform Settings")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    creditTargetUser?.let { target ->
        var amountStr by remember { mutableStateOf("1000") }
        var reason by remember { mutableStateOf("") }
        var isRefund by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { creditTargetUser = null },
            containerColor = colors.card,
            title = { Text("Manage Credits • ${target.username}", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !isRefund, onClick = { isRefund = false }, label = { Text("Allocate Grant") })
                        FilterChip(selected = isRefund, onClick = { isRefund = true }, label = { Text("Process Refund") })
                    }
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter(Char::isDigit) },
                        label = { Text("Credit Amount") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason / Reference") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = (amountStr.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        onAllocateOrRefundCredits(
                            target.userId,
                            amountStr.toLongOrNull() ?: 0L,
                            isRefund,
                            reason,
                        )
                        creditTargetUser = null
                    },
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { creditTargetUser = null }) { Text("Cancel") }
            },
        )
    }

    editingModel?.let { model ->
        var inRate by remember { mutableStateOf(model.inputCreditRate.toString()) }
        var outRate by remember { mutableStateOf(model.outputCreditRate.toString()) }
        var backendId by remember { mutableStateOf(model.backendModelId) }
        var status by remember { mutableStateOf(model.parsedStatus) }

        AlertDialog(
            onDismissRequest = { editingModel = null },
            containerColor = colors.card,
            title = { Text("Edit ${model.name}", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = backendId, onValueChange = { backendId = it }, label = { Text("Backend Model ID") }, singleLine = true)
                    OutlinedTextField(value = inRate, onValueChange = { inRate = it.filter(Char::isDigit) }, label = { Text("Input Credits / 1K Tokens") }, singleLine = true)
                    OutlinedTextField(value = outRate, onValueChange = { outRate = it.filter(Char::isDigit) }, label = { Text("Output Credits / 1K Tokens") }, singleLine = true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ModelStatus.entries.forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.name) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveModel(
                            model.copy(
                                backendModelId = backendId.trim().ifBlank { model.backendModelId },
                                inputCreditRate = inRate.toLongOrNull() ?: model.inputCreditRate,
                                outputCreditRate = outRate.toLongOrNull() ?: model.outputCreditRate,
                                status = status.name,
                            )
                        )
                        editingModel = null
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingModel = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AdminStatCard(label: String, value: String, modifier: Modifier = Modifier) {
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
