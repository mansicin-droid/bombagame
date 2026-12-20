package com.example.game

enum class GamePhase {
  MENU,
  PLAYING,
  LEVEL_UP,
  PAUSED,
  GAME_OVER,
  VICTORY,
}

enum class EnemyKind {
  SLOW,
  FAST,
  TANK,
  BOSS,
}

enum class BossArchetype(
  val title: String,
  val primaryColor: Long,
  val accentColor: Long,
  val coreColor: Long,
) {
  MOLTEN_TITAN(
    title = "ALEV GOLEMİ",
    primaryColor = 0xFF2B120C,
    accentColor = 0xFFF97316,
    coreColor = 0xFFFDE047,
  ),
  ECLIPSE_WARDEN(
    title = "GÖLGE LORDU",
    primaryColor = 0xFF1E0D18,
    accentColor = 0xFFEF4444,
    coreColor = 0xFFF4B942,
  ),
  VOID_SOVEREIGN(
    title = "HİÇLİK İMPARATORU",
    primaryColor = 0xFF140D2A,
    accentColor = 0xFFA855F7,
    coreColor = 0xFF38BDF8,
  ),
}

enum class GemKind {
  XP_SMALL,
  XP_MEDIUM,
  XP_LARGE,
  HEALTH,
}

enum class UpgradeId(
  val title: String,
  val description: String,
  val maxLevel: Int,
  val isWeapon: Boolean,
) {
  LIGHTNING(
    title = "Yıldırım Zinciri",
    description = "Düşmanlar arasında sıçrayan yüksek voltajlı elektrik şimşeği gönderir.",
    maxLevel = GameConfig.MAX_WEAPON_LEVEL,
    isWeapon = true,
  ),
  ORBIT_ORBS(
    title = "Dönen Küre",
    description = "Etrafında dönen küreler düşmanları keser. +1 küre ve daha fazla hasar.",
    maxLevel = GameConfig.MAX_WEAPON_LEVEL,
    isWeapon = true,
  ),
  SHOCKWAVE(
    title = "Şok Dalgası",
    description = "Periyodik genişleyen halka düşmanları iter ve hasar verir.",
    maxLevel = GameConfig.MAX_WEAPON_LEVEL,
    isWeapon = true,
  ),
  FIRE_RATE(
    title = "Seri Atış",
    description = "Otomatik ateş hızı %18 artar.",
    maxLevel = GameConfig.MAX_PASSIVE_LEVEL,
    isWeapon = false,
  ),
  DAMAGE(
    title = "Ağır Mermi",
    description = "Mermi ve silah hasarı %25 artar.",
    maxLevel = GameConfig.MAX_PASSIVE_LEVEL,
    isWeapon = false,
  ),
  MULTI_SHOT(
    title = "Çoklu Atış",
    description = "Her atışta +1 ek mermi yelpaze şeklinde fırlatılır.",
    maxLevel = 4,
    isWeapon = false,
  ),
  PIERCE(
    title = "Delici Atış",
    description = "Mermiler +1 düşmanı daha delip geçer.",
    maxLevel = 4,
    isWeapon = false,
  ),
  MOVE_SPEED(
    title = "Hızlı Adım",
    description = "Hareket hızı %14 artar.",
    maxLevel = GameConfig.MAX_PASSIVE_LEVEL,
    isWeapon = false,
  ),
  MAGNET(
    title = "Büyü Mıknatısı",
    description = "XP taşı toplama menzili %40 genişler.",
    maxLevel = 4,
    isWeapon = false,
  ),
  CRIT(
    title = "Kritik Vuruş",
    description = "Kritik vuruş ihtimali +%12 (2x altın hasar).",
    maxLevel = 4,
    isWeapon = false,
  ),
  VITALITY(
    title = "Yaşam İksiri",
    description = "+25 Maksimum Can ve anında +35 iyileşme.",
    maxLevel = 99,
    isWeapon = false,
  ),
}

data class UpgradeOption(
  val id: UpgradeId,
  val currentLevel: Int,
  val nextLevel: Int,
  val badgeLabel: String,
)

class Enemy {
  var active = false
  var kind = EnemyKind.SLOW
  var bossArchetype = BossArchetype.ECLIPSE_WARDEN
  var x = 0f
  var y = 0f
  var vx = 0f
  var vy = 0f
  var hp = 0f
  var maxHp = 1f
  var speed = 0f
  var radius = 16f
  var damage = 10f
  var xpValue = 1
  var hitFlash = 0f
  var wobblePhase = 0f
  var facingRight = true
  var orbitHitCooldown = 0f
  var bossAttackTimer = 0f
  var bossDashTimer = 0f
  var bossSlamTimer = 0f
  var bossDashVx = 0f
  var bossDashVy = 0f
}

