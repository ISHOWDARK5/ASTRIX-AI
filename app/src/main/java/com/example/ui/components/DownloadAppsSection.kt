package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ASTRIX_WEB_APP_URL
import com.example.data.model.AstrixDownloadCatalog
import com.example.data.model.AstrixDownloadTarget
import com.example.data.model.DownloadOsCategory
import com.example.ui.theme.AstrixTheme
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadAppsSection(
    modifier: Modifier = Modifier,
    title: String = "Download ASTRIX AI Apps",
    subtitle: String = "Available natively across Mobile, Windows, macOS, and Linux with real-time cloud sync.",
) {
    val colors = AstrixTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var filterCategory by remember { mutableStateOf<DownloadOsCategory?>(null) }
    var pendingSaveTarget by remember { mutableStateOf<AstrixDownloadTarget?>(null) }
    var lastSavedBanner by remember { mutableStateOf<String?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        val target = pendingSaveTarget
        pendingSaveTarget = null
        if (uri != null && target != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(target.launcherFileContent.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                lastSavedBanner = "Saved ${target.launcherFileName} for ${target.osName}"
                Toast.makeText(context, lastSavedBanner, Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Save failed: ${err.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val targets = remember(filterCategory) {
        if (filterCategory == null) AstrixDownloadCatalog.targets
        else AstrixDownloadCatalog.targets.filter { it.category == filterCategory }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = filterCategory == null,
                onClick = { filterCategory = null },
                label = { Text("All Platforms (5)") },
                modifier = Modifier.testTag("download_filter_all"),
            )
            FilterChip(
                selected = filterCategory == DownloadOsCategory.MOBILE,
                onClick = { filterCategory = DownloadOsCategory.MOBILE },
                label = { Text("Mobile (Android & iOS)") },
                modifier = Modifier.testTag("download_filter_mobile"),
            )
            FilterChip(
                selected = filterCategory == DownloadOsCategory.DESKTOP,
                onClick = { filterCategory = DownloadOsCategory.DESKTOP },
                label = { Text("Desktop (Win • Mac • Linux)") },
                modifier = Modifier.testTag("download_filter_desktop"),
            )
        }

        if (!lastSavedBanner.isNullOrBlank()) {
            Surface(
                color = colors.success.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, colors.success),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = lastSavedBanner.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.success,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        targets.forEach { target ->
            Surface(
                color = colors.card,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(
                                    imageVector = iconForPlatform(target.id),
                                    contentDescription = target.osName,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(9.dp).size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = target.osName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = target.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }

                        Surface(
                            color = colors.cardElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Text(
                                text = target.version,
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Text(
                        text = "${target.packageFormat} • ${target.architectures}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                    )

                    Surface(
                        color = colors.codeBackground,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = target.cliOrNotes,
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                pendingSaveTarget = target
                                saveLauncher.launch(target.launcherFileName)
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("download_btn_${target.id}"),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download ${target.osName}")
                        }

                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target.launchUrl))
                                runCatching { context.startActivity(intent) }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Web Launch")
                        }

                        if (target.category == DownloadOsCategory.MOBILE) {
                            OutlinedButton(
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Get ASTRIX AI (${target.osName})")
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Download ASTRIX AI for ${target.osName}: $ASTRIX_WEB_APP_URL"
                                        )
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(share, "Share ASTRIX AI")) }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share")
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(target.cliOrNotes))
                                    Toast.makeText(context, "Copied ${target.osName} command", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy Cmd")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun iconForPlatform(id: String): ImageVector = when (id) {
    "android" -> Icons.Rounded.PhoneAndroid
    "ios" -> Icons.Rounded.PhoneIphone
    "windows" -> Icons.Rounded.DesktopWindows
    "macos" -> Icons.Rounded.LaptopMac
    else -> Icons.Rounded.Terminal
}
