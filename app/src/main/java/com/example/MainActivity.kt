package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.NovaDestination
import com.example.firebase.configureAppCheck
import com.example.ui.NovaApp
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.NovaTheme
import com.example.viewmodel.NovaViewModel
import com.example.voice.NovaWakeWordService
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {

    private var openVoiceFromIntent by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE setContent, ViewModels, or Firebase ops.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        checkVoiceIntent(intent)

        setContent {
            var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose {
                    Firebase.auth.removeAuthStateListener(listener)
                }
            }

            val user = currentUser
            if (user == null) {
                NovaTheme {
                    AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
                }
            } else {
                val uid = user.uid
                key(uid) {
                    val novaViewModel: NovaViewModel = viewModel(
                        key = uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY]) {
                                    "APPLICATION_KEY missing from CreationExtras"
                                }
                                val dbId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(dbId)
                                NovaViewModel(
                                    appContext = app,
                                    firestoreDb = db,
                                    currentUserId = uid,
                                )
                            }
                        },
                    )

                    LaunchedEffect(openVoiceFromIntent) {
                        if (openVoiceFromIntent) {
                            openVoiceFromIntent = false
                            novaViewModel.navigateTo(NovaDestination.VOICE)
                        }
                    }

                    NovaApp(
                        viewModel = novaViewModel,
                        userDisplayName = user.displayName.orEmpty(),
                        userEmail = user.email.orEmpty(),
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        checkVoiceIntent(intent)
    }

    private fun checkVoiceIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(NovaWakeWordService.EXTRA_OPEN_VOICE, false) ||
            intent.action == Intent.ACTION_ASSIST
        ) {
            openVoiceFromIntent = true
        }
    }
}
