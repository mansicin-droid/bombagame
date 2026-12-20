package com.example.game.coop

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CoopViewModel(
  private val repository: CoopRepository,
  private val realtimeSync: RealtimeSyncRepository? = null,
  val currentUserId: String,
  val displayName: String,
) : ViewModel() {

  val voiceManager = VoiceChatManager()

  val openRooms: StateFlow<UiState<List<CoopRoom>>> =
    repository
      .observeOpenRooms()
      .map<List<CoopRoom>, UiState<List<CoopRoom>>> { UiState.Success(it) }
      .catch { error ->
        val fsErr =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val root = fsErr ?: error
        Log.w(TAG, "Error observing open rooms", root)
        emit(UiState.Error(root.message ?: "Açık odalar yüklenemedi"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val bestRecord: StateFlow<UserRecord?> =
    repository
      .observeBestRecord(currentUserId)
      .catch { error ->
        val fsErr =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        Log.w(TAG, "Error observing best record", fsErr ?: error)
        emit(null)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null,
      )

  val gearInventory: StateFlow<List<GearItem>> =
    repository
      .observeGearInventory(currentUserId)
      .catch { error ->
        val fsErr =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        Log.w(TAG, "Error observing gear", fsErr ?: error)
        emit(emptyList())
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList(),
      )

  val heroBonuses: StateFlow<HeroBonuses> =
    combine(bestRecord, gearInventory) { rec, gear -> HeroBonuses.compute(rec, gear) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = HeroBonuses(),
      )

  private val _activeRoom = MutableStateFlow<CoopRoom?>(null)
  val activeRoom: StateFlow<CoopRoom?> = _activeRoom.asStateFlow()

  private val _roomPlayers = MutableStateFlow<List<CoopPlayer>>(emptyList())
  val roomPlayers: StateFlow<List<CoopPlayer>> = _roomPlayers.asStateFlow()

  private val _actionError = MutableStateFlow<String?>(null)
  val actionError: StateFlow<String?> = _actionError.asStateFlow()

  private val _micEnabled = MutableStateFlow(true)
  val micEnabled: StateFlow<Boolean> = _micEnabled.asStateFlow()

  private val _isSpeaking = MutableStateFlow(false)
  val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

  private val _speakerMuted = MutableStateFlow(false)
  val speakerMuted: StateFlow<Boolean> = _speakerMuted.asStateFlow()

  private val _activeSpeakerName = MutableStateFlow<String?>(null)
  val activeSpeakerName: StateFlow<String?> = _activeSpeakerName.asStateFlow()

  private var roomJob: Job? = null
  private var playersJob: Job? = null
  private var voiceJob: Job? = null
  private var captureJob: Job? = null
  private var lastSyncedMembers: List<String> = emptyList()
  private val seenVoiceClipIds = HashSet<String>()
  private var initialVoiceBatchSkipped = false

  fun clearError() {
    _actionError.value = null
  }

  fun createOpenRoom(seed: Int, testMode: Boolean, mode: GameMode) {
    viewModelScope.launch {
      _actionError.value = null
      repository
        .createOpenRoom(displayName = displayName, seed = seed, testMode = testMode, mode = mode)
        .onSuccess { room -> attachRoomListeners(room.id) }
        .onFailure { err -> _actionError.value = err.message ?: "Oda açılamadı." }
    }
  }

  fun joinOpenRoom(roomId: String) {
    viewModelScope.launch {
      _actionError.value = null
      repository
        .joinRoom(roomId = roomId, displayName = displayName)
        .onSuccess { room -> attachRoomListeners(room.id) }
        .onFailure { err -> _actionError.value = err.message ?: "Odaya katılınamadı." }
    }
  }

  fun startRoomMatch() {
    val room = _activeRoom.value ?: return
    if (room.hostId != currentUserId) return
    viewModelScope.launch {
      repository.startRoomGame(room.id).onFailure { err ->
        _actionError.value = err.message ?: "Oyun başlatılamadı."
      }
    }
  }

  fun leaveCurrentRoom() {
    val room = _activeRoom.value ?: return
    stopOpenMic()
    detachRoomListeners()
    if (room.hostId == currentUserId) {
      realtimeSync?.cleanupRoom(room.id)
    } else {
      realtimeSync?.removePlayer(room.id, currentUserId)
    }
    _activeRoom.value = null
    _roomPlayers.value = emptyList()
    _activeSpeakerName.value = null
    lastSyncedMembers = emptyList()
    seenVoiceClipIds.clear()
    viewModelScope.launch { repository.leaveOrCloseRoom(room) }
  }

  fun finishCurrentRoomIfHost() {
    val room = _activeRoom.value ?: return
    if (room.hostId != currentUserId || room.status == "FINISHED") return
    viewModelScope.launch { repository.finishRoom(room.id) }
  }

  fun syncPlayerState(
    posX: Float,
    posY: Float,
    hp: Int,
    maxHp: Int,
    level: Int,
    score: Int,
    kills: Int,
    pvpWins: Int,
    alive: Boolean,
    facingRight: Boolean,
    attackPulse: Long,
    attackAngle: Float,
  ) {
    val room = _activeRoom.value ?: return
    if (room.status != "PLAYING") return
    val colorIdx = room.memberUids.indexOf(currentUserId).coerceIn(0, 3)
    if (realtimeSync != null) {
      realtimeSync.pushPlayerState(
        roomId = room.id,
        uid = currentUserId,
        displayName = displayName,
        colorIndex = colorIdx,
        posX = posX,
        posY = posY,
        hp = hp,
        maxHp = maxHp,
        level = level,
        score = score,
        kills = kills,
        pvpWins = pvpWins,
        alive = alive,
        facingRight = facingRight,
        attackPulse = attackPulse,
        attackAngle = attackAngle,
      )
      return
    }
    viewModelScope.launch {
      repository.updatePlayerLiveState(
        roomId = room.id,
        displayName = displayName,
        colorIndex = colorIdx,
        posX = posX,
        posY = posY,
        hp = hp,
        maxHp = maxHp,
        level = level,
        score = score,
        kills = kills,
        pvpWins = pvpWins,
        alive = alive,
        facingRight = facingRight,
        attackPulse = attackPulse,
        attackAngle = attackAngle,
        memberUids = room.memberUids,
      )
    }
  }

  fun syncHostStageAndBoss(
    stage: Int,
    towerFloor: Int,
    bossEngaged: Boolean,
    bossHp: Long,
    bossMaxHp: Long,
  ) {
    val room = _activeRoom.value ?: return
    if (room.hostId != currentUserId || room.status != "PLAYING") return
    realtimeSync?.pushBossState(room.id, stage, towerFloor, bossEngaged, bossHp, bossMaxHp)
    viewModelScope.launch {
      repository.updateHostStageAndBoss(room.id, stage, towerFloor, bossEngaged, bossHp, bossMaxHp)
    }
  }

  /** Starts the continuous open-mic stream if in a room, mic is unmuted, and RECORD_AUDIO is granted. */
  fun ensureOpenMicRunning(hasMicPermission: Boolean) {
    val room = _activeRoom.value ?: return
    if (!_micEnabled.value || !hasMicPermission) {
      stopOpenMic()
      return
    }
    if (captureJob?.isActive == true) return
    captureJob = viewModelScope.launch {
      voiceManager.runOpenMicLoop(
        onSpeakingChanged = { speaking -> _isSpeaking.value = speaking },
        onVoiceChunk = { clip ->
          val active = _activeRoom.value ?: return@runOpenMicLoop
          if (realtimeSync != null) {
            realtimeSync.pushVoiceClip(
              roomId = active.id,
              senderId = currentUserId,
              senderName = displayName,
              audioBase64 = clip.base64,
              durationMs = clip.durationMs,
            )
          } else {
            repository.sendVoiceClip(
              roomId = active.id,
              senderName = displayName,
              audioBase64 = clip.base64,
              durationMs = clip.durationMs,
              memberUids = active.memberUids,
            )
          }
        },
      )
    }
  }

  fun toggleMic(hasMicPermission: Boolean) {
    val next = !_micEnabled.value
    _micEnabled.value = next
    if (next && hasMicPermission) {
      ensureOpenMicRunning(true)
    } else {
      stopOpenMic()
    }
  }

  fun stopOpenMic() {
    voiceManager.stopOpenMic()
    captureJob?.cancel()
    captureJob = null
    _isSpeaking.value = false
  }

  fun toggleSpeakerMute() {
    val next = !_speakerMuted.value
    _speakerMuted.value = next
    voiceManager.speakerMuted = next
  }

  fun saveBossLootDrop(item: GearItem) {
    viewModelScope.launch {
      repository.saveGearDrop(item).onSuccess { newId ->
        // Auto-equip if that slot is currently empty!
        val cur = bestRecord.value ?: UserRecord()
        val updated =
          when (item.slot) {
            "WEAPON" -> if (cur.equippedWeaponId.isEmpty()) cur.copy(equippedWeaponId = newId) else null
            "ARMOR" -> if (cur.equippedArmorId.isEmpty()) cur.copy(equippedArmorId = newId) else null
            "BOOTS" -> if (cur.equippedBootsId.isEmpty()) cur.copy(equippedBootsId = newId) else null
            else -> null
          }
        if (updated != null) {
          repository.saveHeroRecord(updated)
        }
      }
    }
  }

  fun equipGear(item: GearItem) {
    viewModelScope.launch {
      val cur = bestRecord.value ?: UserRecord()
      val updated =
        when (item.slot) {
          "WEAPON" -> cur.copy(equippedWeaponId = item.id)
          "ARMOR" -> cur.copy(equippedArmorId = item.id)
          "BOOTS" -> cur.copy(equippedBootsId = item.id)
          else -> cur
        }
      repository.saveHeroRecord(updated)
    }
  }

  fun upgradeSkill(skillKey: String) {
    viewModelScope.launch {
      val cur = bestRecord.value ?: UserRecord()
      if (cur.skillPoints <= 0L) return@launch
      val updated =
        when (skillKey) {
          "HP" -> if (cur.skillHpLv < 50L) cur.copy(skillPoints = cur.skillPoints - 1, skillHpLv = cur.skillHpLv + 1) else return@launch
          "DMG" -> if (cur.skillDmgLv < 50L) cur.copy(skillPoints = cur.skillPoints - 1, skillDmgLv = cur.skillDmgLv + 1) else return@launch
          "CRIT" -> if (cur.skillCritLv < 50L) cur.copy(skillPoints = cur.skillPoints - 1, skillCritLv = cur.skillCritLv + 1) else return@launch
          "SPD" -> if (cur.skillSpeedLv < 50L) cur.copy(skillPoints = cur.skillPoints - 1, skillSpeedLv = cur.skillSpeedLv + 1) else return@launch
          else -> return@launch
        }
      repository.saveHeroRecord(updated)
    }
  }

  fun saveRunRecord(
    score: Int,
    stage: Int,
    towerFloor: Int,
    elapsedSeconds: Float,
    kills: Int,
    bossesDefeated: Int,
    pvpWinsEarned: Int,
    xpEarned: Int,
  ) {
    viewModelScope.launch {
      val cur = bestRecord.value ?: UserRecord()
      var accLv = cur.accountLevel.coerceAtLeast(1L)
      var accXp = cur.accountXp + xpEarned.coerceAtLeast(0).toLong()
      var sp = cur.skillPoints

      while (accLv < 500L && accXp >= HeroBonuses.xpForLevel(accLv.toInt())) {
        accXp -= HeroBonuses.xpForLevel(accLv.toInt())
        accLv++
        sp++
      }

      val merged = cur.copy(
        score = maxOf(score.toLong(), cur.score),
        bestStage = maxOf(stage.toLong(), cur.bestStage),
        bestTowerFloor = maxOf(towerFloor.toLong(), cur.bestTowerFloor),
        bestTimeSeconds = maxOf(elapsedSeconds.toDouble(), cur.bestTimeSeconds),
        bestKills = maxOf(kills.toLong(), cur.bestKills),
        bossesDefeated = cur.bossesDefeated + bossesDefeated.toLong(),
        pvpWins = cur.pvpWins + pvpWinsEarned.toLong(),
        accountLevel = accLv,
        accountXp = accXp,
        skillPoints = sp.coerceAtMost(1000L),
      )
      repository.saveHeroRecord(merged)
    }
  }

  private fun attachRoomListeners(roomId: String) {
    detachRoomListeners()
    seenVoiceClipIds.clear()
    initialVoiceBatchSkipped = false
    realtimeSync?.registerPresenceAndDisconnect(roomId, currentUserId)

    roomJob =
      viewModelScope.launch {
        repository
          .observeRoom(roomId)
          .catch { error ->
            val fsErr =
              generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing room $roomId", fsErr ?: error)
            emit(null)
          }
          .collect { room ->
            _activeRoom.value = room
            if (room == null) {
              _roomPlayers.value = emptyList()
              return@collect
            }
            if (room.hostId == currentUserId && room.memberUids != lastSyncedMembers) {
              lastSyncedMembers = room.memberUids
              repository.syncPlayerMemberLists(room.id, room.memberUids)
            }
          }
      }

    playersJob =
      viewModelScope.launch {
        if (realtimeSync != null) {
          realtimeSync.observeLivePlayers(roomId).collect { list ->
            if (list.isNotEmpty()) _roomPlayers.value = list
          }
        } else {
          repository
            .observeRoomPlayers(roomId)
            .catch { error ->
              val fsErr =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (fsErr == null && error is CancellationException) throw error
              Log.w(TAG, "Error observing players in $roomId", fsErr ?: error)
              emit(emptyList())
            }
            .collect { list -> _roomPlayers.value = list }
        }
      }

    voiceJob =
      viewModelScope.launch {
        if (realtimeSync != null) {
          realtimeSync.observeLiveVoiceClips(roomId).collect { clip ->
            if (clip.id.isBlank() || clip.id in seenVoiceClipIds) return@collect
            seenVoiceClipIds.add(clip.id)
            if (clip.senderId != currentUserId && !_speakerMuted.value) {
              launch {
                _activeSpeakerName.value = clip.senderName
                voiceManager.playClipBase64(clip.audioBase64)
                if (_activeSpeakerName.value == clip.senderName) {
                  _activeSpeakerName.value = null
                }
              }
            }
          }
        } else {
          repository
            .observeVoiceClips(roomId)
            .catch { error ->
              val fsErr =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (fsErr == null && error is CancellationException) throw error
              Log.w(TAG, "Error observing voice in $roomId", fsErr ?: error)
              emit(emptyList())
            }
            .collect { clips ->
              if (!initialVoiceBatchSkipped) {
                initialVoiceBatchSkipped = true
                clips.forEach { seenVoiceClipIds.add(it.id) }
                return@collect
              }
              for (clip in clips) {
                if (clip.id.isBlank() || clip.id in seenVoiceClipIds) continue
                seenVoiceClipIds.add(clip.id)
                if (clip.senderId != currentUserId && !_speakerMuted.value) {
                  launch {
                    _activeSpeakerName.value = clip.senderName
                    voiceManager.playClipBase64(clip.audioBase64)
                    if (_activeSpeakerName.value == clip.senderName) {
                      _activeSpeakerName.value = null
                    }
                  }
                }
                if (clips.size > 12 && (clip.senderId == currentUserId || _activeRoom.value?.hostId == currentUserId)) {
                  launch { repository.deleteVoiceClip(roomId, clip.id) }
                }
              }
            }
        }
      }
  }

  private fun detachRoomListeners() {
    roomJob?.cancel()
    playersJob?.cancel()
    voiceJob?.cancel()
    captureJob?.cancel()
    roomJob = null
    playersJob = null
    voiceJob = null
    captureJob = null
  }

  override fun onCleared() {
    super.onCleared()
    stopOpenMic()
    detachRoomListeners()
  }

  private companion object {
    const val TAG = "CoopVM"
  }
}
