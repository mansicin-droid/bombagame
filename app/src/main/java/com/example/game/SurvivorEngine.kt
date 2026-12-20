package com.example.game

import com.example.game.coop.CoopPlayer
import com.example.game.coop.GameMode
import com.example.game.coop.GearItem
import com.example.game.coop.GearRarity
import com.example.game.coop.HeroBonuses
import com.example.game.coop.RemotePlayerRenderState
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * High-performance Kotlin survival engine with:
 * - Every-5-stages Boss Battles (Alev Golemi, Gölge Lordu, Hiçlik İmparatoru)
 * - Chain Lightning weapon + Orbiting Orbs + Shockwave Rings + Telegraphed Boss Slams
 * - Real-time Co-op remote teammate state interpolation
 */
class SurvivorEngine(
  private val sound: SoundEngine,
  private val prefs: GamePreferences,
) {
  // Pools
  val enemies = Array(GameConfig.MAX_ENEMIES) { Enemy() }
  val bullets = Array(GameConfig.MAX_BULLETS) { Bullet() }
  val enemyBullets = Array(GameConfig.MAX_ENEMY_BULLETS) { EnemyBullet() }
  val gems = Array(GameConfig.MAX_GEMS) { Gem() }
  val particles = Array(GameConfig.MAX_PARTICLES) { Particle() }
  val damageNumbers = Array(GameConfig.MAX_DAMAGE_NUMBERS) { DamageNumber() }
  val shockwaves = Array(GameConfig.MAX_SHOCKWAVES) { ShockwaveRing() }
  val lightningArcs = Array(GameConfig.MAX_LIGHTNING_ARCS) { LightningArc() }
  val telegraphs = Array(GameConfig.MAX_TELEGRAPHS) { DangerTelegraph() }

  // Remote co-op / arena players (smoothly interpolated on 60fps loop)
  val remotePlayers = LinkedHashMap<String, RemotePlayerRenderState>()
  var isCoopSession = false
  var gameMode: GameMode = GameMode.COOP
  var myColorIndex = 0
  private var currentMyUid = ""
  var myAttackPulse: Long = 0L
  var myAttackAngle: Float = 0f
  var pvpWins = 0
  var pvpRespawnTimer = 0f

  // Loot & Hero RPG progression callbacks
  var onGearDropped: ((GearItem) -> Unit)? = null
  val droppedGearThisRun = mutableListOf<GearItem>()
  private var activeNotification: GameNotification? = null
  private var notificationTimer = 0f
  private var notificationSeq = 0L
  private var currentHeroBonuses = HeroBonuses()

  // Game state
  var phase: GamePhase = GamePhase.MENU
    private set

  var testModeEnabled: Boolean = prefs.testModeEnabled
    private set
  var dailySeed: Int = GameConfig.todaySeed()
    private set
  var dateLabel: String = GameConfig.todayDateLabel()
    private set

  private var rng = Random(dailySeed)

  // Stage / Tower & Boss progression
  var stage = 1
  var towerFloor = 1
  var stageTimer = 0f
  var stageBannerText = ""
  var stageBannerTimer = 0f
  var bossesDefeated = 0

  // Player state
  var playerX = 0f
  var playerY = 0f
  var playerVx = 0f
  var playerVy = 0f
  var playerFacingRight = true
  var playerHp = GameConfig.PLAYER_BASE_MAX_HP
  var playerMaxHp = GameConfig.PLAYER_BASE_MAX_HP
  var playerSpeed = GameConfig.PLAYER_BASE_SPEED
  var playerFireInterval = GameConfig.PLAYER_BASE_FIRE_INTERVAL
  var playerDamage = GameConfig.PLAYER_BASE_DAMAGE
  var playerMagnetRadius = GameConfig.PLAYER_BASE_MAGNET
  var playerPierce = 0
  var playerMultiShot = 1
  var playerCritChance = 0.08f
  var playerHurtTimer = 0f
  var playerWalkPhase = 0f
  var muzzleFlashTimer = 0f
  var muzzleAngle = 0f

  // Progression
  var level = 1
  var xp = 0
  var xpToNext = 8
  var kills = 0
  var score = 0
  var elapsedSeconds = 0f
  var isNewRecord = false

  // Boss state
  var bossSpawned = false
  var bossWarningTimer = 0f
  var bossIndex = -1
  var bossTitle = ""

  // Weapons & Upgrades
  val upgradeLevels = IntArray(UpgradeId.entries.size)
  var orbitAngle = 0f
  var shockwaveTimer = 0f
  var lightningTimer = 0f
  private var fireTimer = 0f
  private var spawnTimer = 0f
  private var trailTimer = 0f
  private var damageNumberCursor = 0
  private var particleCursor = 0
  private var lightningCursor = 0

  // Camera & Juice
  var cameraX = 0f
  var cameraY = 0f
  var shakeIntensity = 0f
  var hitStopTimer = 0f
  var hurtScreenFlash = 0f
  var levelUpFlash = 0f
  var bossKillFlash = 0f

  // Input state
  var inputX = 0f
  var inputY = 0f
  var joystickActive = false
  var joystickOriginX = 0f
  var joystickOriginY = 0f
  var joystickCurrentX = 0f
  var joystickCurrentY = 0f

  private var currentUpgradeOptions: List<UpgradeOption> = emptyList()
  private var activeWeaponsCache: List<ActiveWeaponBadge> = emptyList()
  private var hudDirty = true
  private var hudEmitAccum = 0f

  // Ambient floating embers
  val ambientX = FloatArray(40)
  val ambientY = FloatArray(40)
  val ambientSpeed = FloatArray(40)

  init {
    val ambRng = Random(1337)
    for (i in ambientX.indices) {
      ambientX[i] = (ambRng.nextFloat() * 2f - 1f) * GameConfig.ARENA_HALF_WIDTH
      ambientY[i] = (ambRng.nextFloat() * 2f - 1f) * GameConfig.ARENA_HALF_HEIGHT
      ambientSpeed[i] = 18f + ambRng.nextFloat() * 34f
    }
  }

  fun stageDuration(): Float =
    when (gameMode) {
      GameMode.TOWER -> if (testModeEnabled) GameConfig.TOWER_WAVE_DURATION_TEST else GameConfig.TOWER_WAVE_DURATION_FULL
      GameMode.ARENA -> 999f
      GameMode.COOP -> if (testModeEnabled) GameConfig.STAGE_DURATION_TEST else GameConfig.STAGE_DURATION_FULL
    }

  fun toggleTestMode() {
    testModeEnabled = !testModeEnabled
    prefs.testModeEnabled = testModeEnabled
    hudDirty = true
  }

  fun toggleSound() {
    val next = !sound.enabled
    sound.setEnabled(next)
    prefs.soundEnabled = next
    hudDirty = true
  }

  private fun showNotification(title: String, subtitle: String, accentHex: Long, duration: Float = 3.2f) {
    notificationSeq++
    activeNotification = GameNotification(title = title, subtitle = subtitle, accentHex = accentHex, id = notificationSeq)
    notificationTimer = duration
    hudDirty = true
  }

  fun updateRemotePlayers(players: List<CoopPlayer>, myUid: String) {
    currentMyUid = myUid
    val seen = HashSet<String>()
    for (p in players) {
      if (p.userId == myUid) {
        myColorIndex = p.colorIndex.toInt().coerceIn(0, 3)
        continue
      }
      seen.add(p.userId)
      val existing = remotePlayers[p.userId]
      if (existing == null) {
        remotePlayers[p.userId] =
          RemotePlayerRenderState(
            uid = p.userId,
            displayName = p.displayName,
            colorIndex = p.colorIndex.toInt().coerceIn(0, 3),
            renderX = p.posX.toFloat(),
            renderY = p.posY.toFloat(),
            targetX = p.posX.toFloat(),
            targetY = p.posY.toFloat(),
            hp = p.hp.toFloat(),
            maxHp = p.maxHp.toFloat().coerceAtLeast(1f),
            level = p.level.toInt(),
            pvpWins = p.pvpWins.toInt(),
            alive = p.alive,
            facingRight = p.facingRight,
            lastSeenAttackPulse = p.attackPulse,
            attackAngle = p.attackAngle.toFloat(),
          )
      } else {
        // In ARENA PvP mode, spawn opponent projectile whenever their attackPulse increments!
        if (gameMode == GameMode.ARENA && p.alive && p.attackPulse > existing.lastSeenAttackPulse && phase == GamePhase.PLAYING) {
          spawnOpponentProjectile(existing.renderX, existing.renderY, p.attackAngle.toFloat(), existing.colorIndex)
        }
        // Check if opponent dropped to 0 HP (credit local PvP win if in Arena)
        if (gameMode == GameMode.ARENA && existing.alive && !p.alive && phase == GamePhase.PLAYING) {
          pvpWins++
          score += 500
          showNotification("RAKİP DÜŞTÜ!", "${p.displayName} yenildi · +500", 0xFFF4B942, 2.8f)
          spawnRingParticles(existing.renderX, existing.renderY, 24, 0xFFF4B942.toInt(), 210f, glow = true)
          sound.play(SfxType.LEVEL_UP)
        }
        existing.displayName = p.displayName
        existing.colorIndex = p.colorIndex.toInt().coerceIn(0, 3)
        existing.targetX = p.posX.toFloat()
        existing.targetY = p.posY.toFloat()
        existing.hp = p.hp.toFloat()
        existing.maxHp = p.maxHp.toFloat().coerceAtLeast(1f)
        existing.level = p.level.toInt()
        existing.pvpWins = p.pvpWins.toInt()
        existing.alive = p.alive
        existing.facingRight = p.facingRight
        existing.lastSeenAttackPulse = p.attackPulse
        existing.attackAngle = p.attackAngle.toFloat()
      }
    }
    val iter = remotePlayers.iterator()
    while (iter.hasNext()) {
      if (iter.next().key !in seen) iter.remove()
    }
  }

  private fun spawnOpponentProjectile(ox: Float, oy: Float, angle: Float, colorIdx: Int) {
    val palette = intArrayOf(0xFF38BDF8.toInt(), 0xFF2CE59B.toInt(), 0xFFA855F7.toInt(), 0xFFF4B942.toInt())
    val col = palette[colorIdx.coerceIn(0, 3)]
    for (eb in enemyBullets) {
      if (!eb.active) {
        eb.active = true
        eb.x = ox + cos(angle) * 22f
        eb.y = oy + sin(angle) * 22f
        eb.vx = cos(angle) * 440f
        eb.vy = sin(angle) * 440f
        eb.damage = 16f
        eb.life = 2.0f
        eb.radius = 8.5f
        eb.colorArgb = col
        break
      }
    }
  }

  fun startNewRun(
    coopSeed: Int? = null,
    coopEnabled: Boolean = false,
    forceTestMode: Boolean? = null,
    mode: GameMode = GameMode.COOP,
    heroBonuses: HeroBonuses = HeroBonuses(),
  ) {
    dailySeed = coopSeed ?: GameConfig.todaySeed()
    dateLabel = GameConfig.todayDateLabel()
    isCoopSession = coopEnabled
    gameMode = mode
    currentHeroBonuses = heroBonuses
    if (forceTestMode != null) testModeEnabled = forceTestMode
    rng = Random(dailySeed)

    for (e in enemies) e.active = false
    for (b in bullets) b.active = false
    for (eb in enemyBullets) eb.active = false
    for (g in gems) g.active = false
    for (p in particles) p.active = false
    for (dn in damageNumbers) dn.active = false
    for (sw in shockwaves) sw.active = false
    for (la in lightningArcs) la.active = false
    for (tg in telegraphs) tg.active = false
    for (i in upgradeLevels.indices) upgradeLevels[i] = 0
    if (!coopEnabled) remotePlayers.clear()
    droppedGearThisRun.clear()
    activeNotification = null
    notificationTimer = 0f

    val spawnSpread = if (mode == GameMode.ARENA) 190f else 48f
    playerX = if (coopEnabled) ((myColorIndex - 1.5f) * spawnSpread) else 0f
    playerY = 0f
    playerVx = 0f
    playerVy = 0f
    playerFacingRight = true
    playerMaxHp = GameConfig.PLAYER_BASE_MAX_HP + heroBonuses.bonusHp
    playerHp = playerMaxHp
    playerSpeed = GameConfig.PLAYER_BASE_SPEED + heroBonuses.bonusSpeed
    playerFireInterval = GameConfig.PLAYER_BASE_FIRE_INTERVAL
    playerDamage = GameConfig.PLAYER_BASE_DAMAGE + heroBonuses.bonusDamage
    playerMagnetRadius = GameConfig.PLAYER_BASE_MAGNET
    playerPierce = 0
    playerMultiShot = 1
    playerCritChance = (0.08f + heroBonuses.bonusCrit).coerceAtMost(0.75f)
    playerHurtTimer = 0f
    playerWalkPhase = 0f
    muzzleFlashTimer = 0f
    myAttackPulse = 0L
    myAttackAngle = 0f
    pvpWins = 0
    pvpRespawnTimer = 0f

    stage = 1
    towerFloor = 1
    stageTimer = 0f
    stageBannerText =
      when (mode) {
        GameMode.COOP -> "BÖLÜM 1"
        GameMode.TOWER -> "KULE · KAT 1"
        GameMode.ARENA -> "ARENA PvP!"
      }
    stageBannerTimer = 2.2f
    bossesDefeated = 0

    level = 1
    xp = 0
    xpToNext = 8
    kills = 0
    score = 0
    elapsedSeconds = 0f
    isNewRecord = false
    bossSpawned = false
    bossWarningTimer = 0f
    bossIndex = -1
    bossTitle = ""

    orbitAngle = 0f
    shockwaveTimer = 5f
    lightningTimer = 1.6f
    fireTimer = 0.14f
    spawnTimer = 0.45f
    trailTimer = 0f

    cameraX = playerX
    cameraY = playerY
    shakeIntensity = 0f
    hitStopTimer = 0f
    hurtScreenFlash = 0f
    levelUpFlash = 0f
    bossKillFlash = 0f

    inputX = 0f
    inputY = 0f
    joystickActive = false

    currentUpgradeOptions = emptyList()
    refreshActiveWeaponsCache()

    if (mode != GameMode.ARENA) {
      repeat(6) {
        spawnEnemy(EnemyKind.SLOW, minDist = 300f, maxDist = 420f)
      }
    } else {
      // Spawn a few healing/XP crystals in the Arena center
      repeat(5) { k ->
        val a = (2f * PI.toFloat() * k) / 5f
        spawnGem(cos(a) * 140f, sin(a) * 140f, GemKind.XP_MEDIUM, 4)
      }
    }

    phase = GamePhase.PLAYING
    hudDirty = true
    sound.startMusic()
    sound.play(SfxType.STAGE_UP)
  }

  fun pause() {
    if (phase == GamePhase.PLAYING) {
      phase = GamePhase.PAUSED
      joystickActive = false
      inputX = 0f
      inputY = 0f
      hudDirty = true
      sound.pauseMusic()
    }
  }

  fun resume() {
    if (phase == GamePhase.PAUSED) {
      phase = GamePhase.PLAYING
      hudDirty = true
      sound.startMusic()
    }
  }

  fun returnToMenu() {
    phase = GamePhase.MENU
    isCoopSession = false
    remotePlayers.clear()
    joystickActive = false
    inputX = 0f
    inputY = 0f
    currentUpgradeOptions = emptyList()
    hudDirty = true
    sound.pauseMusic()
  }

  fun setJoystickInput(active: Boolean, originX: Float, originY: Float, curX: Float, curY: Float, maxRadius: Float) {
    joystickActive = active
    joystickOriginX = originX
    joystickOriginY = originY
    if (!active) {
      inputX = 0f
      inputY = 0f
      return
    }
    val dx = curX - originX
    val dy = curY - originY
    val dist = hypot(dx, dy)
    val clamped = dist.coerceAtMost(maxRadius)
    if (dist > 4f) {
      val nx = dx / dist
      val ny = dy / dist
      joystickCurrentX = originX + nx * clamped
      joystickCurrentY = originY + ny * clamped
      val mag = (clamped / maxRadius).coerceIn(0f, 1f)
      inputX = nx * mag
      inputY = ny * mag
    } else {
      joystickCurrentX = originX
      joystickCurrentY = originY
      inputX = 0f
      inputY = 0f
    }
  }

  fun selectUpgrade(optionIndex: Int) {
    if (phase != GamePhase.LEVEL_UP) return
    val option = currentUpgradeOptions.getOrNull(optionIndex) ?: return
    val id = option.id
    upgradeLevels[id.ordinal]++
    val newLv = upgradeLevels[id.ordinal]

    when (id) {
      UpgradeId.LIGHTNING -> lightningTimer = 0.25f
      UpgradeId.ORBIT_ORBS -> Unit
      UpgradeId.SHOCKWAVE -> shockwaveTimer = 0.2f
      UpgradeId.FIRE_RATE -> playerFireInterval = (playerFireInterval * 0.82f).coerceAtLeast(0.13f)
      UpgradeId.DAMAGE -> playerDamage *= 1.25f
      UpgradeId.MULTI_SHOT -> playerMultiShot = (playerMultiShot + 1).coerceAtMost(6)
      UpgradeId.PIERCE -> playerPierce += 1
      UpgradeId.MOVE_SPEED -> playerSpeed *= 1.14f
      UpgradeId.MAGNET -> playerMagnetRadius *= 1.40f
      UpgradeId.CRIT -> playerCritChance = (playerCritChance + 0.12f).coerceAtMost(0.75f)
      UpgradeId.VITALITY -> {
        playerMaxHp += 25f
        val heal = 35f
        playerHp = (playerHp + heal).coerceAtMost(playerMaxHp)
        spawnDamageNumber(playerX, playerY - 26f, heal.toInt(), isCrit = false, isHeal = true, isElectric = false)
      }
    }

    if (id.isWeapon && newLv > 1) score += 60
    levelUpFlash = 0.55f
    spawnRingParticles(playerX, playerY, 16, 0xFFF4B942.toInt(), 145f, glow = true)
    currentUpgradeOptions = emptyList()
    refreshActiveWeaponsCache()
    phase = GamePhase.PLAYING
    hudDirty = true
    sound.play(SfxType.LEVEL_UP)
  }

  fun step(rawDt: Float): Boolean {
    val dt = rawDt.coerceIn(0.001f, 0.05f)
    for (i in ambientY.indices) {
      ambientY[i] -= ambientSpeed[i] * dt
      if (ambientY[i] < -GameConfig.ARENA_HALF_HEIGHT) {
        ambientY[i] = GameConfig.ARENA_HALF_HEIGHT
      }
    }

    // Smoothly interpolate remote friends even during brief overlays
    val interp = (dt * 11f).coerceAtMost(1f)
    for (rp in remotePlayers.values) {
      rp.renderX += (rp.targetX - rp.renderX) * interp
      rp.renderY += (rp.targetY - rp.renderY) * interp
    }

    if (phase != GamePhase.PLAYING) {
      val needsEmit = hudDirty
      hudDirty = false
      return needsEmit
    }

    if (shakeIntensity > 0f) shakeIntensity = (shakeIntensity - dt * 24f).coerceAtLeast(0f)
    if (hurtScreenFlash > 0f) hurtScreenFlash = (hurtScreenFlash - dt * 2.6f).coerceAtLeast(0f)
    if (levelUpFlash > 0f) levelUpFlash = (levelUpFlash - dt * 1.8f).coerceAtLeast(0f)
    if (bossKillFlash > 0f) bossKillFlash = (bossKillFlash - dt * 1.3f).coerceAtLeast(0f)
    if (muzzleFlashTimer > 0f) muzzleFlashTimer = (muzzleFlashTimer - dt).coerceAtLeast(0f)
    if (stageBannerTimer > 0f) stageBannerTimer = (stageBannerTimer - dt).coerceAtLeast(0f)
    if (bossWarningTimer > 0f) bossWarningTimer = (bossWarningTimer - dt).coerceAtLeast(0f)
    if (notificationTimer > 0f) {
      notificationTimer = (notificationTimer - dt).coerceAtLeast(0f)
      if (notificationTimer <= 0f) {
        activeNotification = null
        hudDirty = true
      }
    }

    if (hitStopTimer > 0f) {
      hitStopTimer = (hitStopTimer - dt).coerceAtLeast(0f)
      return false
    }

    elapsedSeconds += dt
    if (playerHurtTimer > 0f) playerHurtTimer = (playerHurtTimer - dt).coerceAtLeast(0f)

    // Handle PvP respawn countdown smoothly
    if (gameMode == GameMode.ARENA && pvpRespawnTimer > 0f) {
      pvpRespawnTimer = (pvpRespawnTimer - dt).coerceAtLeast(0f)
      if (pvpRespawnTimer <= 0f) {
        playerHp = playerMaxHp
        playerX = (rng.nextFloat() * 2f - 1f) * 260f
        playerY = (rng.nextFloat() * 2f - 1f) * 200f
        playerHurtTimer = 1.6f
        spawnRingParticles(playerX, playerY, 20, 0xFF38BDF8.toInt(), 180f, glow = true)
        hudDirty = true
      }
    } else {
      updatePlayer(dt)
      updateAutoFire(dt)
      updateOrbitOrbs(dt)
      updateShockwaveWeapon(dt)
      updateLightningWeapon(dt)
    }

    updateStagesAndSpawning(dt)
    updateBullets(dt)
    updateEnemies(dt)
    updateEnemyBullets(dt)
    updateTelegraphs(dt)
    updateGems(dt)
    updateParticles(dt)
    updateDamageNumbers(dt)
    updateShockwaveRings(dt)
    updateLightningArcs(dt)

    val camLerp = (dt * 7.5f).coerceAtMost(1f)
    cameraX += (playerX - cameraX) * camLerp
    cameraY += (playerY - cameraY) * camLerp

    hudEmitAccum += dt
    val shouldEmit = hudDirty || hudEmitAccum >= 0.066f
    if (shouldEmit) {
      hudDirty = false
      hudEmitAccum = 0f
    }
    return shouldEmit
  }

  fun computeEarnedAccountXp(): Int {
    val base = kills * 2 + bossesDefeated * 120 + pvpWins * 90 + (towerFloor - 1) * 75 + (elapsedSeconds / 4f).toInt()
    return base.coerceAtLeast(15)
  }

  fun buildHudSnapshot(): HudSnapshot {
    val boss = if (bossIndex in enemies.indices && enemies[bossIndex].active) enemies[bossIndex] else null
    val stDur = stageDuration()
    return HudSnapshot(
      phase = phase,
      gameMode = gameMode,
      hp = playerHp,
      maxHp = playerMaxHp,
      xp = xp,
      xpToNext = xpToNext,
      level = level,
      stage = stage,
      towerFloor = towerFloor,
      stageProgress = if (bossSpawned || gameMode == GameMode.ARENA) 1f else (stageTimer / stDur).coerceIn(0f, 1f),
      stageBannerText = stageBannerText,
      stageBannerTimer = stageBannerTimer,
      bossesDefeated = bossesDefeated,
      kills = kills,
      pvpWins = pvpWins,
      pvpRespawnTimer = pvpRespawnTimer,
      score = score,
      elapsedSeconds = elapsedSeconds,
      targetDuration = stDur,
      bossSpawned = bossSpawned,
      bossTitle = bossTitle,
      bossWarningTimer = bossWarningTimer,
      bossHp = boss?.hp ?: 0f,
      bossMaxHp = boss?.maxHp ?: 1f,
      upgradeOptions = currentUpgradeOptions,
      activeWeapons = activeWeaponsCache,
      activeNotification = activeNotification,
      droppedGearThisRun = droppedGearThisRun.toList(),
      earnedAccountXp = computeEarnedAccountXp(),
      isNewRecord = isNewRecord,
      bestScore = prefs.bestScore,
      bestTimeSeconds = prefs.bestTimeSeconds,
      dailySeed = dailySeed,
      dateLabel = dateLabel,
      testModeEnabled = testModeEnabled,
      soundEnabled = sound.enabled,
      teammateCount = remotePlayers.size,
      isCoop = isCoopSession,
    )
  }

  private fun updatePlayer(dt: Float) {
    var ix = inputX
    var iy = inputY
    val len = hypot(ix, iy)
    if (len > 1f) {
      ix /= len
      iy /= len
    }

    val halfW = if (gameMode == GameMode.ARENA) GameConfig.PVP_ARENA_HALF_SIZE else GameConfig.ARENA_HALF_WIDTH
    val halfH = if (gameMode == GameMode.ARENA) GameConfig.PVP_ARENA_HALF_SIZE else GameConfig.ARENA_HALF_HEIGHT
    playerVx = ix * playerSpeed
    playerVy = iy * playerSpeed
    playerX = (playerX + playerVx * dt).coerceIn(-halfW + GameConfig.PLAYER_RADIUS, halfW - GameConfig.PLAYER_RADIUS)
    playerY = (playerY + playerVy * dt).coerceIn(-halfH + GameConfig.PLAYER_RADIUS, halfH - GameConfig.PLAYER_RADIUS)

    if (ix > 0.08f) playerFacingRight = true
    else if (ix < -0.08f) playerFacingRight = false

    if (len > 0.1f) {
      playerWalkPhase += dt * 11f
      if (GameConfig.PLAYER_TRAIL) {
        trailTimer -= dt
        if (trailTimer <= 0f) {
          trailTimer = 0.042f
          spawnParticle(
            x = playerX + (rng.nextFloat() - 0.5f) * 12f,
            y = playerY + 12f,
            vx = -playerVx * 0.15f + (rng.nextFloat() - 0.5f) * 20f,
            vy = -playerVy * 0.15f - rng.nextFloat() * 18f,
            life = 0.34f + rng.nextFloat() * 0.14f,
            size = 4.5f + rng.nextFloat() * 3f,
            colorArgb = if (rng.nextFloat() < 0.3f) 0xCC38BDF8.toInt() else 0x8894A3B8.toInt(),
            glow = rng.nextFloat() < 0.3f,
          )
        }
      }
    }
  }

  private fun updateStagesAndSpawning(dt: Float) {
    // ARENA PvP mode: spawn occasional XP/heal drops instead of endless mobs
    if (gameMode == GameMode.ARENA) {
      spawnTimer -= dt
      if (spawnTimer <= 0f) {
        spawnTimer = 6.5f
        val rx = (rng.nextFloat() * 2f - 1f) * (GameConfig.PVP_ARENA_HALF_SIZE - 80f)
        val ry = (rng.nextFloat() * 2f - 1f) * (GameConfig.PVP_ARENA_HALF_SIZE - 80f)
        spawnGem(rx, ry, if (rng.nextFloat() < 0.45f) GemKind.HEALTH else GemKind.XP_LARGE, 18)
      }
      return
    }

    // TOWER mode: every floor has a short wave followed immediately by a Floor Guardian Boss
    if (gameMode == GameMode.TOWER) {
      if (!bossSpawned) {
        stageTimer += dt
        if (stageTimer >= stageDuration()) {
          stageTimer = stageDuration()
          spawnBossForStage(towerFloor * GameConfig.BOSS_EVERY_N_STAGES)
          bossTitle = "${bossTitle.substringBefore("  (")}  (KAT $towerFloor)"
          hudDirty = true
        }
      }
      val baseInterval = (1.15f - towerFloor * 0.08f).coerceAtLeast(if (bossSpawned) 1.05f else 0.34f)
      spawnTimer -= dt
      if (spawnTimer <= 0f) {
        spawnTimer = baseInterval
        val kind = if (towerFloor >= 2 && rng.nextFloat() < 0.25f) EnemyKind.TANK else if (rng.nextFloat() < 0.55f) EnemyKind.FAST else EnemyKind.SLOW
        spawnEnemy(kind, minDist = 380f, maxDist = 520f)
      }
      return
    }

    // COOP / Solo survival: boss every 5 stages
    if (!bossSpawned) {
      val stDur = stageDuration()
      stageTimer += dt
      if (stageTimer >= stDur) {
        stageTimer -= stDur
        stage++
        val isBossStage = (stage % GameConfig.BOSS_EVERY_N_STAGES == 0)
        if (isBossStage) {
          spawnBossForStage(stage)
        } else {
          stageBannerText = "BÖLÜM $stage"
          stageBannerTimer = 2.0f
          spawnRingParticles(playerX, playerY, 20, 0xFFF4B942.toInt(), 180f, glow = true)
          sound.play(SfxType.STAGE_UP)
        }
        hudDirty = true
      }
    }

    val intensity = (stage - 1).toFloat()
    val baseInterval = (1.30f - intensity * 0.075f).coerceAtLeast(if (bossSpawned) 0.92f else 0.28f)
    spawnTimer -= dt
    if (spawnTimer <= 0f) {
      spawnTimer = baseInterval
      val packSize = (1 + stage / 4).coerceAtMost(4)
      repeat(packSize) {
        val roll = rng.nextFloat()
        val kind =
          when {
            stage >= 3 && roll < 0.18f -> EnemyKind.TANK
            stage >= 2 && roll < 0.50f -> EnemyKind.FAST
            else -> EnemyKind.SLOW
          }
        spawnEnemy(kind, minDist = 420f, maxDist = 580f)
      }
    }
  }

  private fun spawnBossForStage(currentStage: Int) {
    val idx = findFreeEnemySlot()
    if (idx < 0) return
    val tier = (currentStage / GameConfig.BOSS_EVERY_N_STAGES).coerceAtLeast(1)
    val archetype =
      BossArchetype.entries[(tier - 1) % BossArchetype.entries.size]

    val e = enemies[idx]
    val angle = rng.nextFloat() * (2f * PI.toFloat())
    val dist = 460f
    e.active = true
    e.kind = EnemyKind.BOSS
    e.bossArchetype = archetype
    e.x = (playerX + cos(angle) * dist).coerceIn(-GameConfig.ARENA_HALF_WIDTH + 90f, GameConfig.ARENA_HALF_WIDTH - 90f)
    e.y = (playerY + sin(angle) * dist).coerceIn(-GameConfig.ARENA_HALF_HEIGHT + 90f, GameConfig.ARENA_HALF_HEIGHT - 90f)
    e.vx = 0f
    e.vy = 0f
    val coopMult = 1f + remotePlayers.size * 0.45f
    e.maxHp = (850f + tier * 680f + level * 95f) * coopMult
    e.hp = e.maxHp
    e.speed = 92f + tier * 7f
    e.radius = GameConfig.BOSS_RADIUS + (tier - 1).coerceAtMost(3) * 4f
    e.damage = 18f + tier * 4f
    e.xpValue = 60 + tier * 20
    e.hitFlash = 0f
    e.orbitHitCooldown = 0f
    e.wobblePhase = 0f
    e.bossAttackTimer = 1.8f
    e.bossDashTimer = 4.6f
    e.bossSlamTimer = 3.2f
    e.bossDashVx = 0f
    e.bossDashVy = 0f

    bossIndex = idx
    bossSpawned = true
    bossTitle = "${archetype.title}  (BÖLÜM $currentStage)"
    stageBannerText = archetype.title
    stageBannerTimer = 2.8f
    bossWarningTimer = 2.8f
    shakeIntensity = 15f
    spawnShockwave(e.x, e.y, 260f, archetype.accentColor.toInt())
    spawnRingParticles(e.x, e.y, 34, archetype.accentColor.toInt(), 230f, glow = true)
    sound.play(SfxType.BOSS_SPAWN)
    hudDirty = true
  }

  private fun spawnEnemy(kind: EnemyKind, minDist: Float, maxDist: Float) {
    val idx = findFreeEnemySlot()
    if (idx < 0) return
    val e = enemies[idx]
    val angle = rng.nextFloat() * (2f * PI.toFloat())
    val dist = minDist + rng.nextFloat() * (maxDist - minDist)
    val ex = (playerX + cos(angle) * dist).coerceIn(-GameConfig.ARENA_HALF_WIDTH + 40f, GameConfig.ARENA_HALF_WIDTH - 40f)
    val ey = (playerY + sin(angle) * dist).coerceIn(-GameConfig.ARENA_HALF_HEIGHT + 40f, GameConfig.ARENA_HALF_HEIGHT - 40f)

    val hpMult = 1f + (stage - 1) * 0.28f

    e.active = true
    e.kind = kind
    e.x = ex
    e.y = ey
    e.vx = 0f
    e.vy = 0f
    e.hitFlash = 0f
    e.orbitHitCooldown = 0f
    e.wobblePhase = rng.nextFloat() * 6.28f
    e.facingRight = ex < playerX

    when (kind) {
      EnemyKind.SLOW -> {
        e.maxHp = 26f * hpMult
        e.speed = 76f + rng.nextFloat() * 14f + stage * 1.6f
        e.radius = GameConfig.ENEMY_SLOW_RADIUS
        e.damage = 9f + stage * 0.8f
        e.xpValue = 1
      }
      EnemyKind.FAST -> {
        e.maxHp = 18f * hpMult
        e.speed = 136f + rng.nextFloat() * 18f + stage * 2f
        e.radius = GameConfig.ENEMY_FAST_RADIUS
        e.damage = 8f + stage * 0.7f
        e.xpValue = 2
      }
      EnemyKind.TANK -> {
        e.maxHp = 90f * hpMult
        e.speed = 60f + rng.nextFloat() * 8f
        e.radius = GameConfig.ENEMY_TANK_RADIUS
        e.damage = 15f + stage * 1.2f
        e.xpValue = 5
      }
      EnemyKind.BOSS -> Unit
    }
    e.hp = e.maxHp
  }

  private fun updateAutoFire(dt: Float) {
    fireTimer -= dt
    if (fireTimer > 0f) return

    val targetX: Float
    val targetY: Float
    if (gameMode == GameMode.ARENA) {
      // Aim at nearest alive opponent player in Arena PvP mode
      var bestDistSq = 780f * 780f
      var bestRp: RemotePlayerRenderState? = null
      for (rp in remotePlayers.values) {
        if (!rp.alive) continue
        val dx = rp.renderX - playerX
        val dy = rp.renderY - playerY
        val d2 = dx * dx + dy * dy
        if (d2 < bestDistSq) {
          bestDistSq = d2
          bestRp = rp
        }
      }
      if (bestRp != null) {
        targetX = bestRp.renderX
        targetY = bestRp.renderY
      } else {
        // If solo testing Arena, fire along movement/facing direction
        if (kotlin.math.abs(inputX) > 0.05f || kotlin.math.abs(inputY) > 0.05f) {
          targetX = playerX + inputX * 100f
          targetY = playerY + inputY * 100f
        } else return
      }
    } else {
      val targetIdx = findNearestEnemyIndex(playerX, playerY, 660f)
      if (targetIdx < 0) return
      targetX = enemies[targetIdx].x
      targetY = enemies[targetIdx].y
    }

    val baseAngle = atan2(targetY - playerY, targetX - playerX)
    val count = playerMultiShot
    val spread = 0.16f
    val startAngle = baseAngle - spread * (count - 1) * 0.5f

    for (i in 0 until count) {
      val bIdx = findFreeBulletSlot()
      if (bIdx < 0) break
      val angle = startAngle + spread * i
      val isCrit = rng.nextFloat() < playerCritChance
      val dmg = if (isCrit) playerDamage * 2f else playerDamage

      val b = bullets[bIdx]
      b.active = true
      b.x = playerX + cos(angle) * 20f
      b.y = playerY + sin(angle) * 20f
      b.vx = cos(angle) * GameConfig.BULLET_SPEED
      b.vy = sin(angle) * GameConfig.BULLET_SPEED
      b.damage = dmg
      b.life = GameConfig.BULLET_LIFE
      b.radius = if (isCrit) GameConfig.BULLET_RADIUS + 2.2f else GameConfig.BULLET_RADIUS
      b.pierceLeft = playerPierce
      b.isCrit = isCrit
      b.lastHitEnemyIndex = -1
    }

    muzzleAngle = baseAngle
    muzzleFlashTimer = 0.09f
    myAttackAngle = baseAngle
    myAttackPulse++
    if (targetX > playerX + 6f) playerFacingRight = true
    else if (targetX < playerX - 6f) playerFacingRight = false
    fireTimer = playerFireInterval
    sound.play(SfxType.SHOOT)
  }

  private fun updateLightningWeapon(dt: Float) {
    val lv = upgradeLevels[UpgradeId.LIGHTNING.ordinal]
    if (lv <= 0) return
    lightningTimer -= dt
    if (lightningTimer > 0f) return
    lightningTimer = (2.2f - lv * 0.26f).coerceAtLeast(0.95f)

    val bounces = 2 + lv // 3 chains at SEV 1, 7 chains at SEV 5
    val dmg = (26f + lv * 14f) * (playerDamage / GameConfig.PLAYER_BASE_DAMAGE)

    var prevX = playerX
    var prevY = playerY
    val hitSet = HashSet<Int>(bounces + 1)
    var hitAny = false

    repeat(bounces) {
      val nextIdx = findNearestEnemyNotIn(prevX, prevY, 270f, hitSet)
      if (nextIdx < 0) return@repeat
      hitSet.add(nextIdx)
      hitAny = true
      val e = enemies[nextIdx]
      spawnLightningArc(prevX, prevY, e.x, e.y)
      spawnRingParticles(e.x, e.y, 7, 0xFF7DD3FC.toInt(), 125f, glow = true)
      damageEnemy(nextIdx, dmg, isCrit = false, e.x - prevX, e.y - prevY, knockback = 45f, isElectric = true)
      prevX = e.x
      prevY = e.y
    }

    if (hitAny) {
      shakeIntensity = (shakeIntensity + 3f).coerceAtMost(10f)
      sound.play(SfxType.LIGHTNING)
    }
  }

  private fun updateOrbitOrbs(dt: Float) {
    val orbitLv = upgradeLevels[UpgradeId.ORBIT_ORBS.ordinal]
    if (orbitLv <= 0) return

    val orbCount = getOrbitCount()
    val orbitRadius = getOrbitRadius()
    orbitAngle = (orbitAngle + (2.7f + orbitLv * 0.35f) * dt) % (2f * PI.toFloat())
    val orbDmg = (16f + orbitLv * 8f) * (playerDamage / GameConfig.PLAYER_BASE_DAMAGE)
    val orbHitRadius = 16f

    for (e in enemies) {
      if (e.active && e.orbitHitCooldown > 0f) e.orbitHitCooldown -= dt
    }

    for (o in 0 until orbCount) {
      val a = orbitAngle + (2f * PI.toFloat() * o) / orbCount
      val ox = playerX + cos(a) * orbitRadius
      val oy = playerY + sin(a) * orbitRadius
      for (i in enemies.indices) {
        val e = enemies[i]
        if (!e.active || e.orbitHitCooldown > 0f) continue
        val dx = e.x - ox
        val dy = e.y - oy
        val hitDist = e.radius + orbHitRadius
        if (dx * dx + dy * dy <= hitDist * hitDist) {
          e.orbitHitCooldown = 0.34f
          val isCrit = rng.nextFloat() < playerCritChance
          damageEnemy(i, if (isCrit) orbDmg * 2f else orbDmg, isCrit, dx, dy, knockback = 75f)
        }
      }
    }
  }

  fun getOrbitCount(): Int {
    val lv = upgradeLevels[UpgradeId.ORBIT_ORBS.ordinal]
    return if (lv <= 0) 0 else lv + 1
  }

  fun getOrbitRadius(): Float {
    val lv = upgradeLevels[UpgradeId.ORBIT_ORBS.ordinal]
    return 70f + lv * 7f
  }

  private fun updateShockwaveWeapon(dt: Float) {
    val swLv = upgradeLevels[UpgradeId.SHOCKWAVE.ordinal]
    if (swLv <= 0) return
    shockwaveTimer -= dt
    if (shockwaveTimer > 0f) return
    shockwaveTimer = (5.0f - swLv * 0.50f).coerceAtLeast(2.3f)

    val radius = 175f + swLv * 34f
    val dmg = (30f + swLv * 15f) * (playerDamage / GameConfig.PLAYER_BASE_DAMAGE)
    spawnShockwave(playerX, playerY, radius, 0xFF38BDF8.toInt())

    val radiusSq = radius * radius
    for (i in enemies.indices) {
      val e = enemies[i]
      if (!e.active) continue
      val dx = e.x - playerX
      val dy = e.y - playerY
      if (dx * dx + dy * dy <= radiusSq) {
        val kb = if (e.kind == EnemyKind.BOSS) 45f else 230f + swLv * 25f
        damageEnemy(i, dmg, isCrit = false, dx, dy, knockback = kb)
      }
    }
    shakeIntensity = (shakeIntensity + 5f).coerceAtMost(11f)
    sound.play(SfxType.SHOCKWAVE)
  }

  private fun updateBullets(dt: Float) {
    for (b in bullets) {
      if (!b.active) continue
      b.x += b.vx * dt
      b.y += b.vy * dt
      b.life -= dt
      if (b.life <= 0f) {
        b.active = false
        continue
      }
      if (gameMode == GameMode.ARENA) {
        var hitOpponent = false
        for (rp in remotePlayers.values) {
          if (!rp.alive) continue
          val dx = rp.renderX - b.x
          val dy = rp.renderY - b.y
          val hitDist = GameConfig.PLAYER_RADIUS + b.radius + 4f
          if (dx * dx + dy * dy <= hitDist * hitDist) {
            hitOpponent = true
            score += 20
            spawnRingParticles(b.x, b.y, 7, 0xFFEF4444.toInt(), 140f, glow = true)
            spawnDamageNumber(rp.renderX, rp.renderY - 22f, b.damage.toInt(), b.isCrit, false, false)
            sound.play(SfxType.HIT)
            break
          }
        }
        if (hitOpponent) {
          b.active = false
          continue
        }
      }
      for (i in enemies.indices) {
        val e = enemies[i]
        if (!e.active || i == b.lastHitEnemyIndex) continue
        val dx = e.x - b.x
        val dy = e.y - b.y
        val hitDist = e.radius + b.radius
        if (dx * dx + dy * dy <= hitDist * hitDist) {
          b.lastHitEnemyIndex = i
          damageEnemy(i, b.damage, b.isCrit, b.vx, b.vy, knockback = if (e.kind == EnemyKind.BOSS) 14f else 95f)
          if (b.pierceLeft > 0) b.pierceLeft--
          else {
            b.active = false
            break
          }
        }
      }
    }
  }

  private fun damageEnemy(
    enemyIndex: Int,
    amount: Float,
    isCrit: Boolean,
    dirX: Float,
    dirY: Float,
    knockback: Float,
    isElectric: Boolean = false,
  ) {
    val e = enemies[enemyIndex]
    if (!e.active) return

    e.hp -= amount
    if (GameConfig.FLASH_ON_HIT) e.hitFlash = 0.13f

    val dLen = hypot(dirX, dirY)
    if (dLen > 0.01f && knockback > 0f) {
      e.vx += (dirX / dLen) * knockback
      e.vy += (dirY / dLen) * knockback
    }

    if (GameConfig.DAMAGE_NUMBERS) {
      spawnDamageNumber(
        e.x + (rng.nextFloat() - 0.5f) * 18f,
        e.y - e.radius * 0.72f,
        amount.toInt(),
        isCrit = isCrit,
        isHeal = false,
        isElectric = isElectric,
      )
    }

    val sparkColor =
      when {
        isElectric -> 0xFF7DD3FC.toInt()
        isCrit -> 0xFFF4B942.toInt()
        else -> 0xFFFFE4B5.toInt()
      }
    spawnParticle(
      x = e.x + (rng.nextFloat() - 0.5f) * e.radius,
      y = e.y + (rng.nextFloat() - 0.5f) * e.radius,
      vx = (rng.nextFloat() - 0.5f) * 150f,
      vy = (rng.nextFloat() - 0.5f) * 150f,
      life = 0.26f,
      size = if (isCrit) 7f else 4.5f,
      colorArgb = sparkColor,
      glow = isCrit || isElectric,
    )

    if (e.hp <= 0f) killEnemy(enemyIndex)
    else sound.play(SfxType.HIT)
  }

  private fun killEnemy(enemyIndex: Int) {
    val e = enemies[enemyIndex]
    e.active = false
    kills++
    hudDirty = true

    when (e.kind) {
      EnemyKind.SLOW -> {
        score += 10
        spawnGem(e.x, e.y, GemKind.XP_SMALL, 1)
        spawnRingParticles(e.x, e.y, 9, 0xFF6EE7B7.toInt(), 115f, glow = false)
      }
      EnemyKind.FAST -> {
        score += 20
        spawnGem(e.x, e.y, GemKind.XP_SMALL, 2)
        spawnRingParticles(e.x, e.y, 10, 0xFFC084FC.toInt(), 135f, glow = true)
      }
      EnemyKind.TANK -> {
        score += 55
        spawnGem(e.x, e.y, GemKind.XP_MEDIUM, 5)
        if (rng.nextFloat() < 0.30f) spawnGem(e.x + 14f, e.y, GemKind.HEALTH, 28)
        shakeIntensity = (shakeIntensity + 4.5f).coerceAtMost(10f)
        spawnShockwave(e.x, e.y, 90f, 0xFFFB923C.toInt())
        spawnRingParticles(e.x, e.y, 18, 0xFFFB923C.toInt(), 175f, glow = true)
      }
      EnemyKind.BOSS -> {
        bossesDefeated++
        val tier = bossesDefeated
        score += 1500 * tier
        bossSpawned = false
        bossIndex = -1
        bossTitle = ""
        bossKillFlash = 0.85f
        shakeIntensity = 20f
        hitStopTimer = 0.11f

        spawnShockwave(e.x, e.y, 340f, 0xFFF4B942.toInt())
        spawnShockwave(e.x, e.y, 240f, e.bossArchetype.accentColor.toInt())
        spawnRingParticles(e.x, e.y, 46, 0xFFF4B942.toInt(), 290f, glow = true)
        spawnRingParticles(e.x, e.y, 28, e.bossArchetype.coreColor.toInt(), 210f, glow = true)

        // Celebratory fountain of ruby XP gems + healing elixir
        repeat(6) { k ->
          val a = (2f * PI.toFloat() * k) / 6f
          spawnGem(e.x + cos(a) * 34f, e.y + sin(a) * 34f, GemKind.XP_LARGE, 15)
        }
        spawnGem(e.x, e.y, GemKind.HEALTH, 40)

        // Permanent Boss Gear Loot Drop (Weapon / Armor / Boots)!
        val drop = LootGenerator.rollBossDrop(e.bossArchetype.title, tier, rng)
        droppedGearThisRun.add(drop)
        onGearDropped?.invoke(drop)
        val rarity = GearRarity.fromWire(drop.rarity)
        showNotification(
          title = "${rarity.label.uppercase()} GANİMET!",
          subtitle = drop.name,
          accentHex = rarity.colorHex,
          duration = 3.8f,
        )

        if (gameMode == GameMode.TOWER) {
          towerFloor++
          playerHp = (playerHp + playerMaxHp * 0.35f).coerceAtMost(playerMaxHp)
          stageBannerText = "KAT $towerFloor BAŞLADI!"
          stageBannerTimer = 2.8f
        } else {
          playerHp = (playerHp + playerMaxHp * 0.25f).coerceAtMost(playerMaxHp)
          stage++
          stageBannerText = "BOSS YENİLDİ! +${1500 * tier}"
          stageBannerTimer = 2.6f
        }
        stageTimer = 0f
        sound.play(SfxType.BOSS_DEFEAT)
        hudDirty = true
        return
      }
    }
    sound.play(SfxType.DEATH)
  }

  private fun updateEnemies(dt: Float) {
    for (i in enemies.indices) {
      val e = enemies[i]
      if (!e.active) continue

      if (e.hitFlash > 0f) e.hitFlash = (e.hitFlash - dt).coerceAtLeast(0f)
      if (GameConfig.ENEMY_WOBBLE) e.wobblePhase += dt * (if (e.kind == EnemyKind.FAST) 14f else 8f)

      val dx = playerX - e.x
      val dy = playerY - e.y
      val dist = hypot(dx, dy).coerceAtLeast(0.001f)
      val nx = dx / dist
      val ny = dy / dist

      if (e.kind == EnemyKind.BOSS) {
        updateBossAttacks(e, nx, ny, dt)
      }

      val damp = (1f - dt * 7f).coerceAtLeast(0f)
      e.vx *= damp
      e.vy *= damp

      var sepX = 0f
      var sepY = 0f
      if (e.kind != EnemyKind.BOSS) {
        var j = (i + 1) % GameConfig.MAX_ENEMIES
        var checks = 0
        while (checks < 10) {
          val other = enemies[j]
          if (other.active && j != i) {
            val sx = e.x - other.x
            val sy = e.y - other.y
            val minSep = (e.radius + other.radius) * 0.9f
            val d2 = sx * sx + sy * sy
            if (d2 > 0.01f && d2 < minSep * minSep) {
              val d = kotlin.math.sqrt(d2)
              sepX += (sx / d) * 65f
              sepY += (sy / d) * 65f
            }
          }
          j = (j + 4) % GameConfig.MAX_ENEMIES
          checks++
        }
      }

      e.x += (nx * e.speed + e.vx + sepX) * dt
      e.y += (ny * e.speed + e.vy + sepY) * dt
      e.x = e.x.coerceIn(-GameConfig.ARENA_HALF_WIDTH + e.radius, GameConfig.ARENA_HALF_WIDTH - e.radius)
      e.y = e.y.coerceIn(-GameConfig.ARENA_HALF_HEIGHT + e.radius, GameConfig.ARENA_HALF_HEIGHT - e.radius)
      e.facingRight = dx >= 0f

      if (dist <= e.radius + GameConfig.PLAYER_RADIUS * 0.82f) {
        hurtPlayer(e.damage)
      }
    }
  }

  private fun updateBossAttacks(e: Enemy, nx: Float, ny: Float, dt: Float) {
    e.bossAttackTimer -= dt
    if (e.bossAttackTimer <= 0f) {
      e.bossAttackTimer =
        when (e.bossArchetype) {
          BossArchetype.MOLTEN_TITAN -> 2.4f
          BossArchetype.ECLIPSE_WARDEN -> 2.1f
          BossArchetype.VOID_SOVEREIGN -> 1.8f
        }
      fireBossVolley(e)
    }

    e.bossSlamTimer -= dt
    if (e.bossSlamTimer <= 0f) {
      e.bossSlamTimer = 4.2f
      spawnDangerTelegraph(playerX, playerY, 118f, 1.05f, e.damage * 1.1f, e.bossArchetype.accentColor.toInt())
    }

    e.bossDashTimer -= dt
    if (e.bossDashTimer <= 0f) {
      e.bossDashTimer = 5.0f
      e.bossDashVx = nx * 410f
      e.bossDashVy = ny * 410f
      spawnRingParticles(e.x, e.y, 14, e.bossArchetype.accentColor.toInt(), 155f, glow = true)
    }
    e.vx += e.bossDashVx * dt * 2.5f
    e.vy += e.bossDashVy * dt * 2.5f
    e.bossDashVx *= (1f - dt * 2.7f).coerceAtLeast(0f)
    e.bossDashVy *= (1f - dt * 2.7f).coerceAtLeast(0f)
  }

  private fun fireBossVolley(e: Enemy) {
    val count =
      when (e.bossArchetype) {
        BossArchetype.MOLTEN_TITAN -> 10
        BossArchetype.ECLIPSE_WARDEN -> 12
        BossArchetype.VOID_SOVEREIGN -> 16
      }
    val base = rng.nextFloat() * 0.6f
    val bulletColor = e.bossArchetype.accentColor.toInt()
    for (k in 0 until count) {
      for (eb in enemyBullets) {
        if (!eb.active) {
          val a = base + (2f * PI.toFloat() * k) / count
          eb.active = true
          eb.x = e.x + cos(a) * 38f
          eb.y = e.y + sin(a) * 38f
          eb.vx = cos(a) * 240f
          eb.vy = sin(a) * 240f
          eb.damage = 14f
          eb.life = 3.2f
          eb.radius = 9f
          eb.colorArgb = bulletColor
          break
        }
      }
    }
  }

  private fun updateEnemyBullets(dt: Float) {
    for (eb in enemyBullets) {
      if (!eb.active) continue
      eb.x += eb.vx * dt
      eb.y += eb.vy * dt
      eb.life -= dt
      if (eb.life <= 0f) {
        eb.active = false
        continue
      }
      val dx = playerX - eb.x
      val dy = playerY - eb.y
      val hit = eb.radius + GameConfig.PLAYER_RADIUS * 0.78f
      if (dx * dx + dy * dy <= hit * hit) {
        eb.active = false
        hurtPlayer(eb.damage)
      }
    }
  }

  private fun updateTelegraphs(dt: Float) {
    for (tg in telegraphs) {
      if (!tg.active) continue
      tg.timer += dt
      if (tg.timer >= tg.duration) {
        tg.active = false
        spawnShockwave(tg.x, tg.y, tg.maxRadius, tg.colorArgb)
        spawnRingParticles(tg.x, tg.y, 18, tg.colorArgb, 185f, glow = true)
        shakeIntensity = (shakeIntensity + 7f).coerceAtMost(14f)
        sound.play(SfxType.SHOCKWAVE)
        val dx = playerX - tg.x
        val dy = playerY - tg.y
        if (dx * dx + dy * dy <= tg.maxRadius * tg.maxRadius) {
          hurtPlayer(tg.damage)
        }
      }
    }
  }

  private fun hurtPlayer(damage: Float) {
    if (playerHurtTimer > 0f || phase != GamePhase.PLAYING) return
    if (gameMode == GameMode.ARENA && pvpRespawnTimer > 0f) return
    playerHp = (playerHp - damage).coerceAtLeast(0f)
    playerHurtTimer = GameConfig.PLAYER_HURT_COOLDOWN
    hurtScreenFlash = 0.72f
    shakeIntensity = 11f
    hudDirty = true
    sound.play(SfxType.HURT)

    if (playerHp <= 0f) {
      if (gameMode == GameMode.ARENA) {
        pvpRespawnTimer = 2.6f
        showNotification("DÜŞTÜN!", "2.6 sn içinde doğuluyor...", 0xFFEF4444, 2.6f)
        spawnRingParticles(playerX, playerY, 22, 0xFFEF4444.toInt(), 190f, glow = true)
      } else {
        finishRun(victory = false)
      }
    }
  }

  private fun updateGems(dt: Float) {
    val magnetSq = playerMagnetRadius * playerMagnetRadius
    val pickupSq = (GameConfig.PLAYER_RADIUS + 14f) * (GameConfig.PLAYER_RADIUS + 14f)

    for (g in gems) {
      if (!g.active) continue
      g.bobPhase += dt * 4.5f
      val dx = playerX - g.x
      val dy = playerY - g.y
      val distSq = dx * dx + dy * dy

      if (distSq <= magnetSq) g.magnetized = true
      if (g.magnetized) {
        val dist = kotlin.math.sqrt(distSq).coerceAtLeast(0.01f)
        g.x += (dx / dist) * 440f * dt
        g.y += (dy / dist) * 440f * dt
      }

      if (distSq <= pickupSq) {
        g.active = false
        if (g.kind == GemKind.HEALTH) {
          playerHp = (playerHp + g.value.toFloat()).coerceAtMost(playerMaxHp)
          spawnDamageNumber(playerX, playerY - 24f, g.value, isCrit = false, isHeal = true, isElectric = false)
          spawnRingParticles(playerX, playerY, 12, 0xFF2CE59B.toInt(), 105f, glow = true)
          sound.play(SfxType.PICKUP)
        } else {
          xp += g.value
          score += g.value * 5
          sound.play(SfxType.PICKUP)
          if (xp >= xpToNext) triggerLevelUp()
        }
        hudDirty = true
      }
    }
  }

  private fun triggerLevelUp() {
    xp -= xpToNext
    level++
    xpToNext = (8 + level * 5 + (level * level * 0.45f).toInt())
    levelUpFlash = 0.65f
    currentUpgradeOptions = rollUpgradeOptions()
    if (currentUpgradeOptions.isEmpty()) {
      playerHp = (playerHp + 25f).coerceAtMost(playerMaxHp)
      return
    }
    phase = GamePhase.LEVEL_UP
    joystickActive = false
    inputX = 0f
    inputY = 0f
    hudDirty = true
    sound.play(SfxType.LEVEL_UP)
  }

  private fun rollUpgradeOptions(): List<UpgradeOption> {
    val candidates = mutableListOf<UpgradeId>()
    for (id in UpgradeId.entries) {
      if (upgradeLevels[id.ordinal] < id.maxLevel) candidates.add(id)
    }
    if (candidates.isEmpty()) return emptyList()

    val chosen = mutableListOf<UpgradeId>()
    if (level == 2 || level == 3) {
      val weapons = candidates.filter { it.isWeapon }
      if (weapons.isNotEmpty()) {
        val pick = weapons[rng.nextInt(weapons.size)]
        chosen.add(pick)
        candidates.remove(pick)
      }
    }
    while (chosen.size < 3 && candidates.isNotEmpty()) {
      val idx = rng.nextInt(candidates.size)
      chosen.add(candidates.removeAt(idx))
    }

    return chosen.map { id ->
      val cur = upgradeLevels[id.ordinal]
      val next = cur + 1
      val badge =
        when {
          cur == 0 && id.isWeapon -> "YENİ"
          next >= id.maxLevel && id.maxLevel < 50 -> "MAKS"
          else -> "SEV $next"
        }
      UpgradeOption(id = id, currentLevel = cur, nextLevel = next, badgeLabel = badge)
    }
  }

  private fun finishRun(victory: Boolean) {
    phase = if (victory) GamePhase.VICTORY else GamePhase.GAME_OVER
    joystickActive = false
    inputX = 0f
    inputY = 0f
    isNewRecord = prefs.recordRun(score = score, elapsedSeconds = elapsedSeconds, kills = kills, victory = victory || bossesDefeated > 0)
    hudDirty = true
    sound.pauseMusic()
  }

  private fun refreshActiveWeaponsCache() {
    val list = mutableListOf<ActiveWeaponBadge>()
    for (id in UpgradeId.entries) {
      val lv = upgradeLevels[id.ordinal]
      if (lv > 0 && (id.isWeapon || id == UpgradeId.MULTI_SHOT || id == UpgradeId.PIERCE)) {
        list.add(ActiveWeaponBadge(id, lv))
      }
    }
    activeWeaponsCache = list
  }

  private fun updateParticles(dt: Float) {
    for (p in particles) {
      if (!p.active) continue
      p.life -= dt
      if (p.life <= 0f) {
        p.active = false
        continue
      }
      p.x += p.vx * dt
      p.y += p.vy * dt
      val damp = (1f - dt * 3.4f).coerceAtLeast(0f)
      p.vx *= damp
      p.vy *= damp
    }
  }

  private fun updateDamageNumbers(dt: Float) {
    for (dn in damageNumbers) {
      if (!dn.active) continue
      dn.life -= dt
      if (dn.life <= 0f) {
        dn.active = false
        continue
      }
      dn.y += dn.vy * dt
      dn.vy *= (1f - dt * 2.2f).coerceAtLeast(0.2f)
    }
  }

  private fun updateShockwaveRings(dt: Float) {
    for (ring in shockwaves) {
      if (!ring.active) continue
      ring.radius += dt * 490f
      ring.alpha = (1f - ring.radius / ring.maxRadius).coerceIn(0f, 1f)
      if (ring.radius >= ring.maxRadius) ring.active = false
    }
  }

  private fun updateLightningArcs(dt: Float) {
    for (arc in lightningArcs) {
      if (!arc.active) continue
      arc.life -= dt
      if (arc.life <= 0f) arc.active = false
    }
  }

  private fun spawnGem(x: Float, y: Float, kind: GemKind, value: Int) {
    for (g in gems) {
      if (!g.active) {
        g.active = true
        g.kind = kind
        g.x = x
        g.y = y
        g.value = value
        g.bobPhase = rng.nextFloat() * 6.28f
        g.magnetized = false
        return
      }
    }
  }

  private fun spawnParticle(
    x: Float,
    y: Float,
    vx: Float,
    vy: Float,
    life: Float,
    size: Float,
    colorArgb: Int,
    glow: Boolean,
  ) {
    val p = particles[particleCursor]
    particleCursor = (particleCursor + 1) % particles.size
    p.active = true
    p.x = x
    p.y = y
    p.vx = vx
    p.vy = vy
    p.life = life
    p.maxLife = life
    p.size = size
    p.colorArgb = colorArgb
    p.additiveGlow = glow
  }

  private fun spawnRingParticles(x: Float, y: Float, count: Int, colorArgb: Int, speed: Float, glow: Boolean) {
    for (k in 0 until count) {
      val a = (2f * PI.toFloat() * k) / count + rng.nextFloat() * 0.25f
      val s = speed * (0.5f + rng.nextFloat() * 0.6f)
      spawnParticle(
        x = x,
        y = y,
        vx = cos(a) * s,
        vy = sin(a) * s,
        life = 0.35f + rng.nextFloat() * 0.25f,
        size = 4.5f + rng.nextFloat() * 3.5f,
        colorArgb = colorArgb,
        glow = glow,
      )
    }
  }

  private fun spawnShockwave(x: Float, y: Float, maxRadius: Float, colorArgb: Int) {
    for (ring in shockwaves) {
      if (!ring.active) {
        ring.active = true
        ring.x = x
        ring.y = y
        ring.radius = 20f
        ring.maxRadius = maxRadius
        ring.alpha = 1f
        ring.colorArgb = colorArgb
        return
      }
    }
  }

  private fun spawnLightningArc(x1: Float, y1: Float, x2: Float, y2: Float) {
    val arc = lightningArcs[lightningCursor]
    lightningCursor = (lightningCursor + 1) % lightningArcs.size
    arc.active = true
    arc.x1 = x1
    arc.y1 = y1
    arc.x2 = x2
    arc.y2 = y2
    arc.maxLife = 0.22f
    arc.life = arc.maxLife
    arc.seed = rng.nextInt(1, 10000)
  }

  private fun spawnDangerTelegraph(x: Float, y: Float, maxRadius: Float, duration: Float, damage: Float, colorArgb: Int) {
    for (tg in telegraphs) {
      if (!tg.active) {
        tg.active = true
        tg.x = x
        tg.y = y
        tg.maxRadius = maxRadius
        tg.timer = 0f
        tg.duration = duration
        tg.damage = damage
        tg.colorArgb = colorArgb
        return
      }
    }
  }

  private fun spawnDamageNumber(
    x: Float,
    y: Float,
    value: Int,
    isCrit: Boolean,
    isHeal: Boolean,
    isElectric: Boolean,
  ) {
    val dn = damageNumbers[damageNumberCursor]
    damageNumberCursor = (damageNumberCursor + 1) % damageNumbers.size
    dn.active = true
    dn.x = x
    dn.y = y
    dn.vy = if (isCrit) -84f else -58f
    dn.value = value.coerceAtLeast(1)
    dn.maxLife = if (isCrit) 0.85f else 0.65f
    dn.life = dn.maxLife
    dn.isCrit = isCrit
    dn.isHeal = isHeal
    dn.isElectric = isElectric
  }

  private fun findFreeEnemySlot(): Int {
    for (i in enemies.indices) {
      if (!enemies[i].active) return i
    }
    return -1
  }

  private fun findFreeBulletSlot(): Int {
    for (i in bullets.indices) {
      if (!bullets[i].active) return i
    }
    return -1
  }

  private fun findNearestEnemyIndex(x: Float, y: Float, maxDist: Float): Int {
    var bestIdx = -1
    var bestSq = maxDist * maxDist
    for (i in enemies.indices) {
      val e = enemies[i]
      if (!e.active) continue
      val dx = e.x - x
      val dy = e.y - y
      val d2 = dx * dx + dy * dy
      if (d2 < bestSq) {
        bestSq = d2
        bestIdx = i
      }
    }
    return bestIdx
  }

  private fun findNearestEnemyNotIn(x: Float, y: Float, maxDist: Float, excluded: Set<Int>): Int {
    var bestIdx = -1
    var bestSq = maxDist * maxDist
    for (i in enemies.indices) {
      if (i in excluded) continue
      val e = enemies[i]
      if (!e.active) continue
      val dx = e.x - x
      val dy = e.y - y
      val d2 = dx * dx + dy * dy
      if (d2 < bestSq) {
        bestSq = d2
        bestIdx = i
      }
    }
    return bestIdx
  }
}
