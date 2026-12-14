package com.example.game

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

const val WORLD_WIDTH = 1000f
const val SECTOR_HEIGHT = 1750f
private const val HOLD_THRESHOLD_SEC = 0.17f
private const val TETHER_BUFFER_SEC = 0.22f

enum class GamePhase {
    READY,
    PLAYING,
    PAUSED,
    GAME_OVER
}

enum class PlanetKind {
    STANDARD,
    BOOST,
    NEBULA,
    UNSTABLE
}

enum class GameEventType {
    ORBIT_LOCK,
    SLINGSHOT,
    STARDUST,
    SHIELD_GAIN,
    SHIELD_BREAK,
    SECTOR_UP,
    CRASH
}

data class Planet(
    val id: Int,
    val x: Float,
    val y: Float,
    val radius: Float,
    val gravityRadius: Float,
    val kind: PlanetKind,
    val baseColor: Color,
    val ringColor: Color,
    val ringTilt: Float,
    val visited: Boolean = false,
    val instability: Float = 0f,
    val collapsed: Boolean = false
)

data class StardustOrb(
    val id: Int,
    val x: Float,
    val y: Float,
    val collected: Boolean = false,
    val pulsePhase: Float = 0f
)

data class ShieldPickup(
    val id: Int,
    val x: Float,
    val y: Float,
    val collected: Boolean = false,
    val angle: Float = 0f
)

data class Asteroid(
    val id: Int,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val rotation: Float,
    val rotSpeed: Float,
    val vertices: List<Float>,
    val destroyed: Boolean = false
)

data class Particle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val life: Float,
    val maxLife: Float,
    val size: Float,
    val color: Color
)

data class FloatingPopup(
    val x: Float,
    val y: Float,
    val text: String,
    val color: Color,
    val life: Float,
    val maxLife: Float = 0.9f
)

data class TrailPoint(
    val x: Float,
    val y: Float
)

data class BackgroundStar(
    val x: Float,
    val yFraction: Float,
    val size: Float,
    val depth: Float,
    val alpha: Float,
    val phase: Float
)

data class GameSnapshot(
    val phase: GamePhase = GamePhase.READY,
    val shipX: Float = WORLD_WIDTH * 0.5f,
    val shipY: Float = -140f,
    val shipVx: Float = 320f,
    val shipVy: Float = -380f,
    val shipAngle: Float = -PI.toFloat() / 2f,
    val tetheredPlanetId: Int? = 0,
    val orbitRadius: Float = 148f,
    val orbitDirection: Float = 1f,
    val inRangePlanetId: Int? = 0,
    val shieldActive: Boolean = false,
    val score: Long = 0L,
    val sector: Int = 1,
    val combo: Int = 1,
    val maxCombo: Int = 1,
    val stardustEarned: Long = 0L,
    val durationSec: Long = 0L,
    val cameraY: Float = -650f,
    val shakeIntensity: Float = 0f,
    val wallFlashLeft: Float = 0f,
    val wallFlashRight: Float = 0f,
    val sectorBannerText: String? = null,
    val sectorBannerAlpha: Float = 0f,
    val planets: List<Planet> = emptyList(),
    val stardustOrbs: List<StardustOrb> = emptyList(),
    val shieldPickups: List<ShieldPickup> = emptyList(),
    val asteroids: List<Asteroid> = emptyList(),
    val particles: List<Particle> = emptyList(),
    val popups: List<FloatingPopup> = emptyList(),
    val trail: List<TrailPoint> = emptyList(),
    val elapsedTime: Float = 0f,
    val hasLaunchedOnce: Boolean = false
)

class OrbitalEngine(private val random: Random = Random.Default) {
    private var nextId = 1
    private var highestSpawnedY = 0f
    private var lastReleasedPlanetId: Int? = null
    private var releaseCooldown = 0f
    private var highestAltitudeReached = 0f
    private var runTimeSec = 0f
    private var hasLaunchedFirstTime = false

    // Zero-latency hybrid input tracking (supports both Hold-to-Orbit/Release-to-Launch AND Tap-to-Orbit/Tap-to-Launch)
    private var pointerDown = false
    private var pointerHoldTime = 0f
    private var tetherBufferTimer = 0f
    private var latchedByTap = true // Starter planet starts latched so a single click launches immediately!
    private var ignoreNextRelease = false

    val stars: List<BackgroundStar> = List(78) {
        BackgroundStar(
            x = random.nextFloat() * WORLD_WIDTH,
            yFraction = random.nextFloat(),
            size = 1.2f + random.nextFloat() * 2.6f,
            depth = 0.15f + random.nextFloat() * 0.55f,
            alpha = 0.3f + random.nextFloat() * 0.7f,
            phase = random.nextFloat() * (2f * PI.toFloat())
        )
    }

