package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Science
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AstrixModel
import com.example.data.model.ModelCategory
import com.example.data.model.ModelLabJob
import com.example.data.model.ModelProvider
import com.example.data.model.ModelStatus
import com.example.data.model.TrainingStatus
import com.example.data.model.UiState
import com.example.ui.components.formatContextWindow
import com.example.ui.components.iconForModel
import com.example.ui.theme.AstrixTheme
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ModelsAndLabScreen(
    models: List<AstrixModel>,
    labJobsState: UiState<List<ModelLabJob>>,
    modelTestOutput: String?,
    showMenuButton: Boolean,
    onOpenDrawer: () -> Unit,
    onChatWithModel: (AstrixModel) -> Unit,
    onRegisterCustomModel: (AstrixModel, String?) -> Unit,
    onTestModelConnection: (AstrixModel) -> Unit,
    onCreateLabJob: (String, String, String, String, Long, String?, String) -> Unit,
    onAdvanceLabJob: (ModelLabJob, TrainingStatus) -> Unit,
) {
    val colors = AstrixTheme.colors
    var selectedTab by remember { mutableIntStateOf(0) }
    var categoryFilter by remember { mutableStateOf<ModelCategory?>(null) }
    var showConnectDialog by remember { mutableStateOf(false) }
    var showNewJobDialog by remember { mutableStateOf(false) }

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
                            Text("Models & Model Lab", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text("Registry, external endpoints & fine-tuning pipelines", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                    Button(
                        onClick = { if (selectedTab == 0) showConnectDialog = true else showNewJobDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("models_primary_action"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (selectedTab == 0) "Connect" else "New Job")
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = colors.sidebar,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Model Library") },
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("ASTRIX Model Lab") },
                    )
                }
            }
        }

        if (!modelTestOutput.isNullOrBlank()) {
            Surface(
                color = colors.cardElevated,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    text = modelTestOutput,
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (selectedTab == 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = categoryFilter == null,
                    onClick = { categoryFilter = null },
                    label = { Text("All (${models.size})") },
                )
                FilterChip(
                    selected = categoryFilter == ModelCategory.ASTRIX_ORIGINAL,
                    onClick = { categoryFilter = ModelCategory.ASTRIX_ORIGINAL },
                    label = { Text("ASTRIX Original") },
                )
                FilterChip(
                    selected = categoryFilter == ModelCategory.CONNECTED,
                    onClick = { categoryFilter = ModelCategory.CONNECTED },
                    label = { Text("Connected") },
                )
                FilterChip(
                    selected = categoryFilter == ModelCategory.CUSTOM,
                    onClick = { categoryFilter = ModelCategory.CUSTOM },
                    label = { Text("Custom") },
                )
            }

            val filtered = models.filter { categoryFilter == null || it.parsedCategory == categoryFilter }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(filtered, key = { it.id }) { model ->
                    Surface(
                        color = colors.card,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = iconForModel(model),
                                        contentDescription = model.name,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(model.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                        Text(
                                            text = "${model.modelIdentifier} • v${model.version} • ${model.provider}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                        )
                                    }
                                }
                                Surface(
                                    color = if (model.parsedStatus == ModelStatus.ACTIVE) colors.success.copy(alpha = 0.15f) else colors.warning.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = model.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (model.parsedStatus == ModelStatus.ACTIVE) colors.success else colors.warning,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            Text(model.description, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SpecBadge("Ctx ${formatContextWindow(model.contextWindow)}")
                                SpecBadge("In: ${model.inputCreditRate} cr/1K")
                                SpecBadge("Out: ${model.outputCreditRate} cr/1K")
                                model.capabilities.take(3).forEach { SpecBadge(it) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onChatWithModel(model) },
                                    shape = RoundedCornerShape(10.dp),
                                    enabled = model.parsedStatus == ModelStatus.ACTIVE || model.parsedStatus == ModelStatus.BETA,
                                ) {
                                    Text("Chat with Model")
                                }
                                OutlinedButton(
                                    onClick = { onTestModelConnection(model) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Test")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Model Lab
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
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Science, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("External Training & Deployment Registry", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            }
                            Text(
                                text = "Register fine-tuning projects, track dataset versions, and link external OpenAI-compatible or self-hosted inference endpoints into the ASTRIX Model Router.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }

                when (labJobsState) {
                    is UiState.Loading -> item {
                        CircularProgressIndicator(modifier = Modifier.padding(24.dp))
                    }
                    is UiState.Error -> item {
                        Text(labJobsState.message, color = MaterialTheme.colorScheme.error)
                    }
                    is UiState.Success -> {
                        if (labJobsState.data.isEmpty()) {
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
                                        Text("No Model Lab jobs yet", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                        Text(
                                            "Create a training project to track datasets, versions, and custom inference endpoints.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                        )
                                        Button(onClick = { showNewJobDialog = true }) {
                                            Text("Create Training Job")
                                        }
                                    }
                                }
                            }
                        } else {
                            items(labJobsState.data, key = { it.id }) { job ->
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
                                            Text("${job.modelName} v${job.version}", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text(
                                                    text = job.trainingStatus,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Base: ${job.baseModelId} • Dataset: ${job.datasetName} (${job.datasetSamples} samples)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                        )
                                        if (job.notes.isNotBlank()) {
                                            Text(job.notes, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                        }
                                        if (!job.endpointUrl.isNullOrBlank()) {
                                            Text("Endpoint: ${job.endpointUrl}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = colors.info)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (job.parsedStatus == TrainingStatus.QUEUED) {
                                                OutlinedButton(onClick = { onAdvanceLabJob(job, TrainingStatus.TRAINING) }) {
                                                    Text("Start Training")
                                                }
                                            }
                                            if (job.parsedStatus == TrainingStatus.TRAINING) {
                                                Button(onClick = { onAdvanceLabJob(job, TrainingStatus.DEPLOYED) }) {
                                                    Text("Mark Deployed")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConnectDialog) {
        ConnectCustomModelDialog(
            onDismiss = { showConnectDialog = false },
            onSave = { model, token ->
                onRegisterCustomModel(model, token)
                showConnectDialog = false
            },
        )
    }

    if (showNewJobDialog) {
        NewLabJobDialog(
            onDismiss = { showNewJobDialog = false },
            onCreate = { name, base, ver, dataset, samples, endpoint, notes ->
                onCreateLabJob(name, base, ver, dataset, samples, endpoint, notes)
                showNewJobDialog = false
            },
        )
    }
}

@Composable
private fun SpecBadge(text: String) {
    val colors = AstrixTheme.colors
    Surface(
        color = colors.sidebar,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ConnectCustomModelDialog(
    onDismiss: () -> Unit,
    onSave: (AstrixModel, String?) -> Unit,
) {
    val colors = AstrixTheme.colors
    var name by remember { mutableStateOf("") }
    var identifier by remember { mutableStateOf("") }
    var backendModelId by remember { mutableStateOf("") }
    var endpointUrl by remember { mutableStateOf("") }
    var bearerToken by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("Connected external OpenAI-compatible inference endpoint") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("Connect Custom Model", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true)
                OutlinedTextField(value = identifier, onValueChange = { identifier = it }, label = { Text("Model ID (e.g. my-llama-70b)") }, singleLine = true)
                OutlinedTextField(value = backendModelId, onValueChange = { backendModelId = it }, label = { Text("Provider Model Name") }, singleLine = true)
                OutlinedTextField(value = endpointUrl, onValueChange = { endpointUrl = it }, label = { Text("HTTP/HTTPS Endpoint URL") }, singleLine = true)
                OutlinedTextField(value = bearerToken, onValueChange = { bearerToken = it }, label = { Text("Endpoint API Key (stored on-device only)") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, maxLines = 2)
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && identifier.isNotBlank() && backendModelId.isNotBlank() && endpointUrl.isNotBlank(),
                onClick = {
                    onSave(
                        AstrixModel(
                            name = name.trim(),
                            modelIdentifier = identifier.trim().lowercase(),
                            backendModelId = backendModelId.trim(),
                            category = ModelCategory.CUSTOM.name,
                            provider = ModelProvider.OPENAI_COMPATIBLE.name,
                            endpointUrl = endpointUrl.trim(),
                            description = description.trim(),
                            capabilities = listOf("Custom Endpoint", "OpenAI Compatible"),
                            contextWindow = 128_000L,
                            maxOutputTokens = 4096L,
                            inputCreditRate = 2L,
                            outputCreditRate = 4L,
                            status = ModelStatus.ACTIVE.name,
                            version = "1.0.0",
                        ),
                        bearerToken.takeIf { it.isNotBlank() },
                    )
                },
            ) {
                Text("Register")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun NewLabJobDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, Long, String?, String) -> Unit,
) {
    val colors = AstrixTheme.colors
    var modelName by remember { mutableStateOf("") }
    var baseModelId by remember { mutableStateOf("gemini-4-hydrogen") }
    var version by remember { mutableStateOf("1.0.0") }
    var datasetName by remember { mutableStateOf("") }
    var samplesStr by remember { mutableStateOf("1500") }
    var endpointUrl by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("New Model Lab Training Job", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = modelName, onValueChange = { modelName = it }, label = { Text("Model Name") }, singleLine = true)
                OutlinedTextField(value = baseModelId, onValueChange = { baseModelId = it }, label = { Text("Base Model") }, singleLine = true)
                OutlinedTextField(value = version, onValueChange = { version = it }, label = { Text("Version") }, singleLine = true)
                OutlinedTextField(value = datasetName, onValueChange = { datasetName = it }, label = { Text("Dataset Name") }, singleLine = true)
                OutlinedTextField(value = samplesStr, onValueChange = { samplesStr = it.filter(Char::isDigit) }, label = { Text("Sample Count") }, singleLine = true)
                OutlinedTextField(value = endpointUrl, onValueChange = { endpointUrl = it }, label = { Text("Target Inference Endpoint (optional)") }, singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Training Notes") }, maxLines = 2)
            }
        },
        confirmButton = {
            Button(
                enabled = modelName.isNotBlank() && datasetName.isNotBlank(),
                onClick = {
                    onCreate(
                        modelName,
                        baseModelId,
                        version,
                        datasetName,
                        samplesStr.toLongOrNull() ?: 0L,
                        endpointUrl.takeIf { it.isNotBlank() },
                        notes,
                    )
                },
            ) {
                Text("Queue Job")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
