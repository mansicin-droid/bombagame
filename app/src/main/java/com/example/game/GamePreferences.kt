package com.example.game

import android.content.Context
import android.content.SharedPreferences

/**
 * Local SharedPreferences storage for high score, best survival time,
 * sound preference, and quick test mode preference.
 */
class GamePreferences(context: Context) {
  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  var soundEnabled: Boolean
    get() = prefs.getBoolean(KEY_SOUND_ENABLED, true)
    set(value) = prefs.edit().putBoolean(KEY_SOUND_ENABLED, value).apply()

  var testModeEnabled: Boolean
    get() = prefs.getBoolean(KEY_TEST_MODE, false)
    set(value) = prefs.edit().putBoolean(KEY_TEST_MODE, value).apply()

  val bestScore: Int
    get() = prefs.getInt(KEY_BEST_SCORE, 0)

  val bestTimeSeconds: Float
    get() = prefs.getFloat(KEY_BEST_TIME, 0f)

  val bestKills: Int
    get() = prefs.getInt(KEY_BEST_KILLS, 0)

  val victories: Int
    get() = prefs.getInt(KEY_VICTORIES, 0)

  /** Updates saved records if the finished run improved any metric. Returns true if new best score. */
  fun recordRun(score: Int, elapsedSeconds: Float, kills: Int, victory: Boolean): Boolean {
    var isNewRecord = false
    val editor = prefs.edit()
    if (score > bestScore) {
      editor.putInt(KEY_BEST_SCORE, score)
      isNewRecord = true
    }
    if (elapsedSeconds > bestTimeSeconds) {
      editor.putFloat(KEY_BEST_TIME, elapsedSeconds)
    }
    if (kills > bestKills) {
      editor.putInt(KEY_BEST_KILLS, kills)
    }
    if (victory) {
      editor.putInt(KEY_VICTORIES, victories + 1)
    }
    editor.apply()
    return isNewRecord
  }

  private companion object {
    const val PREFS_NAME = "son_on_dakika_prefs"
    const val KEY_SOUND_ENABLED = "sound_enabled"
    const val KEY_TEST_MODE = "test_mode_enabled"
    const val KEY_BEST_SCORE = "best_score"
    const val KEY_BEST_TIME = "best_time"
    const val KEY_BEST_KILLS = "best_kills"
    const val KEY_VICTORIES = "victories"
  }
}
