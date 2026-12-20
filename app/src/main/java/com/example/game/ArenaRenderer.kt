package com.example.game

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Upgraded high-impact dark gothic renderer:
 * - Multi-layered blooms & additive-style glows
 * - Animated jagged Chain Lightning bolts
 * - Telegraphed Boss slam warning rings & 3 distinct boss silhouettes
 * - Flickering corner torch braziers & drifting embers
 * - Outlined pop-scale floating damage numbers
 * - Co-op teammate avatars, nameplates, HP bars, and off-screen arrows
 */
class ArenaRenderer {
  private val dmgPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

  private val dmgStrokePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      style = Paint.Style.STROKE
      strokeWidth = 5f
      color = 0xDD070A10.toInt()
    }

  private val namePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textSize = 20f
    }

  private val nameBgPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      style = Paint.Style.STROKE
      strokeWidth = 4f
      textSize = 20f
      color = 0xCC060911.toInt()
    }

  private val reusablePath = Path()
  private val tileSize = 96f

  private val groundBase = Color(0xFF131723)
  private val groundAlt = Color(0xFF171C2A)
  private val groundLine = Color(0xFF20273B)
  private val groundCrack = Color(0xFF0D1119)

  private val teamColors =
    arrayOf(
      Color(0xFF38BDF8), // Cyan
      Color(0xFF2CE59B), // Emerald
      Color(0xFFA855F7), // Violet
      Color(0xFFF4B942), // Gold
    )

  private val teamCloakDark =
    arrayOf(
      Color(0xFF12263F),
      Color(0xFF0E3328),
      Color(0xFF2A1444),
      Color(0xFF3F2B0D),
    )

  private val slowBody = Color(0xFF3F6248)
  private val slowDark = Color(0xFF253C2C)
  private val fastBody = Color(0xFF6D28D9)
  private val fastWing = Color(0xFF9333EA)
  private val tankBody = Color(0xFF334155)
  private val tankArmor = Color(0xFF64748B)
  private val tankCore = Color(0xFFF97316)

  fun drawWorld(scope: DrawScope, engine: SurvivorEngine, timeSec: Float) = with(scope) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f

    val shakeX = if (engine.shakeIntensity > 0.1f) sin(timeSec * 67f) * engine.shakeIntensity else 0f
    val shakeY = if (engine.shakeIntensity > 0.1f) cos(timeSec * 59f) * engine.shakeIntensity else 0f
    val camX = engine.cameraX - cx + shakeX
    val camY = engine.cameraY - cy + shakeY

    drawRect(color = Color(0xFF080B12))

    withTransform({
      translate(left = -camX, top = -camY)
    }) {
      drawTiledGround(camX, camY, w, h, engine.gameMode)
      drawArenaBoundaryAndBraziers(timeSec, engine.gameMode)
      drawAmbientEmbers(engine, timeSec)
      drawTelegraphs(engine, timeSec)
      drawShockwaves(engine)
      drawGems(engine, timeSec)
      drawOrbitOrbs(engine, timeSec)
      drawRemoteTeammates(engine, timeSec)
      drawEnemies(engine, timeSec)
      drawPlayer(engine, timeSec)
      drawBullets(engine)
      drawEnemyBullets(engine, timeSec)
      drawLightningArcs(engine, timeSec)
      drawParticles(engine)
      drawDamageNumbers(engine)
    }

    drawOffscreenBossIndicator(engine, w, h)
    drawOffscreenTeammateIndicators(engine, w, h)

    if (GameConfig.VIGNETTE_ENABLED) {
      drawRect(
        brush =
          Brush.radialGradient(
            colors = listOf(Color.Transparent, Color(0xB806080E)),
            center = Offset(cx, cy),
            radius = maxOf(w, h) * 0.65f,
          ),
        size = size,
      )
    }

    // Low HP pulsing crimson danger edge
    val hpPct = engine.playerHp / engine.playerMaxHp.coerceAtLeast(1f)
    if (hpPct < 0.30f && engine.phase == GamePhase.PLAYING) {
      val pulse = (0.14f + 0.12f * sin(timeSec * 7f)).coerceIn(0f, 0.28f)
      drawRect(
        brush =
          Brush.radialGradient(
            colors = listOf(Color.Transparent, Color(0xFFEF4444).copy(alpha = pulse)),
            center = Offset(cx, cy),
            radius = maxOf(w, h) * 0.62f,
          ),
        size = size,
      )
    }

    if (engine.hurtScreenFlash > 0.01f) {
      drawRect(color = Color(0xFFEF4444).copy(alpha = engine.hurtScreenFlash * 0.38f), size = size)
    }

    if (engine.levelUpFlash > 0.01f) {
      drawRect(
        brush =
          Brush.radialGradient(
            colors = listOf(Color(0xFFF4B942).copy(alpha = engine.levelUpFlash * 0.32f), Color.Transparent),
            center = Offset(cx, cy),
            radius = maxOf(w, h) * 0.58f,
          ),
        size = size,
      )
    }

    if (engine.bossKillFlash > 0.01f) {
      drawRect(color = Color(0xFFFFF3B0).copy(alpha = engine.bossKillFlash * 0.36f), size = size)
    }

    drawJoystick(engine)
  }

  private fun DrawScope.drawTiledGround(
    camX: Float,
    camY: Float,
    viewW: Float,
    viewH: Float,
    mode: com.example.game.coop.GameMode,
  ) {
    val halfW = if (mode == com.example.game.coop.GameMode.ARENA) GameConfig.PVP_ARENA_HALF_SIZE else GameConfig.ARENA_HALF_WIDTH
    val halfH = if (mode == com.example.game.coop.GameMode.ARENA) GameConfig.PVP_ARENA_HALF_SIZE else GameConfig.ARENA_HALF_HEIGHT
    val minX = maxOf(-halfW, camX - tileSize)
    val maxX = minOf(halfW, camX + viewW + tileSize)
    val minY = maxOf(-halfH, camY - tileSize)
    val maxY = minOf(halfH, camY + viewH + tileSize)

    val startCol = floor(minX / tileSize).toInt()
    val endCol = floor(maxX / tileSize).toInt()
    val startRow = floor(minY / tileSize).toInt()
    val endRow = floor(maxY / tileSize).toInt()

    val baseFill =
      when (mode) {
        com.example.game.coop.GameMode.TOWER -> Color(0xFF141126)
        com.example.game.coop.GameMode.ARENA -> Color(0xFF1D1119)
        com.example.game.coop.GameMode.COOP -> groundBase
      }
    val altFill =
      when (mode) {
        com.example.game.coop.GameMode.TOWER -> Color(0xFF1A1632)
        com.example.game.coop.GameMode.ARENA -> Color(0xFF241620)
        com.example.game.coop.GameMode.COOP -> groundAlt
      }

    for (row in startRow..endRow) {
      val y = row * tileSize
      for (col in startCol..endCol) {
        val x = col * tileSize
        val hash = ((col * 73856093) xor (row * 19349663)) and 0xFF
        val fill = if ((row + col) and 1 == 0) baseFill else altFill
        drawRect(color = fill, topLeft = Offset(x, y), size = Size(tileSize, tileSize))
        drawRect(
          color = groundLine,
          topLeft = Offset(x, y),
          size = Size(tileSize, tileSize),
          style = Stroke(width = 1.4f),
        )
        if (hash < 56) {
          drawCircle(
            color = groundCrack,
            radius = 3.5f,
            center = Offset(x + 18f + (hash % 48), y + 20f + ((hash * 3) % 48)),
          )
        } else if (hash in 180..215) {
          val px = x + 16f + (hash % 36)
          val py = y + 22f + ((hash * 5) % 40)
          drawLine(groundCrack, Offset(px, py), Offset(px + 22f, py + 13f), strokeWidth = 1.8f)
        } else if (hash > 243) {
          val runeColor =
            when (mode) {
              com.example.game.coop.GameMode.TOWER -> Color(0x33A855F7)
              com.example.game.coop.GameMode.ARENA -> Color(0x33EF4444)
              com.example.game.coop.GameMode.COOP -> Color(0x2238BDF8)
            }
          drawCircle(
            color = runeColor,
            radius = 20f,
            center = Offset(x + tileSize * 0.5f, y + tileSize * 0.5f),
            style = Stroke(width = 1.6f),
          )
        }
      }
    }
  }

  private fun DrawScope.drawArenaBoundaryAndBraziers(timeSec: Float, mode: com.example.game.coop.GameMode) {
    val pulse = 0.55f + 0.25f * sin(timeSec * 2.5f)
    val left = if (mode == com.example.game.coop.GameMode.ARENA) -GameConfig.PVP_ARENA_HALF_SIZE else -GameConfig.ARENA_HALF_WIDTH
    val top = if (mode == com.example.game.coop.GameMode.ARENA) -GameConfig.PVP_ARENA_HALF_SIZE else -GameConfig.ARENA_HALF_HEIGHT
    val width = -left * 2f
    val height = -top * 2f
    val borderCol =
      when (mode) {
        com.example.game.coop.GameMode.TOWER -> Color(0xFFA855F7)
        com.example.game.coop.GameMode.ARENA -> Color(0xFFEF4444)
        com.example.game.coop.GameMode.COOP -> Color(0xFFEF4444)
      }

    if (mode == com.example.game.coop.GameMode.ARENA) {
      drawCircle(
        color = Color(0x44EF4444),
        radius = 210f,
        center = Offset.Zero,
        style = Stroke(width = 3.5f),
      )
    }

    drawRect(
      color = borderCol.copy(alpha = pulse),
      topLeft = Offset(left, top),
      size = Size(width, height),
      style = Stroke(width = 8f),
    )
    drawRect(
      color = Color(0xFFF4B942).copy(alpha = 0.42f),
      topLeft = Offset(left + 12f, top + 12f),
      size = Size(width - 24f, height - 24f),
      style = Stroke(width = 2.2f),
    )

    // Corner flickering braziers
    val corners =
      arrayOf(
        Offset(left + 90f, top + 90f),
        Offset(-left - 90f, top + 90f),
        Offset(left + 90f, -top - 90f),
        Offset(-left - 90f, -top - 90f),
        Offset(0f, top + 70f),
        Offset(0f, -top - 70f),
      )
    val flicker = 0.88f + 0.12f * sin(timeSec * 13f)
    for (pt in corners) {
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(Color(0x55F97316), Color(0x18F4B942), Color.Transparent),
            center = pt,
            radius = 160f * flicker,
          ),
        radius = 160f * flicker,
        center = pt,
      )
      drawCircle(color = Color(0xFF1F2937), radius = 16f, center = pt)
      drawCircle(color = Color(0xFFF97316), radius = 9.5f * flicker, center = pt)
      drawCircle(color = Color(0xFFFEF08A), radius = 4.5f, center = pt)
    }
  }

  private fun DrawScope.drawAmbientEmbers(engine: SurvivorEngine, timeSec: Float) {
    for (i in engine.ambientX.indices) {
      val drift = sin(timeSec * 1.4f + i) * 18f
      val alpha = 0.22f + 0.22f * sin(timeSec * 2.8f + i * 0.7f)
      val col =
        when (i % 4) {
          0 -> Color(0xFF2CE59B)
          1 -> Color(0xFF38BDF8)
          else -> Color(0xFFF4B942)
        }
      drawCircle(
        color = col.copy(alpha = alpha * 0.45f),
        radius = if (i % 4 == 0) 9f else 6f,
        center = Offset(engine.ambientX[i] + drift, engine.ambientY[i]),
      )
      drawCircle(
        color = col.copy(alpha = alpha),
        radius = if (i % 4 == 0) 3.4f else 2.2f,
        center = Offset(engine.ambientX[i] + drift, engine.ambientY[i]),
      )
    }
  }

  private fun DrawScope.drawTelegraphs(engine: SurvivorEngine, timeSec: Float) {
    for (tg in engine.telegraphs) {
      if (!tg.active) continue
      val pct = (tg.timer / tg.duration).coerceIn(0f, 1f)
      val base = Color(tg.colorArgb)
      val flash = 0.55f + 0.35f * sin(timeSec * 24f)
      drawCircle(
        color = base.copy(alpha = 0.14f + pct * 0.22f),
        radius = tg.maxRadius * pct,
        center = Offset(tg.x, tg.y),
      )
      drawCircle(
        color = base.copy(alpha = flash),
        radius = tg.maxRadius,
        center = Offset(tg.x, tg.y),
        style = Stroke(width = 4f),
      )
      drawCircle(
        color = Color.White.copy(alpha = 0.45f * pct),
        radius = tg.maxRadius * pct,
        center = Offset(tg.x, tg.y),
        style = Stroke(width = 2.5f),
      )
    }
  }

  private fun DrawScope.drawShockwaves(engine: SurvivorEngine) {
    for (ring in engine.shockwaves) {
      if (!ring.active) continue
      val a = ring.alpha
      val mainCol = Color(ring.colorArgb)
      drawCircle(color = mainCol.copy(alpha = a * 0.20f), radius = ring.radius, center = Offset(ring.x, ring.y))
      drawCircle(
        color = mainCol.copy(alpha = a * 0.92f),
        radius = ring.radius,
        center = Offset(ring.x, ring.y),
        style = Stroke(width = 7f + (1f - a) * 6f),
      )
      drawCircle(
        color = Color.White.copy(alpha = a * 0.7f),
        radius = (ring.radius - 10f).coerceAtLeast(1f),
        center = Offset(ring.x, ring.y),
        style = Stroke(width = 2.8f),
      )
    }
  }

  private fun DrawScope.drawLightningArcs(engine: SurvivorEngine, timeSec: Float) {
    for (arc in engine.lightningArcs) {
      if (!arc.active) continue
      val a = (arc.life / arc.maxLife).coerceIn(0f, 1f)
      val segments = 6
      val dx = (arc.x2 - arc.x1) / segments
      val dy = (arc.y2 - arc.y1) / segments
      val nx = -dy * 0.35f
      val ny = dx * 0.35f

      reusablePath.reset()
      reusablePath.moveTo(arc.x1, arc.y1)
      for (s in 1 until segments) {
        val jitter = sin(arc.seed + s * 4.7f + timeSec * 48f)
        reusablePath.lineTo(arc.x1 + dx * s + nx * jitter, arc.y1 + dy * s + ny * jitter)
      }
      reusablePath.lineTo(arc.x2, arc.y2)

      // Outer violet glow
      drawPath(
        path = reusablePath,
        color = Color(0xFFA855F7).copy(alpha = a * 0.65f),
        style = Stroke(width = 14f, cap = StrokeCap.Round),
      )
      // Mid electric cyan
      drawPath(
        path = reusablePath,
        color = Color(0xFF38BDF8).copy(alpha = a * 0.95f),
        style = Stroke(width = 6.5f, cap = StrokeCap.Round),
      )
      // Crisp pure white core
      drawPath(
        path = reusablePath,
        color = Color.White.copy(alpha = a),
        style = Stroke(width = 2.8f, cap = StrokeCap.Round),
      )
    }
  }

  private fun DrawScope.drawGems(engine: SurvivorEngine, timeSec: Float) {
    for (g in engine.gems) {
      if (!g.active) continue
      val bob = sin(g.bobPhase + timeSec * 1.2f) * 3.5f
      val gx = g.x
      val gy = g.y + bob

      drawOval(color = Color(0x66000000), topLeft = Offset(gx - 7f, g.y + 7f), size = Size(14f, 6f))

      if (g.kind == GemKind.HEALTH) {
        drawCircle(color = Color(0x442CE59B), radius = 17f, center = Offset(gx, gy))
        drawRoundRect(
          color = Color(0xFF10B981),
          topLeft = Offset(gx - 7f, gy - 7f),
          size = Size(14f, 15f),
          cornerRadius = CornerRadius(4f, 4f),
        )
        drawRect(Color.White, Offset(gx - 1.5f, gy - 4f), Size(3f, 9f))
        drawRect(Color.White, Offset(gx - 4.5f, gy - 1f), Size(9f, 3f))
      } else {
        val (outer, inner, sz) =
          when (g.kind) {
            GemKind.XP_SMALL -> Triple(Color(0xFF10B981), Color(0xFF6EE7B7), 8.5f)
            GemKind.XP_MEDIUM -> Triple(Color(0xFF38BDF8), Color(0xFFBAE6FD), 11f)
            GemKind.XP_LARGE -> Triple(Color(0xFFEF4444), Color(0xFFFCA5A5), 14f)
            GemKind.HEALTH -> Triple(Color(0xFF10B981), Color(0xFF6EE7B7), 9f)
          }
        drawCircle(color = outer.copy(alpha = 0.34f), radius = sz + 6f, center = Offset(gx, gy))
        reusablePath.reset()
        reusablePath.moveTo(gx, gy - sz)
        reusablePath.lineTo(gx + sz * 0.72f, gy)
        reusablePath.lineTo(gx, gy + sz)
        reusablePath.lineTo(gx - sz * 0.72f, gy)
        reusablePath.close()
        drawPath(reusablePath, outer)
        drawCircle(inner, sz * 0.28f, Offset(gx - 1.5f, gy - 2f))
      }
    }
  }

  private fun DrawScope.drawOrbitOrbs(engine: SurvivorEngine, timeSec: Float) {
    val count = engine.getOrbitCount()
    if (count <= 0) return
    val radius = engine.getOrbitRadius()
    drawCircle(
      color = Color(0x3338BDF8),
      radius = radius,
      center = Offset(engine.playerX, engine.playerY),
      style = Stroke(width = 2f),
    )
    for (o in 0 until count) {
      val a = engine.orbitAngle + (2f * PI.toFloat() * o) / count
      val ox = engine.playerX + cos(a) * radius
      val oy = engine.playerY + sin(a) * radius
      // Glowing streak tail behind each orb
      val prevA = a - 0.36f
      drawLine(
        color = Color(0x5538BDF8),
        start = Offset(engine.playerX + cos(prevA) * radius, engine.playerY + sin(prevA) * radius),
        end = Offset(ox, oy),
        strokeWidth = 9f,
        cap = StrokeCap.Round,
      )
      drawCircle(color = Color(0x5538BDF8), radius = 22f + sin(timeSec * 12f) * 2f, center = Offset(ox, oy))
      drawCircle(color = Color(0xFF38BDF8), radius = 11f, center = Offset(ox, oy))
      drawCircle(color = Color.White, radius = 5.5f, center = Offset(ox - 1f, oy - 1f))
      drawCircle(color = Color(0xFFF4B942), radius = 13f, center = Offset(ox, oy), style = Stroke(width = 2.2f))
    }
  }

  private fun DrawScope.drawRemoteTeammates(engine: SurvivorEngine, timeSec: Float) {
    val canvas = drawContext.canvas.nativeCanvas
    for (rp in engine.remotePlayers.values) {
      val idx = rp.colorIndex.coerceIn(0, 3)
      val col = teamColors[idx]
      val dark = teamCloakDark[idx]
      val alpha = if (rp.alive) 1f else 0.35f
      val bob = sin(timeSec * 6f + idx) * 2f
      val flip = if (rp.facingRight) 1f else -1f

      val isOpponent = engine.gameMode == com.example.game.coop.GameMode.ARENA
      val haloCol = if (isOpponent) Color(0xFFEF4444) else col

      // Teammate synergy halo or crimson PvP opponent ring
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(haloCol.copy(alpha = 0.32f * alpha), Color.Transparent),
            center = Offset(rp.renderX, rp.renderY),
            radius = 60f,
          ),
        radius = 60f,
        center = Offset(rp.renderX, rp.renderY),
      )
      if (isOpponent && rp.alive) {
        drawCircle(
          color = Color(0xCCEF4444),
          radius = 28f + sin(timeSec * 8f) * 2.5f,
          center = Offset(rp.renderX, rp.renderY),
          style = Stroke(width = 2.5f),
        )
      }

      drawOval(
        color = Color(0x66000000),
        topLeft = Offset(rp.renderX - 15f, rp.renderY + 11f),
        size = Size(30f, 10f),
      )

      withTransform({
        translate(left = rp.renderX, top = rp.renderY + bob)
        scale(scaleX = flip, scaleY = 1f, pivot = Offset.Zero)
      }) {
        reusablePath.reset()
        reusablePath.moveTo(-13f, 13f)
        reusablePath.lineTo(-10f, -8f)
        reusablePath.lineTo(10f, -8f)
        reusablePath.lineTo(14f, 13f)
        reusablePath.close()
        drawPath(reusablePath, col.copy(alpha = 0.85f * alpha))
        drawPath(reusablePath, dark.copy(alpha = alpha), style = Stroke(width = 2.4f))
        drawCircle(dark.copy(alpha = alpha), 10.5f, Offset(0f, -10f))
        drawCircle(col.copy(alpha = alpha), 8.2f, Offset(1f, -10f))
        drawCircle(Color.White.copy(alpha = alpha), 2.2f, Offset(5f, -10f))
      }

      // Floating mini HP bar + name tag
      val bw = 46f
      val hpPct = (rp.hp / rp.maxHp.coerceAtLeast(1f)).coerceIn(0f, 1f)
      drawRect(Color(0xAA000000), Offset(rp.renderX - bw * 0.5f, rp.renderY - 34f), Size(bw, 5f))
      drawRect(col, Offset(rp.renderX - bw * 0.5f, rp.renderY - 34f), Size(bw * hpPct, 5f))

      val label = if (rp.alive) rp.displayName else "${rp.displayName} (Düştü)"
      namePaint.color =
        (0xFF000000.toInt()) or
          ((col.red * 255).toInt() shl 16) or
          ((col.green * 255).toInt() shl 8) or
          (col.blue * 255).toInt()
      canvas.drawText(label, rp.renderX, rp.renderY - 40f, nameBgPaint)
      canvas.drawText(label, rp.renderX, rp.renderY - 40f, namePaint)
    }
  }

  private fun DrawScope.drawPlayer(engine: SurvivorEngine, timeSec: Float) {
    val px = engine.playerX
    val py = engine.playerY
    val moving = engine.playerVx != 0f || engine.playerVy != 0f
    val bob = if (moving) sin(engine.playerWalkPhase) * 3f else sin(timeSec * 3f) * 1.2f
    val flip =
      if (GameConfig.SPRITE_FACES_RIGHT) {
        if (engine.playerFacingRight) 1f else -1f
      } else {
        if (engine.playerFacingRight) -1f else 1f
      }

    val col = if (engine.isCoopSession) teamColors[engine.myColorIndex.coerceIn(0, 3)] else Color(0xFF38BDF8)
    val dark = if (engine.isCoopSession) teamCloakDark[engine.myColorIndex.coerceIn(0, 3)] else Color(0xFF12243D)

    // Lantern light + faint magnet shimmer ring
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(col.copy(alpha = 0.30f), Color.Transparent),
          center = Offset(px, py),
          radius = 112f,
        ),
      radius = 112f,
      center = Offset(px, py),
    )
    val magnetPulse = 0.85f + 0.15f * sin(timeSec * 2.4f)
    drawCircle(
      color = Color(0x142CE59B),
      radius = engine.playerMagnetRadius * magnetPulse,
      center = Offset(px, py),
      style = Stroke(width = 1.4f),
    )

    drawOval(color = Color(0x88000000), topLeft = Offset(px - 17f, py + 11f), size = Size(34f, 12f))

    val blink = engine.playerHurtTimer > 0f && ((timeSec * 20f).toInt() and 1) == 0
    val cloakColor = if (blink) Color(0xFFFF6B7A) else col.copy(alpha = 0.72f)
    val hoodColor = if (blink) Color.White else Color(0xFFF4B942)

    withTransform({
      translate(left = px, top = py + bob)
      scale(scaleX = flip, scaleY = 1f, pivot = Offset.Zero)
    }) {
      reusablePath.reset()
      reusablePath.moveTo(-14f, 14f)
      reusablePath.lineTo(-11f, -8f)
      reusablePath.lineTo(10f, -8f)
      reusablePath.lineTo(15f, 14f)
      reusablePath.close()
      drawPath(reusablePath, cloakColor)
      drawPath(reusablePath, dark, style = Stroke(width = 2.6f))

      drawCircle(dark, 11.5f, Offset(0f, -10f))
      drawCircle(cloakColor, 9.5f, Offset(1f, -10f))
      drawArc(
        color = hoodColor,
        startAngle = 190f,
        sweepAngle = 160f,
        useCenter = false,
        topLeft = Offset(-9.5f, -19.5f),
        size = Size(19f, 19f),
        style = Stroke(width = 2.8f),
      )
      drawCircle(Color(0xFFE0F2FE), 2.3f, Offset(5.5f, -10f))

      // Glowing lantern
      drawCircle(col.copy(alpha = 0.55f), 11f, Offset(14f, 2f))
      drawCircle(col, 5f, Offset(14f, 2f))
      drawCircle(Color.White, 2.2f, Offset(14f, 2f))
    }

    if (engine.muzzleFlashTimer > 0f) {
      val fx = px + cos(engine.muzzleAngle) * 26f
      val fy = py + sin(engine.muzzleAngle) * 26f
      drawCircle(Color(0x88FFF3B0), 17f, Offset(fx, fy))
      drawCircle(Color(0xFFF4B942), 8f, Offset(fx, fy))
      drawCircle(Color.White, 3.8f, Offset(fx, fy))
    }
  }

  private fun DrawScope.drawEnemies(engine: SurvivorEngine, timeSec: Float) {
    for (e in engine.enemies) {
      if (!e.active) continue
      val wobbleScale = if (GameConfig.ENEMY_WOBBLE) 1f + sin(e.wobblePhase) * 0.06f else 1f
      val wobbleRot = if (GameConfig.ENEMY_WOBBLE) sin(e.wobblePhase * 0.8f) * 6f else 0f
      val flashWhite = e.hitFlash > 0.06f
      val flashRed = e.hitFlash > 0f && !flashWhite
      val flip =
        if (GameConfig.SPRITE_FACES_RIGHT) {
          if (e.facingRight) 1f else -1f
        } else {
          if (e.facingRight) -1f else 1f
        }

      drawOval(
        color = Color(0x77000000),
        topLeft = Offset(e.x - e.radius * 0.9f, e.y + e.radius * 0.55f),
        size = Size(e.radius * 1.8f, e.radius * 0.52f),
      )

      withTransform({
        translate(left = e.x, top = e.y)
        rotate(degrees = wobbleRot, pivot = Offset.Zero)
        scale(scaleX = flip * wobbleScale, scaleY = 1f / wobbleScale, pivot = Offset.Zero)
      }) {
        when (e.kind) {
          EnemyKind.SLOW -> {
            val bodyCol = if (flashWhite) Color.White else if (flashRed) Color(0xFFFF6B7A) else slowBody
            val outline = if (flashWhite) Color(0xFFFEE2E2) else slowDark
            drawRoundRect(bodyCol, Offset(-14f, -14f), Size(28f, 28f), CornerRadius(9f, 9f))
            drawRoundRect(outline, Offset(-14f, -14f), Size(28f, 28f), CornerRadius(9f, 9f), Stroke(2.6f))
            drawCircle(Color(0xFFFBBF24), 2.8f, Offset(6f, -4f))
            drawCircle(Color(0xFFFBBF24), 2.4f, Offset(10f, -4f))
          }
          EnemyKind.FAST -> {
            val bodyCol = if (flashWhite) Color.White else if (flashRed) Color(0xFFFF6B7A) else fastBody
            val wingCol = if (flashWhite) Color.White else fastWing
            val wingY = sin(e.wobblePhase * 1.8f) * 6f
            reusablePath.reset()
            reusablePath.moveTo(0f, 0f)
            reusablePath.lineTo(-19f, -12f + wingY)
            reusablePath.lineTo(-10f, 8f)
            reusablePath.close()
            drawPath(reusablePath, wingCol)

            reusablePath.reset()
            reusablePath.moveTo(0f, 0f)
            reusablePath.lineTo(15f, -13f - wingY * 0.6f)
            reusablePath.lineTo(8f, 7f)
            reusablePath.close()
            drawPath(reusablePath, wingCol)

            drawCircle(bodyCol, 11.5f, Offset.Zero)
            drawCircle(Color(0xFFF43F5E), 2.8f, Offset(4.5f, -2f))
          }
          EnemyKind.TANK -> {
            val bodyCol = if (flashWhite) Color.White else if (flashRed) Color(0xFFFF6B7A) else tankBody
            drawRoundRect(bodyCol, Offset(-24f, -24f), Size(48f, 48f), CornerRadius(10f, 10f))
            drawRoundRect(tankArmor, Offset(-19f, -19f), Size(38f, 38f), CornerRadius(7f, 7f), Stroke(3.5f))
            drawCircle(tankCore.copy(alpha = 0.4f), 11f, Offset(4f, 0f))
            drawCircle(tankCore, 6.8f, Offset(4f, 0f))
            drawCircle(Color(0xFFFEF08A), 3f, Offset(4f, 0f))
          }
          EnemyKind.BOSS -> {
            val arch = e.bossArchetype
            val accent = Color(arch.accentColor)
            val core = Color(arch.coreColor)
            val baseCol = if (flashWhite) Color.White else if (flashRed) Color(0xFFFF8A95) else Color(arch.primaryColor)
            val auraPulse = 1f + 0.1f * sin(timeSec * 5.2f)

            // Massive multi-ring boss aura
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(accent.copy(alpha = 0.36f), Color.Transparent),
                  center = Offset.Zero,
                  radius = e.radius * 1.9f * auraPulse,
                ),
              radius = e.radius * 1.9f * auraPulse,
              center = Offset.Zero,
            )

            // Counter-rotating rune shards
            val shardCount = if (arch == BossArchetype.VOID_SOVEREIGN) 6 else 4
            for (k in 0 until shardCount) {
              val a = timeSec * 1.9f + k * (2f * PI.toFloat() / shardCount)
              val sx = cos(a) * (e.radius + 17f)
              val sy = sin(a) * (e.radius + 17f)
              drawCircle(accent.copy(alpha = 0.45f), 12f, Offset(sx, sy))
              drawCircle(accent, 7f, Offset(sx, sy))
              drawCircle(core, 3f, Offset(sx, sy))
            }

            if (arch == BossArchetype.VOID_SOVEREIGN) {
              drawCircle(
                color = core.copy(alpha = 0.5f),
                radius = e.radius + 26f,
                center = Offset.Zero,
                style = Stroke(width = 2.5f),
              )
            }

            // Main body
            drawCircle(baseCol, e.radius, Offset.Zero)
            drawCircle(accent, e.radius, Offset.Zero, style = Stroke(width = 5.5f))

            // Boss crown
            reusablePath.reset()
            reusablePath.moveTo(-28f, -26f)
            reusablePath.lineTo(-20f, -56f)
            reusablePath.lineTo(-5f, -34f)
            reusablePath.lineTo(6f, -62f)
            reusablePath.lineTo(20f, -34f)
            reusablePath.lineTo(30f, -50f)
            reusablePath.lineTo(24f, -24f)
            reusablePath.close()
            drawPath(reusablePath, core)

            // Menacing core eye
            drawCircle(accent.copy(alpha = 0.5f), 14f, Offset(12f, -6f))
            drawCircle(accent, 8f, Offset(12f, -6f))
            drawCircle(Color.White, 3.5f, Offset(13f, -6f))
          }
        }
      }

      if (e.kind == EnemyKind.TANK && e.hp < e.maxHp) {
        val bw = 42f
        val pct = (e.hp / e.maxHp).coerceIn(0f, 1f)
        drawRect(Color(0xAA000000), Offset(e.x - bw * 0.5f, e.y - e.radius - 11f), Size(bw, 5f))
        drawRect(Color(0xFFFB923C), Offset(e.x - bw * 0.5f, e.y - e.radius - 11f), Size(bw * pct, 5f))
      }
    }
  }

  private fun DrawScope.drawBullets(engine: SurvivorEngine) {
    for (b in engine.bullets) {
      if (!b.active) continue
      val core = if (b.isCrit) Color(0xFFFEF08A) else Color.White
      val glow = if (b.isCrit) Color(0xFFF4B942) else Color(0xFF38BDF8)
      drawLine(
        color = glow.copy(alpha = 0.62f),
        start = Offset(b.x - b.vx * 0.032f, b.y - b.vy * 0.032f),
        end = Offset(b.x, b.y),
        strokeWidth = b.radius * 1.6f,
        cap = StrokeCap.Round,
      )
      drawCircle(glow.copy(alpha = 0.45f), b.radius + 6f, Offset(b.x, b.y))
      drawCircle(core, b.radius, Offset(b.x, b.y))
    }
  }

  private fun DrawScope.drawEnemyBullets(engine: SurvivorEngine, timeSec: Float) {
    val pulse = 1f + 0.16f * sin(timeSec * 14f)
    for (eb in engine.enemyBullets) {
      if (!eb.active) continue
      val c = Color(eb.colorArgb)
      drawCircle(c.copy(alpha = 0.36f), (eb.radius + 7f) * pulse, Offset(eb.x, eb.y))
      drawCircle(c, eb.radius, Offset(eb.x, eb.y))
      drawCircle(Color.White, eb.radius * 0.44f, Offset(eb.x, eb.y))
    }
  }

  private fun DrawScope.drawParticles(engine: SurvivorEngine) {
    for (p in engine.particles) {
      if (!p.active) continue
      val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
      val c = Color(p.colorArgb)
      val r = p.size * (0.4f + alpha * 0.6f)
      if (p.additiveGlow) {
        drawCircle(c.copy(alpha = alpha * 0.34f), r * 2.2f, Offset(p.x, p.y))
      }
      drawCircle(c.copy(alpha = alpha), r, Offset(p.x, p.y))
    }
  }

  private fun DrawScope.drawDamageNumbers(engine: SurvivorEngine) {
    val canvas = drawContext.canvas.nativeCanvas
    for (dn in engine.damageNumbers) {
      if (!dn.active) continue
      val lifeRatio = (dn.life / dn.maxLife).coerceIn(0f, 1f)
      val alpha = (lifeRatio * 255f).toInt().coerceIn(0, 255)
      val age = 1f - lifeRatio
      val pop = if (age < 0.22f) LootGenerator.easeOutBack(age / 0.22f) * 1.18f else 1f
      val size =
        when {
          dn.isCrit -> 36f * pop
          dn.isElectric -> 28f * pop
          dn.isHeal -> 28f * pop
          else -> 22f * pop
        }
      dmgPaint.textSize = size
      dmgStrokePaint.textSize = size
      dmgStrokePaint.color = (alpha shl 24) or 0x070A10
      dmgPaint.color =
        when {
          dn.isHeal -> (alpha shl 24) or 0x2CE59B
          dn.isElectric -> (alpha shl 24) or 0x7DD3FC
          dn.isCrit -> (alpha shl 24) or 0xF4B942
          else -> (alpha shl 24) or 0xF8FAFC
        }
      val label =
        when {
          dn.isHeal -> "+${dn.value}"
          dn.isCrit -> "${dn.value}!"
          dn.isElectric -> "⚡${dn.value}"
          else -> dn.value.toString()
        }
      canvas.drawText(label, dn.x, dn.y, dmgStrokePaint)
      canvas.drawText(label, dn.x, dn.y, dmgPaint)
    }
  }

  private fun DrawScope.drawOffscreenBossIndicator(engine: SurvivorEngine, w: Float, h: Float) {
    val idx = engine.bossIndex
    if (idx !in engine.enemies.indices) return
    val boss = engine.enemies[idx]
    if (!boss.active) return
    drawEdgeArrow(
      wx = boss.x,
      wy = boss.y,
      engine = engine,
      w = w,
      h = h,
      fillColor = Color(boss.bossArchetype.accentColor),
      strokeColor = Color(boss.bossArchetype.coreColor),
      size = 18f,
    )
  }

  private fun DrawScope.drawOffscreenTeammateIndicators(engine: SurvivorEngine, w: Float, h: Float) {
    for (rp in engine.remotePlayers.values) {
      val col = teamColors[rp.colorIndex.coerceIn(0, 3)]
      drawEdgeArrow(
        wx = rp.renderX,
        wy = rp.renderY,
        engine = engine,
        w = w,
        h = h,
        fillColor = col,
        strokeColor = Color.White,
        size = 12f,
      )
    }
  }

  private fun DrawScope.drawEdgeArrow(
    wx: Float,
    wy: Float,
    engine: SurvivorEngine,
    w: Float,
    h: Float,
    fillColor: Color,
    strokeColor: Color,
    size: Float,
  ) {
    val sx = wx - engine.cameraX + w * 0.5f
    val sy = wy - engine.cameraY + h * 0.5f
    if (sx in 40f..(w - 40f) && sy in 40f..(h - 40f)) return
    val angle = atan2(sy - h * 0.5f, sx - w * 0.5f)
    val ix = (w * 0.5f + cos(angle) * (w * 0.42f)).coerceIn(48f, w - 48f)
    val iy = (h * 0.5f + sin(angle) * (h * 0.36f)).coerceIn(64f, h - 48f)
    withTransform({
      translate(left = ix, top = iy)
      rotate(degrees = (angle * 180f / PI.toFloat()), pivot = Offset.Zero)
    }) {
      reusablePath.reset()
      reusablePath.moveTo(size, 0f)
      reusablePath.lineTo(-size * 0.65f, -size * 0.65f)
      reusablePath.lineTo(-size * 0.35f, 0f)
      reusablePath.lineTo(-size * 0.65f, size * 0.65f)
      reusablePath.close()
      drawPath(reusablePath, fillColor)
      drawPath(reusablePath, strokeColor, style = Stroke(width = 2.2f))
    }
  }

  private fun DrawScope.drawJoystick(engine: SurvivorEngine) {
    if (!engine.joystickActive) return
    val ox = engine.joystickOriginX
    val oy = engine.joystickOriginY
    val kx = engine.joystickCurrentX
    val ky = engine.joystickCurrentY
    drawCircle(Color(0x26F8FAFC), 74f, Offset(ox, oy))
    drawCircle(Color(0x77F4B942), 74f, Offset(ox, oy), style = Stroke(width = 3f))
    drawCircle(Color(0xCCF4B942), 28f, Offset(kx, ky))
    drawCircle(Color(0xFF0B0E16), 10f, Offset(kx, ky))
  }
}
