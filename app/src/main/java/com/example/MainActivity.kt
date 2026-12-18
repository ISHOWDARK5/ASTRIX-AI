package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.AstrixModelRouter
import com.example.data.preferences.LocalPreferencesStore
import com.example.data.repository.AstrixRepository
import com.example.ui.screens.AstrixAppShell
import com.example.ui.screens.LandingAndAuthScreen
import com.example.ui.theme.AstrixAiTheme
import com.example.ui.viewmodel.AstrixViewModel
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            AstrixRootApp()
        }
    }
}

@Composable
fun AstrixRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferencesStore = remember(context) { LocalPreferencesStore(context.applicationContext) }
    val isDarkTheme by preferencesStore.isDarkTheme.collectAsStateWithLifecycle(initialValue = true)

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    AstrixAiTheme(darkTheme = isDarkTheme) {
        val user = currentUser
        if (user == null) {
            LandingAndAuthScreen(
                isDarkTheme = isDarkTheme,
                onToggleTheme = { dark ->
                    scope.launch { preferencesStore.setDarkTheme(dark) }
                },
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                },
            )
        } else {
            val uid = user.uid
            key(uid) {
                val astrixViewModel: AstrixViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val dbId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(dbId)
                            val prefs = LocalPreferencesStore(app)
                            AstrixViewModel(
                                repository = AstrixRepository(db),
                                modelRouter = AstrixModelRouter(prefs),
                                preferencesStore = prefs,
                                currentUserId = uid,
                                firebaseUser = user,
                            )
                        }
                    }
                )

                AstrixAppShell(
                    viewModel = astrixViewModel,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = { dark ->
                        astrixViewModel.toggleTheme(dark)
                    },
                )
            }
        }
    }
}
