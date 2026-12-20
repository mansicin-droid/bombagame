package com.example.game.coop

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GameMode(val wireName: String, val label: String, val shortLabel: String) {
  COOP("COOP", "Co-op Hayatta Kalma", "CO-OP"),
  ARENA("ARENA", "Arena PvP", "ARENA"),
  TOWER("TOWER", "Kule Modu", "KULE");

  companion object {
    fun fromWire(raw: String?): GameMode =
      entries.firstOrNull { it.wireName == raw } ?: COOP
  }
}

enum class GearSlot(val wireName: String, val label: String) {
  WEAPON("WEAPON", "Silah"),
  ARMOR("ARMOR", "Zırh"),
  BOOTS("BOOTS", "Ayakkabı");

  companion object {
    fun fromWire(raw: String?): GearSlot =
      entries.firstOrNull { it.wireName == raw } ?: WEAPON
  }
}

enum class GearRarity(val wireName: String, val label: String, val colorHex: Long, val statMult: Float) {
  COMMON("COMMON", "Sıradan", 0xFF94A3B8, 1.0f),
  RARE("RARE", "Nadir", 0xFF38BDF8, 1.45f),
  EPIC("EPIC", "Destansı", 0xFFA855F7, 2.0f),
  LEGENDARY("LEGENDARY", "Efsanevi", 0xFFF4B942, 2.8f);

  companion object {
    fun fromWire(raw: String?): GearRarity =
      entries.firstOrNull { it.wireName == raw } ?: COMMON
  }
}

@Keep
@IgnoreExtraProperties
data class CoopRoom(
  @DocumentId val id: String = "",
  val hostId: String = "",
  val hostName: String = "",
  val roomTitle: String = "",
  val mode: String = "COOP", // COOP, ARENA, TOWER
  val status: String = "WAITING", // WAITING, PLAYING, FINISHED
  val seed: Long = 0L,
  val stage: Long = 1L,
  val towerFloor: Long = 1L,
  val bossEngaged: Boolean = false,
  val bossHp: Long = 0L,
  val bossMaxHp: Long = 1L,
  val memberUids: List<String> = emptyList(),
  val maxPlayers: Long = 4L,
  val testMode: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CoopPlayer(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "Avcı",
  val colorIndex: Long = 0L,
  val posX: Double = 0.0,
  val posY: Double = 0.0,
  val hp: Long = 100L,
  val maxHp: Long = 100L,
  val level: Long = 1L,
  val score: Long = 0L,
  val kills: Long = 0L,
  val pvpWins: Long = 0L,
  val alive: Boolean = true,
  val ready: Boolean = true,
  val facingRight: Boolean = true,
  val attackPulse: Long = 0L,
  val attackAngle: Double = 0.0,
  val memberUids: List<String> = emptyList(),
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VoiceClip(
  @DocumentId val id: String = "",
  val senderId: String = "",
  val senderName: String = "Avcı",
  val audioBase64: String = "",
  val durationMs: Long = 1000L,
  val memberUids: List<String> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserRecord(
  @DocumentId val id: String = "",
  val score: Long = 0L,
  val bestStage: Long = 1L,
  val bestTowerFloor: Long = 1L,
  val bestTimeSeconds: Double = 0.0,
  val bestKills: Long = 0L,
  val bossesDefeated: Long = 0L,
  val pvpWins: Long = 0L,
  val accountLevel: Long = 1L,
  val accountXp: Long = 0L,
  val skillPoints: Long = 0L,
  val skillHpLv: Long = 0L,
  val skillDmgLv: Long = 0L,
  val skillCritLv: Long = 0L,
  val skillSpeedLv: Long = 0L,
  val equippedWeaponId: String = "",
  val equippedArmorId: String = "",
  val equippedBootsId: String = "",
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GearItem(
  @DocumentId val id: String = "",
  val slot: String = "WEAPON", // WEAPON, ARMOR, BOOTS
  val rarity: String = "COMMON", // COMMON, RARE, EPIC, LEGENDARY
  val name: String = "Demir Kılıç",
  val attackBonus: Long = 0L,
  val hpBonus: Long = 0L,
  val speedBonus: Long = 0L,
  val critBonus: Long = 0L,
  val sourceBoss: String = "Alev Golemi",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

/** Computed permanent hero bonuses injected at the start of every run (Solo, Co-op, Arena, Tower). */
data class HeroBonuses(
  val accountLevel: Int = 1,
  val bonusHp: Float = 0f,
  val bonusDamage: Float = 0f,
  val bonusSpeed: Float = 0f,
  val bonusCrit: Float = 0f,
) {
  companion object {
    fun xpForLevel(level: Int): Long = 100L + (level - 1).coerceAtLeast(0) * 65L

    fun compute(record: UserRecord?, gearList: List<GearItem>): HeroBonuses {
      if (record == null) return HeroBonuses()
      val weapon = gearList.firstOrNull { it.id == record.equippedWeaponId && it.slot == "WEAPON" }
      val armor = gearList.firstOrNull { it.id == record.equippedArmorId && it.slot == "ARMOR" }
      val boots = gearList.firstOrNull { it.id == record.equippedBootsId && it.slot == "BOOTS" }

      val lvHp = (record.accountLevel - 1).coerceAtLeast(0) * 8f
      val lvDmg = (record.accountLevel - 1).coerceAtLeast(0) * 1.6f
      val skHp = record.skillHpLv * 20f
      val skDmg = record.skillDmgLv * 4.5f
      val skCrit = record.skillCritLv * 0.03f
      val skSpd = record.skillSpeedLv * 12f

      val gearHp = (weapon?.hpBonus ?: 0L) + (armor?.hpBonus ?: 0L) + (boots?.hpBonus ?: 0L)
      val gearDmg = (weapon?.attackBonus ?: 0L) + (armor?.attackBonus ?: 0L) + (boots?.attackBonus ?: 0L)
      val gearSpd = (weapon?.speedBonus ?: 0L) + (armor?.speedBonus ?: 0L) + (boots?.speedBonus ?: 0L)
      val gearCrit = (weapon?.critBonus ?: 0L) + (armor?.critBonus ?: 0L) + (boots?.critBonus ?: 0L)

      return HeroBonuses(
        accountLevel = record.accountLevel.toInt().coerceAtLeast(1),
        bonusHp = lvHp + skHp + gearHp,
        bonusDamage = lvDmg + skDmg + gearDmg,
        bonusSpeed = skSpd + gearSpd,
        bonusCrit = (skCrit + gearCrit / 100f).coerceAtMost(0.45f),
      )
    }
  }
}

/** Smooth interpolated remote player state consumed directly by ArenaRenderer on the 60fps loop. */
class RemotePlayerRenderState(
  val uid: String,
  var displayName: String,
  var colorIndex: Int,
  var renderX: Float,
  var renderY: Float,
  var targetX: Float,
  var targetY: Float,
  var hp: Float,
  var maxHp: Float,
  var level: Int,
  var pvpWins: Int,
  var alive: Boolean,
  var facingRight: Boolean,
  var lastSeenAttackPulse: Long,
  var attackAngle: Float,
)

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}