    var state: GameSnapshot = createInitialSnapshot()
        private set

    fun reset(): GameSnapshot {
        nextId = 1
        highestSpawnedY = 0f
        lastReleasedPlanetId = null
        releaseCooldown = 0f
        highestAltitudeReached = 0f
        runTimeSec = 0f
        hasLaunchedFirstTime = false
        pointerDown = false
        pointerHoldTime = 0f
        tetherBufferTimer = 0f
        latchedByTap = true
        ignoreNextRelease = false
        state = createInitialSnapshot()
        return state
    }

    private fun createInitialSnapshot(): GameSnapshot {
        val starterPlanet = Planet(
            id = 0,
            x = WORLD_WIDTH * 0.5f,
            y = 0f,
            radius = 62f,
            gravityRadius = 330f,
            kind = PlanetKind.STANDARD,
            baseColor = Color(0xFF00C2FF),
            ringColor = Color(0xFF00E5FF),
            ringTilt = 0.25f,
            visited = true
        )
        val planets = mutableListOf(starterPlanet)
        val orbs = mutableListOf<StardustOrb>()
        val shields = mutableListOf<ShieldPickup>()
        val asteroids = mutableListOf<Asteroid>()

        highestSpawnedY = 0f
        spawnAhead(
            targetTopY = -3600f,
            planets = planets,
            orbs = orbs,
            shields = shields,
            asteroids = asteroids
        )

        val initialOrbitRadius = 148f
        val startAngle = -PI.toFloat() * 0.72f
        val shipX = starterPlanet.x + cos(startAngle) * initialOrbitRadius
        val shipY = starterPlanet.y + sin(startAngle) * initialOrbitRadius
        val tangentAngle = startAngle + PI.toFloat() / 2f

        return GameSnapshot(
            phase = GamePhase.PLAYING,
            shipX = shipX,
            shipY = shipY,
            shipVx = cos(tangentAngle) * 440f,
            shipVy = sin(tangentAngle) * 440f,
            shipAngle = tangentAngle,
            tetheredPlanetId = starterPlanet.id,
            orbitRadius = initialOrbitRadius,
            orbitDirection = 1f,
            inRangePlanetId = starterPlanet.id,
            shieldActive = true,
            score = 0L,
            sector = 1,
            combo = 1,
            maxCombo = 1,
            stardustEarned = 0L,
            durationSec = 0L,
            cameraY = -680f,
            planets = planets,
            stardustOrbs = orbs,
            shieldPickups = shields,
            asteroids = asteroids,
            hasLaunchedOnce = false
        )
    }

    fun setPaused(paused: Boolean): GameSnapshot {
        val nextPhase = when {
            state.phase == GamePhase.GAME_OVER -> GamePhase.GAME_OVER
            paused -> GamePhase.PAUSED
            else -> GamePhase.PLAYING
        }
        if (paused) {
            pointerDown = false
            tetherBufferTimer = 0f
        }
        state = state.copy(phase = nextPhase)
        return state
    }

    /**
     * Called synchronously on pointer DOWN for zero-frame-latency response.
     * - If currently latched in orbit (including the starter planet), launches IMMEDIATELY on press.
     * - If in free flight, immediately tethers to the nearest planet in range (or arms a 220ms catch buffer).
     */
    fun onPointerDown(
        trailColor: Color,
        onEvent: (GameEventType) -> Unit
    ): GameSnapshot {
        if (state.phase != GamePhase.PLAYING) return state

        pointerDown = true
        pointerHoldTime = 0f
        ignoreNextRelease = false

        if (state.tetheredPlanetId != null) {
            // Immediate slingshot launch on tap/click!
            performSlingshotLaunch(trailColor, onEvent)
            ignoreNextRelease = true
            latchedByTap = false
            tetherBufferTimer = 0f
            return state
        }

        // In free flight: attempt instant tether catch right now!
        val caught = tryLockNearestPlanet(onEvent)
        if (!caught) {
            // Buffer the press so if the ship enters a gravity ring within 220ms, it snaps immediately
            tetherBufferTimer = TETHER_BUFFER_SEC
        }
        return state
    }

    /**
     * Called synchronously on pointer UP for instant slingshot release after a hold.
     * - If the user held (>= 170ms) while orbiting, releases IMMEDIATELY on finger-up!
     * - If the user did a quick tap (< 170ms) to catch a planet, keeps the ship latched in orbit
     *   so their next tap launches it cleanly!
     */
    fun onPointerUp(
        trailColor: Color,
        onEvent: (GameEventType) -> Unit
    ): GameSnapshot {
        pointerDown = false
        if (state.phase != GamePhase.PLAYING) return state

        if (ignoreNextRelease) {
            ignoreNextRelease = false
            return state
        }

        if (state.tetheredPlanetId != null) {
            if (pointerHoldTime >= HOLD_THRESHOLD_SEC) {
                // Classic hold-and-release slingshot: launch IMMEDIATELY!
                performSlingshotLaunch(trailColor, onEvent)
                latchedByTap = false
            } else {
                // Quick click caught the planet: stay latched in orbit until next tap!
                latchedByTap = true
            }
        }
        return state
    }