class Bullet {
  var active = false
  var x = 0f
  var y = 0f
  var vx = 0f
  var vy = 0f
  var damage = 10f
  var life = 0f
  var radius = 6f
  var pierceLeft = 0
  var isCrit = false
  var lastHitEnemyIndex = -1
}

class EnemyBullet {
  var active = false
  var x = 0f
  var y = 0f
  var vx = 0f
  var vy = 0f
  var damage = 12f
  var life = 0f
  var radius = 8f
  var colorArgb = 0xFFEF4444.toInt()
}

class Gem {
  var active = false
  var kind = GemKind.XP_SMALL
  var x = 0f
  var y = 0f
  var value = 1
  var bobPhase = 0f
  var magnetized = false
}

class Particle {
  var active = false
  var x = 0f
  var y = 0f
  var vx = 0f
  var vy = 0f
  var life = 0f
  var maxLife = 1f
  var size = 4f
  var colorArgb = 0xFFFFFFFF.toInt()
  var additiveGlow = false
}

class DamageNumber {
  var active = false
  var x = 0f
  var y = 0f
  var vy = -45f
  var value = 0
  var life = 0f
  var maxLife = 0.65f
  var isCrit = false
  var isHeal = false
  var isElectric = false
}

class ShockwaveRing {
  var active = false
  var x = 0f
  var y = 0f
  var radius = 0f
  var maxRadius = 210f
  var alpha = 1f
  var colorArgb = 0xFF38BDF8.toInt()
}

class LightningArc {
  var active = false
  var x1 = 0f
  var y1 = 0f
  var x2 = 0f
  var y2 = 0f
  var life = 0f
  var maxLife = 0.22f
  var seed = 0
}

class DangerTelegraph {
  var active = false
  var x = 0f
  var y = 0f
  var maxRadius = 120f
  var timer = 0f
  var duration = 1.0f
  var damage = 20f
  var colorArgb = 0xFFEF4444.toInt()
}

data class ActiveWeaponBadge(
  val id: UpgradeId,
  val level: Int,
)

/** FXGL-inspired lightweight in-game toast notification (loot drops, tower clears, achievements). */
data class GameNotification(
  val title: String,
  val subtitle: String,
  val accentHex: Long,
  val id: Long = 0L,
)

data class HudSnapshot(
  val phase: GamePhase = GamePhase.MENU,
  val gameMode: com.example.game.coop.GameMode = com.example.game.coop.GameMode.COOP,
  val hp: Float = GameConfig.PLAYER_BASE_MAX_HP,
  val maxHp: Float = GameConfig.PLAYER_BASE_MAX_HP,
  val xp: Int = 0,
  val xpToNext: Int = 10,
  val level: Int = 1,
  val stage: Int = 1,
  val towerFloor: Int = 1,
  val stageProgress: Float = 0f,
  val stageBannerText: String = "",
  val stageBannerTimer: Float = 0f,
  val bossesDefeated: Int = 0,
  val kills: Int = 0,
  val pvpWins: Int = 0,
  val pvpRespawnTimer: Float = 0f,
  val score: Int = 0,
  val elapsedSeconds: Float = 0f,
  val targetDuration: Float = GameConfig.GAME_DURATION_FULL,
  val bossSpawned: Boolean = false,
  val bossTitle: String = "",
  val bossWarningTimer: Float = 0f,
  val bossHp: Float = 0f,
  val bossMaxHp: Float = 1f,
  val upgradeOptions: List<UpgradeOption> = emptyList(),
  val activeWeapons: List<ActiveWeaponBadge> = emptyList(),
  val activeNotification: GameNotification? = null,
  val droppedGearThisRun: List<com.example.game.coop.GearItem> = emptyList(),
  val earnedAccountXp: Int = 0,
  val isNewRecord: Boolean = false,
  val bestScore: Int = 0,
  val bestTimeSeconds: Float = 0f,
  val dailySeed: Int = GameConfig.todaySeed(),
  val dateLabel: String = GameConfig.todayDateLabel(),
  val testModeEnabled: Boolean = false,
  val soundEnabled: Boolean = true,
  val teammateCount: Int = 0,
  val isCoop: Boolean = false,
)
