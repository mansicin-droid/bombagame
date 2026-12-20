package com.example.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.game.coop.CoopViewModel
import com.example.game.coop.GameMode
import com.example.game.coop.UserRecord
import com.example.game.coop.signOutFromGoogle

@Composable
fun SonOnDakikaApp(
  engine: SurvivorEngine,
  shareHandler: ShareHandler,
  coopViewModel: CoopViewModel,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val openRoomsState by coopViewModel.openRooms.collectAsStateWithLifecycle()
  val activeRoom by coopViewModel.activeRoom.collectAsStateWithLifecycle()
  val roomPlayers by coopViewModel.roomPlayers.collectAsStateWithLifecycle()
  val actionError by coopViewModel.actionError.collectAsStateWithLifecycle()
  val bestRecord by coopViewModel.bestRecord.collectAsStateWithLifecycle()
  val gearInventory by coopViewModel.gearInventory.collectAsStateWithLifecycle()
  val heroBonuses by coopViewModel.heroBonuses.collectAsStateWithLifecycle()
  val micEnabled by coopViewModel.micEnabled.collectAsStateWithLifecycle()
  val isSpeaking by coopViewModel.isSpeaking.collectAsStateWithLifecycle()
  val speakerMuted by coopViewModel.speakerMuted.collectAsStateWithLifecycle()
  val activeSpeakerName by coopViewModel.activeSpeakerName.collectAsStateWithLifecycle()

  var selectedMode by remember { mutableStateOf(GameMode.COOP) }
  var showHeroDialog by remember { mutableStateOf(false) }

  val renderer = remember { ArenaRenderer() }
  var hud by remember { mutableStateOf(engine.buildHudSnapshot()) }
  var frameTick by remember { mutableLongStateOf(0L) }
  var animTimeSec by remember { mutableStateOf(0f) }

  val pressedKeys = remember { mutableSetOf<Key>() }
  val focusRequester = remember { FocusRequester() }

  // Persist every boss loot drop straight to Firestore
  DisposableEffect(engine, coopViewModel) {
    engine.onGearDropped = { drop -> coopViewModel.saveBossLootDrop(drop) }
    onDispose { engine.onGearDropped = null }
  }

  // Feed remote teammate / opponent positions into engine smoothly
  LaunchedEffect(roomPlayers) {
    engine.updateRemotePlayers(roomPlayers, coopViewModel.currentUserId)
  }

  // Auto-start game when host launches the room
  LaunchedEffect(activeRoom?.status, activeRoom?.id) {
    val room = activeRoom ?: return@LaunchedEffect
    if (room.status == "PLAYING" && engine.phase == GamePhase.MENU) {
      showHeroDialog = false
      engine.startNewRun(
        coopSeed = room.seed.toInt(),
        coopEnabled = true,
        forceTestMode = room.testMode,
        mode = GameMode.fromWire(room.mode),
        heroBonuses = heroBonuses,
      )
      hud = engine.buildHudSnapshot()
      runCatching { focusRequester.requestFocus() }
    }
  }

  // Save RPG record (XP, level, skill points, tower floor, PvP wins) when a run ends
  LaunchedEffect(hud.phase) {
    if (hud.phase == GamePhase.GAME_OVER || hud.phase == GamePhase.VICTORY) {
      coopViewModel.saveRunRecord(
        score = hud.score,
        stage = hud.stage,
        towerFloor = hud.towerFloor,
        elapsedSeconds = hud.elapsedSeconds,
        kills = hud.kills,
        bossesDefeated = hud.bossesDefeated,
        pvpWinsEarned = hud.pvpWins,
        xpEarned = hud.earnedAccountXp,
      )
      coopViewModel.finishCurrentRoomIfHost()
    }
  }

  // Main 60fps loop + throttled co-op/PvP sync (~4.5Hz)
  LaunchedEffect(engine) {
    var lastNanos = 0L
    var syncAccum = 0f
    var hostBossSyncAccum = 0f
    while (true) {
      withFrameNanos { nowNanos ->
        val dt =
          if (lastNanos == 0L) 0.016f
          else ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastNanos = nowNanos
        animTimeSec += dt

        if (engine.phase == GamePhase.PLAYING && !engine.joystickActive) {
          var kx = 0f
          var ky = 0f
          if (Key.A in pressedKeys || Key.DirectionLeft in pressedKeys) kx -= 1f
          if (Key.D in pressedKeys || Key.DirectionRight in pressedKeys) kx += 1f
          if (Key.W in pressedKeys || Key.DirectionUp in pressedKeys) ky -= 1f
          if (Key.S in pressedKeys || Key.DirectionDown in pressedKeys) ky += 1f
          engine.inputX = kx
          engine.inputY = ky
        }

        val emitHud = engine.step(dt)
        if (emitHud) {
          hud = engine.buildHudSnapshot()
        }

        if (engine.isCoopSession && (engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.GAME_OVER)) {
          syncAccum += dt
          if (syncAccum >= 0.09f) {
            syncAccum = 0f
            coopViewModel.syncPlayerState(
              posX = engine.playerX,
              posY = engine.playerY,
              hp = engine.playerHp.toInt(),
              maxHp = engine.playerMaxHp.toInt(),
              level = engine.level,
              score = engine.score,
              kills = engine.kills,
              pvpWins = engine.pvpWins,
              alive = engine.playerHp > 0f && engine.pvpRespawnTimer <= 0f,
              facingRight = engine.playerFacingRight,
              attackPulse = engine.myAttackPulse,
              attackAngle = engine.myAttackAngle,
            )
          }
          hostBossSyncAccum += dt
          if (hostBossSyncAccum >= 0.8f && engine.phase == GamePhase.PLAYING) {
            hostBossSyncAccum = 0f
            val boss =
              if (engine.bossIndex in engine.enemies.indices && engine.enemies[engine.bossIndex].active)
                engine.enemies[engine.bossIndex]
              else null
            coopViewModel.syncHostStageAndBoss(
              stage = engine.stage,
              towerFloor = engine.towerFloor,
              bossEngaged = engine.bossSpawned,
              bossHp = boss?.hp?.toLong() ?: 0L,
              bossMaxHp = boss?.maxHp?.toLong()?.coerceAtLeast(1L) ?: 1L,
            )
          }
        }
        frameTick = nowNanos
      }
    }
  }

  DisposableEffect(Unit) {
    runCatching { focusRequester.requestFocus() }
    onDispose { pressedKeys.clear() }
  }

  BackHandler(enabled = hud.phase != GamePhase.MENU) {
    when (hud.phase) {
      GamePhase.PLAYING -> {
        engine.pause()
        hud = engine.buildHudSnapshot()
      }
      GamePhase.PAUSED -> {
        engine.resume()
        hud = engine.buildHudSnapshot()
      }
      GamePhase.GAME_OVER, GamePhase.VICTORY -> {
        coopViewModel.leaveCurrentRoom()
        engine.returnToMenu()
        hud = engine.buildHudSnapshot()
      }
      GamePhase.LEVEL_UP, GamePhase.MENU -> Unit
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .focusRequester(focusRequester)
        .focusable()
        .onKeyEvent { event ->
          val key = event.key
          if (event.type == KeyEventType.KeyDown) {
            pressedKeys.add(key)
            if (hud.phase == GamePhase.LEVEL_UP) {
              when (key) {
                Key.One, Key.NumPad1 -> {
                  engine.selectUpgrade(0)
                  hud = engine.buildHudSnapshot()
                  return@onKeyEvent true
                }
                Key.Two, Key.NumPad2 -> {
                  engine.selectUpgrade(1)
                  hud = engine.buildHudSnapshot()
                  return@onKeyEvent true
                }
                Key.Three, Key.NumPad3 -> {
                  engine.selectUpgrade(2)
                  hud = engine.buildHudSnapshot()
                  return@onKeyEvent true
                }
                else -> Unit
              }
            }
            if (key == Key.P || key == Key.Escape) {
              if (hud.phase == GamePhase.PLAYING) {
                engine.pause()
                hud = engine.buildHudSnapshot()
                return@onKeyEvent true
              } else if (hud.phase == GamePhase.PAUSED) {
                engine.resume()
                hud = engine.buildHudSnapshot()
                return@onKeyEvent true
              }
            }
          } else if (event.type == KeyEventType.KeyUp) {
            pressedKeys.remove(key)
          }
          false
        }
  ) {
    if (hud.phase == GamePhase.MENU) {
      val displayHud =
        hud.copy(
          bestScore = maxOf(hud.bestScore, bestRecord?.score?.toInt() ?: 0),
          bestTimeSeconds = maxOf(hud.bestTimeSeconds, bestRecord?.bestTimeSeconds?.toFloat() ?: 0f),
        )
      MenuScreen(
        snapshot = displayHud,
        currentUserId = coopViewModel.currentUserId,
        displayName = coopViewModel.displayName,
        selectedMode = selectedMode,
        userRecord = bestRecord,
        micEnabled = micEnabled,
        isSpeaking = isSpeaking,
        speakerMuted = speakerMuted,
        activeSpeakerName = activeSpeakerName,
        openRoomsState = openRoomsState,
        activeRoom = activeRoom,
        roomPlayers = roomPlayers,
        actionError = actionError,
        onSelectMode = { selectedMode = it },
        onOpenHeroDialog = { showHeroDialog = true },
        onStartSolo = {
          coopViewModel.leaveCurrentRoom()
          engine.startNewRun(
            coopSeed = null,
            coopEnabled = false,
            mode = selectedMode,
            heroBonuses = heroBonuses,
          )
          hud = engine.buildHudSnapshot()
          runCatching { focusRequester.requestFocus() }
        },
        onCreateRoom = {
          coopViewModel.createOpenRoom(
            seed = engine.dailySeed,
            testMode = engine.testModeEnabled,
            mode = selectedMode,
          )
        },
        onJoinRoom = { roomId ->
          coopViewModel.joinOpenRoom(roomId)
        },
        onStartRoomMatch = {
          coopViewModel.startRoomMatch()
        },
        onLeaveRoom = {
          coopViewModel.leaveCurrentRoom()
        },
        onMicPermissionResult = { granted -> coopViewModel.ensureOpenMicRunning(granted) },
        onToggleMic = { hasPerm -> coopViewModel.toggleMic(hasPerm) },
        onToggleSpeaker = { coopViewModel.toggleSpeakerMute() },
        onToggleSound = {
          engine.toggleSound()
          hud = engine.buildHudSnapshot()
        },
        onToggleTestMode = {
          engine.toggleTestMode()
          hud = engine.buildHudSnapshot()
        },
        onSignOut = {
          coopViewModel.leaveCurrentRoom()
          engine.returnToMenu()
          signOutFromGoogle(credentialManager, scope)
        },
      )

      if (showHeroDialog) {
        HeroGearDialog(
          record = bestRecord ?: UserRecord(),
          bonuses = heroBonuses,
          gearList = gearInventory,
          onUpgradeSkill = { key -> coopViewModel.upgradeSkill(key) },
          onEquipGear = { item -> coopViewModel.equipGear(item) },
          onDismiss = { showHeroDialog = false },
        )
      }
    } else {
      Canvas(
        modifier =
          Modifier.fillMaxSize()
            .pointerInput(hud.phase) {
              if (hud.phase != GamePhase.PLAYING) return@pointerInput
              awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val origin = down.position
                val maxRadius = 74f
                engine.setJoystickInput(true, origin.x, origin.y, origin.x, origin.y, maxRadius)
                do {
                  val event = awaitPointerEvent()
                  val change = event.changes.firstOrNull { it.id == down.id }
                  if (change != null && change.pressed) {
                    val pos = change.position
                    engine.setJoystickInput(true, origin.x, origin.y, pos.x, pos.y, maxRadius)
                    change.consume()
                  } else {
                    break
                  }
                } while (true)
                engine.setJoystickInput(false, 0f, 0f, 0f, 0f, maxRadius)
              }
            }
      ) {
        if (frameTick >= 0L) {
          renderer.drawWorld(this, engine, animTimeSec)
        }
      }

      CombatHud(
        snapshot = hud,
        micEnabled = micEnabled,
        isSpeaking = isSpeaking,
        speakerMuted = speakerMuted,
        activeSpeakerName = activeSpeakerName,
        onMicPermissionResult = { granted -> coopViewModel.ensureOpenMicRunning(granted) },
        onToggleMic = { hasPerm -> coopViewModel.toggleMic(hasPerm) },
        onToggleSpeaker = { coopViewModel.toggleSpeakerMute() },
        onPause = {
          engine.pause()
          hud = engine.buildHudSnapshot()
        },
        onToggleSound = {
          engine.toggleSound()
          hud = engine.buildHudSnapshot()
        },
      )

      when (hud.phase) {
        GamePhase.LEVEL_UP -> {
          LevelUpOverlay(
            options = hud.upgradeOptions,
            onSelect = { idx ->
              engine.selectUpgrade(idx)
              hud = engine.buildHudSnapshot()
            },
          )
        }
        GamePhase.PAUSED -> {
          PauseOverlay(
            soundEnabled = hud.soundEnabled,
            onResume = {
              engine.resume()
              hud = engine.buildHudSnapshot()
            },
            onRestart = {
              engine.startNewRun(
                coopSeed = if (engine.isCoopSession) engine.dailySeed else null,
                coopEnabled = engine.isCoopSession,
                mode = engine.gameMode,
                heroBonuses = heroBonuses,
              )
              hud = engine.buildHudSnapshot()
            },
            onToggleSound = {
              engine.toggleSound()
              hud = engine.buildHudSnapshot()
            },
            onMenu = {
              coopViewModel.leaveCurrentRoom()
              engine.returnToMenu()
              hud = engine.buildHudSnapshot()
            },
          )
        }
        GamePhase.GAME_OVER, GamePhase.VICTORY -> {
          EndRunOverlay(
            snapshot = hud,
            onRestart = {
              engine.startNewRun(
                coopSeed = if (engine.isCoopSession) engine.dailySeed else null,
                coopEnabled = engine.isCoopSession,
                mode = engine.gameMode,
                heroBonuses = heroBonuses,
              )
              hud = engine.buildHudSnapshot()
            },
            onShare = {
              shareHandler.shareScore(
                dateLabel = hud.dateLabel,
                seed = hud.dailySeed,
                score = hud.score,
                formattedTime = GameConfig.formatTime(hud.elapsedSeconds),
                victory = hud.bossesDefeated > 0,
              )
            },
            onMenu = {
              coopViewModel.leaveCurrentRoom()
              engine.returnToMenu()
              hud = engine.buildHudSnapshot()
            },
          )
        }
        GamePhase.MENU, GamePhase.PLAYING -> Unit
      }
    }
  }
}