    private fun performSlingshotLaunch(
        trailColor: Color,
        onEvent: (GameEventType) -> Unit
    ) {
        val currentTetherId = state.tetheredPlanetId ?: return
        val planet = state.planets.firstOrNull { it.id == currentTetherId }
        val boostFactor = if (planet?.kind == PlanetKind.BOOST) 1.32f else 1.22f
        val baseSpeed = hypot(state.shipVx, state.shipVy).coerceIn(500f, 820f)
        val launchSpeed = (baseSpeed * boostFactor).coerceAtMost(980f)
        val dirAngle = state.shipAngle

        val particles = state.particles.toMutableList()
        spawnBurst(
            particles = particles,
            x = state.shipX,
            y = state.shipY,
            count = 16,
            baseSpeed = 250f,
            color = if (planet?.kind == PlanetKind.BOOST) Color(0xFFFFB800) else trailColor
        )

        lastReleasedPlanetId = currentTetherId
        releaseCooldown = 0.16f
        hasLaunchedFirstTime = true
        onEvent(GameEventType.SLINGSHOT)

        state = state.copy(
            tetheredPlanetId = null,
            shipVx = cos(dirAngle) * launchSpeed,
            shipVy = sin(dirAngle) * launchSpeed,
            shipAngle = dirAngle,
            particles = particles,
            shakeIntensity = max(state.shakeIntensity, 3.5f),
            hasLaunchedOnce = true
        )
    }

    private fun findNearestCatchablePlanet(
        planets: List<Planet>,
        shipX: Float,
        shipY: Float,
        extraMargin: Float = 1.0f
    ): Planet? {
        return planets
            .filter { !it.collapsed }
            .filter { !(it.id == lastReleasedPlanetId && releaseCooldown > 0f) }
            .map { p -> p to hypot(shipX - p.x, shipY - p.y) }
            .filter { (p, dist) -> dist <= p.gravityRadius * extraMargin && dist > p.radius + 6f }
            .minByOrNull { (_, dist) -> dist }
            ?.first
    }

    private fun tryLockNearestPlanet(
        onEvent: (GameEventType) -> Unit
    ): Boolean {
        val target = findNearestCatchablePlanet(state.planets, state.shipX, state.shipY, extraMargin = 1.08f)
            ?: return false

        val planets = state.planets.toMutableList()
        val pIdx = planets.indexOfFirst { it.id == target.id }
        if (pIdx == -1) return false

        val planet = planets[pIdx]
        val dx = state.shipX - planet.x
        val dy = state.shipY - planet.y
        val dist = hypot(dx, dy).coerceAtLeast(planet.radius + 48f)
        val newOrbitRadius = dist.coerceIn(planet.radius + 54f, planet.gravityRadius * 0.9f)

        val cross = dx * state.shipVy - dy * state.shipVx
        val newOrbitDir = if (cross >= 0f) 1f else -1f

        var combo = state.combo
        var maxCombo = state.maxCombo
        var score = state.score
        val popups = state.popups.toMutableList()
        val particles = state.particles.toMutableList()

        if (!planet.visited) {
            planets[pIdx] = planet.copy(visited = true)
            combo += 1
            if (combo > maxCombo) maxCombo = combo
            val bonus = (100L * combo) + if (planet.kind == PlanetKind.BOOST) 150L else 0L
            score += bonus
            val label = if (planet.kind == PlanetKind.BOOST) {
                "PULSAR x$combo +$bonus"
            } else {
                "ORBIT x$combo +$bonus"
            }
            popups.add(
                FloatingPopup(
                    x = planet.x,
                    y = planet.y - planet.radius - 26f,
                    text = label,
                    color = planet.ringColor,
                    life = 0.95f,
                    maxLife = 0.95f
                )
            )
        }

        val currentAngle = atan2(dy, dx)
        val tangentAngle = currentAngle + (PI.toFloat() / 2f) * newOrbitDir
        val speed = hypot(state.shipVx, state.shipVy).coerceIn(460f, 700f)

        spawnBurst(particles, state.shipX, state.shipY, count = 10, baseSpeed = 175f, color = planet.ringColor)
        onEvent(GameEventType.ORBIT_LOCK)
        tetherBufferTimer = 0f
        latchedByTap = !pointerDown

        state = state.copy(
            planets = planets,
            tetheredPlanetId = planet.id,
            inRangePlanetId = planet.id,
            orbitRadius = newOrbitRadius,
            orbitDirection = newOrbitDir,
            shipVx = cos(tangentAngle) * speed,
            shipVy = sin(tangentAngle) * speed,
            shipAngle = tangentAngle,
            combo = combo,
            maxCombo = maxCombo,
            score = score,
            shakeIntensity = max(state.shakeIntensity, 4.5f),
            particles = particles,
            popups = popups
        )
        return true
    }

