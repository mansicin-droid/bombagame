package com.example.game

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.HeadsetOff
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.game.coop.GearItem
import com.example.game.coop.GearRarity
import com.example.game.coop.GearSlot
import com.example.game.coop.HeroBonuses
import com.example.game.coop.UserRecord

@Composable
fun HeroGearDialog(
  record: UserRecord,
  bonuses: HeroBonuses,
  gearList: List<GearItem>,
  onUpgradeSkill: (String) -> Unit,
  onEquipGear: (GearItem) -> Unit,
  onDismiss: () -> Unit,
) {
  val xpNeeded = HeroBonuses.xpForLevel(record.accountLevel.toInt()).coerceAtLeast(1L)
  val xpRatio = (record.accountXp.toFloat() / xpNeeded.toFloat()).coerceIn(0f, 1f)

  Box(
    modifier = Modifier.fillMaxSize().background(Color(0xD8080B12)).padding(16.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
      modifier = Modifier.fillMaxWidth().widthIn(max = 820.dp).height(340.dp),
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp)) {
              Text(
                text = "SEV ${record.accountLevel}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
            Column {
              Text("KAHRAMAN & EKİPMAN", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                  modifier = Modifier.width(120.dp).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF1F2937))
                ) {
                  Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(xpRatio).background(MaterialTheme.colorScheme.secondary))
                }
                Text(
                  text = "${record.accountXp}/$xpNeeded XP • Kule Kat ${record.bestTowerFloor} • PvP ${record.pvpWins}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("hero_dialog_close")) {
            Icon(Icons.Filled.Close, contentDescription = "Kapat", tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }

        // Split: Left Skills | Right Gear Inventory
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          // Left: Permanent Skills
          Column(
            modifier = Modifier.weight(0.95f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("YETENEKLER", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
              Text(
                text = "Puan: ${record.skillPoints}",
                style = MaterialTheme.typography.labelMedium,
                color = if (record.skillPoints > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            SkillUpgradeRow("Can (+${bonuses.bonusHp.toInt()})", "Sv.${record.skillHpLv}", Icons.Filled.Favorite, Color(0xFFFF5F6D), record.skillPoints > 0) { onUpgradeSkill("HP") }
            SkillUpgradeRow("Hasar (+${bonuses.bonusDamage.toInt()})", "Sv.${record.skillDmgLv}", Icons.Filled.LocalFireDepartment, Color(0xFFF4B942), record.skillPoints > 0) { onUpgradeSkill("DMG") }
            SkillUpgradeRow("Kritik (+${(bonuses.bonusCrit * 100).toInt()}%)", "Sv.${record.skillCritLv}", Icons.Filled.AutoAwesome, Color(0xFFA855F7), record.skillPoints > 0) { onUpgradeSkill("CRIT") }
            SkillUpgradeRow("Hız (+${bonuses.bonusSpeed.toInt()})", "Sv.${record.skillSpeedLv}", Icons.AutoMirrored.Filled.DirectionsRun, Color(0xFF2CE59B), record.skillPoints > 0) { onUpgradeSkill("SPD") }
          }

          // Right: Boss Loot Equipment (Weapon / Armor / Boots)
          Column(
            modifier = Modifier.weight(1.25f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "BOSS EKİPMANLARI (${gearList.size})",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.tertiary,
            )
            if (gearList.isEmpty()) {
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxSize(),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) {
                  Text(
                    text = "Henüz ekipman yok. Boss veya Kule Muhafızı yenerek Silah, Zırh ve Ayakkabı düşür!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            } else {
              LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                items(gearList, key = { it.id.ifEmpty { it.name + it.attackBonus + it.hpBonus } }) { item ->
                  val rarity = GearRarity.fromWire(item.rarity)
                  val slot = GearSlot.fromWire(item.slot)
                  val equipped =
                    item.id.isNotEmpty() && (item.id == record.equippedWeaponId || item.id == record.equippedArmorId || item.id == record.equippedBootsId)
                  val rarityCol = Color(rarity.colorHex)
                  val statText = buildString {
                    if (item.attackBonus > 0) append("+${item.attackBonus} Hsr  ")
                    if (item.hpBonus > 0) append("+${item.hpBonus} Can  ")
                    if (item.speedBonus > 0) append("+${item.speedBonus} Hız  ")
                    if (item.critBonus > 0) append("+%${item.critBonus} Krt")
                  }.trim()

                  Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (equipped) 0.85f else 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(if (equipped) 1.5.dp else 1.dp, rarityCol.copy(alpha = if (equipped) 0.95f else 0.45f)),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                      ) {
                        Icon(
                          imageVector =
                            when (slot) {
                              GearSlot.WEAPON -> Icons.Filled.SportsMma
                              GearSlot.ARMOR -> Icons.Filled.Shield
                              GearSlot.BOOTS -> Icons.Filled.Checkroom
                            },
                          contentDescription = slot.label,
                          tint = rarityCol,
                          modifier = Modifier.size(20.dp),
                        )
                        Column {
                          Text(
                            text = "${item.name} (${slot.label})",
                            style = MaterialTheme.typography.labelLarge,
                            color = rarityCol,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                          Text(
                            text = "${rarity.label} • $statText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                      }
                      if (equipped) {
                        Text(
                          text = "KUŞANILDI",
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = FontWeight.Bold,
                          color = MaterialTheme.colorScheme.secondary,
                          modifier = Modifier.padding(horizontal = 8.dp),
                        )
                      } else {
                        OutlinedButton(
                          onClick = { onEquipGear(item) },
                          shape = RoundedCornerShape(8.dp),
                          border = BorderStroke(1.dp, rarityCol),
                          modifier = Modifier.height(48.dp),
                        ) {
                          Text("KUŞAN", style = MaterialTheme.typography.labelSmall, color = rarityCol)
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
    }
  }
}

@Composable
private fun SkillUpgradeRow(
  label: String,
  levelLabel: String,
  icon: ImageVector,
  color: Color,
  canUpgrade: Boolean,
  onUpgrade: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    shape = RoundedCornerShape(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
        Column {
          Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
          Text(levelLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      Button(
        onClick = onUpgrade,
        enabled = canUpgrade,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color(0xFF0A0D14)),
        modifier = Modifier.height(48.dp).width(54.dp),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "Yükselt", modifier = Modifier.size(18.dp))
      }
    }
  }
}

/**
 * Always-on (open-mic) Voice Chat control with automatic permission check and one-tap mute/unmute.
 * No push-to-talk holding required — speaks automatically with Voice Activity Detection.
 */
@Composable
fun OpenMicVoiceControl(
  micEnabled: Boolean,
  isSpeaking: Boolean,
  speakerMuted: Boolean,
  activeSpeakerName: String?,
  compact: Boolean = false,
  onPermissionResult: (Boolean) -> Unit,
  onToggleMic: (Boolean) -> Unit,
  onToggleSpeaker: () -> Unit,
) {
  val context = LocalContext.current
  val hasPerm =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      onPermissionResult(granted)
    }

  LaunchedEffect(hasPerm, micEnabled) {
    if (hasPerm) {
      onPermissionResult(true)
    } else if (micEnabled) {
      permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
      shape = RoundedCornerShape(10.dp),
    ) {
      IconButton(onClick = onToggleSpeaker, modifier = Modifier.testTag("voice_speaker_toggle")) {
        Icon(
          imageVector = if (speakerMuted) Icons.Filled.HeadsetOff else Icons.Filled.Headset,
          contentDescription = "Hoparlör",
          tint = if (speakerMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
        )
      }
    }

    val liveOn = micEnabled && hasPerm
    val bgColor =
      when {
        !liveOn -> MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
        isSpeaking -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
      }
    val borderColor =
      when {
        !liveOn -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        isSpeaking -> Color.White
        activeSpeakerName != null -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
      }

    Surface(
      onClick = {
        val grantedNow =
          ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!grantedNow) {
          permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
          onToggleMic(true)
        }
      },
      shape = RoundedCornerShape(12.dp),
      color = bgColor,
      border = BorderStroke(1.5.dp, borderColor),
      modifier = Modifier.height(48.dp).testTag("voice_mic_toggle"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = if (compact) 12.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = if (liveOn) Icons.Filled.Mic else Icons.Filled.MicOff,
          contentDescription = if (liveOn) "Mikrofon Açık" else "Mikrofon Kapalı",
          tint =
            when {
              !liveOn -> MaterialTheme.colorScheme.error
              isSpeaking -> Color(0xFF06110D)
              else -> MaterialTheme.colorScheme.secondary
            },
          modifier = Modifier.size(18.dp),
        )
        if (!compact || isSpeaking || activeSpeakerName != null || !liveOn) {
          Text(
            text =
              when {
                activeSpeakerName != null -> "$activeSpeakerName..."
                isSpeaking -> "KONUŞUYOR"
                liveOn -> "MİK AÇIK"
                else -> "MİK KAPALI"
              },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color =
              when {
                !liveOn -> MaterialTheme.colorScheme.error
                isSpeaking -> Color(0xFF06110D)
                else -> MaterialTheme.colorScheme.secondary
              },
          )
        }
      }
    }
  }
}
