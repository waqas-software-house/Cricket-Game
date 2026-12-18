package com.example

import android.content.Context
import android.os.Bundle
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.ApexCricketDatabase
import com.example.data.local.GamePreferencesRepository
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.MultiplayerRepository
import com.example.data.remote.authStateFlow
import com.example.engine.CricketAudioEngine
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CareerAndSettingsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GameplayScreen
import com.example.ui.screens.MatchSetupScreen
import com.example.ui.screens.MultiplayerScreen
import com.example.ui.screens.TeamBuilderScreen
import com.example.ui.screens.TournamentScreen
import com.example.ui.theme.ApexCricketTheme
import com.example.viewmodel.ApexCricketViewModel
import com.example.viewmodel.AppScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ApexCricketTheme {
                ApexCricketRoot()
            }
        }
    }
}

@Composable
fun ApexCricketRoot() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val vm: ApexCricketViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val firestore = FirebaseFirestore.getInstance(databaseId)
                        @Suppress("DEPRECATION")
                        val vibrator = app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                        ApexCricketViewModel(
                            currentUserId = user.uid,
                            userDisplayName = user.displayName ?: "Apex Striker",
                            cloudRepo = CloudSyncRepository(firestore),
                            multiplayerRepo = MultiplayerRepository(firestore),
                            localDb = ApexCricketDatabase.getInstance(app),
                            prefsRepo = GamePreferencesRepository(app),
                            audioEngine = CricketAudioEngine(),
                            vibrator = vibrator
                        )
                    }
                }
            )
            AuthenticatedAppContent(vm)
        }
    }
}

@Composable
private fun AuthenticatedAppContent(viewModel: ApexCricketViewModel) {
    val screen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMsg) {
        val msg = statusMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (screen) {
                AppScreen.DASHBOARD -> DashboardScreen(viewModel)
                AppScreen.MATCH_SETUP -> MatchSetupScreen(viewModel)
                AppScreen.GAMEPLAY -> GameplayScreen(viewModel)
                AppScreen.TOURNAMENT -> TournamentScreen(viewModel)
                AppScreen.MULTIPLAYER -> MultiplayerScreen(viewModel)
                AppScreen.TEAM_BUILDER -> TeamBuilderScreen(viewModel)
                AppScreen.CAREER_AND_SETTINGS -> CareerAndSettingsScreen(viewModel)
            }
        }
    }
}
