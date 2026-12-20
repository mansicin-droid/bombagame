package com.example.game.coop

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class CoopRepository(private val db: FirebaseFirestore) {
  private val auth = Firebase.auth

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("Önce Google ile giriş yapmalısınız.")
  }

  private fun sanitizeName(raw: String?): String {
    val cleaned = raw?.trim()?.take(24).orEmpty()
    return if (cleaned.isNotEmpty()) cleaned else "Avcı"
  }

  /** Live feed of all WAITING open rooms shown directly on the main screen. */
  fun observeOpenRooms(): Flow<List<CoopRoom>> = flow {
    val uid = requireUserId()
    val path = "rooms"
    emitAll(
      db.collection(path)
        .whereEqualTo("status", "WAITING")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(CoopRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt?.seconds ?: 0L }
        }
        .catch { error ->
          val fsErr =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (fsErr == null && error is CancellationException) throw error
          val ex = fsErr ?: (error as? Exception)
          if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeRoom(roomId: String): Flow<CoopRoom?> = flow {
    val uid = requireUserId()
    val path = "rooms/$roomId"
    emitAll(
      db.collection("rooms")
        .document(roomId)
        .snapshots()
        .map { snap ->
          if (!snap.exists()) null
          else snap.toObject(CoopRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          val fsErr =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (fsErr == null && error is CancellationException) throw error
          val ex = fsErr ?: (error as? Exception)
          if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  fun observeRoomPlayers(roomId: String): Flow<List<CoopPlayer>> = flow {
    val uid = requireUserId()
    val path = "rooms/$roomId/players"
    emitAll(
      db.collection("rooms")
        .document(roomId)
        .collection("players")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(CoopPlayer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.colorIndex }
        }
        .catch { error ->
          val fsErr =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (fsErr == null && error is CancellationException) throw error
          val ex = fsErr ?: (error as? Exception)
          if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeVoiceClips(roomId: String): Flow<List<VoiceClip>> = flow {
    val uid = requireUserId()
    val path = "rooms/$roomId/voice"
    emitAll(
      db.collection("rooms")
        .document(roomId)
        .collection("voice")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(VoiceClip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
        }
        .catch { error ->
          val fsErr =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (fsErr == null && error is CancellationException) throw error
          val ex = fsErr ?: (error as? Exception)
          if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeBestRecord(userId: String): Flow<UserRecord?> = flow {
    val path = "users/$userId/records/best"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("records")
        .document("best")
        .snapshots()
        .map { snap ->
          if (!snap.exists()) null
          else snap.toObject(UserRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          val fsErr =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (fsErr == null && error is CancellationException) throw error
          val ex = fsErr ?: (error as? Exception)
          if (ex != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(ex, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  fun observeGearInventory(userId: String): Flow<List<GearItem>> = flow {
    val path = "users/$userId/gear"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("gear")
        .snapshots()
        .map { snap ->
          snap.toObjects(GearItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending {
              val r = GearRarity.fromWire(it.rarity).ordinal
              r * 1000L + (it.attackBonus * 4 + it.hpBonus + it.speedBonus * 2 + it.critBonus * 10)
            }
        }
        .catch { error ->
          val fsErr =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (fsErr == null && error is CancellationException) throw error
          val ex = fsErr ?: (error as? Exception)
          if (ex != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(ex, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun createOpenRoom(
    displayName: String,
    seed: Int,
    testMode: Boolean,
    mode: GameMode,
  ): Result<CoopRoom> {
    var path = "rooms"
    return try {
      val uid = requireUserId()
      val hostName = sanitizeName(displayName)
      val roomTitle = "$hostName - ${mode.shortLabel}".take(40)
      val docRef = db.collection("rooms").document()
      path = docRef.path
      val roomData =
        mapOf(
          "hostId" to uid,
          "hostName" to hostName,
          "roomTitle" to roomTitle,
          "mode" to mode.wireName,
          "status" to "WAITING",
          "seed" to seed.toLong(),
          "stage" to 1L,
          "towerFloor" to 1L,
          "bossEngaged" to false,
          "bossHp" to 0L,
          "bossMaxHp" to 1L,
          "memberUids" to listOf(uid),
          "maxPlayers" to 4L,
          "testMode" to testMode,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(roomData).await()

      val playerRef = docRef.collection("players").document(uid)
      playerRef
        .set(
          mapOf(
            "userId" to uid,
            "displayName" to hostName,
            "colorIndex" to 0L,
            "posX" to 0.0,
            "posY" to 0.0,
            "hp" to 100L,
            "maxHp" to 100L,
            "level" to 1L,
            "score" to 0L,
            "kills" to 0L,
            "pvpWins" to 0L,
            "alive" to true,
            "ready" to true,
            "facingRight" to true,
            "attackPulse" to 0L,
            "attackAngle" to 0.0,
            "memberUids" to listOf(uid),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      Result.success(
        CoopRoom(
          id = docRef.id,
          hostId = uid,
          hostName = hostName,
          roomTitle = roomTitle,
          mode = mode.wireName,
          status = "WAITING",
          seed = seed.toLong(),
          stage = 1L,
          towerFloor = 1L,
          bossEngaged = false,
          bossHp = 0L,
          bossMaxHp = 1L,
          memberUids = listOf(uid),
          maxPlayers = 4L,
          testMode = testMode,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun joinRoom(roomId: String, displayName: String): Result<CoopRoom> {
    val path = "rooms/$roomId"
    return try {
      val uid = requireUserId()
      val name = sanitizeName(displayName)
      val roomRef = db.collection("rooms").document(roomId)
      val snap = roomRef.get().await()
      if (!snap.exists()) return Result.failure(IllegalStateException("Oda bulunamadı."))
      val room =
        snap.toObject(CoopRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          ?: return Result.failure(IllegalStateException("Oda verisi okunamadı."))
      if (room.status != "WAITING") {
        return Result.failure(IllegalStateException("Bu oda zaten başlamış."))
      }
      if (room.memberUids.size >= 4 && uid !in room.memberUids) {
        return Result.failure(IllegalStateException("Oda dolu (4/4)."))
      }

      val updatedMembers =
        if (uid in room.memberUids) room.memberUids else room.memberUids + uid

      if (uid !in room.memberUids) {
        roomRef
          .update(
            mapOf(
              "memberUids" to updatedMembers,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }

      val colorIdx = updatedMembers.indexOf(uid).coerceIn(0, 3).toLong()
      val offsetX = ((colorIdx - 1.5) * 65.0).coerceIn(-160.0, 160.0)
      val playerRef = roomRef.collection("players").document(uid)
      playerRef
        .set(
          mapOf(
            "userId" to uid,
            "displayName" to name,
            "colorIndex" to colorIdx,
            "posX" to offsetX,
            "posY" to (Random.nextDouble(-30.0, 30.0)),
            "hp" to 100L,
            "maxHp" to 100L,
            "level" to 1L,
            "score" to 0L,
            "kills" to 0L,
            "pvpWins" to 0L,
            "alive" to true,
            "ready" to true,
            "facingRight" to true,
            "attackPulse" to 0L,
            "attackAngle" to 0.0,
            "memberUids" to updatedMembers,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      Result.success(room.copy(memberUids = updatedMembers))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  /** Host keeps denormalized memberUids synced across existing player docs whenever friends join. */
  suspend fun syncPlayerMemberLists(roomId: String, memberUids: List<String>): Result<Unit> {
    val path = "rooms/$roomId/players"
    return try {
      requireUserId()
      val batch = db.batch()
      val col = db.collection("rooms").document(roomId).collection("players")
      for (memberUid in memberUids) {
        val docRef = col.document(memberUid)
        batch.update(
          docRef,
          mapOf(
            "memberUids" to memberUids,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun startRoomGame(roomId: String): Result<Unit> {
    val path = "rooms/$roomId"
    return try {
      requireUserId()
      db.collection("rooms")
        .document(roomId)
        .update(
          mapOf(
            "status" to "PLAYING",
            "stage" to 1L,
            "towerFloor" to 1L,
            "bossEngaged" to false,
            "bossHp" to 0L,
            "bossMaxHp" to 1L,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateHostStageAndBoss(
    roomId: String,
    stage: Int,
    towerFloor: Int,
    bossEngaged: Boolean,
    bossHp: Long,
    bossMaxHp: Long,
  ): Result<Unit> {
    val path = "rooms/$roomId"
    return try {
      requireUserId()
      db.collection("rooms")
        .document(roomId)
        .update(
          mapOf(
            "stage" to stage.toLong().coerceIn(1L, 999L),
            "towerFloor" to towerFloor.toLong().coerceIn(1L, 999L),
            "bossEngaged" to bossEngaged,
            "bossHp" to bossHp.coerceIn(0L, 1_000_000L),
            "bossMaxHp" to bossMaxHp.coerceIn(1L, 1_000_000L),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun finishRoom(roomId: String): Result<Unit> {
    val path = "rooms/$roomId"
    return try {
      requireUserId()
      db.collection("rooms")
        .document(roomId)
        .update(
          mapOf(
            "status" to "FINISHED",
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updatePlayerLiveState(
    roomId: String,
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
    memberUids: List<String>,
  ): Result<Unit> {
    var path = "rooms/$roomId/players"
    return try {
      val uid = requireUserId()
      val ref = db.collection("rooms").document(roomId).collection("players").document(uid)
      path = ref.path
      ref
        .update(
          mapOf(
            "displayName" to sanitizeName(displayName),
            "colorIndex" to colorIndex.coerceIn(0, 3).toLong(),
            "posX" to posX.toDouble().coerceIn(-1950.0, 1950.0),
            "posY" to posY.toDouble().coerceIn(-1950.0, 1950.0),
            "hp" to hp.coerceIn(0, 50000).toLong(),
            "maxHp" to maxHp.coerceIn(1, 50000).toLong(),
            "level" to level.coerceIn(1, 999).toLong(),
            "score" to score.coerceIn(0, 50_000_000).toLong(),
            "kills" to kills.coerceIn(0, 1_000_000).toLong(),
            "pvpWins" to pvpWins.coerceIn(0, 10_000).toLong(),
            "alive" to alive,
            "ready" to true,
            "facingRight" to facingRight,
            "attackPulse" to attackPulse.coerceIn(0L, 10_000_000L),
            "attackAngle" to attackAngle.toDouble().coerceIn(-9.5, 9.5),
            "memberUids" to memberUids,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun sendVoiceClip(
    roomId: String,
    senderName: String,
    audioBase64: String,
    durationMs: Long,
    memberUids: List<String>,
  ): Result<Unit> {
    var path = "rooms/$roomId/voice"
    return try {
      val uid = requireUserId()
      val ref = db.collection("rooms").document(roomId).collection("voice").document()
      path = ref.path
      ref
        .set(
          mapOf(
            "senderId" to uid,
            "senderName" to sanitizeName(senderName),
            "audioBase64" to audioBase64,
            "durationMs" to durationMs.coerceIn(100L, 4000L),
            "memberUids" to memberUids,
            "createdAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteVoiceClip(roomId: String, clipId: String) {
    runCatching {
      db.collection("rooms").document(roomId).collection("voice").document(clipId).delete().await()
    }
  }

  suspend fun leaveOrCloseRoom(room: CoopRoom): Result<Unit> {
    val path = "rooms/${room.id}"
    return try {
      val uid = requireUserId()
      val roomRef = db.collection("rooms").document(room.id)
      if (room.hostId == uid) {
        for (memberUid in room.memberUids) {
          runCatching { roomRef.collection("players").document(memberUid).delete().await() }
        }
        roomRef.delete().await()
      } else {
        if (room.status == "WAITING") {
          val remaining = room.memberUids.filter { it != uid }
          if (remaining.isNotEmpty()) {
            roomRef
              .update(
                mapOf(
                  "memberUids" to remaining,
                  "updatedAt" to FieldValue.serverTimestamp(),
                )
              )
              .await()
          }
        }
        runCatching { roomRef.collection("players").document(uid).delete().await() }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun saveHeroRecord(record: UserRecord): Result<Unit> {
    var path = "users/unknown/records/best"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid).collection("records").document("best")
      path = docRef.path
      docRef
        .set(
          mapOf(
            "score" to record.score.coerceIn(0L, 50_000_000L),
            "bestStage" to record.bestStage.coerceIn(1L, 999L),
            "bestTowerFloor" to record.bestTowerFloor.coerceIn(1L, 999L),
            "bestTimeSeconds" to record.bestTimeSeconds.coerceIn(0.0, 86400.0),
            "bestKills" to record.bestKills.coerceIn(0L, 1_000_000L),
            "bossesDefeated" to record.bossesDefeated.coerceIn(0L, 10_000L),
            "pvpWins" to record.pvpWins.coerceIn(0L, 100_000L),
            "accountLevel" to record.accountLevel.coerceIn(1L, 500L),
            "accountXp" to record.accountXp.coerceIn(0L, 10_000_000L),
            "skillPoints" to record.skillPoints.coerceIn(0L, 1000L),
            "skillHpLv" to record.skillHpLv.coerceIn(0L, 50L),
            "skillDmgLv" to record.skillDmgLv.coerceIn(0L, 50L),
            "skillCritLv" to record.skillCritLv.coerceIn(0L, 50L),
            "skillSpeedLv" to record.skillSpeedLv.coerceIn(0L, 50L),
            "equippedWeaponId" to record.equippedWeaponId.take(128),
            "equippedArmorId" to record.equippedArmorId.take(128),
            "equippedBootsId" to record.equippedBootsId.take(128),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun saveGearDrop(item: GearItem): Result<String> {
    var path = "users/unknown/gear"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid).collection("gear").document()
      path = docRef.path
      docRef
        .set(
          mapOf(
            "slot" to item.slot,
            "rarity" to item.rarity,
            "name" to item.name.take(40),
            "attackBonus" to item.attackBonus.coerceIn(0L, 500L),
            "hpBonus" to item.hpBonus.coerceIn(0L, 2000L),
            "speedBonus" to item.speedBonus.coerceIn(0L, 250L),
            "critBonus" to item.critBonus.coerceIn(0L, 50L),
            "sourceBoss" to item.sourceBoss.take(40),
            "createdAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }
}
