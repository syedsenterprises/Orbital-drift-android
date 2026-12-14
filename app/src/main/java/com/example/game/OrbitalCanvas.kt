package com.example.game

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.data.HullShape
import com.example.data.ShipSkin
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun OrbitalGameCanvas(
    snapshot: GameSnapshot,
    stars: List<BackgroundStar>,
    skin: ShipSkin,
    modifier: Modifier = Modifier
) {
    val popupPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val scale = size.width / WORLD_WIDTH
        val worldHeight = size.height / scale

        // Subtle camera shake offset
        val shakeX = if (snapshot.shakeIntensity > 0.2f) {
            sin(snapshot.elapsedTime * 55f) * snapshot.shakeIntensity * scale
        } else 0f
        val shakeY = if (snapshot.shakeIntensity > 0.2f) {
            cos(snapshot.elapsedTime * 49f) * snapshot.shakeIntensity * scale
        } else 0f

        // 1. Deep cosmic sector backdrop gradient
        val sectorTint = when ((snapshot.sector - 1) % 5) {
            0 -> Color(0xFF0A1633)
            1 -> Color(0xFF1A0E36)
            2 -> Color(0xFF211608)
            3 -> Color(0xFF290A1E)
            else -> Color(0xFF072124)
        }
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF050711), sectorTint, Color(0xFF070A17))
            )
        )

        // 2. Parallax twinkling starfield
        for (star in stars) {
            val sx = star.x * scale
            val rawY = ((star.yFraction * worldHeight) - snapshot.cameraY * star.depth) % worldHeight
            val sy = (if (rawY < 0f) rawY + worldHeight else rawY) * scale
            val twinkle = 0.55f + 0.45f * sin(snapshot.elapsedTime * 2.5f + star.phase)
            drawCircle(
                color = Color(0xFFE0ECFF).copy(alpha = (star.alpha * twinkle).coerceIn(0.1f, 0.95f)),
                radius = star.size * scale,
                center = Offset(sx, sy)
            )
        }

        // 3. Deflector side wall glow flashes
        if (snapshot.wallFlashLeft > 0.01f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFF00E5FF).copy(alpha = snapshot.wallFlashLeft * 0.45f), Color.Transparent),
                    startX = 0f,
                    endX = size.width * 0.12f
                ),
                size = Size(size.width * 0.12f, size.height)
            )
        }
        if (snapshot.wallFlashRight > 0.01f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color(0xFF00E5FF).copy(alpha = snapshot.wallFlashRight * 0.45f)),
                    startX = size.width * 0.88f,
                    endX = size.width
                ),
                topLeft = Offset(size.width * 0.88f, 0f),
                size = Size(size.width * 0.12f, size.height)
            )
        }

        fun toScreen(wx: Float, wy: Float): Offset = Offset(
            x = wx * scale + shakeX,
            y = (wy - snapshot.cameraY) * scale + shakeY
        )

        // 4. Planets & Gravity Wells
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(14f * scale, 12f * scale), snapshot.elapsedTime * 30f * scale)
        for (planet in snapshot.planets) {
            if (planet.collapsed) continue
            val center = toScreen(planet.x, planet.y)
            if (center.y < -420f * scale || center.y > size.height + 420f * scale) continue

            val isTethered = planet.id == snapshot.tetheredPlanetId
            val isInRange = planet.id == snapshot.inRangePlanetId
            val gRadiusPx = planet.gravityRadius * scale
            val pRadiusPx = planet.radius * scale

            // Gravity capture ring
            val ringAlpha = when {
                isTethered -> 0.55f
                isInRange -> 0.42f
                else -> 0.16f
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        planet.ringColor.copy(alpha = if (isTethered) 0.16f else 0.05f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = gRadiusPx
                ),
                radius = gRadiusPx,
                center = center
            )
            drawCircle(
                color = planet.ringColor.copy(alpha = ringAlpha),
                radius = gRadiusPx,
                center = center,
                style = Stroke(
                    width = (if (isTethered || isInRange) 3.2f else 1.8f) * scale,
                    pathEffect = if (isTethered) null else dashEffect
                )
            )

            // Planet body with radiant atmospheric glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        planet.ringColor.copy(alpha = 0.5f),
                        planet.baseColor.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = pRadiusPx * 1.65f
                ),
                radius = pRadiusPx * 1.65f,
                center = center
            )

            val coreHighlight = if (planet.kind == PlanetKind.UNSTABLE) {
                Color(0xFFFFD166).copy(alpha = 0.5f + planet.instability * 0.5f)
            } else {
                Color.White.copy(alpha = 0.72f)
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(coreHighlight, planet.baseColor, Color(0xFF0A0D20)),
                    center = Offset(center.x - pRadiusPx * 0.28f, center.y - pRadiusPx * 0.28f),
                    radius = pRadiusPx * 1.25f
                ),
                radius = pRadiusPx,
                center = center
            )

            // Unstable countdown arc
            if (planet.kind == PlanetKind.UNSTABLE && planet.instability > 0.01f) {
                drawArc(
                    color = Color(0xFFFF4D6D),
                    startAngle = -90f,
                    sweepAngle = 360f * (1f - planet.instability),
                    useCenter = false,
                    topLeft = Offset(center.x - pRadiusPx * 1.28f, center.y - pRadiusPx * 1.28f),
                    size = Size(pRadiusPx * 2.56f, pRadiusPx * 2.56f),
                    style = Stroke(width = 6f * scale, cap = StrokeCap.Round)
                )
            }

            // Stylized tilted planetary ring
            withTransform({
                rotate(degrees = planet.ringTilt * 57.3f, pivot = center)
            }) {
                drawOval(
                    color = planet.ringColor.copy(alpha = 0.7f),
                    topLeft = Offset(center.x - pRadiusPx * 1.55f, center.y - pRadiusPx * 0.34f),
                    size = Size(pRadiusPx * 3.1f, pRadiusPx * 0.68f),
                    style = Stroke(width = 3.5f * scale)
                )
            }
        }

        // 5. Stardust Orbs
        for (orb in snapshot.stardustOrbs) {
            if (orb.collected) continue
            val pos = toScreen(orb.x, orb.y)
            if (pos.y < -60f || pos.y > size.height + 60f) continue
            val pulse = 1f + 0.16f * sin(orb.pulsePhase)
            val r = 13f * scale * pulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFD166).copy(alpha = 0.75f), Color.Transparent),
                    center = pos,
                    radius = r * 2.3f
                ),
                radius = r * 2.3f,
                center = pos
            )
            val diamond = Path().apply {
                moveTo(pos.x, pos.y - r)
                lineTo(pos.x + r * 0.72f, pos.y)
                lineTo(pos.x, pos.y + r)
                lineTo(pos.x - r * 0.72f, pos.y)
                close()
            }
            drawPath(diamond, color = Color(0xFFFFE57F))
            drawPath(diamond, color = Color.White, style = Stroke(width = 1.6f * scale))
        }

        // 6. Nova Shield Pickups
        for (pickup in snapshot.shieldPickups) {
            if (pickup.collected) continue
            val pos = toScreen(pickup.x, pickup.y)
            if (pos.y < -80f || pos.y > size.height + 80f) continue
            val r = 21f * scale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF00F5A0).copy(alpha = 0.55f), Color.Transparent),
                    center = pos,
                    radius = r * 2.2f
                ),
                radius = r * 2.2f,
                center = pos
            )
            val hex = Path().apply {
                for (i in 0 until 6) {
                    val a = pickup.angle + i * (PI.toFloat() / 3f)
                    val px = pos.x + cos(a) * r
                    val py = pos.y + sin(a) * r
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(hex, color = Color(0xFF00F5A0).copy(alpha = 0.25f))
            drawPath(hex, color = Color(0xFF00F5A0), style = Stroke(width = 3f * scale))
        }

        // 7. Asteroids
        for (asteroid in snapshot.asteroids) {
            if (asteroid.destroyed) continue
            val pos = toScreen(asteroid.x, asteroid.y)
            if (pos.y < -80f || pos.y > size.height + 80f) continue
            val poly = Path().apply {
                val n = asteroid.vertices.size
                for (i in 0 until n) {
                    val a = asteroid.rotation + i * (2f * PI.toFloat() / n)
                    val rr = asteroid.radius * asteroid.vertices[i] * scale
                    val px = pos.x + cos(a) * rr
                    val py = pos.y + sin(a) * rr
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(poly, color = Color(0xFF321325))
            drawPath(poly, color = Color(0xFFFF4D6D), style = Stroke(width = 3f * scale))
        }

        // 8. Energy Tether Beam & Tangent Aim Trajectory Guide
        val shipPos = toScreen(snapshot.shipX, snapshot.shipY)
        val tetheredPlanet = snapshot.planets.firstOrNull { it.id == snapshot.tetheredPlanetId && !it.collapsed }
        if (tetheredPlanet != null && snapshot.phase != GamePhase.GAME_OVER) {
            val planetPos = toScreen(tetheredPlanet.x, tetheredPlanet.y)
            // Outer glow beam
            drawLine(
                color = tetheredPlanet.ringColor.copy(alpha = 0.35f),
                start = planetPos,
                end = shipPos,
                strokeWidth = 11f * scale,
                cap = StrokeCap.Round
            )
            // Core plasma beam
            drawLine(
                color = Color.White.copy(alpha = 0.9f),
                start = planetPos,
                end = shipPos,
                strokeWidth = 3.2f * scale,
                cap = StrokeCap.Round
            )

            // Crisp tangent launch aim guide line + dots
            val speed = hypot(snapshot.shipVx, snapshot.shipVy).coerceAtLeast(1f)
            val ux = snapshot.shipVx / speed
            val uy = snapshot.shipVy / speed
            val aimEnd = Offset(shipPos.x + ux * 240f * scale, shipPos.y + uy * 240f * scale)
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(skin.primaryColor.copy(alpha = 0.78f), Color.Transparent),
                    start = shipPos,
                    end = aimEnd
                ),
                start = shipPos,
                end = aimEnd,
                strokeWidth = 3.2f * scale,
                cap = StrokeCap.Round
            )
            for (stepIdx in 1..7) {
                val dist = stepIdx * 36f * scale
                val dotPos = Offset(shipPos.x + ux * dist, shipPos.y + uy * dist)
                val dotAlpha = (1f - stepIdx / 8.2f) * 0.95f
                drawCircle(
                    color = Color.White.copy(alpha = dotAlpha),
                    radius = (4.6f - stepIdx * 0.35f) * scale,
                    center = dotPos
                )
            }
        }

        // 9. Plasma Ship Ribbon Trail
        if (snapshot.trail.size >= 2) {
            for (i in 1 until snapshot.trail.size) {
                val frac = i.toFloat() / snapshot.trail.size.toFloat()
                val p1 = toScreen(snapshot.trail[i - 1].x, snapshot.trail[i - 1].y)
                val p2 = toScreen(snapshot.trail[i].x, snapshot.trail[i].y)
                drawLine(
                    color = skin.trailColor.copy(alpha = frac * 0.72f),
                    start = p1,
                    end = p2,
                    strokeWidth = (frac * 11f) * scale,
                    cap = StrokeCap.Round
                )
            }
        }

        // 10. Particles
        for (p in snapshot.particles) {
            val pos = toScreen(p.x, p.y)
            val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
            drawCircle(
                color = p.color.copy(alpha = alpha),
                radius = p.size * alpha * scale,
                center = pos
            )
        }

        // 11. Spacecraft + Active Nova Shield
        if (snapshot.phase != GamePhase.GAME_OVER) {
            if (snapshot.shieldActive) {
                val shieldR = 34f * scale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF00F5A0).copy(alpha = 0.24f), Color.Transparent),
                        center = shipPos,
                        radius = shieldR * 1.4f
                    ),
                    radius = shieldR * 1.4f,
                    center = shipPos
                )
                drawCircle(
                    color = Color(0xFF00F5A0).copy(alpha = 0.85f),
                    radius = shieldR,
                    center = shipPos,
                    style = Stroke(width = 2.8f * scale)
                )
            }

            drawSpacecraft(
                center = shipPos,
                angleRad = snapshot.shipAngle,
                sizePx = 26f * scale,
                skin = skin
            )
        }

        // 12. Floating Combo & Score Popups
        for (pop in snapshot.popups) {
            val pos = toScreen(pop.x, pop.y)
            val alpha = (pop.life / pop.maxLife).coerceIn(0f, 1f)
            popupPaint.color = pop.color.copy(alpha = alpha).toArgb()
            popupPaint.textSize = 30f * scale
            drawContext.canvas.nativeCanvas.drawText(pop.text, pos.x, pos.y, popupPaint)
        }
    }
}