@Composable
private fun CombatHud(
  snapshot: HudSnapshot,
  micEnabled: Boolean,
  isSpeaking: Boolean,
  speakerMuted: Boolean,
  activeSpeakerName: String?,
  onMicPermissionResult: (Boolean) -> Unit,
  onToggleMic: (Boolean) -> Unit,
  onToggleSpeaker: () -> Unit,
  onPause: () -> Unit,
  onToggleSound: () -> Unit,
) {
  Column(
    modifier =
      Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      val xpPct = (snapshot.xp.toFloat() / snapshot.xpToNext.coerceAtLeast(1)).coerceIn(0f, 1f)
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.secondary,
          shape = RoundedCornerShape(6.dp),
        ) {
          Text(
            text = "${stringResource(R.string.hud_level)} ${snapshot.level}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
          )
        }

        Box(
          modifier =
            Modifier.weight(1f)
              .height(10.dp)
              .clip(RoundedCornerShape(5.dp))
              .background(Color(0xAA141926))
        ) {
          Box(
            modifier =
              Modifier.fillMaxHeight()
                .fillMaxWidth(xpPct)
                .background(MaterialTheme.colorScheme.secondary)
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val hpPct = (snapshot.hp / snapshot.maxHp.coerceAtLeast(1f)).coerceIn(0f, 1f)
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Box(
                modifier =
                  Modifier.width(96.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF2B1419))
              ) {
                Box(
                  modifier =
                    Modifier.fillMaxHeight()
                      .fillMaxWidth(hpPct)
                      .background(if (hpPct < 0.3f) MaterialTheme.colorScheme.error else Color(0xFFFF5F6D))
                )
              }
              Text(
                text = "${snapshot.hp.toInt()}/${snapshot.maxHp.toInt()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }

          if (snapshot.activeWeapons.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              snapshot.activeWeapons.forEach { badge ->
                Surface(
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                  shape = RoundedCornerShape(8.dp),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f)),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                  ) {
                    Icon(
                      imageVector = upgradeIcon(badge.id),
                      contentDescription = badge.id.title,
                      tint = MaterialTheme.colorScheme.tertiary,
                      modifier = Modifier.size(13.dp),
                    )
                    Text("${badge.level}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                  }
                }
              }
            }
          }
        }

        // Center: Mode-specific Stage / Tower Floor / Arena PvP badge
        val remToBoss =
          GameConfig.BOSS_EVERY_N_STAGES - (snapshot.stage % GameConfig.BOSS_EVERY_N_STAGES)
        val centerTitle =
          when (snapshot.gameMode) {
            GameMode.ARENA -> "ARENA • ${snapshot.pvpWins} ZAFER"
            GameMode.TOWER -> if (snapshot.bossSpawned) "KAT ${snapshot.towerFloor} BOSS!" else "KULE • KAT ${snapshot.towerFloor}"
            GameMode.COOP -> if (snapshot.bossSpawned) "BOSS!" else "BÖLÜM ${snapshot.stage}"
          }
        val centerAccent =
          when {
            snapshot.bossSpawned || snapshot.gameMode == GameMode.ARENA -> MaterialTheme.colorScheme.error
            snapshot.gameMode == GameMode.TOWER -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.primary
          }
        Surface(
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, centerAccent.copy(alpha = 0.7f)),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = centerTitle,
                style = MaterialTheme.typography.labelLarge,
                color = centerAccent,
              )
              if (!snapshot.bossSpawned && snapshot.gameMode == GameMode.COOP) {
                Text(
                  text = "• Boss'a $remToBoss",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            if (!snapshot.bossSpawned && snapshot.gameMode != GameMode.ARENA) {
              Box(
                modifier =
                  Modifier.width(120.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF1F2937))
              ) {
                Box(
                  modifier =
                    Modifier.fillMaxHeight()
                      .fillMaxWidth(snapshot.stageProgress)
                      .background(centerAccent)
                )
              }
            }
          }
        }

        // Right: Teammates, Kills, Score, Controls
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (snapshot.isCoop) {
            Surface(
              color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
              shape = RoundedCornerShape(8.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.Filled.Groups, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(14.dp))
                Text("${snapshot.teammateCount + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
              }
            }
          }

          Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f), shape = RoundedCornerShape(10.dp)) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(Icons.Filled.Whatshot, stringResource(R.string.hud_kills), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Text("${snapshot.kills}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(Icons.Filled.Star, stringResource(R.string.hud_score), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                Text("${snapshot.score}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
              }
            }
          }

          Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f), shape = RoundedCornerShape(10.dp)) {
            IconButton(onClick = onToggleSound, modifier = Modifier.testTag("hud_sound_button")) {
              Icon(
                imageVector =
                  if (snapshot.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp
                  else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = stringResource(R.string.cd_sound_toggle),
                tint = MaterialTheme.colorScheme.onSurface,
              )
            }
          }

          Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f), shape = RoundedCornerShape(10.dp)) {
            IconButton(onClick = onPause, modifier = Modifier.testTag("hud_pause_button")) {
              Icon(Icons.Filled.Pause, stringResource(R.string.cd_pause), tint = MaterialTheme.colorScheme.primary)
            }
          }
        }
      }

      // Dramatic Stage / Boss Banner + FXGL-inspired Notification Toast
      if (snapshot.activeNotification != null) {
        val note = snapshot.activeNotification
        val accent = Color(note.accentHex)
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, accent),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = note.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
              )
              Text(
                text = note.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      } else if (snapshot.stageBannerTimer > 0f && snapshot.stageBannerText.isNotEmpty()) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          val isBossBanner = snapshot.bossSpawned || snapshot.stageBannerText.contains("BOSS")
          Surface(
            color =
              if (isBossBanner) MaterialTheme.colorScheme.error.copy(alpha = 0.90f)
              else MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (isBossBanner) Color(0xFFF4B942) else MaterialTheme.colorScheme.primary),
          ) {
            Text(
              text = snapshot.stageBannerText,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 1.6.sp,
              color = if (isBossBanner) Color.White else MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp),
            )
          }
        }
      }
    }

    // Bottom row: Boss HP bar (center) + In-Room Voice PTT (right)
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.Bottom,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      if (snapshot.bossSpawned && snapshot.bossHp > 0f) {
        val bossPct = (snapshot.bossHp / snapshot.bossMaxHp.coerceAtLeast(1f)).coerceIn(0f, 1f)
        Surface(
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.85f)),
          modifier = Modifier.weight(1f).widthIn(max = 460.dp),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "${snapshot.bossTitle}  •  ${snapshot.bossHp.toInt()} / ${snapshot.bossMaxHp.toInt()}",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFFFF8A95),
            )
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .height(11.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(Color(0xFF2B1016))
            ) {
              Box(
                modifier =
                  Modifier.fillMaxHeight()
                    .fillMaxWidth(bossPct)
                    .background(MaterialTheme.colorScheme.error)
              )
            }
          }
        }
      } else {
        Box(modifier = Modifier.weight(1f))
      }

      if (snapshot.isCoop) {
        OpenMicVoiceControl(
          micEnabled = micEnabled,
          isSpeaking = isSpeaking,
          speakerMuted = speakerMuted,
          activeSpeakerName = activeSpeakerName,
          compact = true,
          onPermissionResult = onMicPermissionResult,
          onToggleMic = onToggleMic,
          onToggleSpeaker = onToggleSpeaker,
        )
      }
    }
  }
}
