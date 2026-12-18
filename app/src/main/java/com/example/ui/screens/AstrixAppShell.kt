package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.Conversation
import com.example.data.model.UiState
import com.example.ui.components.LowBalanceBanner
import com.example.ui.theme.AstrixTheme
import com.example.ui.viewmodel.AstrixViewModel
import kotlinx.coroutines.launch

enum class AstrixDestination(val label: String, val icon: ImageVector) {
    CHAT("AI Chat", Icons.Rounded.ChatBubbleOutline),
    PROJECTS("Projects", Icons.Rounded.Folder),
    MODELS("Models & Lab", Icons.Rounded.Hub),
    DEVELOPER("API & Developers", Icons.Rounded.Api),
    CREDITS("Usage & Credits", Icons.Rounded.AccountBalanceWallet),
    ADMIN("Admin Panel", Icons.Rounded.AdminPanelSettings),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

@Composable
fun AstrixAppShell(
    viewModel: AstrixViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
) {
    val colors = AstrixTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    var activeDestination by remember { mutableStateOf(AstrixDestination.CHAT) }
    var searchQuery by remember { mutableStateOf("") }
    var renamingConversation by remember { mutableStateOf<Conversation?>(null) }
    var renameText by remember { mutableStateOf("") }

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val walletState by viewModel.creditWallet.collectAsStateWithLifecycle()
    val transactionsState by viewModel.creditTransactions.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversations.collectAsStateWithLifecycle()
    val selectedConversationId by viewModel.selectedConversationId.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessages.collectAsStateWithLifecycle()
    val projectsState by viewModel.projects.collectAsStateWithLifecycle()
    val apiKeysState by viewModel.apiKeys.collectAsStateWithLifecycle()
    val apiUsageState by viewModel.apiUsage.collectAsStateWithLifecycle()
    val creditAlertsState by viewModel.creditAlerts.collectAsStateWithLifecycle()
    val webhooksState by viewModel.webhooks.collectAsStateWithLifecycle()
    val webhookDeliveriesState by viewModel.webhookDeliveries.collectAsStateWithLifecycle()
    val labJobsState by viewModel.modelLabJobs.collectAsStateWithLifecycle()
    val platformConfig by viewModel.platformConfig.collectAsStateWithLifecycle()
    val chatSession by viewModel.chatSession.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val newlyGeneratedKey by viewModel.newlyGeneratedApiKey.collectAsStateWithLifecycle()
    val newlyGeneratedWebhookSecret by viewModel.newlyGeneratedWebhookSecret.collectAsStateWithLifecycle()
    val gatewayResponseJson by viewModel.gatewayResponseJson.collectAsStateWithLifecycle()
    val isRunningGateway by viewModel.isRunningGateway.collectAsStateWithLifecycle()
    val isTestingWebhook by viewModel.isTestingWebhook.collectAsStateWithLifecycle()
    val lastWebhookTestResult by viewModel.lastWebhookTestResult.collectAsStateWithLifecycle()
    val lowBalanceBanner by viewModel.lowBalanceBanner.collectAsStateWithLifecycle()
    val modelTestOutput by viewModel.modelTestOutput.collectAsStateWithLifecycle()
    val adminUsersState by viewModel.adminUsers.collectAsStateWithLifecycle()
    val adminWalletsState by viewModel.adminWallets.collectAsStateWithLifecycle()
    val adminAuditLogsState by viewModel.adminAuditLogs.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val wallet = (walletState as? UiState.Success)?.data
    val conversations = (conversationsState as? UiState.Success)?.data.orEmpty()
    val activeConversation = conversations.firstOrNull { it.id == selectedConversationId }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    BackHandler(enabled = activeDestination != AstrixDestination.CHAT) {
        activeDestination = AstrixDestination.CHAT
    }

    val sidebarContent: @Composable (Boolean) -> Unit = { closeOnSelect ->
        AstrixSidebar(
            profileName = profile?.username ?: "ASTRIX Builder",
            profileRole = profile?.role ?: "USER",
            creditBalance = wallet?.balance,
            conversations = conversations,
            selectedConversationId = selectedConversationId,
            activeDestination = activeDestination,
            isAdmin = profile?.isAdminUser == true,
            searchQuery = searchQuery,
            onSearchChange = { searchQuery = it },
            onNewChat = {
                viewModel.startNewChat()
                activeDestination = AstrixDestination.CHAT
                if (closeOnSelect) scope.launch { drawerState.close() }
            },
            onSelectConversation = { conv ->
                viewModel.selectConversation(conv)
                activeDestination = AstrixDestination.CHAT
                if (closeOnSelect) scope.launch { drawerState.close() }
            },
            onRenameConversation = { conv ->
                renamingConversation = conv
                renameText = conv.title
            },
            onDeleteConversation = { conv ->
                viewModel.deleteConversation(conv.id)
            },
            onSelectDestination = { dest ->
                activeDestination = dest
                if (closeOnSelect) scope.launch { drawerState.close() }
            },
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val isWideScreen = maxWidth >= 840.dp

        val mainContent: @Composable (Boolean) -> Unit = { showMenuButton ->
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        lowBalanceBanner?.let { bannerState ->
                            LowBalanceBanner(
                                state = bannerState,
                                onOpenSettings = { activeDestination = AstrixDestination.SETTINGS },
                                onDismiss = { viewModel.dismissLowBalanceBanner() },
                                onMarkEmailSent = { alertId -> viewModel.markAlertOpenedInMail(alertId) },
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) {
                    when (activeDestination) {
                        AstrixDestination.CHAT -> ChatScreen(
                            activeConversation = activeConversation,
                            messagesState = activeMessagesState,
                            models = models,
                            chatSession = chatSession,
                            creditBalance = wallet?.balance,
                            showMenuButton = showMenuButton,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onNewChat = { viewModel.startNewChat() },
                            onSelectModel = { viewModel.selectModel(it) },
                            onSendMessage = { viewModel.sendMessage(it) },
                            onStopGeneration = { viewModel.stopGeneration() },
                            onRegenerateMessage = { viewModel.regenerateLastAssistantMessage(it) },
                            onEditAndResend = { msg, updated -> viewModel.editAndResendUserMessage(msg, updated) },
                            onSetAttachment = { viewModel.setAttachment(it) },
                            onDismissError = { viewModel.clearChatError() },
                            onOpenCredits = { activeDestination = AstrixDestination.CREDITS },
                            estimateCredits = { viewModel.estimatePromptCredits(it) },
                        )

                        AstrixDestination.PROJECTS -> ProjectsScreen(
                            projectsState = projectsState,
                            models = models,
                            showMenuButton = showMenuButton,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onCreateProject = { name, desc, sys, modelId ->
                                viewModel.createProject(name, desc, sys, modelId)
                            },
                            onDeleteProject = { viewModel.deleteProject(it) },
                            onStartChatInProject = { project ->
                                viewModel.startNewChat(projectId = project.id, modelId = project.defaultModelId)
                                activeDestination = AstrixDestination.CHAT
                            },
                        )

                        AstrixDestination.MODELS -> ModelsAndLabScreen(
                            models = models,
                            labJobsState = labJobsState,
                            modelTestOutput = modelTestOutput,
                            showMenuButton = showMenuButton,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onChatWithModel = { model ->
                                viewModel.startNewChat(modelId = model.id)
                                activeDestination = AstrixDestination.CHAT
                            },
                            onRegisterCustomModel = { model, token ->
                                viewModel.registerCustomModel(model, token, isCustomUserModel = true)
                            },
                            onTestModelConnection = { viewModel.testModelConnection(it) },
                            onCreateLabJob = { name, base, ver, dataset, samples, endpoint, notes ->
                                viewModel.createModelLabJob(name, base, ver, dataset, samples, endpoint, notes)
                            },
                            onAdvanceLabJob = { job, status -> viewModel.advanceModelLabJob(job, status) },
                        )

                        AstrixDestination.DEVELOPER -> DeveloperPortalScreen(
                            apiKeysState = apiKeysState,
                            apiUsageState = apiUsageState,
                            webhooksState = webhooksState,
                            webhookDeliveriesState = webhookDeliveriesState,
                            models = models,
                            remainingCredits = wallet?.balance ?: 0L,
                            newlyGeneratedKey = newlyGeneratedKey,
                            newlyGeneratedWebhookSecret = newlyGeneratedWebhookSecret,
                            gatewayResponseJson = gatewayResponseJson,
                            isRunningGateway = isRunningGateway,
                            isTestingWebhook = isTestingWebhook,
                            lastWebhookTestResult = lastWebhookTestResult,
                            showMenuButton = showMenuButton,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onGenerateApiKey = { name, rpm, cap ->
                                viewModel.generateApiKey(name, rpm, cap)
                            },
                            onDismissGeneratedKey = { viewModel.dismissNewlyGeneratedApiKey() },
                            onDismissGeneratedWebhookSecret = { viewModel.dismissNewlyGeneratedWebhookSecret() },
                            onRevokeApiKey = { viewModel.revokeApiKey(it) },
                            onDeleteApiKey = { viewModel.deleteApiKey(it) },
                            onRunGatewayTest = { ep, key, modelId, prompt ->
                                viewModel.runApiGatewayTest(ep, key, modelId, prompt)
                            },
                            onCreateWebhook = { name, url, events ->
                                viewModel.createWebhook(name, url, events)
                            },
                            onToggleWebhookStatus = { viewModel.toggleWebhookStatus(it) },
                            onUpdateWebhookEvents = { hook, events ->
                                viewModel.updateWebhookEvents(hook, events)
                            },
                            onDeleteWebhook = { viewModel.deleteWebhook(it) },
                            onTestWebhookDelivery = { hook, ev, payload, secret ->
                                viewModel.testWebhookDelivery(hook, ev, payload, secret)
                            },
                        )

                        AstrixDestination.CREDITS -> CreditsUsageScreen(
                            walletState = walletState,
                            transactionsState = transactionsState,
                            alertsState = creditAlertsState,
                            lowBalanceThreshold = profile?.lowBalanceThreshold ?: 200L,
                            models = models,
                            platformConfig = platformConfig,
                            showMenuButton = showMenuButton,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onAcknowledgeAlert = { viewModel.acknowledgeAlert(it) },
                            onMarkAlertOpenedInMail = { viewModel.markAlertOpenedInMail(it) },
                            onOpenAlertSettings = { activeDestination = AstrixDestination.SETTINGS },
                        )

                        AstrixDestination.ADMIN -> AdminDashboardScreen(
                            currentUserProfile = profile,
                            usersState = adminUsersState,
                            walletsState = adminWalletsState,
                            models = models,
                            auditLogsState = adminAuditLogsState,
                            platformConfig = platformConfig,
                            showMenuButton = showMenuButton,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onAllocateOrRefundCredits = { uid, amt, refund, reason ->
                                viewModel.adminAllocateOrRefundCredits(uid, amt, refund, reason)
                            },
                            onUpdateUserRoleAndStatus = { user, role, status ->
                                viewModel.adminUpdateUserRoleAndStatus(user, role, status)
                            },
                            onSaveModel = { model ->
                                viewModel.registerCustomModel(model, endpointToken = null, isCustomUserModel = false)
                            },
                            onSyncDefaultModels = { viewModel.adminSyncDefaultModels() },
                            onUpdatePlatformConfig = { welcome, rpm, maint, summary ->
                                viewModel.adminUpdatePlatformConfig(welcome, rpm, maint, summary)
                            },
                        )

                        AstrixDestination.SETTINGS -> SettingsScreen(
                            profile = profile,
                            isDarkTheme = isDarkTheme,
                            showMenuButton = showMenuButton,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onToggleTheme = onToggleTheme,
                            onSaveProfile = { name, bio, notif, dark ->
                                viewModel.updateProfile(name, bio, notif, dark)
                            },
                            onSaveAlertSettings = { threshold, emailOn, inAppOn, alertEmail ->
                                viewModel.saveLowBalanceAlertSettings(threshold, emailOn, inAppOn, alertEmail)
                            },
                            onSendTestAlert = { viewModel.sendTestLowBalanceAlert() },
                            onSignOut = {
                                signOutUser(credentialManager, scope)
                            },
                            onDeleteAccount = {
                                viewModel.deleteAccountData {
                                    signOutUser(credentialManager, scope)
                                }
                            },
                        )
                    }
                        }
                    }
                }
            }
        }

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = colors.sidebar,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.width(290.dp).fillMaxHeight(),
                ) {
                    sidebarContent(false)
                }
                Surface(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    mainContent(false)
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = colors.sidebar,
                        drawerContentColor = colors.textPrimary,
                        modifier = Modifier.width(300.dp),
                    ) {
                        sidebarContent(true)
                    }
                },
            ) {
                mainContent(true)
            }
        }
    }

    renamingConversation?.let { conv ->
        AlertDialog(
            onDismissRequest = { renamingConversation = null },
            containerColor = colors.card,
            title = { Text("Rename Conversation", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameConversation(conv.id, renameText)
                        renamingConversation = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingConversation = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AstrixSidebar(
    profileName: String,
    profileRole: String,
    creditBalance: Long?,
    conversations: List<Conversation>,
    selectedConversationId: String?,
    activeDestination: AstrixDestination,
    isAdmin: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (Conversation) -> Unit,
    onRenameConversation: (Conversation) -> Unit,
    onDeleteConversation: (Conversation) -> Unit,
    onSelectDestination: (AstrixDestination) -> Unit,
) {
    val colors = AstrixTheme.colors
    val filteredConversations = remember(conversations, searchQuery) {
        if (searchQuery.isBlank()) conversations
        else conversations.filter { it.title.contains(searchQuery, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.sidebar)
            .padding(12.dp),
    ) {
        // Brand Header + New Chat
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.img_astrix_emblem),
                    contentDescription = "ASTRIX AI",
                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)),
                )
                Spacer(Modifier.width(8.dp))
                Text("ASTRIX AI", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .testTag("sidebar_new_chat_button")
                    .clickable(onClick = onNewChat),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "New Chat", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Search Conversations
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search chats...", style = MaterialTheme.typography.bodySmall) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        )

        // Navigation Links
        val destinations = AstrixDestination.entries.filter {
            it != AstrixDestination.ADMIN || isAdmin
        }
        destinations.forEach { dest ->
            val selected = activeDestination == dest
            Surface(
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else colors.sidebar,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .testTag("nav_${dest.name.lowercase()}")
                    .clickable { onSelectDestination(dest) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        tint = if (selected) MaterialTheme.colorScheme.primary else colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = dest.label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (selected) MaterialTheme.colorScheme.primary else colors.textPrimary,
                    )
                }
            }
        }

        HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 10.dp))
        Text(
            text = "RECENT CONVERSATIONS",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            if (filteredConversations.isEmpty()) {
                item {
                    Text(
                        text = "No conversations yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            } else {
                items(filteredConversations, key = { it.id }) { conv ->
                    val isSelected = conv.id == selectedConversationId && activeDestination == AstrixDestination.CHAT
                    Surface(
                        color = if (isSelected) colors.cardElevated else colors.sidebar,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectConversation(conv) },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = conv.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) colors.textPrimary else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onRenameConversation(conv) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                            }
                            IconButton(onClick = { onDeleteConversation(conv) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 8.dp))

        // User Profile & Credit Footer
        Surface(
            color = colors.card,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectDestination(AstrixDestination.SETTINGS) },
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profileName,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = profileRole,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = "${creditBalance ?: 0} cr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}
