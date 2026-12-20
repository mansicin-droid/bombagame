package com.example.game

import com.example.game.coop.GearItem
import com.example.game.coop.GearRarity
import com.example.game.coop.GearSlot
import kotlin.random.Random

/**
 * Generates permanent RPG equipment loot (Silah / Zırh / Ayakkabı) dropped by bosses,
 * plus FXGL-inspired easing interpolators for buttery pop/bounce visual juice.
 */
object LootGenerator {
  private val weaponNames = arrayOf(
    "Alev Kılıcı",
    "Gölge Hançeri",
    "Yıldırım Baltası",
    "Hiçlik Mızrağı",
    "Ruh Kırıcı",
    "Ejder Dişi",
  )

  private val armorNames = arrayOf(
    "Ejderha Zırhı",
    "Karanlık Pelerin",
    "Titan Plakası",
    "Gölge Örgüsü",
    "Alev Kalkanı",
    "Hiçlik Zırhı",
  )

  private val bootsNames = arrayOf(
    "Fırtına Çizmesi",
    "Rüzgar Adımı",
    "Gölge Çizmesi",
    "Alev Taban",
    "Yıldırım Ayakkabısı",
    "Hiçlik Adımı",
  )

  fun rollBossDrop(bossTitle: String, tier: Int, rng: Random): GearItem {
    val slot = GearSlot.entries[rng.nextInt(GearSlot.entries.size)]
    val roll = rng.nextFloat() + (tier - 1) * 0.09f
    val rarity =
      when {
        roll >= 0.94f -> GearRarity.LEGENDARY
        roll >= 0.68f -> GearRarity.EPIC
        roll >= 0.34f -> GearRarity.RARE
        else -> GearRarity.COMMON
      }

    val mult = rarity.statMult * (1f + (tier - 1).coerceAtLeast(0) * 0.22f)
    val baseName =
      when (slot) {
        GearSlot.WEAPON -> weaponNames[rng.nextInt(weaponNames.size)]
        GearSlot.ARMOR -> armorNames[rng.nextInt(armorNames.size)]
        GearSlot.BOOTS -> bootsNames[rng.nextInt(bootsNames.size)]
      }

    val atk: Long
    val hp: Long
    val spd: Long
    val crit: Long
    when (slot) {
      GearSlot.WEAPON -> {
        atk = (8f * mult).toLong().coerceIn(3L, 480L)
        hp = if (rarity.ordinal >= 2) (15f * mult).toLong().coerceIn(0L, 600L) else 0L
        spd = 0L
        crit = (2f * mult).toLong().coerceIn(1L, 35L)
      }
      GearSlot.ARMOR -> {
        atk = if (rarity.ordinal >= 2) (4f * mult).toLong().coerceIn(0L, 200L) else 0L
        hp = (45f * mult).toLong().coerceIn(20L, 1800L)
        spd = 0L
        crit = 0L
      }
      GearSlot.BOOTS -> {
        atk = 0L
        hp = (16f * mult).toLong().coerceIn(0L, 600L)
        spd = (18f * mult).toLong().coerceIn(8L, 220L)
        crit = if (rarity.ordinal >= 1) (2f * mult).toLong().coerceIn(0L, 25L) else 0L
      }
    }

    return GearItem(
      slot = slot.wireName,
      rarity = rarity.wireName,
      name = baseName.take(40),
      attackBonus = atk,
      hpBonus = hp,
      speedBonus = spd,
      critBonus = crit,
      sourceBoss = bossTitle.take(40),
    )
  }

  /** FXGL-style smooth ease-out cubic interpolator (t in 0..1). */
  fun easeOutCubic(t: Float): Float {
    val inv = 1f - t.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
  }

  /** FXGL-style elastic pop interpolator for damage numbers and loot bursts (t in 0..1). */
  fun easeOutBack(t: Float): Float {
    val x = t.coerceIn(0f, 1f) - 1f
    val c1 = 1.70158f
    val c3 = c1 + 1f
    return 1f + c3 * x * x * x + c1 * x * x
  }
}
