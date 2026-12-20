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
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.game.AndroidShareHandler
import com.example.game.GamePreferences
import com.example.game.SonOnDakikaApp
import com.example.game.SoundEngine
import com.example.game.SurvivorEngine
import com.example.game.coop.AuthScreen
import com.example.game.coop.CoopRepository
import com.example.game.coop.CoopViewModel
import com.example.game.coop.RealtimeSyncRepository
import com.example.ui.theme.SonOnDakikaTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
  private lateinit var prefs: GamePreferences
  private lateinit var soundEngine: SoundEngine
  private lateinit var gameEngine: SurvivorEngine
  private lateinit var shareHandler: AndroidShareHandler

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    hideSystemBars()

    prefs = GamePreferences(applicationContext)
    soundEngine = SoundEngine(initialEnabled = prefs.soundEnabled)
    gameEngine = SurvivorEngine(sound = soundEngine, prefs = prefs)
    shareHandler = AndroidShareHandler(this)

    setContent {
      SonOnDakikaTheme {
        AppRoot(
          gameEngine = gameEngine,
          shareHandler = shareHandler,
        )
      }
    }
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) hideSystemBars()
  }

  override fun onPause() {
    super.onPause()
    soundEngine.pauseMusic()
    gameEngine.pause()
  }

  override fun onDestroy() {
    super.onDestroy()
    soundEngine.release()
  }

  private fun hideSystemBars() {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
  }
}

@Composable
private fun AppRoot(
  gameEngine: SurvivorEngine,
  shareHandler: AndroidShareHandler,
) {
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
  } else {
    val uid = user.uid
    val name =
      user.displayName?.trim()?.takeIf { it.isNotEmpty() }
        ?: user.email?.substringBefore("@")?.takeIf { it.isNotEmpty() }
        ?: "Avcı"
    key(uid) {
      val coopViewModel: CoopViewModel =
        viewModel(
          key = uid,
          factory =
            viewModelFactory {
              initializer {
                val app =
                  checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                  }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val rtdbUrl = app.getString(R.string.rtdb_url)
                val rtdb = FirebaseDatabase.getInstance(rtdbUrl)
                CoopViewModel(
                  repository = CoopRepository(db),
                  realtimeSync = RealtimeSyncRepository(rtdb),
                  currentUserId = uid,
                  displayName = name,
                )
              }
            },
        )
      SonOnDakikaApp(
        engine = gameEngine,
        shareHandler = shareHandler,
        coopViewModel = coopViewModel,
      )
    }
  }
}
