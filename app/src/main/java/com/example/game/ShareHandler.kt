package com.example.game

import android.content.Context
import android.content.Intent
import com.example.R

interface ShareHandler {
  fun shareScore(dateLabel: String, seed: Int, score: Int, formattedTime: String, victory: Boolean)
}

class AndroidShareHandler(private val context: Context) : ShareHandler {
  override fun shareScore(
    dateLabel: String,
    seed: Int,
    score: Int,
    formattedTime: String,
    victory: Boolean,
  ) {
    val status = if (victory) " [ZAFER]" else ""
    val message = "Son 10 Dakika$status - $dateLabel seed $seed: $score puan, $formattedTime"
    val sendIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
      }
    val chooser =
      Intent.createChooser(sendIntent, context.getString(R.string.share_chooser_title)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(chooser)
  }
}
