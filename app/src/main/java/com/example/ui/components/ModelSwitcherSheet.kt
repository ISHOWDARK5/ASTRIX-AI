package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AstrixModel
import com.example.data.model.ModelCategory
import com.example.data.model.ModelStatus
import com.example.ui.theme.AstrixTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSwitcherSheet(
    models: List<AstrixModel>,
    selectedModelId: String,
    onSelectModel: (AstrixModel) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AstrixTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val originals = models.filter { it.parsedCategory == ModelCategory.ASTRIX_ORIGINAL }
    val connected = models.filter { it.parsedCategory == ModelCategory.CONNECTED }
    val custom = models.filter { it.parsedCategory == ModelCategory.CUSTOM }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.sidebar,
        contentColor = colors.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "Select ASTRIX Intelligence",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
            )
            Text(
                text = "Switch models mid-conversation; routing and credit rates update immediately.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(16.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (originals.isNotEmpty()) {
                    item { SectionLabel("A. ASTRIX ORIGINAL MODELS") }
                    items(originals, key = { it.id }) { model ->
                        ModelSwitcherRow(
                            model = model,
                            isSelected = model.id == selectedModelId || model.modelIdentifier == selectedModelId,
                            onClick = { onSelectModel(model) },
                        )
                    }
                }
                if (connected.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        SectionLabel("B. CONNECTED MODELS")
                    }
                    items(connected, key = { it.id }) { model ->
                        ModelSwitcherRow(
                            model = model,
                            isSelected = model.id == selectedModelId || model.modelIdentifier == selectedModelId,
                            onClick = { onSelectModel(model) },
                        )
                    }
                }
                if (custom.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        SectionLabel("C. CUSTOM USER MODELS")
                    }
                    items(custom, key = { it.id }) { model ->
                        ModelSwitcherRow(
                            model = model,
                            isSelected = model.id == selectedModelId || model.modelIdentifier == selectedModelId,
                            onClick = { onSelectModel(model) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelSwitcherRow(
    model: AstrixModel,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AstrixTheme.colors
    val available = model.parsedStatus == ModelStatus.ACTIVE || model.parsedStatus == ModelStatus.BETA
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else colors.card,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else colors.border,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_option_${model.modelIdentifier}")
            .clickable(enabled = available, onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = iconForModel(model),
                        contentDescription = model.name,
                        tint = if (available) MaterialTheme.colorScheme.primary else colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = model.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (available) colors.textPrimary else colors.textSecondary,
                        )
                        Text(
                            text = "${model.modelIdentifier} • ${model.provider} • ${formatContextWindow(model.contextWindow)} ctx",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Surface(
                        color = colors.cardElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.border),
                    ) {
                        Text(
                            text = if (available) "${model.inputCreditRate}/${model.outputCreditRate} cr/1K" else model.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (available) colors.textPrimary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = model.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            if (model.capabilities.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    model.capabilities.take(4).forEach { cap ->
                        Surface(
                            color = colors.sidebar,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = cap,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

fun iconForModel(model: AstrixModel): ImageVector = when (model.modelIdentifier) {
    "astrix-flash" -> Icons.Rounded.FlashOn
    "astrix-code" -> Icons.Rounded.Code
    "astrix-reasoning" -> Icons.Rounded.Psychology
    "astrix-vision" -> Icons.Rounded.Visibility
    "astrix-ultra" -> Icons.Rounded.AutoAwesome
    else -> when (model.parsedCategory) {
        ModelCategory.ASTRIX_ORIGINAL -> Icons.Rounded.AutoAwesome
        ModelCategory.CONNECTED -> Icons.Rounded.Hub
        ModelCategory.CUSTOM -> Icons.Rounded.Tune
    }
}

fun formatContextWindow(tokens: Long): String = when {
    tokens >= 1_000_000L -> "${tokens / 1_000_000L}M"
    tokens >= 1_000L -> "${tokens / 1_000L}K"
    else -> tokens.toString()
}
