package com.example.game

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.coop.CoopPlayer
import com.example.game.coop.CoopRoom
import com.example.game.coop.GameMode
import com.example.game.coop.UiState
import com.example.game.coop.UserRecord

@Composable
fun MenuScreen(
  snapshot: HudSnapshot,
  currentUserId: String,
  displayName: String,
  selectedMode: GameMode,
  userRecord: UserRecord?,
  micEnabled: Boolean,
  isSpeaking: Boolean,
  speakerMuted: Boolean,
  activeSpeakerName: String?,
  openRoomsState: UiState<List<CoopRoom>>,
  activeRoom: CoopRoom?,
  roomPlayers: List<CoopPlayer>,
  actionError: String?,
  onSelectMode: (GameMode) -> Unit,
  onOpenHeroDialog: () -> Unit,
  onStartSolo: () -> Unit,
  onCreateRoom: () -> Unit,
  onJoinRoom: (String) -> Unit,
  onStartRoomMatch: () -> Unit,
  onLeaveRoom: () -> Unit,
  onMicPermissionResult: (Boolean) -> Unit,
  onToggleMic: (Boolean) -> Unit,
  onToggleSpeaker: () -> Unit,
  onToggleSound: () -> Unit,
  onToggleTestMode: () -> Unit,
  onSignOut: () -> Unit,
) {
  Box(modifier = Modifier.fillMaxSize()) {
    Image(
      painter = painterResource(id = R.drawable.img_menu_bg_1797691973331),
      contentDescription = stringResource(R.string.cd_menu_bg),
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.horizontalGradient(
              colors = listOf(Color(0xEA090C13), Color(0xCC090C13), Color(0x88090C13))
            )
          )
    )

    Column(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 22.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      // Top utility bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Filled.CalendarToday, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
              Text(
                text = "Seed #${snapshot.dailySeed}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }

          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Filled.EmojiEvents, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
              Text(
                text = "En İyi: ${snapshot.bestScore}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          val accLv = userRecord?.accountLevel ?: 1L
          val sp = userRecord?.skillPoints ?: 0L
          Surface(
            onClick = onOpenHeroDialog,
            color = if (sp > 0) MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (sp > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
            modifier = Modifier.height(48.dp).testTag("menu_hero_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = if (sp > 0) "SEV $accLv • +$sp PUAN" else "SEV $accLv • EKİPMAN",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (sp > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
              )
            }
          }

          Text(
            text = displayName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(12.dp),
          ) {
            IconButton(onClick = onToggleSound, modifier = Modifier.testTag("menu_sound_button")) {
              Icon(
                imageVector =
                  if (snapshot.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp
                  else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = stringResource(R.string.cd_sound_toggle),
                tint = if (snapshot.soundEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(12.dp),
          ) {
            IconButton(onClick = onSignOut, modifier = Modifier.testTag("menu_signout_button")) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = "Çıkış yap",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // Main Split Layout: Left Hero Actions | Right Live Open Rooms Panel (No Codes!)
      Row(
        modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Left column: Title + Solo Play + Create Room + Mode toggle
        Column(
          modifier = Modifier.weight(1.05f),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.22f),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
          ) {
            Text(
              text = "HER 5 BÖLÜMDE DEV BOSS SAVAŞI",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFFFF8A95),
              letterSpacing = 1.4.sp,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
          }

          Text(
            text = stringResource(R.string.app_name).uppercase(),
            style = MaterialTheme.typography.displayMedium.copy(fontSize = 38.sp),
            color = MaterialTheme.colorScheme.onBackground,
          )

          Text(
            text = "Tek başına veya arkadaşlarınla aynı arenada hayatta kal.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          // Mode selector pills: CO-OP / ARENA PvP / KULE
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GameMode.entries.forEach { mode ->
              val selected = mode == selectedMode
              val accent =
                when (mode) {
                  GameMode.COOP -> MaterialTheme.colorScheme.secondary
                  GameMode.ARENA -> MaterialTheme.colorScheme.error
                  GameMode.TOWER -> MaterialTheme.colorScheme.tertiary
                }
              Surface(
                onClick = { onSelectMode(mode) },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) accent.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.height(48.dp).testTag("mode_pill_${mode.wireName}"),
              ) {
                Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                  Text(
                    text = mode.shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }

          if (actionError != null) {
            Text(
              text = actionError,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.error,
            )
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Button(
              onClick = onStartSolo,
              shape = RoundedCornerShape(14.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
              modifier = Modifier.height(50.dp).widthIn(min = 148.dp).testTag("menu_play_button"),
            ) {
              Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(22.dp))
              Spacer(Modifier.width(4.dp))
              Text("TEK OYNA", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
            }

            if (activeRoom == null) {
              Button(
                onClick = onCreateRoom,
                shape = RoundedCornerShape(14.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                  ),
                modifier = Modifier.height(50.dp).widthIn(min = 140.dp).testTag("menu_create_room_button"),
              ) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text("ODA AÇ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
              }
            }
          }

          Surface(
            onClick = onToggleTestMode,
            shape = RoundedCornerShape(10.dp),
            color =
              if (snapshot.testModeEnabled) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
              else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            border =
              BorderStroke(
                1.dp,
                if (snapshot.testModeEnabled) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.outline,
              ),
            modifier = Modifier.height(48.dp).testTag("menu_mode_toggle"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = if (snapshot.testModeEnabled) Icons.Filled.Bolt else Icons.Filled.Speed,
                contentDescription = null,
                tint = if (snapshot.testModeEnabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = if (snapshot.testModeEnabled) "Hızlı Mod (Her bölüm 6 sn)" else "Normal Mod (Her bölüm 18 sn)",
                style = MaterialTheme.typography.labelSmall,
                color = if (snapshot.testModeEnabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        // Right column: Live Open Rooms Feed OR Active Room Lobby
        Surface(
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
          shape = RoundedCornerShape(18.dp),
          border =
            BorderStroke(
              1.5.dp,
              if (activeRoom != null) MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f)
              else MaterialTheme.colorScheme.outline.copy(alpha = 0.75f),
            ),
          modifier = Modifier.weight(1f).fillMaxSize(),
        ) {
          if (activeRoom != null) {
            ActiveRoomLobbyPanel(
              room = activeRoom,
              players = roomPlayers,
              isHost = activeRoom.hostId == currentUserId,
              micEnabled = micEnabled,
              isSpeaking = isSpeaking,
              speakerMuted = speakerMuted,
              activeSpeakerName = activeSpeakerName,
              onStart = onStartRoomMatch,
              onLeave = onLeaveRoom,
              onMicPermissionResult = onMicPermissionResult,
              onToggleMic = onToggleMic,
              onToggleSpeaker = onToggleSpeaker,
            )
          } else {
            OpenRoomsFeedPanel(
              openRoomsState = openRoomsState,
              onJoin = onJoinRoom,
              onCreateRoom = onCreateRoom,
            )
          }
        }
      }

      Text(
        text = "Dokunmatik: Ekranda sürükle (otomatik ateş)  •  Klavye: WASD / Ok  •  Seviye: 1 / 2 / 3  •  Bir oda açıldığında burada anında görünür",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun OpenRoomsFeedPanel(
  openRoomsState: UiState<List<CoopRoom>>,
  onJoin: (String) -> Unit,
  onCreateRoom: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Filled.Groups, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
        Text("AÇIK ODALAR", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
      }
      if (openRoomsState is UiState.Success) {
        Text(
          text = "${openRoomsState.data.size} oda",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.secondary,
        )
      }
    }

    when (openRoomsState) {
      UiState.Loading -> {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
        }
      }
      is UiState.Error -> {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = openRoomsState.message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
      is UiState.Success -> {
        val rooms = openRoomsState.data
        if (rooms.isEmpty()) {
          Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "Şu an açık oda yok.",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = "İlk odayı sen aç, arkadaşların ana ekranda görüp katılsın!",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
              onClick = onCreateRoom,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.height(48.dp),
            ) {
              Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Hemen Oda Aç", style = MaterialTheme.typography.labelMedium)
            }
          }
        } else {
          LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rooms, key = { it.id }) { room ->
              val isFull = room.memberUids.size >= room.maxPlayers.toInt()
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  val roomMode = GameMode.fromWire(room.mode)
                  val modeCol =
                    when (roomMode) {
                      GameMode.COOP -> MaterialTheme.colorScheme.secondary
                      GameMode.ARENA -> MaterialTheme.colorScheme.error
                      GameMode.TOWER -> MaterialTheme.colorScheme.tertiary
                    }
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      Surface(color = modeCol.copy(alpha = 0.22f), shape = RoundedCornerShape(5.dp)) {
                        Text(
                          text = roomMode.shortLabel,
                          style = MaterialTheme.typography.labelSmall,
                          color = modeCol,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                      Text(
                        text = room.roomTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Text(
                      text = "${room.memberUids.size}/${room.maxPlayers} oyuncu • ${if (room.testMode) "Hızlı" else "Normal"}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Button(
                    onClick = { onJoin(room.id) },
                    enabled = !isFull,
                    shape = RoundedCornerShape(10.dp),
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                      ),
                    modifier = Modifier.height(48.dp).testTag("join_room_${room.id}"),
                  ) {
                    Text(if (isFull) "DOLU" else "KATIL", style = MaterialTheme.typography.labelLarge)
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ActiveRoomLobbyPanel(
  room: CoopRoom,
  players: List<CoopPlayer>,
  isHost: Boolean,
  micEnabled: Boolean,
  isSpeaking: Boolean,
  speakerMuted: Boolean,
  activeSpeakerName: String?,
  onStart: () -> Unit,
  onLeave: () -> Unit,
  onMicPermissionResult: (Boolean) -> Unit,
  onToggleMic: (Boolean) -> Unit,
  onToggleSpeaker: () -> Unit,
) {
  val palette = listOf(Color(0xFF38BDF8), Color(0xFF2CE59B), Color(0xFFA855F7), Color(0xFFF4B942))
  val roomMode = GameMode.fromWire(room.mode)

  Column(
    modifier = Modifier.fillMaxSize().padding(14.dp),
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = room.roomTitle,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.secondary,
          )
          Text(
            text = "${roomMode.label} • ${room.memberUids.size}/4 oyuncu",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onLeave, modifier = Modifier.testTag("lobby_leave_button")) {
          Icon(Icons.Filled.Close, contentDescription = "Odadan çık", tint = MaterialTheme.colorScheme.error)
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        players.forEach { p ->
          val dotCol = palette[p.colorIndex.toInt().coerceIn(0, 3)]
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            shape = RoundedCornerShape(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.size(10.dp).background(dotCol, CircleShape))
                Text(p.displayName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
              }
              Text(
                text = if (p.userId == room.hostId) "KURUCU" else "HAZIR",
                style = MaterialTheme.typography.labelSmall,
                color = if (p.userId == room.hostId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
              )
            }
          }
        }
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Sesli Sohbet (Sürekli Açık)",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OpenMicVoiceControl(
          micEnabled = micEnabled,
          isSpeaking = isSpeaking,
          speakerMuted = speakerMuted,
          activeSpeakerName = activeSpeakerName,
          compact = false,
          onPermissionResult = onMicPermissionResult,
          onToggleMic = onToggleMic,
          onToggleSpeaker = onToggleSpeaker,
        )
      }

      if (isHost) {
        Button(
          onClick = onStart,
          shape = RoundedCornerShape(12.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("lobby_start_button"),
        ) {
          Icon(Icons.Filled.PlayArrow, null)
          Spacer(Modifier.width(6.dp))
          Text("OYUNU BAŞLAT", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
        }
      } else {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(modifier = Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(
              text = "Oda kurucusunun başlatması bekleniyor...",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}
