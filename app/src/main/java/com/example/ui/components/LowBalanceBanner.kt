package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AstrixTheme
import com.example.ui.viewmodel.LowBalanceBannerState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LowBalanceBanner(
    state: LowBalanceBannerState,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    onMarkEmailSent: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AstrixTheme.colors
    val context = LocalContext.current

    Surface(
        color = colors.warning.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, colors.warning),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("low_balance_alert_banner"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "Low credit balance warning",
                        tint = colors.warning,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Low Credit Balance: ${state.balance} cr left",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                        )
                        Text(
                            text = buildString {
                                append("Threshold: ${state.threshold} cr")
                                if (state.emailAlertsEnabled && state.recipientEmail.isNotBlank()) {
                                    append(" • Email alert queued for ${state.recipientEmail}")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss alert", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.recipientEmail.isNotBlank()) {
                    Button(
                        onClick = {
                            val subject = Uri.encode("ASTRIX AI Low-Balance Credit Alert (${state.balance} cr left)")
                            val body = Uri.encode(
                                "Automated Alert:\nYour ASTRIX AI credit wallet currently has ${state.balance} credits remaining, " +
                                    "which is at or below your threshold of ${state.threshold} credits."
                            )
                            val mailIntent = Intent(
                                Intent.ACTION_SENDTO,
                                Uri.parse("mailto:${state.recipientEmail}?subject=$subject&body=$body")
                            )
                            runCatching { context.startActivity(mailIntent) }
                                .onSuccess { state.latestAlertId?.let(onMarkEmailSent) }
                                .onFailure { Toast.makeText(context, "Email alert queued in Firestore.", Toast.LENGTH_SHORT).show() }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.warning),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Send Email Alert")
                    }
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, colors.border),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Adjust Threshold")
                }
            }
        }
    }
}
