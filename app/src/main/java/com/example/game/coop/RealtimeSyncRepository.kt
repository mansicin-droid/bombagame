package com.example.game.coop

import android.util.Log
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Ultra-low-latency WebSocket sync via Firebase Realtime Database:
 * - Live player positions, HP, PvP attack pulses (~11Hz, near-zero lag!)
 * - Automatic onDisconnect() cleanup when a player closes the app
 * - Fast Push-to-Talk voice clip delivery in-room
 * Durable data (lobby rooms, RPG level/skills, Boss Gear, records) stays in Cloud Firestore.
 */
class RealtimeSyncRepository(private val rtdb: FirebaseDatabase) {

  fun registerPresenceAndDisconnect(roomId: String, uid: String) {
    runCatching {
      rtdb.getReference("liveRooms/$roomId/players/$uid").onDisconnect().removeValue()
    }
  }

  fun pushPlayerState(
    roomId: String,
    uid: String,
    displayName: String,
    colorIndex: Int,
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
    val payload = mapOf<String, Any>(
      "userId" to uid,
      "displayName" to displayName.trim().take(24).ifEmpty { "Avcı" },
      "colorIndex" to colorIndex.coerceIn(0, 3),
      "posX" to posX.toDouble().coerceIn(-1950.0, 1950.0),
      "posY" to posY.toDouble().coerceIn(-1950.0, 1950.0),
      "hp" to hp.coerceIn(0, 50000),
      "maxHp" to maxHp.coerceIn(1, 50000),
      "level" to level.coerceIn(1, 999),
      "score" to score.coerceIn(0, 50_000_000),
      "kills" to kills.coerceIn(0, 1_000_000),
      "pvpWins" to pvpWins.coerceIn(0, 10_000),
      "alive" to alive,
      "facingRight" to facingRight,
      "attackPulse" to attackPulse.coerceIn(0L, 10_000_000L),
      "attackAngle" to attackAngle.toDouble().coerceIn(-9.5, 9.5),
      "updatedAt" to ServerValue.TIMESTAMP,
    )
    rtdb.getReference("liveRooms/$roomId/players/$uid")
      .setValue(payload)
      .addOnFailureListener { e -> Log.w(TAG, "RTDB player write failed", e) }
  }

  fun pushBossState(
    roomId: String,
    stage: Int,
    towerFloor: Int,
    bossEngaged: Boolean,
    bossHp: Long,
    bossMaxHp: Long,
  ) {
    val payload = mapOf<String, Any>(
      "stage" to stage.coerceIn(1, 999),
      "towerFloor" to towerFloor.coerceIn(1, 999),
      "bossEngaged" to bossEngaged,
      "bossHp" to bossHp.coerceIn(0L, 1_000_000L),
      "bossMaxHp" to bossMaxHp.coerceIn(1L, 1_000_000L),
      "updatedAt" to ServerValue.TIMESTAMP,
    )
    rtdb.getReference("liveRooms/$roomId/boss")
      .setValue(payload)
      .addOnFailureListener { e -> Log.w(TAG, "RTDB boss write failed", e) }
  }

  fun pushVoiceClip(
    roomId: String,
    senderId: String,
    senderName: String,
    audioBase64: String,
    durationMs: Long,
  ) {
    val ref = rtdb.getReference("liveRooms/$roomId/voice").push()
    val payload = mapOf<String, Any>(
      "senderId" to senderId,
      "senderName" to senderName.trim().take(24).ifEmpty { "Avcı" },
      "audioBase64" to audioBase64,
      "durationMs" to durationMs.coerceIn(100L, 4000L),
      "createdAt" to ServerValue.TIMESTAMP,
    )
    ref.setValue(payload)
      .addOnFailureListener { e -> Log.w(TAG, "RTDB voice write failed", e) }
  }

  fun removePlayer(roomId: String, uid: String) {
    runCatching { rtdb.getReference("liveRooms/$roomId/players/$uid").removeValue() }
  }

  fun cleanupRoom(roomId: String) {
    runCatching { rtdb.getReference("liveRooms/$roomId").removeValue() }
  }

  fun observeLivePlayers(roomId: String): Flow<List<CoopPlayer>> = callbackFlow {
    val ref = rtdb.getReference("liveRooms/$roomId/players")
    val listener = object : ValueEventListener {
      override fun onDataChange(snapshot: DataSnapshot) {
        val list = mutableListOf<CoopPlayer>()
        for (child in snapshot.children) {
          val userId = child.child("userId").getValue(String::class.java) ?: continue
          list.add(
            CoopPlayer(
              id = userId,
              userId = userId,
              displayName = child.child("displayName").getValue(String::class.java) ?: "Avcı",
              colorIndex = child.child("colorIndex").getValue(Long::class.java) ?: 0L,
              posX = child.child("posX").getValue(Double::class.java) ?: 0.0,
              posY = child.child("posY").getValue(Double::class.java) ?: 0.0,
              hp = child.child("hp").getValue(Long::class.java) ?: 100L,
              maxHp = child.child("maxHp").getValue(Long::class.java) ?: 100L,
              level = child.child("level").getValue(Long::class.java) ?: 1L,
              score = child.child("score").getValue(Long::class.java) ?: 0L,
              kills = child.child("kills").getValue(Long::class.java) ?: 0L,
              pvpWins = child.child("pvpWins").getValue(Long::class.java) ?: 0L,
              alive = child.child("alive").getValue(Boolean::class.java) ?: true,
              ready = true,
              facingRight = child.child("facingRight").getValue(Boolean::class.java) ?: true,
              attackPulse = child.child("attackPulse").getValue(Long::class.java) ?: 0L,
              attackAngle = child.child("attackAngle").getValue(Double::class.java) ?: 0.0,
            )
          )
        }
        trySend(list.sortedBy { it.colorIndex })
      }

      override fun onCancelled(error: DatabaseError) {
        Log.w(TAG, "RTDB live players cancelled: ${error.message}")
      }
    }
    ref.addValueEventListener(listener)
    awaitClose { ref.removeEventListener(listener) }
  }

  fun observeLiveVoiceClips(roomId: String): Flow<VoiceClip> = callbackFlow {
    val ref = rtdb.getReference("liveRooms/$roomId/voice").limitToLast(1)
    val startMs = System.currentTimeMillis() - 1500L
    val listener = object : ChildEventListener {
      override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
        val createdAt = snapshot.child("createdAt").getValue(Long::class.java) ?: 0L
        if (createdAt in 1 until startMs) return
        val senderId = snapshot.child("senderId").getValue(String::class.java) ?: return
        val audio = snapshot.child("audioBase64").getValue(String::class.java) ?: return
        val name = snapshot.child("senderName").getValue(String::class.java) ?: "Avcı"
        val dur = snapshot.child("durationMs").getValue(Long::class.java) ?: 1000L
        val id = snapshot.key ?: return
        trySend(VoiceClip(id = id, senderId = senderId, senderName = name, audioBase64 = audio, durationMs = dur))
      }

      override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
      override fun onChildRemoved(snapshot: DataSnapshot) = Unit
      override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
      override fun onCancelled(error: DatabaseError) {
        Log.w(TAG, "RTDB live voice cancelled: ${error.message}")
      }
    }
    ref.addChildEventListener(listener)
    awaitClose { ref.removeEventListener(listener) }
  }

  private companion object {
    const val TAG = "RtdbSync"
  }
}
