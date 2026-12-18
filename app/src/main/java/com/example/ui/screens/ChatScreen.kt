package com.example.ui.screens

import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AstrixModel
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.UiState
import com.example.ui.components.AstrixMarkdownView
import com.example.ui.components.ModelSwitcherSheet
import com.example.ui.components.iconForModel
import com.example.ui.theme.AstrixTheme
import com.example.ui.viewmodel.ChatAttachment
import com.example.ui.viewmodel.ChatSessionState
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    activeConversation: Conversation?,
    messagesState: UiState<List<ChatMessage>>,
    models: List<AstrixModel>,
    chatSession: ChatSessionState,
    creditBalance: Long?,
    showMenuButton: Boolean,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onSelectModel: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onRegenerateMessage: (ChatMessage) -> Unit,
    onEditAndResend: (ChatMessage, String) -> Unit,
    onSetAttachment: (ChatAttachment?) -> Unit,
    onDismissError: () -> Unit,
    onOpenCredits: () -> Unit,
    estimateCredits: (String) -> Long,
) {
    val colors = AstrixTheme.colors
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var showModelSwitcher by remember { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editedText by remember { mutableStateOf("") }

    val selectedModel = remember(models, chatSession.activeModelId) {
        models.firstOrNull {
            it.id == chatSession.activeModelId || it.modelIdentifier == chatSession.activeModelId
        } ?: models.firstOrNull()
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        val maxDim = 1280
                        val w = info.size.width
                        val h = info.size.height
                        if (w > maxDim || h > maxDim) {
                            val scale = maxDim.toFloat() / maxOf(w, h)
                            decoder.setTargetSize((w * scale).toInt(), (h * scale).toInt())
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                val name = resolveFileName(context, uri) ?: "image_attachment.jpg"
                onSetAttachment(ChatAttachment(fileName = name, mimeType = "image/*", bitmap = bitmap))
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val name = resolveFileName(context, uri) ?: "document.txt"
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    it.readText().take(24_000)
                }
                if (!text.isNullOrBlank()) {
                    onSetAttachment(ChatAttachment(fileName = name, mimeType = "text/plain", textContent = text))
                }
            }
        }
    }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(messages.size, chatSession.streamingText.length) {
        val totalItems = messages.size + if (chatSession.isGenerating) 1 else 0
        if (totalItems > 0) {
            listState.scrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        // Conversation Header with Model Switcher & Live Credit Pill
        Surface(
            color = colors.sidebar,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    if (showMenuButton) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier.testTag("chat_menu_button"),
                        ) {
                            Icon(Icons.Rounded.Menu, contentDescription = "Open sidebar", tint = colors.textPrimary)
                        }
                    }

                    // Model Switcher Dropdown Trigger
                    Surface(
                        color = colors.card,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .testTag("model_switcher_button")
                            .clickable { showModelSwitcher = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (selectedModel != null) {
                                Icon(
                                    imageVector = iconForModel(selectedModel),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = selectedModel?.name ?: "ASTRIX Pro",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Switch model",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Credit Balance Badge
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .testTag("chat_credit_balance_pill")
                            .clickable(onClick = onOpenCredits),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = "Credit balance",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "${creditBalance ?: "..."} cr",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    IconButton(
                        onClick = onNewChat,
                        modifier = Modifier.testTag("chat_new_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "New chat", tint = colors.textPrimary)
                    }
                }
            }
        }

        // Error Banner
        AnimatedVisibility(visible = chatSession.errorBanner != null) {
            Surface(
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = chatSession.errorBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismissError) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Messages Area or Empty State
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (messagesState is UiState.Loading && activeConversation != null) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else if (messages.isEmpty() && !chatSession.isGenerating) {
                ChatEmptyState(
                    model = selectedModel,
                    onPickStarter = { starter ->
                        inputText = starter
                    },
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatMessageBubble(
                            message = msg,
                            onRegenerate = { onRegenerateMessage(msg) },
                            onEditClick = {
                                editingMessage = msg
                                editedText = msg.content
                            },
                            modifier = Modifier.widthIn(max = 720.dp),
                        )
                    }
                    if (chatSession.isGenerating) {
                        item(key = "streaming_assistant") {
                            StreamingAssistantCard(
                                modelName = selectedModel?.name ?: "ASTRIX AI",
                                streamingText = chatSession.streamingText,
                                modifier = Modifier.widthIn(max = 720.dp),
                            )
                        }
                    }
                }
            }
        }

        // Bottom Composer
        Surface(
            color = colors.sidebar,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(modifier = Modifier.widthIn(max = 740.dp).fillMaxWidth()) {
                    // Attachment Pill
                    AnimatedVisibility(visible = chatSession.attachment != null) {
                        chatSession.attachment?.let { att ->
                            Surface(
                                color = colors.cardElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.padding(bottom = 8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = if (att.bitmap != null) Icons.Rounded.Image else Icons.Rounded.AttachFile,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = att.fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(onClick = { onSetAttachment(null) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove attachment", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        color = colors.card,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            TextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                placeholder = {
                                    Text(
                                        text = "Message ${selectedModel?.name ?: "ASTRIX AI"}...",
                                        color = colors.textSecondary,
                                    )
                                },
                                maxLines = 6,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_prompt_input"),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            imagePicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier.testTag("attach_image_button"),
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = "Attach image", tint = colors.textSecondary)
                                    }
                                    IconButton(
                                        onClick = {
                                            filePicker.launch(arrayOf("text/*", "application/json"))
                                        },
                                        modifier = Modifier.testTag("attach_file_button"),
                                    ) {
                                        Icon(Icons.Rounded.AttachFile, contentDescription = "Attach text or code file", tint = colors.textSecondary)
                                    }
                                    if (inputText.isNotBlank() || chatSession.attachment != null) {
                                        Text(
                                            text = "Est. ~${estimateCredits(inputText)} cr",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                        )
                                    }
                                }

                                if (chatSession.isGenerating) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.error,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .testTag("stop_generation_button")
                                            .clickable(onClick = onStopGeneration),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.Stop, contentDescription = "Stop generation", tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Stop", style = MaterialTheme.typography.labelMedium, color = Color.White)
                                        }
                                    }
                                } else {
                                    val canSend = inputText.isNotBlank() || chatSession.attachment != null
                                    IconButton(
                                        onClick = {
                                            val textToSend = inputText
                                            inputText = ""
                                            onSendMessage(textToSend)
                                        },
                                        enabled = canSend,
                                        modifier = Modifier.testTag("send_message_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = "Send message",
                                            tint = if (canSend) MaterialTheme.colorScheme.primary else colors.textSecondary.copy(alpha = 0.4f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showModelSwitcher) {
        ModelSwitcherSheet(
            models = models,
            selectedModelId = selectedModel?.id ?: chatSession.activeModelId,
            onSelectModel = { chosen ->
                onSelectModel(chosen.id)
                showModelSwitcher = false
            },
            onDismiss = { showModelSwitcher = false },
        )
    }

    editingMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            containerColor = colors.card,
            title = { Text("Edit & Resend Message", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = editedText
                        editingMessage = null
                        onEditAndResend(target, updated)
                    }
                ) {
                    Text("Resend")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatEmptyState(
    model: AstrixModel?,
    onPickStarter: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AstrixTheme.colors
    Column(
        modifier = modifier
            .widthIn(max = 560.dp)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_astrix_emblem),
            contentDescription = "ASTRIX AI",
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(14.dp)),
        )
        Text(
            text = "What can we build today?",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
        )
        Text(
            text = "Active model: ${model?.name ?: "ASTRIX Pro"} (${model?.inputCreditRate ?: 3}/${model?.outputCreditRate ?: 6} cr per 1K tokens)",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(6.dp))
        val starters = listOf(
            "Design a rate-limited Kotlin API gateway with clean error handling",
            "Explain zero-trust Firestore rules vs client-side filtering",
            "Write a clean Python async worker for streaming embeddings",
            "Compare ASTRIX Flash vs ASTRIX Reasoning for latency-critical tasks",
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            starters.forEach { prompt ->
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.clickable { onPickStarter(prompt) },
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onRegenerate: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AstrixTheme.colors
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }

    val isUser = message.role == "user"
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else colors.card,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else colors.border),
            modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 1f),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isUser) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = if (isUser) "You" else message.modelName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isUser) MaterialTheme.colorScheme.primary else colors.textPrimary,
                        )
                    }
                    if (!isUser && message.creditsUsed > 0L) {
                        Text(
                            text = "${message.inputTokens + message.outputTokens} tok • ${message.creditsUsed} cr",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                if (!message.attachmentName.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = colors.cardElevated,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = "Attachment: ${message.attachmentName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (isUser) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary,
                    )
                } else {
                    AstrixMarkdownView(text = message.content)
                }
            }
        }

        Row(
            modifier = Modifier.padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(message.content))
                    copied = true
                }
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = "Copy message",
                    tint = if (copied) colors.success else colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (isUser) {
                IconButton(onClick = onEditClick) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit and resend", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                }
            } else {
                IconButton(onClick = onRegenerate) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate response", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun StreamingAssistantCard(
    modelName: String,
    streamingText: String,
    modifier: Modifier = Modifier,
) {
    val colors = AstrixTheme.colors
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$modelName • Generating...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (streamingText.isBlank()) {
                Text(
                    text = "Routing request and streaming response...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            } else {
                AstrixMarkdownView(text = streamingText)
            }
        }
    }
}

private fun resolveFileName(context: android.content.Context, uri: Uri): String? {
    return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
    }
}
