package com.example.game

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.DoubleArrow
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

fun upgradeIcon(id: UpgradeId): ImageVector =
  when (id) {
    UpgradeId.LIGHTNING -> Icons.Filled.FlashOn
    UpgradeId.ORBIT_ORBS -> Icons.Filled.AllInclusive
    UpgradeId.SHOCKWAVE -> Icons.Filled.Waves
    UpgradeId.FIRE_RATE -> Icons.Filled.Bolt
    UpgradeId.DAMAGE -> Icons.Filled.LocalFireDepartment
    UpgradeId.MULTI_SHOT -> Icons.Filled.CallSplit
    UpgradeId.PIERCE -> Icons.Filled.DoubleArrow
    UpgradeId.MOVE_SPEED -> Icons.AutoMirrored.Filled.DirectionsRun
    UpgradeId.MAGNET -> Icons.Filled.Radar
    UpgradeId.CRIT -> Icons.Filled.AutoAwesome
    UpgradeId.VITALITY -> Icons.Filled.Favorite
  }

@Composable
fun LevelUpOverlay(
  options: List<UpgradeOption>,
  onSelect: (Int) -> Unit,
) {
  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Color(0xC9080B12))
        .padding(horizontal = 24.dp, vertical = 18.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier.widthIn(max = 760.dp),
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = stringResource(R.string.levelup_title),
          style = MaterialTheme.typography.displayMedium,
          color = MaterialTheme.colorScheme.primary,
          letterSpacing = 2.sp,
        )
        Text(
          text = stringResource(R.string.levelup_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        options.forEachIndexed { index, option ->
          val accent =
            when {
              option.id.isWeapon -> MaterialTheme.colorScheme.tertiary
              option.id == UpgradeId.VITALITY -> MaterialTheme.colorScheme.secondary
              else -> MaterialTheme.colorScheme.primary
            }

          Surface(
            onClick = { onSelect(index) },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.7f)),
            modifier =
              Modifier.weight(1f)
                .height(196.dp)
                .testTag("upgrade_card_$index"),
          ) {
            Column(
              modifier = Modifier.fillMaxSize().padding(14.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.SpaceBetween,
            ) {
              // Top badge row: key shortcut + YENİ / SEV X
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  shape = RoundedCornerShape(6.dp),
                ) {
                  Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }

                Surface(
                  color =
                    if (option.badgeLabel == "YENİ") MaterialTheme.colorScheme.secondary
                    else accent.copy(alpha = 0.22f),
                  shape = RoundedCornerShape(6.dp),
                ) {
                  Text(
                    text = option.badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color =
                      if (option.badgeLabel == "YENİ") MaterialTheme.colorScheme.onSecondary
                      else accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }

              // Center icon badge
              Surface(
                color = accent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(50.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = upgradeIcon(option.id),
                    contentDescription = option.id.title,
                    tint = accent,
                    modifier = Modifier.size(28.dp),
                  )
                }
              }

              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = option.id.title,
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  textAlign = TextAlign.Center,
                )
                Text(
                  text = option.id.description,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                  maxLines = 3,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun PauseOverlay(
  soundEnabled: Boolean,
  onResume: () -> Unit,
  onRestart: () -> Unit,
  onToggleSound: () -> Unit,
  onMenu: () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize().background(Color(0xB8080B12)),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.widthIn(min = 320.dp, max = 380.dp),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(R.string.pause_title),
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.primary,
          letterSpacing = 2.sp,
        )

        Button(
          onClick = onResume,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_resume_button"),
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.pause_resume), style = MaterialTheme.typography.labelLarge)
        }

        OutlinedButton(
          onClick = onToggleSound,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_sound_button"),
        ) {
          Icon(
            imageVector =
              if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp
              else Icons.AutoMirrored.Filled.VolumeOff,
            contentDescription = null,
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text =
              if (soundEnabled) stringResource(R.string.sound_on)
              else stringResource(R.string.sound_off),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onRestart,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("pause_restart_button"),
          ) {
            Text(stringResource(R.string.pause_restart), style = MaterialTheme.typography.labelSmall)
          }
          OutlinedButton(
            onClick = onMenu,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("pause_menu_button"),
          ) {
            Text(stringResource(R.string.pause_menu), style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
  }
}

@Composable
fun EndRunOverlay(
  snapshot: HudSnapshot,
  onRestart: () -> Unit,
  onShare: () -> Unit,
  onMenu: () -> Unit,
) {
  val isVictory = snapshot.phase == GamePhase.VICTORY
  val titleColor =
    if (isVictory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error

  Box(
    modifier = Modifier.fillMaxSize().background(Color(0xCC080B12)),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.5.dp, titleColor.copy(alpha = 0.7f)),
      modifier = Modifier.widthIn(min = 380.dp, max = 500.dp),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text(
          text =
            if (isVictory) stringResource(R.string.victory_title)
            else stringResource(R.string.gameover_title),
          style = MaterialTheme.typography.displayMedium,
          color = titleColor,
          letterSpacing = 2.sp,
        )

        if (isVictory) {
          Text(
            text = stringResource(R.string.victory_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
          )
        } else if (snapshot.isNewRecord) {
          Text(
            text = "Yeni En İyi Skor!",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }

        // Stats grid
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          StatPill("Skor", "${snapshot.score}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
          when (snapshot.gameMode) {
            com.example.game.coop.GameMode.TOWER ->
              StatPill("Kule", "Kat ${snapshot.towerFloor}", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
            com.example.game.coop.GameMode.ARENA ->
              StatPill("PvP", "${snapshot.pvpWins}", MaterialTheme.colorScheme.error, Modifier.weight(1f))
            com.example.game.coop.GameMode.COOP ->
              StatPill("Bölüm", "${snapshot.stage}", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
          }
          StatPill("Boss", "${snapshot.bossesDefeated}", MaterialTheme.colorScheme.error, Modifier.weight(1f))
          StatPill("+XP", "${snapshot.earnedAccountXp}", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }

        if (snapshot.droppedGearThisRun.isNotEmpty()) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            snapshot.droppedGearThisRun.take(3).forEach { drop ->
              val col = Color(com.example.game.coop.GearRarity.fromWire(drop.rarity).colorHex)
              Surface(color = col.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, col)) {
                Text(
                  text = drop.name,
                  style = MaterialTheme.typography.labelSmall,
                  color = col,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }
          }
        }

        Text(
          text = "${snapshot.dateLabel}  •  Seed #${snapshot.dailySeed}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onRestart,
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier = Modifier.weight(1.2f).height(48.dp).testTag("end_replay_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_play_again), style = MaterialTheme.typography.labelLarge)
          }

          OutlinedButton(
            onClick = onShare,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
            modifier = Modifier.weight(1f).height(48.dp).testTag("end_share_button"),
          ) {
            Icon(
              Icons.Filled.Share,
              contentDescription = stringResource(R.string.cd_share_score),
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              stringResource(R.string.action_share),
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
        }

        OutlinedButton(
          onClick = onMenu,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("end_menu_button"),
        ) {
          Text(stringResource(R.string.pause_menu), style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}

@Composable
private fun StatPill(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    shape = RoundedCornerShape(12.dp),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        color = valueColor,
      )
    }
  }
}
