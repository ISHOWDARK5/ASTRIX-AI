package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.model.DefaultAstrixCatalog
import com.example.ui.components.DownloadAppsSection
import com.example.ui.components.formatContextWindow
import com.example.ui.components.iconForModel
import com.example.ui.theme.AstrixTheme
import com.example.ui.theme.MonoFontFamily
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LandingAndAuthScreen(
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onAuthSuccess: () -> Unit,
) {
    val colors = AstrixTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val listState = rememberLazyListState()

    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var expandedFaqIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope,
        )
    }

    fun triggerGoogleSignIn() {
        authError = null
        isSigningIn = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isSigningIn = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isSigningIn = false
                authError = msg
            },
            scope = scope,
            onAuthCancelled = {
                isSigningIn = false
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Landing Navigation Bar
            Surface(
                color = colors.sidebar.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, colors.border),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.img_astrix_emblem),
                                contentDescription = "ASTRIX AI Logo",
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "ASTRIX AI",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = "One Intelligence. Infinite Possibilities.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onToggleTheme(!isDarkTheme) },
                                modifier = Modifier.testTag("landing_theme_toggle"),
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = "Toggle theme",
                                    tint = colors.textSecondary,
                                )
                            }
                            Button(
                                onClick = { triggerGoogleSignIn() },
                                enabled = !isSigningIn,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("nav_sign_in_button"),
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Text("Sign in")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val navItems = listOf(
                            "Features" to 1,
                            "Models" to 2,
                            "Developers" to 3,
                            "Pricing" to 4,
                            "Download" to 5,
                            "FAQ" to 6,
                        )
                        navItems.forEach { (label, targetIdx) ->
                            TextButton(
                                onClick = { scope.launch { listState.animateScrollToItem(targetIdx) } },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(label, color = colors.textSecondary)
                            }
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize(),
            ) {
                // 0: Hero Section
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 720.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_astrix_hero),
                                    contentDescription = "ASTRIX AI Neural Prism",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Transparent,
                                                    colors.card.copy(alpha = 0.92f),
                                                )
                                            )
                                        ),
                                )
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(20.dp),
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            text = "ASTRIX AI ECOSYSTEM v4.0",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Intelligence Without Limits.",
                                        style = MaterialTheme.typography.displaySmall,
                                        color = colors.textPrimary,
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Meet ASTRIX AI. One intelligent platform for conversations, coding, reasoning, creativity and development.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textSecondary,
                        )

                        AnimatedVisibility(visible = authError != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = authError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = { triggerGoogleSignIn() },
                                enabled = !isSigningIn,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                                modifier = Modifier.testTag("hero_start_chatting_button"),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isSigningIn) "Signing in..." else "Start Chatting with Google")
                            }
                            OutlinedButton(
                                onClick = { scope.launch { listState.animateScrollToItem(2) } },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                                modifier = Modifier.testTag("hero_explore_models_button"),
                            ) {
                                Text("Explore Models")
                            }
                            OutlinedButton(
                                onClick = { scope.launch { listState.animateScrollToItem(5) } },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                                modifier = Modifier.testTag("hero_download_apps_button"),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Download Apps")
                            }
                        }
                    }
                }

                // 1: Feature Showcase
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 720.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Platform Architecture",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary,
                        )
                        val features = listOf(
                            Triple(Icons.Rounded.Hub, "Dynamic Model Router", "Switch seamlessly between ASTRIX Flash, Pro, Ultra, Reasoning, Code, Vision, and custom endpoints per turn."),
                            Triple(Icons.Rounded.AccountBalanceWallet, "Independent Credit Economy", "Atomic Firestore ledger with real-time token metering, model-specific pricing, refunds, and free welcome grants."),
                            Triple(Icons.Rounded.Key, "API Keys & Gateway", "Generate SHA-256 hashed astrix_live_ keys with RPM rate limits, monthly caps, and OpenAI-compatible JSON completions."),
                            Triple(Icons.Rounded.Science, "ASTRIX Model Lab & Admin", "Track fine-tuning datasets, deploy custom inference endpoints, manage users/roles, and inspect audit logs."),
                        )
                        features.forEach { (icon, title, desc) ->
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = title,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(10.dp).size(20.dp),
                                        )
                                    }
                                    Column {
                                        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                        Spacer(Modifier.height(4.dp))
                                        Text(desc, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                // 2: Model Showcase
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 720.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "ASTRIX Model Family",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Backed by real cloud inference with automatic failover and transparent credit pricing.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        DefaultAstrixCatalog.models.forEach { model ->
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = iconForModel(model),
                                                contentDescription = model.name,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column {
                                                Text(model.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                                Text(
                                                    text = "${model.modelIdentifier} • ${formatContextWindow(model.contextWindow)} context",
                                                    style = MaterialTheme.typography.labelSmall,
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
                                                text = "${model.inputCreditRate}/${model.outputCreditRate} cr/1K",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(model.description, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                                }
                            }
                        }
                    }
                }

                // 3: Developer API Section
                item {
                    Surface(
                        color = colors.card,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Api, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Developer API Gateway", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
                            }
                            Text(
                                text = "Authenticate with hashed astrix_live_ bearer tokens, enforce per-key RPM rate limits, and meter usage directly against your credit wallet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                            Surface(
                                color = colors.codeBackground,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = """POST /api/v1/chat/completions
Authorization: Bearer astrix_live_YOUR_KEY
{
  "model": "astrix-pro",
  "messages": [
    {"role": "user", "content": "Hello ASTRIX AI"}
  ]
}""",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }

                // 4: Credit System & Pricing
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 720.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Independent Credit System & Tiers", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                        val tiers = listOf(
                            Triple("Free Builder", "2,500 Credits Included", "Full access to ASTRIX Flash, Pro, Code, Vision, API keys, and Model Lab."),
                            Triple("Pro Studio", "25,000 Credits • $20", "Higher RPM API quotas, priority routing, and custom connected endpoints."),
                            Triple("Enterprise Scale", "150,000 Credits • $99", "Admin RBAC controls, team allocations, audit logs, and dedicated endpoint SLA."),
                        )
                        tiers.forEach { (title, badge, desc) ->
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                        Text(badge, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(desc, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                                }
                            }
                        }
                        Button(
                            onClick = { triggerGoogleSignIn() },
                            enabled = !isSigningIn,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("pricing_get_started_button"),
                        ) {
                            Text("Get Started with 2,500 Free Credits")
                        }
                    }
                }

                // 5: Download Apps (Mobile, Windows, macOS, Linux)
                item {
                    DownloadAppsSection(
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    )
                }

                // 6: FAQ & Footer
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 720.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Frequently Asked Questions", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                        val faqs = listOf(
                            "How do ASTRIX credits work?" to "Every user receives an independent credit wallet in Firestore. Each AI chat turn or API call atomically deducts credits based on the selected model's input/output token rates.",
                            "Are API keys stored securely?" to "Yes. Plaintext astrix_live_ keys are shown exactly once at creation. Only a cryptographic SHA-256 hash and short prefix are stored in the database.",
                            "Can I connect my own hosted or OpenAI-compatible models?" to "Yes. In the Model Library or Model Lab, you can register custom HTTP/HTTPS inference endpoints with local-only bearer tokens and switch to them directly in chat.",
                            "How is authentication handled?" to "ASTRIX AI uses Google Sign-In via Jetpack Credential Manager and enforces per-user isolation and role-based admin controls via Firestore Security Rules.",
                        )
                        faqs.forEachIndexed { idx, (q, a) ->
                            val expanded = expandedFaqIndex == idx
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedFaqIndex = if (expanded) -1 else idx },
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = q,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(
                                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = if (expanded) "Collapse" else "Expand",
                                            tint = colors.textSecondary,
                                        )
                                    }
                                    AnimatedVisibility(visible = expanded) {
                                        Text(
                                            text = a,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textSecondary,
                                            modifier = Modifier.padding(top = 8.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Security, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ASTRIX AI • Zero-Trust Cloud SaaS", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            Text("© 2026 ASTRIX AI", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
            }
        }
    }
}