    fun step(
        dtRaw: Float,
        worldHeight: Float,
        trailColor: Color,
        onEvent: (GameEventType) -> Unit
    ): GameSnapshot {
        if (state.phase != GamePhase.PLAYING) return state

        val dt = dtRaw.coerceIn(0.001f, 0.033f)
        val elapsed = state.elapsedTime + dt
        if (hasLaunchedFirstTime) {
            runTimeSec += dt
        }
        if (releaseCooldown > 0f) {
            releaseCooldown = (releaseCooldown - dt).coerceAtLeast(0f)
        }
        if (pointerDown) {
            pointerHoldTime += dt
        }
        if (tetherBufferTimer > 0f) {
            tetherBufferTimer = (tetherBufferTimer - dt).coerceAtLeast(0f)
        }

        // If player is holding OR has an active tap-catch buffer in free flight, snap immediately upon entering a gravity well!
        if (state.tetheredPlanetId == null && (pointerDown || tetherBufferTimer > 0f)) {
            tryLockNearestPlanet(onEvent)
        }

        val planets = state.planets.toMutableList()
        val orbs = state.stardustOrbs.toMutableList()
        val shields = state.shieldPickups.toMutableList()
        val asteroids = state.asteroids.toMutableList()
        val particles = state.particles.toMutableList()
        val popups = state.popups.toMutableList()
        val trail = state.trail.toMutableList()

        var shipX = state.shipX
        var shipY = state.shipY
        var shipVx = state.shipVx
        var shipVy = state.shipVy
        var shipAngle = state.shipAngle
        var tetheredId = state.tetheredPlanetId
        var orbitRadius = state.orbitRadius
        val orbitDir = state.orbitDirection
        var shieldActive = state.shieldActive
        var score = state.score
        var sector = state.sector
        var combo = state.combo
        val maxCombo = state.maxCombo
        var stardustEarned = state.stardustEarned
        var shake = (state.shakeIntensity - dt * 38f).coerceAtLeast(0f)
        var wallLeft = (state.wallFlashLeft - dt * 2.5f).coerceAtLeast(0f)
        var wallRight = (state.wallFlashRight - dt * 2.5f).coerceAtLeast(0f)
        var bannerText = state.sectorBannerText
        var bannerAlpha = (state.sectorBannerAlpha - dt * 0.48f).coerceAtLeast(0f)
        if (bannerAlpha <= 0f) bannerText = null

        val nearestInRange = findNearestCatchablePlanet(planets, shipX, shipY, extraMargin = 1.08f)

        // Integrate ship motion
        if (tetheredId != null) {
            val pIdx = planets.indexOfFirst { it.id == tetheredId && !it.collapsed }
            if (pIdx == -1) {
                tetheredId = null
            } else {
                val planet = planets[pIdx]
                val targetRadius = (planet.radius + 78f).coerceAtMost(orbitRadius)
                orbitRadius += (targetRadius - orbitRadius) * (dt * 3.0f)

                val currentAngle = atan2(shipY - planet.y, shipX - planet.x)
                val tangentialSpeed = when {
                    !hasLaunchedFirstTime && planet.id == 0 -> 430f
                    planet.kind == PlanetKind.BOOST -> (590f + sector * 16f).coerceAtMost(740f)
                    planet.kind == PlanetKind.UNSTABLE -> (540f + sector * 16f).coerceAtMost(700f)
                    else -> (485f + sector * 15f).coerceAtMost(660f)
                }

                val omega = (tangentialSpeed / orbitRadius.coerceAtLeast(72f)) * orbitDir
                val nextAngle = currentAngle + omega * dt

                shipX = planet.x + cos(nextAngle) * orbitRadius
                shipY = planet.y + sin(nextAngle) * orbitRadius
                val tangentAngle = nextAngle + (PI.toFloat() / 2f) * orbitDir
                shipVx = cos(tangentAngle) * tangentialSpeed
                shipVy = sin(tangentAngle) * tangentialSpeed
                shipAngle = tangentAngle

                if (planet.kind == PlanetKind.UNSTABLE && hasLaunchedFirstTime) {
                    val nextInstability = planet.instability + dt * 0.42f
                    if (nextInstability >= 1f) {
                        planets[pIdx] = planet.copy(instability = 1f, collapsed = true)
                        tetheredId = null
                        latchedByTap = false
                        shake = 12f
                        spawnBurst(particles, planet.x, planet.y, count = 24, baseSpeed = 320f, color = Color(0xFFFF4D6D))
                        popups.add(
                            FloatingPopup(
                                x = planet.x,
                                y = planet.y - 30f,
                                text = "CORE COLLAPSE!",
                                color = Color(0xFFFF4D6D),
                                life = 0.9f
                            )
                        )
                    } else {
                        planets[pIdx] = planet.copy(instability = nextInstability)
                    }
                }
            }
        } else {
            // Free cosmic flight with gentle gravitational curve near planets
            var ax = 0f
            var ay = 0f
            for (planet in planets) {
                if (planet.collapsed) continue
                val dx = planet.x - shipX
                val dy = planet.y - shipY
                val distSq = dx * dx + dy * dy
                val dist = hypot(dx, dy)
                if (dist < planet.gravityRadius * 0.9f && dist > planet.radius + 10f) {
                    val pull = (26_000f / distSq.coerceAtLeast(6000f)).coerceAtMost(220f)
                    ax += (dx / dist) * pull
                    ay += (dy / dist) * pull
                }
            }

            shipVx += ax * dt
            shipVy += ay * dt

            val speed = hypot(shipVx, shipVy)
            if (speed > 960f) {
                val scale = 960f / speed
                shipVx *= scale
                shipVy *= scale
            } else if (speed < 360f && hasLaunchedFirstTime) {
                val scale = 360f / speed.coerceAtLeast(1f)
                shipVx *= scale
                shipVy *= scale
            }

            shipX += shipVx * dt
            shipY += shipVy * dt
            shipAngle = atan2(shipVy, shipVx)

            // Plasma deflector walls on left and right edges
            if (shipX < 32f) {
                shipX = 32f
                shipVx = abs(shipVx) * 0.94f
                shipAngle = atan2(shipVy, shipVx)
                wallLeft = 1f
                if (combo > 1) combo = 1
                shake = max(shake, 5f)
                spawnBurst(particles, shipX, shipY, count = 8, baseSpeed = 180f, color = Color(0xFF00E5FF))
            } else if (shipX > WORLD_WIDTH - 32f) {
                shipX = WORLD_WIDTH - 32f
                shipVx = -abs(shipVx) * 0.94f
                shipAngle = atan2(shipVy, shipVx)
                wallRight = 1f
                if (combo > 1) combo = 1
                shake = max(shake, 5f)
                spawnBurst(particles, shipX, shipY, count = 8, baseSpeed = 180f, color = Color(0xFF00E5FF))
            }
        }

        // Update altitude score & sectors
        val altitude = (-shipY).coerceAtLeast(0f)
        if (altitude > highestAltitudeReached) {
            val deltaAlt = altitude - highestAltitudeReached
            highestAltitudeReached = altitude
            score += ((deltaAlt * 0.16f) * (1f + (combo - 1) * 0.15f)).toLong()
        }

        val computedSector = (highestAltitudeReached / SECTOR_HEIGHT).toInt() + 1
        if (computedSector > sector) {
            sector = computedSector
            score += sector * 250L
            bannerText = "SECTOR $sector — ${sectorTitle(sector)}"
            bannerAlpha = 1.6f
            onEvent(GameEventType.SECTOR_UP)
        }

        // Smooth camera tracking upward
        val desiredCamY = min(state.cameraY, shipY - worldHeight * 0.56f)
        val cameraY = state.cameraY + (desiredCamY - state.cameraY) * (dt * 6.5f)

        // Procedural spawning ahead
        if (highestSpawnedY > cameraY - worldHeight * 1.4f) {
            spawnAhead(
                targetTopY = cameraY - worldHeight * 2.2f,
                planets = planets,
                orbs = orbs,
                shields = shields,
                asteroids = asteroids
            )
        }

        // Collect Stardust Orbs (magnetic pull)
        for (i in orbs.indices) {
            val orb = orbs[i]
            if (orb.collected) continue
            val dx = shipX - orb.x
            val dy = shipY - orb.y
            val dist = hypot(dx, dy)
            if (dist < 44f) {
                orbs[i] = orb.copy(collected = true)
                stardustEarned += 1L
                val pts = 25L * combo
                score += pts
                onEvent(GameEventType.STARDUST)
                spawnBurst(particles, orb.x, orb.y, count = 7, baseSpeed = 150f, color = Color(0xFFFFD166))
                popups.add(
                    FloatingPopup(
                        x = orb.x,
                        y = orb.y - 14f,
                        text = "+$pts",
                        color = Color(0xFFFFD166),
                        life = 0.65f,
                        maxLife = 0.65f
                    )
                )
            } else if (dist < 130f) {
                val pull = (1f - dist / 130f) * 410f * dt
                orbs[i] = orb.copy(
                    x = orb.x + (dx / dist) * pull,
                    y = orb.y + (dy / dist) * pull,
                    pulsePhase = orb.pulsePhase + dt * 4f
                )
            } else {
                orbs[i] = orb.copy(pulsePhase = orb.pulsePhase + dt * 3.5f)
            }
        }

        // Collect Shield Pickups
        for (i in shields.indices) {
            val pickup = shields[i]
            if (pickup.collected) continue
            val dist = hypot(shipX - pickup.x, shipY - pickup.y)
            if (dist < 50f) {
                shields[i] = pickup.copy(collected = true)
                shieldActive = true
                score += 200L
                onEvent(GameEventType.SHIELD_GAIN)
                spawnBurst(particles, pickup.x, pickup.y, count = 16, baseSpeed = 240f, color = Color(0xFF00F5A0))
                popups.add(
                    FloatingPopup(
                        x = pickup.x,
                        y = pickup.y - 20f,
                        text = "NOVA SHIELD!",
                        color = Color(0xFF00F5A0),
                        life = 1.0f,
                        maxLife = 1.0f
                    )
                )
            } else {
                shields[i] = pickup.copy(angle = pickup.angle + dt * 2.2f)
            }
        }

        // Update Asteroids & collisions
        var crashed = false
        for (i in asteroids.indices) {
            val a = asteroids[i]
            if (a.destroyed) continue
            var nx = a.x + a.vx * dt
            val ny = a.y + a.vy * dt
            var nvx = a.vx
            if (nx < a.radius + 20f) {
                nx = a.radius + 20f
                nvx = abs(nvx)
            } else if (nx > WORLD_WIDTH - a.radius - 20f) {
                nx = WORLD_WIDTH - a.radius - 20f
                nvx = -abs(nvx)
            }
            asteroids[i] = a.copy(
                x = nx,
                y = ny,
                vx = nvx,
                rotation = a.rotation + a.rotSpeed * dt
            )

            val dist = hypot(shipX - nx, shipY - ny)
            if (dist < a.radius + 18f) {
                if (shieldActive) {
                    shieldActive = false
                    asteroids[i] = asteroids[i].copy(destroyed = true)
                    score += 250L
                    shake = 14f
                    onEvent(GameEventType.SHIELD_BREAK)
                    spawnBurst(particles, nx, ny, count = 22, baseSpeed = 310f, color = Color(0xFF00F5A0))
                    popups.add(
                        FloatingPopup(
                            x = nx,
                            y = ny - 24f,
                            text = "SHATTER +250",
                            color = Color(0xFF00F5A0),
                            life = 0.9f
                        )
                    )
                } else {
                    crashed = true
                }
            }
        }

        // Direct planet core collisions
        if (!crashed) {
            for (planet in planets) {
                if (planet.collapsed) continue
                val dist = hypot(shipX - planet.x, shipY - planet.y)
                if (dist < planet.radius + 12f) {
                    if (shieldActive) {
                        shieldActive = false
                        val bounceAngle = atan2(shipY - planet.y, shipX - planet.x)
                        shipX = planet.x + cos(bounceAngle) * (planet.radius + 34f)
                        shipY = planet.y + sin(bounceAngle) * (planet.radius + 34f)
                        shipVx = cos(bounceAngle) * 560f
                        shipVy = sin(bounceAngle) * 560f
                        tetheredId = null
                        latchedByTap = false
                        shake = 14f
                        onEvent(GameEventType.SHIELD_BREAK)
                        spawnBurst(particles, shipX, shipY, count = 18, baseSpeed = 280f, color = Color(0xFF00F5A0))
                        popups.add(
                            FloatingPopup(
                                x = shipX,
                                y = shipY - 24f,
                                text = "SHIELD DEFLECT!",
                                color = Color(0xFF00F5A0),
                                life = 0.9f
                            )
                        )
                    } else {
                        crashed = true
                    }
                    break
                }
            }
        }

        // Abyss fall check
        if (!crashed && hasLaunchedFirstTime && shipY > cameraY + worldHeight + 90f) {
            crashed = true
        }

        // Trail
        trail.add(TrailPoint(shipX, shipY))
        if (trail.size > 28) {
            trail.removeAt(0)
        }

        // Particles
        val activeParticles = mutableListOf<Particle>()
        for (p in particles) {
            val nl = p.life - dt
            if (nl > 0f) {
                activeParticles.add(
                    p.copy(
                        x = p.x + p.vx * dt,
                        y = p.y + p.vy * dt,
                        vx = p.vx * (1f - dt * 1.8f),
                        vy = p.vy * (1f - dt * 1.8f),
                        life = nl
                    )
                )
            }
        }

        // Popups
        val activePopups = mutableListOf<FloatingPopup>()
        for (pop in popups) {
            val nl = pop.life - dt
            if (nl > 0f) {
                activePopups.add(pop.copy(y = pop.y - 48f * dt, life = nl))
            }
        }

        // Cull far-below entities
        val cullY = cameraY + worldHeight + 480f
        planets.removeAll { it.y > cullY }
        orbs.removeAll { it.collected || it.y > cullY }
        shields.removeAll { it.collected || it.y > cullY }
        asteroids.removeAll { it.destroyed || it.y > cullY }

        if (crashed) {
            pointerDown = false
            tetherBufferTimer = 0f
            spawnBurst(activeParticles, shipX, shipY, count = 36, baseSpeed = 360f, color = Color(0xFFFF4D6D))
            spawnBurst(activeParticles, shipX, shipY, count = 18, baseSpeed = 220f, color = Color(0xFFFFB800))
            onEvent(GameEventType.CRASH)
            state = state.copy(
                phase = GamePhase.GAME_OVER,
                shipX = shipX,
                shipY = shipY,
                shipVx = 0f,
                shipVy = 0f,
                tetheredPlanetId = null,
                shieldActive = false,
                score = score,
                sector = sector,
                combo = combo,
                maxCombo = maxCombo,
                stardustEarned = stardustEarned,
                durationSec = runTimeSec.toLong().coerceAtLeast(1L),
                cameraY = cameraY,
                shakeIntensity = 18f,
                particles = activeParticles,
                popups = activePopups,
                trail = trail,
                elapsedTime = elapsed,
                hasLaunchedOnce = hasLaunchedFirstTime
            )
            return state
        }

        state = state.copy(
            phase = GamePhase.PLAYING,
            shipX = shipX,
            shipY = shipY,
            shipVx = shipVx,
            shipVy = shipVy,
            shipAngle = shipAngle,
            tetheredPlanetId = tetheredId,
            orbitRadius = orbitRadius,
            orbitDirection = orbitDir,
            inRangePlanetId = nearestInRange?.id,
            shieldActive = shieldActive,
            score = score,
            sector = sector,
            combo = combo,
            maxCombo = maxCombo,
            stardustEarned = stardustEarned,
            durationSec = runTimeSec.toLong(),
            cameraY = cameraY,
            shakeIntensity = shake,
            wallFlashLeft = wallLeft,
            wallFlashRight = wallRight,
            sectorBannerText = bannerText,
            sectorBannerAlpha = bannerAlpha,
            planets = planets,
            stardustOrbs = orbs,
            shieldPickups = shields,
            asteroids = asteroids,
            particles = activeParticles,
            popups = activePopups,
            trail = trail,
            elapsedTime = elapsed,
            hasLaunchedOnce = hasLaunchedFirstTime
        )
        return state
    }