fun DrawScope.drawSpacecraft(
    center: Offset,
    angleRad: Float,
    sizePx: Float,
    skin: ShipSkin
) {
    // Ship faces +X at angle 0, so rotate by angleRad in degrees
    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = angleRad * 57.29578f, pivot = Offset.Zero)
    }) {
        // Thruster bloom behind hull
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(skin.trailColor.copy(alpha = 0.8f), Color.Transparent),
                center = Offset(-sizePx * 0.72f, 0f),
                radius = sizePx * 0.95f
            ),
            radius = sizePx * 0.95f,
            center = Offset(-sizePx * 0.72f, 0f)
        )

        val hullPath = Path().apply {
            when (skin.hullShape) {
                HullShape.DELTA -> {
                    moveTo(sizePx * 1.15f, 0f)
                    lineTo(-sizePx * 0.78f, -sizePx * 0.75f)
                    lineTo(-sizePx * 0.42f, 0f)
                    lineTo(-sizePx * 0.78f, sizePx * 0.75f)
                    close()
                }
                HullShape.SPEAR -> {
                    moveTo(sizePx * 1.35f, 0f)
                    lineTo(-sizePx * 0.25f, -sizePx * 0.46f)
                    lineTo(-sizePx * 0.92f, -sizePx * 0.85f)
                    lineTo(-sizePx * 0.55f, 0f)
                    lineTo(-sizePx * 0.92f, sizePx * 0.85f)
                    lineTo(-sizePx * 0.25f, sizePx * 0.46f)
                    close()
                }
                HullShape.CRESCENT -> {
                    moveTo(sizePx * 1.05f, 0f)
                    lineTo(sizePx * 0.1f, -sizePx * 0.95f)
                    lineTo(-sizePx * 0.75f, -sizePx * 0.6f)
                    lineTo(-sizePx * 0.2f, 0f)
                    lineTo(-sizePx * 0.75f, sizePx * 0.6f)
                    lineTo(sizePx * 0.1f, sizePx * 0.95f)
                    close()
                }
                HullShape.PRISM -> {
                    moveTo(sizePx * 1.2f, 0f)
                    lineTo(sizePx * 0.1f, -sizePx * 0.78f)
                    lineTo(-sizePx * 0.9f, -sizePx * 0.35f)
                    lineTo(-sizePx * 0.9f, sizePx * 0.35f)
                    lineTo(sizePx * 0.1f, sizePx * 0.78f)
                    close()
                }
                HullShape.CROWN -> {
                    moveTo(sizePx * 1.25f, 0f)
                    lineTo(sizePx * 0.35f, -sizePx * 0.45f)
                    lineTo(-sizePx * 0.15f, -sizePx * 0.95f)
                    lineTo(-sizePx * 0.82f, -sizePx * 0.58f)
                    lineTo(-sizePx * 0.48f, 0f)
                    lineTo(-sizePx * 0.82f, sizePx * 0.58f)
                    lineTo(-sizePx * 0.15f, sizePx * 0.95f)
                    lineTo(sizePx * 0.35f, sizePx * 0.45f)
                    close()
                }
            }
        }

        drawPath(hullPath, color = skin.primaryColor)
        drawPath(hullPath, color = Color.White.copy(alpha = 0.92f), style = Stroke(width = sizePx * 0.11f))

        // Glowing cockpit core
        val cockpit = Path().apply {
            moveTo(sizePx * 0.52f, 0f)
            lineTo(-sizePx * 0.15f, -sizePx * 0.25f)
            lineTo(-sizePx * 0.32f, 0f)
            lineTo(-sizePx * 0.15f, sizePx * 0.25f)
            close()
        }
        drawPath(cockpit, color = skin.accentColor)
    }
}
