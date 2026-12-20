package com.example.game

import java.util.Calendar
import java.util.Locale

/**
 * Centralized game tuning, stage/boss cycle config, juice flags, pool sizes, and daily seed helper.
 */
object GameConfig {
  // Stage duration before advancing to next stage (Boss spawns on every 5th stage: 5, 10, 15...)
  const val STAGE_DURATION_FULL = 18f
  const val STAGE_DURATION_TEST = 6f // Reach Stage 5 Boss in ~24 seconds!
  const val BOSS_EVERY_N_STAGES = 5

  // Tower mode wave duration before Floor Guardian Boss spawns
  const val TOWER_WAVE_DURATION_FULL = 14f
  const val TOWER_WAVE_DURATION_TEST = 5f

  // Legacy summary labels
  const val GAME_DURATION_FULL = 600f
  const val GAME_DURATION_TEST = 45f

  // Arena world dimensions (world units)
  const val ARENA_HALF_WIDTH = 1400f
  const val ARENA_HALF_HEIGHT = 1000f
  const val PVP_ARENA_HALF_SIZE = 540f

  // Sprite facing configuration
  const val SPRITE_FACES_RIGHT = true

  // Visual juice flags
  const val FLASH_ON_HIT = true
  const val DAMAGE_NUMBERS = true
  const val PLAYER_TRAIL = true
  const val VIGNETTE_ENABLED = true
  const val ENEMY_WOBBLE = true

  // Pool capacities (pre-allocated once, zero gameplay allocations)
  const val MAX_ENEMIES = 180
  const val MAX_BULLETS = 220
  const val MAX_ENEMY_BULLETS = 80
  const val MAX_GEMS = 240
  const val MAX_PARTICLES = 360
  const val MAX_DAMAGE_NUMBERS = 48
  const val MAX_SHOCKWAVES = 10
  const val MAX_LIGHTNING_ARCS = 24
  const val MAX_TELEGRAPHS = 8

  // Player base stats
  const val PLAYER_RADIUS = 18f
  const val PLAYER_BASE_SPEED = 250f
  const val PLAYER_BASE_MAX_HP = 100f
  const val PLAYER_BASE_FIRE_INTERVAL = 0.52f
  const val PLAYER_BASE_DAMAGE = 20f
  const val PLAYER_BASE_MAGNET = 120f
  const val PLAYER_HURT_COOLDOWN = 0.65f
  const val BULLET_SPEED = 590f
  const val BULLET_RADIUS = 6.5f
  const val BULLET_LIFE = 1.65f

  // Weapon max levels
  const val MAX_WEAPON_LEVEL = 5
  const val MAX_PASSIVE_LEVEL = 5

  // Enemy base radii
  const val ENEMY_SLOW_RADIUS = 17f
  const val ENEMY_FAST_RADIUS = 14f
  const val ENEMY_TANK_RADIUS = 26f
  const val BOSS_RADIUS = 48f

  fun todaySeed(): Int {
    val cal = Calendar.getInstance()
    val y = cal.get(Calendar.YEAR)
    val m = cal.get(Calendar.MONTH) + 1
    val d = cal.get(Calendar.DAY_OF_MONTH)
    return y * 10000 + m * 100 + d
  }

  fun todayDateLabel(): String {
    val cal = Calendar.getInstance()
    val y = cal.get(Calendar.YEAR)
    val m = cal.get(Calendar.MONTH) + 1
    val d = cal.get(Calendar.DAY_OF_MONTH)
    return String.format(Locale.ROOT, "%04d-%02d-%02d", y, m, d)
  }

  fun formatTime(seconds: Float): String {
    val clamped = seconds.coerceAtLeast(0f).toInt()
    val mins = clamped / 60
    val secs = clamped % 60
    return String.format(Locale.ROOT, "%02d:%02d", mins, secs)
  }
}