    private fun spawnAhead(
        targetTopY: Float,
        planets: MutableList<Planet>,
        orbs: MutableList<StardustOrb>,
        shields: MutableList<ShieldPickup>,
        asteroids: MutableList<Asteroid>
    ) {
        var lastPlanet = planets.lastOrNull()
        while (highestSpawnedY > targetTopY) {
            val sectorAtY = ((-highestSpawnedY) / SECTOR_HEIGHT).toInt() + 1
            val verticalGap = (355f + random.nextFloat() * 110f + (sectorAtY * 8f).coerceAtMost(70f))
            val newY = highestSpawnedY - verticalGap

            val prevX = lastPlanet?.x ?: (WORLD_WIDTH * 0.5f)
            val newX = if (prevX < WORLD_WIDTH * 0.45f) {
                (WORLD_WIDTH * 0.54f + random.nextFloat() * (WORLD_WIDTH * 0.28f))
            } else if (prevX > WORLD_WIDTH * 0.55f) {
                (WORLD_WIDTH * 0.18f + random.nextFloat() * (WORLD_WIDTH * 0.28f))
            } else {
                (WORLD_WIDTH * 0.20f + random.nextFloat() * (WORLD_WIDTH * 0.60f))
            }.coerceIn(170f, WORLD_WIDTH - 170f)

            val roll = random.nextFloat()
            val kind = when {
                sectorAtY >= 3 && roll < 0.18f -> PlanetKind.UNSTABLE
                roll < 0.38f -> PlanetKind.BOOST
                roll < 0.62f -> PlanetKind.NEBULA
                else -> PlanetKind.STANDARD
            }

            val radius = when (kind) {
                PlanetKind.BOOST -> 48f + random.nextFloat() * 14f
                PlanetKind.UNSTABLE -> 52f + random.nextFloat() * 12f
                PlanetKind.NEBULA -> 62f + random.nextFloat() * 16f
                PlanetKind.STANDARD -> 54f + random.nextFloat() * 18f
            }
            val gravityRadius = when (kind) {
                PlanetKind.BOOST -> 335f
                PlanetKind.UNSTABLE -> 325f
                PlanetKind.NEBULA -> 365f
                PlanetKind.STANDARD -> 345f
            }

            val (baseColor, ringColor) = when (kind) {
                PlanetKind.STANDARD -> Color(0xFF00B4D8) to Color(0xFF00E5FF)
                PlanetKind.BOOST -> Color(0xFFFF9F1C) to Color(0xFFFFD166)
                PlanetKind.NEBULA -> Color(0xFF9D4EDD) to Color(0xFFFF2E93)
                PlanetKind.UNSTABLE -> Color(0xFFE63946) to Color(0xFFFF6B6B)
            }

            val planet = Planet(
                id = nextId++,
                x = newX,
                y = newY,
                radius = radius,
                gravityRadius = gravityRadius,
                kind = kind,
                baseColor = baseColor,
                ringColor = ringColor,
                ringTilt = -0.35f + random.nextFloat() * 0.7f
            )
            planets.add(planet)

            if (lastPlanet != null) {
                val orbCount = 3 + random.nextInt(3)
                val midX = (lastPlanet.x + planet.x) * 0.5f + (if (random.nextBoolean()) 70f else -70f)
                val midY = (lastPlanet.y + planet.y) * 0.5f
                for (k in 1..orbCount) {
                    val t = k.toFloat() / (orbCount + 1).toFloat()
                    val inv = 1f - t
                    val ox = inv * inv * lastPlanet.x + 2 * inv * t * midX + t * t * planet.x
                    val oy = inv * inv * lastPlanet.y + 2 * inv * t * midY + t * t * planet.y
                    if (hypot(ox - planet.x, oy - planet.y) > planet.radius + 45f &&
                        hypot(ox - lastPlanet.x, oy - lastPlanet.y) > lastPlanet.radius + 45f
                    ) {
                        orbs.add(
                            StardustOrb(
                                id = nextId++,
                                x = ox.coerceIn(70f, WORLD_WIDTH - 70f),
                                y = oy,
                                pulsePhase = k * 0.7f
                            )
                        )
                    }
                }
            }

            if (planet.id % 7 == 0) {
                val shieldX = (WORLD_WIDTH - newX).coerceIn(130f, WORLD_WIDTH - 130f)
                val shieldY = newY + verticalGap * 0.48f
                shields.add(
                    ShieldPickup(
                        id = nextId++,
                        x = shieldX,
                        y = shieldY
                    )
                )
            }

            if (sectorAtY >= 2 && random.nextFloat() < (0.30f + sectorAtY * 0.08f).coerceAtMost(0.75f)) {
                val ax = if (newX > WORLD_WIDTH * 0.5f) {
                    110f + random.nextFloat() * 240f
                } else {
                    WORLD_WIDTH - 110f - random.nextFloat() * 240f
                }
                val ay = newY + verticalGap * 0.45f
                val tooCloseToPlanet = planets.any { hypot(ax - it.x, ay - it.y) < it.radius + 125f }
                if (!tooCloseToPlanet) {
                    val speedX = (36f + sectorAtY * 14f) * (if (random.nextBoolean()) 1f else -1f)
                    val verts = List(7) { 0.78f + random.nextFloat() * 0.36f }
                    asteroids.add(
                        Asteroid(
                            id = nextId++,
                            x = ax,
                            y = ay,
                            vx = speedX.coerceIn(-130f, 130f),
                            vy = 0f,
                            radius = 24f + random.nextFloat() * 14f,
                            rotation = random.nextFloat() * 6.28f,
                            rotSpeed = (-1.6f + random.nextFloat() * 3.2f),
                            vertices = verts
                        )
                    )
                }
            }

            lastPlanet = planet
            highestSpawnedY = newY
        }
    }

    private fun spawnBurst(
        particles: MutableList<Particle>,
        x: Float,
        y: Float,
        count: Int,
        baseSpeed: Float,
        color: Color
    ) {
        repeat(count) {
            val angle = random.nextFloat() * 2f * PI.toFloat()
            val speed = baseSpeed * (0.4f + random.nextFloat() * 0.9f)
            val life = 0.25f + random.nextFloat() * 0.45f
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    life = life,
                    maxLife = life,
                    size = 3.5f + random.nextFloat() * 5.5f,
                    color = color
                )
            )
        }
    }

    private fun sectorTitle(sector: Int): String = when (sector) {
        1 -> "ION DRIFT"
        2 -> "NEBULA BELT"
        3 -> "PULSAR CORE"
        4 -> "CRIMSON VOID"
        5 -> "SINGULARITY RIFT"
        else -> "DEEP AETHER"
    }
}
