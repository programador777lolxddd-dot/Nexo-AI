package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.CloudAiService
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.AiPreferencesRepository
import com.example.data.ConversationRepository
import com.example.firebase.configureAppCheck
import com.example.ui.auth.AccessDeniedScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.chat.ChatViewModel
import com.example.ui.chat.MainFeatureScreen
import com.example.ui.theme.NexoAiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            NexoAiTheme {
                AppContent()
            }
        }
    }
}

private sealed interface AccessState {
    data object Checking : AccessState
    data class Granted(val isAdmin: Boolean) : AccessState
    data class Denied(val errorMessage: String? = null) : AccessState
}

@Composable
private fun AppContent(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* authStateFlow updates automatically */ })
    } else {
        val uid = user.uid
        val email = user.email.orEmpty()
        var accessState by remember(uid) { mutableStateOf<AccessState>(AccessState.Checking) }
        var refreshTrigger by remember(uid) { mutableIntStateOf(0) }

        LaunchedEffect(uid, email, refreshTrigger) {
            accessState = AccessState.Checking
            val repo = ConversationRepository(context.applicationContext)
            val result = repo.checkUserAccess(email)
            accessState = result.fold(
                onSuccess = { allowed ->
                    if (allowed) {
                        AccessState.Granted(isAdmin = repo.isAdminEmail(email))
                    } else {
                        AccessState.Denied()
                    }
                },
                onFailure = { err ->
                    AccessState.Denied(err.localizedMessage)
                }
            )
        }

        when (val state = accessState) {
            is AccessState.Checking -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            is AccessState.Denied -> {
                AccessDeniedScreen(
                    email = email,
                    errorMessage = state.errorMessage,
                    onRetry = { refreshTrigger++ },
                    onSignOut = { signOut(credentialManager, scope) }
                )
            }
            is AccessState.Granted -> {
                key(uid) {
                    val chatViewModel: ChatViewModel = viewModel(
                        key = uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY]) {
                                    "APPLICATION_KEY missing from CreationExtras"
                                }
                                val databaseId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(databaseId)
                                ChatViewModel(
                                    repository = ConversationRepository(db),
                                    preferencesRepository = AiPreferencesRepository(app),
                                    aiService = CloudAiService(),
                                    currentUserId = uid,
                                    isAdmin = state.isAdmin
                                )
                            }
                        }
                    )
                    MainFeatureScreen(viewModel = chatViewModel)
                }
            }
        }
    }
}
