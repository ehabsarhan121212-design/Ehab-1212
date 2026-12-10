package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutUser
import com.example.data.CloudRepository
import com.example.data.LocalPrefsRepository
import com.example.data.authStateFlow
import com.example.engine.SafFileEngine
import com.example.model.AppLanguage
import com.example.ui.AuthScreen
import com.example.ui.WorkspaceScreen
import com.example.ui.theme.TidyBoxHubTheme
import com.example.viewmodel.TidyBoxViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TidyBoxHubApp()
        }
    }
}

@Composable
private fun TidyBoxHubApp() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()

    val credentialManager = remember { CredentialManager.create(context) }
    val prefsRepo = remember { LocalPrefsRepository(appContext) }
    val cloudRepo = remember { CloudRepository(appContext) }
    val safEngine = remember { SafFileEngine(appContext) }

    val language by prefsRepo.languageFlow.collectAsState(initial = AppLanguage.ENGLISH)
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsState(initial = Firebase.auth.currentUser)

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {},
            onUnauthenticated = {},
            scope = scope
        )
    }

    val isArabic = language == AppLanguage.ARABIC
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        TidyBoxHubTheme(isArabic = isArabic) {
            val user = currentUser
            if (user == null) {
                AuthScreen(
                    language = language,
                    onToggleLanguage = {
                        val next = if (language == AppLanguage.ENGLISH) AppLanguage.ARABIC else AppLanguage.ENGLISH
                        scope.launch { prefsRepo.setLanguage(next) }
                    },
                    credentialManager = credentialManager,
                    onAuthSuccess = {}
                )
            } else {
                key(user.uid) {
                    val vm: TidyBoxViewModel = viewModel(
                        key = user.uid,
                        factory = viewModelFactory {
                            initializer {
                                TidyBoxViewModel(
                                    cloudRepo = cloudRepo,
                                    prefsRepo = prefsRepo,
                                    safEngine = safEngine,
                                    currentUserId = user.uid,
                                    initialDisplayName = user.displayName,
                                    initialEmail = user.email
                                )
                            }
                        }
                    )
                    val vmState by vm.uiState.collectAsStateWithLifecycle()
                    val vmArabic = vmState.language == AppLanguage.ARABIC
                    CompositionLocalProvider(
                        LocalLayoutDirection provides if (vmArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                    ) {
                        WorkspaceScreen(
                            viewModel = vm,
                            onSignOutRequested = {
                                signOutUser(credentialManager, scope)
                            }
                        )
                    }
                }
            }
        }
    }
}
