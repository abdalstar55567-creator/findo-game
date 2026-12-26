package com.abdalstar.findit

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.input.GestureDetector
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.FitViewport
import kotlin.math.cos
import kotlin.math.sin

interface GameEventListener {
    fun onLevelCompleted(levelId: Int, breakdown: ScoreBreakdown)
    fun onExitRequested()
}

/**
 * Playable Findo hidden-object scene.
 *
 * Features:
 * - True 16:9 undistorted artwork (1920x1080) with Linear filtering.
 * - Responsive fixed Landscape (1920x1080 HUD) and Portrait (1080x1920 HUD) layouts.
 * - Bottom thumbnail icon tray (1x10 in landscape, 2x5 in portrait) instead of text words.
 * - Cartoon HUD, animated stars, floating +100/-10/-50 popups, and confetti celebrations.
 */
class FindItGame(
    private val levelId: Int = 1,
    private val listener: GameEventListener? = null
) : ApplicationAdapter() {

    private data class Target(
        val id: String,
        val x: Float,
        val y: Float,
        val radius: Float = 66f,
        var found: Boolean = false,
        var foundAnim: Float = 0f,
        var tilePulse: Float = 0f,
        var iconTexture: Texture? = null
    )

    private data class ScorePopup(
        val text: String,
        val x: Float,
        val y: Float,
        val bgColor: Color,
        val lipColor: Color,
        val textColor: Color,
        val isPenalty: Boolean,
        val isHudSpace: Boolean,
        var age: Float = 0f,
        val duration: Float = 1.05f
    )

    private data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val size: Float,
        var rotation: Float,
        val rotSpeed: Float,
        val color: Color,
        val isStar: Boolean,
        val isHudSpace: Boolean,
        val gravity: Float = 380f,
        var age: Float = 0f,
        val duration: Float = 0.9f
    )

    private data class TapRipple(
        val x: Float,
        val y: Float,
        var age: Float = 0f,
        val duration: Float = 0.45f
    )

    private companion object {
        const val WORLD_W = 1920f
        const val WORLD_H = 1080f
    }

    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var glyphLayout: GlyphLayout
    private lateinit var scene: Texture
    private lateinit var camera: OrthographicCamera
    private lateinit var hudCamera: OrthographicCamera
    private lateinit var hudViewport: FitViewport

    private val targets = mutableListOf<Target>()
    private val iconRects = mutableListOf<Rectangle>()
    private val popups = mutableListOf<ScorePopup>()
    private val particles = mutableListOf<Particle>()
    private val ripples = mutableListOf<TapRipple>()

    // Dynamic layout state (updates on create & resize for Landscape / Portrait)
    private var isPortrait = false
    private var hudW = 1920f
    private var hudH = 1080f
    private var trayH = 124f
    private var hudBarMinY = 972f

    // Actual screen-pixel viewport for the distortion-free scene above the thumbnail tray
    private var sceneVpX = 0
    private var sceneVpY = 0
    private var sceneVpW = 1920
    private var sceneVpH = 956
    private var minZoom = 0.42f
    private var maxZoom = 1.0f

    // Shared HUD bounds for drawing and hit testing
    private val scorePillRect = Rectangle()
    private val starsPillRect = Rectangle()
    private val foundPillRect = Rectangle()
    private val mistakePillRect = Rectangle()
    private val hintBtnRect = Rectangle()
    private val exitBtnRect = Rectangle()

    private var score = 0
    private var mistakes = 0
    private var hintsUsed = 0
    private var appliedMistakePenalty = 0
    private var appliedHintPenalty = 0
    private var lastProjectedStars = ScoringSystem.MAX_STARS
    private var starChangeAnim = 0f
    private var scorePulseAnim = 0f
    private var scorePenaltyAnim = 0f
    private var hintBtnAnim = 0f
    private var completed = false
    private var celebrateTime = 0f
    private var elapsedTime = 0f

    private var hintTarget: Target? = null
    private var hintSeconds = 0f
    private var zoomStart = 1f

    // Cartoon color palette
    private val outlineDark = Color(0.08f, 0.14f, 0.25f, 1f)
    private val goldTop = Color(1f, 0.89f, 0.24f, 1f)
    private val goldDeep = Color(0.95f, 0.62f, 0.08f, 1f)
    private val goldOutline = Color(0.32f, 0.18f, 0.04f, 1f)
    private val starEmptyFill = Color(0.20f, 0.30f, 0.45f, 1f)
    private val starEmptyLip = Color(0.13f, 0.20f, 0.32f, 1f)
    private val creamFill = Color(1f, 0.97f, 0.89f, 1f)
    private val creamLip = Color(0.86f, 0.77f, 0.60f, 1f)
    private val navyPill = Color(0.09f, 0.20f, 0.36f, 0.95f)
    private val navyPillLip = Color(0.05f, 0.11f, 0.21f, 0.95f)
    private val greenBright = Color(0.20f, 0.88f, 0.46f, 1f)
    private val coralBright = Color(1f, 0.34f, 0.38f, 1f)
    private val coralLip = Color(0.68f, 0.14f, 0.18f, 1f)
    private val purpleBright = Color(0.62f, 0.38f, 0.96f, 1f)
    private val purpleLip = Color(0.36f, 0.16f, 0.64f, 1f)
    private val confettiPalette = listOf(
        Color(1f, 0.86f, 0.22f, 1f),
        Color(0.24f, 0.90f, 0.52f, 1f),
        Color(0.30f, 0.72f, 1f, 1f),
        Color(1f, 0.42f, 0.62f, 1f),
        Color(0.72f, 0.46f, 1f, 1f),
        Color(1f, 0.58f, 0.20f, 1f)
    )

    override fun create() {
        try {
            camera = OrthographicCamera()
            hudCamera = OrthographicCamera()
            batch = SpriteBatch()
            shapes = ShapeRenderer()
            font = BitmapFont().apply {
                data.setScale(2.1f)
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            }
            glyphLayout = GlyphLayout()

            // Enable smooth Linear filtering for sharper zoom & clearer details.
            scene = Texture(Gdx.files.internal("amusement_park.png")).apply {
                setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            }

            createTargets()
            configureLayout(Gdx.graphics.width, Gdx.graphics.height, resetCamera = true)

            val gestures = GestureDetector(object : GestureDetector.GestureAdapter() {
                override fun touchDown(x: Float, y: Float, pointer: Int, button: Int): Boolean {
                    zoomStart = camera.zoom
                    return false
                }

                override fun tap(x: Float, y: Float, count: Int, button: Int): Boolean {
                    handleTap(x, y)
                    return true
                }

                override fun pan(x: Float, y: Float, deltaX: Float, deltaY: Float): Boolean {
                    if (completed || sceneVpW <= 0 || sceneVpH <= 0) return true
                    val worldDx = -deltaX * (camera.viewportWidth * camera.zoom / sceneVpW.toFloat())
                    val worldDy = deltaY * (camera.viewportHeight * camera.zoom / sceneVpH.toFloat())
                    camera.position.add(worldDx, worldDy, 0f)
                    clampCamera()
                    camera.update()
                    return true
                }

                override fun zoom(initialDistance: Float, distance: Float): Boolean {
                    if (completed) return true
                    if (initialDistance > 0f) {
                        camera.zoom = (zoomStart * initialDistance / distance).coerceIn(minZoom, maxZoom)
                        clampCamera()
                        camera.update()
                    }
                    return true
                }

                override fun pinchStop() {
                    zoomStart = camera.zoom
                }
            })
            Gdx.input.inputProcessor = InputMultiplexer(gestures)
        } catch (error: Throwable) {
            Gdx.app.error("Findo", "Game initialization failed", error)
            throw error
        }
    }

    private fun configureLayout(width: Int, height: Int, resetCamera: Boolean) {
        if (width <= 0 || height <= 0) return
        isPortrait = height > width
        if (isPortrait) {
            hudW = 1080f
            hudH = 1920f
            trayH = 290f
            hudBarMinY = 1790f

            scorePillRect.set(16f, 1808f, 226f, 76f)
            starsPillRect.set(254f, 1808f, 182f, 76f)
            foundPillRect.set(448f, 1808f, 154f, 76f)
            mistakePillRect.set(16f, 1718f, 136f, 66f)
            hintBtnRect.set(622f, 1718f, 250f, 76f)
            exitBtnRect.set(884f, 1718f, 180f, 76f)
        } else {
            hudW = 1920f
            hudH = 1080f
            trayH = 124f
            hudBarMinY = 978f

            scorePillRect.set(22f, 990f, 286f, 70f)
            starsPillRect.set(324f, 990f, 218f, 70f)
            foundPillRect.set(558f, 990f, 176f, 70f)
            mistakePillRect.set(750f, 990f, 132f, 70f)
            hintBtnRect.set(1296f, 990f, 250f, 70f)
            exitBtnRect.set(1562f, 990f, 186f, 70f)
        }

        hudViewport = FitViewport(hudW, hudH, hudCamera)
        hudViewport.update(width, height, true)
        hudCamera.position.set(hudW * 0.5f, hudH * 0.5f, 0f)
        hudCamera.update()

        // Reserve the bottom thumbnail tray completely outside the scene viewport!
        val trayFrac = trayH / hudH
        val trayPx = (hudViewport.screenHeight * trayFrac).toInt()
        sceneVpX = hudViewport.screenX
        sceneVpY = hudViewport.screenY + trayPx
        sceneVpW = hudViewport.screenWidth.coerceAtLeast(1)
        sceneVpH = (hudViewport.screenHeight - trayPx).coerceAtLeast(1)

        val sceneAspect = sceneVpW.toFloat() / sceneVpH.toFloat()
        if (isPortrait) {
            // Fill vertical height with crisp park artwork; swipe left/right to explore full width.
            camera.viewportHeight = WORLD_H
            camera.viewportWidth = WORLD_H * sceneAspect
            minZoom = 0.42f
            maxZoom = (WORLD_W / camera.viewportWidth).coerceAtLeast(1.0f)
        } else {
            // Fill full width edge-to-edge with zero distortion; all 10 targets stay visible at start.
            camera.viewportWidth = WORLD_W
            camera.viewportHeight = WORLD_W / sceneAspect
            minZoom = 0.42f
            maxZoom = 1.0f
        }

        if (resetCamera) {
            camera.zoom = 1f
            camera.position.set(WORLD_W * 0.5f, WORLD_H * 0.5f, 0f)
            zoomStart = 1f
        } else {
            camera.zoom = camera.zoom.coerceIn(minZoom, maxZoom)
        }
        clampCamera()
        camera.update()

        layoutIconTiles()
    }

    private fun layoutIconTiles() {
        iconRects.clear()
        val count = targets.size
        if (count == 0) return

        if (isPortrait) {
            val cols = 5
            val rows = 2
            val padX = 18f
            val gapX = 14f
            val padY = 18f
            val gapY = 14f
            val tileW = (hudW - padX * 2f - gapX * (cols - 1)) / cols
            val tileH = (trayH - padY * 2f - gapY * (rows - 1)) / rows
            for (i in 0 until count) {
                val col = i % cols
                val row = 1 - (i / cols) // Top row shows first 5 targets, bottom row shows next 5
                val x = padX + col * (tileW + gapX)
                val y = padY + row * (tileH + gapY)
                iconRects += Rectangle(x, y, tileW, tileH)
            }
        } else {
            val cols = count
            val padX = 18f
            val gapX = 12f
            val padY = 12f
            val tileW = (hudW - padX * 2f - gapX * (cols - 1)) / cols
            val tileH = trayH - padY * 2f
            for (i in 0 until cols) {
                val x = padX + i * (tileW + gapX)
                iconRects += Rectangle(x, padY, tileW, tileH)
            }
        }
    }

    /** Safely resets the current level from either the GL thread or Android UI thread. */
    fun restartLevel() {
        val app = Gdx.app ?: return
        app.postRunnable {
            score = 0
            mistakes = 0
            hintsUsed = 0
            appliedMistakePenalty = 0
            appliedHintPenalty = 0
            lastProjectedStars = ScoringSystem.MAX_STARS
            starChangeAnim = 0f
            scorePulseAnim = 0f
            scorePenaltyAnim = 0f
            hintBtnAnim = 0f
            completed = false
            celebrateTime = 0f
            hintTarget = null
            hintSeconds = 0f
            popups.clear()
            particles.clear()
            ripples.clear()
            targets.forEach {
                it.found = false
                it.foundAnim = 0f
                it.tilePulse = 0f
            }
            camera.zoom = 1f
            camera.position.set(WORLD_W * 0.5f, WORLD_H * 0.5f, 0f)
            clampCamera()
            camera.update()
            zoomStart = 1f
        }
    }

    private fun createTargets() {
        disposeTargetIcons()
        targets.clear()
        // Pixel-calibrated coordinates on the 1920x1080 amusement_park.png artwork (bottom-up Y).
        targets += Target("lamp", 132f, 845f, 76f)
        targets += Target("balloons", 412f, 688f, 88f)
        targets += Target("ferris_star", 805f, 795f, 70f)
        targets += Target("castle", 1265f, 810f, 98f)
        targets += Target("popcorn", 1185f, 505f, 90f)
        targets += Target("carousel_horse", 1550f, 488f, 84f)
        targets += Target("duck", 365f, 186f, 68f)
        targets += Target("bench", 990f, 286f, 104f)
        targets += Target("ball", 1564f, 152f, 74f)
        targets += Target("fire_hydrant", 1796f, 176f, 74f)

        targets.forEach { target ->
            val path = "icons/level1/${target.id}.png"
            if (Gdx.files.internal(path).exists()) {
                target.iconTexture = Texture(Gdx.files.internal(path)).apply {
                    setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                }
            }
        }
    }

    private fun handleTap(screenX: Float, screenY: Float) {
        if (completed) {
            listener?.onExitRequested()
            return
        }
        val hudPoint = hudViewport.unproject(Vector2(screenX, screenY))

        // Tapping a bottom thumbnail icon gives a gentle pulse with zero penalty.
        if (hudPoint.y < trayH) {
            iconRects.forEachIndexed { index, rect ->
                if (rect.contains(hudPoint.x, hudPoint.y) && index < targets.size) {
                    targets[index].tilePulse = 0.4f
                }
            }
            return
        }

        // Top floating HUD buttons (exact hitboxes, never counted as mistakes).
        if (exitBtnRect.contains(hudPoint.x, hudPoint.y)) {
            listener?.onExitRequested()
            return
        }
        if (hintBtnRect.contains(hudPoint.x, hudPoint.y)) {
            showHint()
            return
        }
        if (hudPoint.y >= hudBarMinY) return
        if (isPortrait && mistakePillRect.contains(hudPoint.x, hudPoint.y)) return

        // Convert tap directly into true 1920x1080 artwork space using the scene viewport.
        val wp3 = camera.unproject(
            Vector3(screenX, screenY, 0f),
            sceneVpX.toFloat(),
            sceneVpY.toFloat(),
            sceneVpW.toFloat(),
            sceneVpH.toFloat()
        )
        val worldX = wp3.x
        val worldY = wp3.y

        val target = targets.firstOrNull { !it.found && Vector2.dst(worldX, worldY, it.x, it.y) <= it.radius }
        if (target != null) {
            target.found = true
            target.foundAnim = 0.001f
            target.tilePulse = 0.5f
            score += ScoringSystem.TARGET_POINTS
            scorePulseAnim = 0.42f
            spawnPopup(
                text = "+${ScoringSystem.TARGET_POINTS}",
                x = target.x,
                y = target.y + 48f,
                bgColor = goldTop,
                lipColor = goldDeep,
                textColor = goldOutline,
                isPenalty = false,
                isHudSpace = false,
                duration = 1.15f
            )
            spawnStarBurst(target.x, target.y, isHudSpace = false, count = 14)
            if (hintTarget == target) {
                hintTarget = null
                hintSeconds = 0f
            }
            if (targets.all { it.found }) finishLevel()
        } else {
            mistakes++
            val (nextScore, deducted) = ScoringSystem.applyPenalty(score, ScoringSystem.MISTAKE_PENALTY)
            score = nextScore
            appliedMistakePenalty += deducted
            scorePenaltyAnim = 0.36f
            checkProjectedStarChange()
            ripples += TapRipple(worldX, worldY)
            spawnPopup(
                text = "-${ScoringSystem.MISTAKE_PENALTY}",
                x = worldX,
                y = worldY + 34f,
                bgColor = coralBright,
                lipColor = coralLip,
                textColor = Color.WHITE,
                isPenalty = true,
                isHudSpace = false,
                duration = 0.9f
            )
        }
    }

    private fun showHint() {
        val next = targets.firstOrNull { !it.found } ?: return
        hintsUsed++
        val (nextScore, deducted) = ScoringSystem.applyPenalty(score, ScoringSystem.HINT_PENALTY)
        score = nextScore
        appliedHintPenalty += deducted
        scorePenaltyAnim = 0.42f
        hintBtnAnim = 0.32f
        checkProjectedStarChange()

        hintTarget = next
        hintSeconds = 3.0f
        next.tilePulse = 0.6f
        camera.position.set(next.x, next.y, 0f)
        camera.zoom = (if (isPortrait) 0.72f else 0.75f).coerceIn(minZoom, maxZoom)
        clampCamera()
        camera.update()

        spawnPopup(
            text = "-${ScoringSystem.HINT_PENALTY}",
            x = hintBtnRect.x + hintBtnRect.width * 0.5f,
            y = hintBtnRect.y - 42f,
            bgColor = purpleBright,
            lipColor = purpleLip,
            textColor = Color.WHITE,
            isPenalty = true,
            isHudSpace = true,
            duration = 1.15f
        )
    }

    private fun checkProjectedStarChange() {
        val currentProjected = ScoringSystem.projectedStars(mistakes, hintsUsed, targets.size)
        if (currentProjected != lastProjectedStars) {
            lastProjectedStars = currentProjected
            starChangeAnim = 0.55f
        }
    }

    private fun finishLevel() {
        if (completed) return
        completed = true
        celebrateTime = 0f
        val breakdown = ScoringSystem.calculateBreakdown(
            foundCount = targets.count { it.found },
            totalTargets = targets.size,
            mistakes = mistakes,
            hintsUsed = hintsUsed,
            appliedMistakePenalty = appliedMistakePenalty,
            appliedHintPenalty = appliedHintPenalty
        )
        score = breakdown.finalScore
        scorePulseAnim = 0.7f
        lastProjectedStars = breakdown.stars
        starChangeAnim = 0.8f

        spawnConfettiBurst(64)
        camera.zoom = 1f
        camera.position.set(WORLD_W * 0.5f, WORLD_H * 0.5f, 0f)
        clampCamera()
        camera.update()

        listener?.onLevelCompleted(levelId, breakdown)
    }

    private fun spawnPopup(
        text: String,
        x: Float,
        y: Float,
        bgColor: Color,
        lipColor: Color,
        textColor: Color,
        isPenalty: Boolean,
        isHudSpace: Boolean,
        duration: Float
    ) {
        val maxX = if (isHudSpace) hudW - 90f else WORLD_W - 90f
        val maxY = if (isHudSpace) hudH - 90f else WORLD_H - 90f
        popups += ScorePopup(
            text = text,
            x = x.coerceIn(90f, maxX),
            y = y.coerceIn(90f, maxY),
            bgColor = bgColor,
            lipColor = lipColor,
            textColor = textColor,
            isPenalty = isPenalty,
            isHudSpace = isHudSpace,
            duration = duration
        )
    }

    private fun spawnStarBurst(x: Float, y: Float, isHudSpace: Boolean, count: Int) {
        for (i in 0 until count) {
            val angle = (MathUtils.PI2 * i / count) + MathUtils.random(-0.2f, 0.2f)
            val speed = MathUtils.random(130f, 340f)
            val color = confettiPalette[i % confettiPalette.size]
            particles += Particle(
                x = x,
                y = y,
                vx = cos(angle) * speed,
                vy = sin(angle) * speed + 90f,
                size = MathUtils.random(12f, 22f),
                rotation = MathUtils.random(0f, 360f),
                rotSpeed = MathUtils.random(-300f, 300f),
                color = if (i % 2 == 0) goldTop else color,
                isStar = i % 3 != 2,
                isHudSpace = isHudSpace,
                gravity = 360f,
                duration = MathUtils.random(0.65f, 1.05f)
            )
        }
    }

    private fun spawnConfettiBurst(count: Int) {
        for (i in 0 until count) {
            val startX = MathUtils.random(hudW * 0.06f, hudW * 0.94f)
            val startY = MathUtils.random(hudH * 0.72f, hudH * 1.05f)
            particles += Particle(
                x = startX,
                y = startY,
                vx = MathUtils.random(-180f, 180f),
                vy = MathUtils.random(-80f, 220f),
                size = MathUtils.random(10f, 20f),
                rotation = MathUtils.random(0f, 360f),
                rotSpeed = MathUtils.random(-360f, 360f),
                color = confettiPalette[i % confettiPalette.size],
                isStar = i % 3 == 0,
                isHudSpace = true,
                gravity = 240f,
                duration = MathUtils.random(1.8f, 3.2f)
            )
        }
    }

    private fun clampCamera() {
        val halfW = camera.viewportWidth * 0.5f * camera.zoom
        val halfH = camera.viewportHeight * 0.5f * camera.zoom
        camera.position.x = if (halfW * 2f >= WORLD_W) WORLD_W * 0.5f else camera.position.x.coerceIn(halfW, WORLD_W - halfW)
        camera.position.y = if (halfH * 2f >= WORLD_H) WORLD_H * 0.5f else camera.position.y.coerceIn(halfH, WORLD_H - halfH)
    }

    private fun updateAnimations(delta: Float) {
        elapsedTime += delta
        if (hintSeconds > 0f) {
            hintSeconds -= delta
            if (hintSeconds <= 0f) hintTarget = null
        }
        if (scorePulseAnim > 0f) scorePulseAnim = (scorePulseAnim - delta).coerceAtLeast(0f)
        if (scorePenaltyAnim > 0f) scorePenaltyAnim = (scorePenaltyAnim - delta).coerceAtLeast(0f)
        if (starChangeAnim > 0f) starChangeAnim = (starChangeAnim - delta).coerceAtLeast(0f)
        if (hintBtnAnim > 0f) hintBtnAnim = (hintBtnAnim - delta).coerceAtLeast(0f)

        targets.forEach { target ->
            if (target.found && target.foundAnim < 1f) {
                target.foundAnim = (target.foundAnim + delta * 2.4f).coerceAtMost(1f)
            }
            if (target.tilePulse > 0f) {
                target.tilePulse = (target.tilePulse - delta).coerceAtLeast(0f)
            }
        }

        val popupIter = popups.iterator()
        while (popupIter.hasNext()) {
            val p = popupIter.next()
            p.age += delta
            if (p.age >= p.duration) popupIter.remove()
        }

        val particleIter = particles.iterator()
        while (particleIter.hasNext()) {
            val pt = particleIter.next()
            pt.age += delta
            pt.vy -= pt.gravity * delta
            pt.x += pt.vx * delta
            pt.y += pt.vy * delta
            pt.rotation += pt.rotSpeed * delta
            if (pt.age >= pt.duration) particleIter.remove()
        }

        val rippleIter = ripples.iterator()
        while (rippleIter.hasNext()) {
            val r = rippleIter.next()
            r.age += delta
            if (r.age >= r.duration) rippleIter.remove()
        }

        if (completed) {
            celebrateTime += delta
            if (particles.size < 22 && MathUtils.random() < delta * 8f) {
                spawnConfettiBurst(8)
            }
        }
    }

    override fun render() {
        val delta = Gdx.graphics.deltaTime.coerceAtMost(0.05f)
        updateAnimations(delta)

        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST)
        Gdx.gl.glViewport(0, 0, Gdx.graphics.width, Gdx.graphics.height)
        Gdx.gl.glClearColor(0.035f, 0.075f, 0.13f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        // 1) Distortion-free scene layer clipped cleanly above the bottom icon tray.
        Gdx.gl.glViewport(sceneVpX, sceneVpY, sceneVpW, sceneVpH)
        Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST)
        Gdx.gl.glScissor(sceneVpX, sceneVpY, sceneVpW, sceneVpH)

        camera.update()
        batch.projectionMatrix = camera.combined
        batch.begin()
        batch.draw(scene, 0f, 0f, WORLD_W, WORLD_H)
        batch.end()

        enableBlend()
        shapes.projectionMatrix = camera.combined
        renderFoundMarkersAndHint()
        renderWrongTapRipples()
        renderParticles(isHudSpace = false)
        renderPopups(isHudSpace = false)

        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST)

        // 2) Fixed HUD & Thumbnail Icon Tray layer (independent of zoom and pan).
        hudViewport.apply()
        hudCamera.update()
        batch.projectionMatrix = hudCamera.combined
        shapes.projectionMatrix = hudCamera.combined

        enableBlend()
        renderBottomIconTray()
        renderTopCartoonHud()
        if (completed) {
            renderCompletionSunburst()
        }
        renderPopups(isHudSpace = true)
        renderParticles(isHudSpace = true)
    }

    private fun renderFoundMarkersAndHint() {
        shapes.begin(ShapeRenderer.ShapeType.Line)
        targets.filter { it.found }.forEach { target ->
            val scale = if (target.foundAnim < 1f) bounceScale(target.foundAnim) else 1f
            val r = target.radius * scale
            shapes.color = Color(0.04f, 0.25f, 0.12f, 0.9f)
            for (offset in 0..2) {
                shapes.circle(target.x, target.y, r + 9f + offset * 1.8f, 48)
            }
            // Thick bright green circular marker (never a triangle).
            shapes.color = Color(0.16f, 1f, 0.44f, 1f)
            for (offset in 0..4) {
                shapes.circle(target.x, target.y, r + offset * 2.1f, 48)
            }
        }
        hintTarget?.let { target ->
            val pulse = 1f + sin(elapsedTime * 7f) * 0.08f
            shapes.color = Color(1f, 0.88f, 0.18f, 0.95f)
            for (offset in 0..3) {
                shapes.circle(target.x, target.y, (target.radius + 14f) * pulse + offset * 2.5f, 48)
            }
        }
        shapes.end()

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        targets.filter { it.found }.forEach { target ->
            val r = target.radius + 12f
            val twinkle = 0.7f + 0.3f * sin(elapsedTime * 4.5f + target.x * 0.05f)
            drawCartoonStar(target.x + r * 0.72f, target.y + r * 0.72f, 11f * twinkle, goldTop, goldOutline, outlineScale = 1.28f)
        }
        shapes.end()
    }

    private fun renderWrongTapRipples() {
        if (ripples.isEmpty()) return
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        ripples.forEach { ripple ->
            val p = (ripple.age / ripple.duration).coerceIn(0f, 1f)
            val alpha = 1f - p
            val size = 18f + p * 34f
            val thickness = 7f * (1f - p * 0.4f)
            shapes.color = Color(0.12f, 0.02f, 0.04f, alpha * 0.75f)
            drawCross(ripple.x, ripple.y, size + 3f, thickness + 5f)
            shapes.color = Color(1f, 0.30f, 0.36f, alpha)
            drawCross(ripple.x, ripple.y, size, thickness)
        }
        shapes.end()
    }

    private fun renderBottomIconTray() {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        // Rich dark-navy comic bar backdrop with golden top accent border
        shapes.color = Color(0.04f, 0.10f, 0.20f, 0.98f)
        shapes.rect(0f, 0f, hudW, trayH)
        shapes.color = Color(1f, 0.80f, 0.22f, 1f)
        shapes.rect(0f, trayH - 4f, hudW, 4f)

        targets.forEachIndexed { index, target ->
            val rect = iconRects.getOrNull(index) ?: return@forEachIndexed
            val isHinted = hintTarget == target
            val pulseScale = if (target.tilePulse > 0f) {
                1f + sin((target.tilePulse / 0.5f).coerceIn(0f, 1f) * MathUtils.PI) * 0.10f
            } else if (isHinted) {
                1f + sin(elapsedTime * 7f) * 0.045f
            } else {
                1f
            }
            val cx = rect.x + rect.width * 0.5f
            val cy = rect.y + rect.height * 0.5f
            val w = rect.width * pulseScale
            val h = rect.height * pulseScale
            val fill = when {
                target.found -> Color(0.84f, 0.96f, 0.88f, 1f)
                isHinted -> Color(1f, 0.95f, 0.65f, 1f)
                else -> creamFill
            }
            val lip = when {
                target.found -> Color(0.45f, 0.78f, 0.58f, 1f)
                isHinted -> Color(0.92f, 0.68f, 0.12f, 1f)
                else -> creamLip
            }
            val border = when {
                target.found -> greenBright
                isHinted -> goldTop
                else -> Color(0.28f, 0.44f, 0.68f, 1f)
            }
            drawCartoonPill(
                x = cx - w * 0.5f,
                y = cy - h * 0.5f + 2f,
                w = w,
                h = h - 4f,
                r = 18f,
                fill = fill,
                lip = lip,
                outline = border,
                highlightAlpha = 0.28f,
                lipOffset = 4f,
                borderThickness = 3f
            )
        }
        shapes.end()

        // Draw isolated thumbnail icons centered inside each rounded tile
        batch.begin()
        targets.forEachIndexed { index, target ->
            val rect = iconRects.getOrNull(index) ?: return@forEachIndexed
            val tex = target.iconTexture ?: return@forEachIndexed
            val pulseScale = if (target.tilePulse > 0f) {
                1f + sin((target.tilePulse / 0.5f).coerceIn(0f, 1f) * MathUtils.PI) * 0.10f
            } else {
                1f
            }
            val maxIconSize = minOf(rect.width, rect.height) * 0.84f * pulseScale
            val cx = rect.x + rect.width * 0.5f
            val cy = rect.y + rect.height * 0.5f + 2f
            batch.setColor(1f, 1f, 1f, if (target.found) 0.48f else 1f)
            batch.draw(tex, cx - maxIconSize * 0.5f, cy - maxIconSize * 0.5f, maxIconSize, maxIconSize)
        }
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()

        // Draw crisp cartoon green checkmark badges on top of found thumbnail tiles
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        targets.forEachIndexed { index, target ->
            if (!target.found) return@forEachIndexed
            val rect = iconRects.getOrNull(index) ?: return@forEachIndexed
            val badgeR = minOf(rect.width, rect.height) * 0.20f
            val bx = rect.x + rect.width - badgeR * 0.8f
            val by = rect.y + rect.height - badgeR * 0.72f
            shapes.color = outlineDark
            shapes.circle(bx, by, badgeR + 3f, 20)
            shapes.color = greenBright
            shapes.circle(bx, by, badgeR, 20)
            shapes.color = Color.WHITE
            drawCheckmark(bx, by - 1f, badgeR * 0.55f, (badgeR * 0.28f).coerceAtLeast(3f))
        }
        shapes.end()
    }

    private fun renderTopCartoonHud() {
        val found = targets.count { it.found }
        val projected = ScoringSystem.projectedStars(mistakes, hintsUsed, targets.size)
        val starRadiusBase = if (isPortrait) 19f else 22f
        val starSpacing = if (isPortrait) 48f else 56f

        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // 1) Score Pill
        val scoreShakeX = if (scorePenaltyAnim > 0f) sin(elapsedTime * 62f) * (scorePenaltyAnim / 0.4f) * 9f else 0f
        val scoreScale = if (scorePulseAnim > 0f) 1f + sin((scorePulseAnim / 0.42f).coerceIn(0f, 1f) * MathUtils.PI) * 0.14f else 1f
        val scoreBg = if (scorePenaltyAnim > 0f) Color(0.55f, 0.12f, 0.18f, 0.96f) else navyPill
        val scoreBorder = when {
            scorePenaltyAnim > 0f -> coralBright
            scorePulseAnim > 0f -> goldTop
            else -> Color(1f, 0.80f, 0.22f, 1f)
        }
        drawScaledPill(scorePillRect, scoreScale, scoreShakeX, scoreBg, navyPillLip, scoreBorder)
        drawCartoonStar(
            cx = scorePillRect.x + (if (isPortrait) 40f else 46f) + scoreShakeX,
            cy = scorePillRect.y + scorePillRect.height * 0.5f + 1f,
            outerRadius = (if (isPortrait) 20f else 23f) * scoreScale,
            fill = goldTop,
            outline = goldOutline,
            outlineScale = 1.24f
        )

        // 2) Live 3 Cartoon Stars Bar
        drawCartoonPill(
            starsPillRect.x, starsPillRect.y, starsPillRect.width, starsPillRect.height,
            26f, navyPill, navyPillLip, Color(0.32f, 0.56f, 0.86f, 1f), highlightAlpha = 0.14f
        )
        val starAnimScale = if (starChangeAnim > 0f) 1f + sin((starChangeAnim / 0.55f).coerceIn(0f, 1f) * MathUtils.PI) * 0.22f else 1f
        for (i in 0 until ScoringSystem.MAX_STARS) {
            val isCenter = i == 1
            val cx = starsPillRect.x + starsPillRect.width * 0.5f + (i - 1) * starSpacing
            val cy = starsPillRect.y + starsPillRect.height * 0.5f + if (isCenter) 4f else -1f
            val radius = (if (isCenter) starRadiusBase + 4f else starRadiusBase) * (if (i == projected) starAnimScale else 1f)
            val earned = i < projected
            drawCartoonStar(
                cx = cx,
                cy = cy,
                outerRadius = radius,
                fill = if (earned) goldTop else starEmptyFill,
                outline = if (earned) goldOutline else outlineDark,
                innerFill = if (earned) goldDeep else starEmptyLip,
                outlineScale = 1.25f,
                glossy = earned
            )
        }

        // 3) Found Counter Pill
        drawCartoonPill(
            foundPillRect.x, foundPillRect.y, foundPillRect.width, foundPillRect.height,
            26f, navyPill, navyPillLip, greenBright, highlightAlpha = 0.12f
        )
        val fIconR = if (isPortrait) 17f else 20f
        val fIconX = foundPillRect.x + (if (isPortrait) 34f else 40f)
        val fIconY = foundPillRect.y + foundPillRect.height * 0.5f + 1f
        shapes.color = outlineDark
        shapes.circle(fIconX, fIconY, fIconR + 3f, 24)
        shapes.color = greenBright
        shapes.circle(fIconX, fIconY, fIconR, 24)
        shapes.color = Color.WHITE
        drawCheckmark(fIconX, fIconY - 1f, fIconR * 0.55f, 4.5f)

        // 4) Mistakes Counter Pill (always shown in landscape; shown when > 0 in portrait for cleaner view)
        if (!isPortrait || mistakes > 0) {
            drawCartoonPill(
                mistakePillRect.x, mistakePillRect.y, mistakePillRect.width, mistakePillRect.height,
                24f, navyPill, navyPillLip, if (mistakes > 0) coralBright else Color(0.36f, 0.48f, 0.64f, 1f), highlightAlpha = 0.12f
            )
            val mIconR = if (isPortrait) 16f else 19f
            val mIconX = mistakePillRect.x + (if (isPortrait) 34f else 38f)
            val mIconY = mistakePillRect.y + mistakePillRect.height * 0.5f + 1f
            shapes.color = outlineDark
            shapes.circle(mIconX, mIconY, mIconR + 3f, 24)
            shapes.color = if (mistakes > 0) coralBright else Color(0.36f, 0.48f, 0.64f, 1f)
            shapes.circle(mIconX, mIconY, mIconR, 24)
            shapes.color = Color.WHITE
            drawCross(mIconX, mIconY, mIconR * 0.45f, 4.2f)
        }

        // 5) HINT (-50) Button
        val hintPress = if (hintBtnAnim > 0f) sin((hintBtnAnim / 0.32f).coerceIn(0f, 1f) * MathUtils.PI) * 5f else 0f
        drawCartoonPill(
            hintBtnRect.x, hintBtnRect.y - hintPress, hintBtnRect.width, hintBtnRect.height,
            24f, Color(1f, 0.78f, 0.16f, 1f), Color(0.76f, 0.45f, 0.04f, 1f), outlineDark, highlightAlpha = 0.28f
        )
        drawLightbulbIcon(hintBtnRect.x + 42f, hintBtnRect.y + hintBtnRect.height * 0.5f - hintPress)

        // 6) EXIT Button
        drawCartoonPill(
            exitBtnRect.x, exitBtnRect.y, exitBtnRect.width, exitBtnRect.height,
            24f, coralBright, coralLip, outlineDark, highlightAlpha = 0.22f
        )
        val exitIconX = exitBtnRect.x + (if (isPortrait) 38f else 42f)
        val exitIconY = exitBtnRect.y + exitBtnRect.height * 0.5f + 1f
        shapes.color = outlineDark
        drawCross(exitIconX, exitIconY, 11f, 7.5f)
        shapes.color = Color.WHITE
        drawCross(exitIconX, exitIconY, 10f, 4.2f)
        shapes.end()

        batch.begin()
        drawOutlinedText(
            text = "$score",
            centerX = scorePillRect.x + scorePillRect.width * 0.60f + scoreShakeX,
            centerY = scorePillRect.y + scorePillRect.height * 0.52f,
            scale = (if (isPortrait) 2.25f else 2.55f) * scoreScale,
            fill = if (scorePenaltyAnim > 0f) Color(1f, 0.85f, 0.85f, 1f) else goldTop,
            outline = outlineDark
        )
        drawOutlinedText(
            text = "$found/${targets.size}",
            centerX = foundPillRect.x + foundPillRect.width * 0.63f,
            centerY = foundPillRect.y + foundPillRect.height * 0.52f,
            scale = if (isPortrait) 1.9f else 2.15f,
            fill = Color.WHITE,
            outline = outlineDark
        )
        if (!isPortrait || mistakes > 0) {
            drawOutlinedText(
                text = "$mistakes",
                centerX = mistakePillRect.x + mistakePillRect.width * 0.67f,
                centerY = mistakePillRect.y + mistakePillRect.height * 0.52f,
                scale = if (isPortrait) 1.95f else 2.15f,
                fill = if (mistakes > 0) Color(1f, 0.72f, 0.74f, 1f) else Color.WHITE,
                outline = outlineDark
            )
        }
        drawOutlinedText(
            text = "HINT -${ScoringSystem.HINT_PENALTY}",
            centerX = hintBtnRect.x + hintBtnRect.width * 0.61f,
            centerY = hintBtnRect.y + hintBtnRect.height * 0.52f - hintPress,
            scale = if (isPortrait) 1.8f else 1.9f,
            fill = Color.WHITE,
            outline = goldOutline
        )
        drawOutlinedText(
            text = "EXIT",
            centerX = exitBtnRect.x + exitBtnRect.width * 0.64f,
            centerY = exitBtnRect.y + exitBtnRect.height * 0.52f,
            scale = if (isPortrait) 1.8f else 1.95f,
            fill = Color.WHITE,
            outline = coralLip
        )
        batch.end()
    }

    private fun renderPopups(isHudSpace: Boolean) {
        val visible = popups.filter { it.isHudSpace == isHudSpace }
        if (visible.isEmpty()) return

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        visible.forEach { p ->
            val progress = (p.age / p.duration).coerceIn(0f, 1f)
            val alpha = if (progress > 0.65f) 1f - ((progress - 0.65f) / 0.35f) else 1f
            val scale = bounceScale(progress * 2.5f)
            val floatY = p.y + progress * 92f
            val shakeX = if (p.isPenalty) sin(p.age * 46f) * (1f - progress) * 14f else 0f
            val w = (if (p.text.length >= 4) 128f else 108f) * scale
            val h = 60f * scale
            val bg = Color(p.bgColor.r, p.bgColor.g, p.bgColor.b, alpha)
            val lip = Color(p.lipColor.r, p.lipColor.g, p.lipColor.b, alpha)
            val stroke = Color(outlineDark.r, outlineDark.g, outlineDark.b, alpha)
            drawCartoonPill(
                x = p.x + shakeX - w * 0.5f,
                y = floatY - h * 0.5f,
                w = w,
                h = h,
                r = h * 0.45f,
                fill = bg,
                lip = lip,
                outline = stroke,
                highlightAlpha = 0.25f * alpha,
                lipOffset = 5f * scale
            )
            if (!p.isPenalty) {
                drawCartoonStar(
                    cx = p.x + shakeX - w * 0.5f + 2f,
                    cy = floatY + h * 0.38f,
                    outerRadius = 15f * scale,
                    fill = Color(1f, 0.94f, 0.45f, alpha),
                    outline = Color(goldOutline.r, goldOutline.g, goldOutline.b, alpha),
                    outlineScale = 1.25f,
                    glossy = false
                )
            }
        }
        shapes.end()

        batch.begin()
        visible.forEach { p ->
            val progress = (p.age / p.duration).coerceIn(0f, 1f)
            val alpha = if (progress > 0.65f) 1f - ((progress - 0.65f) / 0.35f) else 1f
            val scale = bounceScale(progress * 2.5f)
            val floatY = p.y + progress * 92f
            val shakeX = if (p.isPenalty) sin(p.age * 46f) * (1f - progress) * 14f else 0f
            drawOutlinedText(
                text = p.text,
                centerX = p.x + shakeX,
                centerY = floatY + 2f,
                scale = 2.2f * scale,
                fill = Color(p.textColor.r, p.textColor.g, p.textColor.b, alpha),
                outline = Color(outlineDark.r, outlineDark.g, outlineDark.b, alpha * 0.65f)
            )
        }
        batch.end()
    }

    private fun renderParticles(isHudSpace: Boolean) {
        val visible = particles.filter { it.isHudSpace == isHudSpace }
        if (visible.isEmpty()) return

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        visible.forEach { pt ->
            val progress = (pt.age / pt.duration).coerceIn(0f, 1f)
            val alpha = (1f - progress * progress).coerceIn(0f, 1f)
            val fill = Color(pt.color.r, pt.color.g, pt.color.b, alpha)
            val outline = Color(outlineDark.r, outlineDark.g, outlineDark.b, alpha * 0.7f)
            if (pt.isStar) {
                drawCartoonStar(
                    cx = pt.x,
                    cy = pt.y,
                    outerRadius = pt.size * (1f - progress * 0.35f),
                    fill = fill,
                    outline = outline,
                    rotationDeg = pt.rotation,
                    outlineScale = 1.25f,
                    glossy = false
                )
            } else {
                shapes.color = fill
                shapes.rect(pt.x - pt.size * 0.5f, pt.y - pt.size * 0.25f, pt.size * 0.5f, pt.size * 0.25f, pt.size, pt.size * 0.55f, 1f, 1f, pt.rotation)
            }
        }
        shapes.end()
    }

    private fun renderCompletionSunburst() {
        val fadeIn = (celebrateTime / 0.4f).coerceIn(0f, 1f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.03f, 0.08f, 0.17f, 0.52f * fadeIn)
        shapes.rect(0f, 0f, hudW, hudH)

        val cx = hudW * 0.5f
        val cy = hudH * 0.52f
        val rayCount = 12
        val rayLength = maxOf(hudW, hudH) * 0.6f
        val halfAngle = MathUtils.PI2 / (rayCount * 4f)
        val baseAngle = elapsedTime * 0.35f
        shapes.color = Color(1f, 0.85f, 0.25f, 0.16f * fadeIn)
        for (i in 0 until rayCount) {
            val a = baseAngle + i * (MathUtils.PI2 / rayCount)
            shapes.triangle(
                cx, cy,
                cx + cos(a - halfAngle) * rayLength, cy + sin(a - halfAngle) * rayLength,
                cx + cos(a + halfAngle) * rayLength, cy + sin(a + halfAngle) * rayLength
            )
        }
        shapes.end()
    }

    private fun drawScaledPill(rect: Rectangle, scale: Float, shiftX: Float, fill: Color, lip: Color, outline: Color) {
        val cx = rect.x + rect.width * 0.5f + shiftX
        val cy = rect.y + rect.height * 0.5f
        val w = rect.width * scale
        val h = rect.height * scale
        drawCartoonPill(cx - w * 0.5f, cy - h * 0.5f, w, h, 26f * scale, fill, lip, outline, highlightAlpha = 0.16f)
    }

    private fun drawCartoonPill(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        r: Float,
        fill: Color,
        lip: Color,
        outline: Color,
        highlightAlpha: Float = 0.18f,
        lipOffset: Float = 5f,
        borderThickness: Float = 3.5f
    ) {
        val radius = r.coerceAtMost(minOf(w, h) * 0.5f)
        shapes.color = outline
        drawRoundedRect(x - borderThickness, y - lipOffset - borderThickness, w + borderThickness * 2f, h + borderThickness * 2f, radius + borderThickness)
        shapes.color = lip
        drawRoundedRect(x, y - lipOffset, w, h, radius)
        shapes.color = outline
        drawRoundedRect(x - borderThickness, y - borderThickness, w + borderThickness * 2f, h + borderThickness * 2f, radius + borderThickness)
        shapes.color = fill
        drawRoundedRect(x, y, w, h, radius)
        if (highlightAlpha > 0f) {
            shapes.color = Color(1f, 1f, 1f, highlightAlpha)
            val pad = radius * 0.45f
            drawRoundedRect(x + pad, y + h * 0.56f, (w - pad * 2f).coerceAtLeast(4f), h * 0.28f, h * 0.14f)
        }
    }

    private fun drawRoundedRect(x: Float, y: Float, w: Float, h: Float, r: Float) {
        val rad = r.coerceAtMost(minOf(w, h) * 0.5f).coerceAtLeast(0f)
        shapes.rect(x + rad, y, (w - rad * 2f).coerceAtLeast(0f), h)
        shapes.rect(x, y + rad, w, (h - rad * 2f).coerceAtLeast(0f))
        if (rad > 0f) {
            shapes.circle(x + rad, y + rad, rad, 16)
            shapes.circle(x + w - rad, y + rad, rad, 16)
            shapes.circle(x + rad, y + h - rad, rad, 16)
            shapes.circle(x + w - rad, y + h - rad, rad, 16)
        }
    }

    private fun drawCartoonStar(
        cx: Float,
        cy: Float,
        outerRadius: Float,
        fill: Color,
        outline: Color,
        innerFill: Color? = null,
        rotationDeg: Float = 0f,
        outlineScale: Float = 1.24f,
        glossy: Boolean = true
    ) {
        shapes.color = outline
        drawStarPolygon(cx, cy, outerRadius * outlineScale, outerRadius * 0.52f * outlineScale, rotationDeg)
        if (innerFill != null) {
            shapes.color = innerFill
            drawStarPolygon(cx, cy - outerRadius * 0.06f, outerRadius, outerRadius * 0.50f, rotationDeg)
            shapes.color = fill
            drawStarPolygon(cx, cy + outerRadius * 0.03f, outerRadius * 0.90f, outerRadius * 0.45f, rotationDeg)
        } else {
            shapes.color = fill
            drawStarPolygon(cx, cy, outerRadius, outerRadius * 0.50f, rotationDeg)
        }
        if (glossy && outerRadius >= 14f) {
            shapes.color = Color(1f, 1f, 1f, 0.72f)
            shapes.circle(cx - outerRadius * 0.22f, cy + outerRadius * 0.24f, outerRadius * 0.16f, 12)
        }
    }

    private fun drawStarPolygon(cx: Float, cy: Float, outerR: Float, innerR: Float, rotationDeg: Float) {
        val points = 10
        val startAngle = (90f + rotationDeg) * MathUtils.degreesToRadians
        for (i in 0 until points) {
            val a1 = startAngle + i * (MathUtils.PI2 / points)
            val a2 = startAngle + (i + 1) * (MathUtils.PI2 / points)
            val r1 = if (i % 2 == 0) outerR else innerR
            val r2 = if ((i + 1) % 2 == 0) outerR else innerR
            shapes.triangle(
                cx, cy,
                cx + cos(a1) * r1, cy + sin(a1) * r1,
                cx + cos(a2) * r2, cy + sin(a2) * r2
            )
        }
    }

    private fun drawCheckmark(cx: Float, cy: Float, size: Float, width: Float) {
        shapes.rectLine(cx - size * 0.75f, cy, cx - size * 0.15f, cy - size * 0.65f, width)
        shapes.rectLine(cx - size * 0.18f, cy - size * 0.65f, cx + size * 0.85f, cy + size * 0.72f, width)
    }

    private fun drawCross(cx: Float, cy: Float, size: Float, width: Float) {
        shapes.rectLine(cx - size, cy - size, cx + size, cy + size, width)
        shapes.rectLine(cx - size, cy + size, cx + size, cy - size, width)
    }

    private fun drawLightbulbIcon(cx: Float, cy: Float) {
        shapes.color = outlineDark
        shapes.circle(cx, cy + 5f, 15f, 20)
        shapes.rect(cx - 8f, cy - 15f, 16f, 10f)
        shapes.color = Color(1f, 0.96f, 0.45f, 1f)
        shapes.circle(cx, cy + 5f, 11.5f, 20)
        shapes.color = Color.WHITE
        shapes.circle(cx - 3.5f, cy + 8.5f, 3.5f, 10)
        shapes.color = Color(0.75f, 0.80f, 0.88f, 1f)
        shapes.rect(cx - 5f, cy - 12f, 10f, 6f)
    }

    private fun drawOutlinedText(
        text: String,
        centerX: Float,
        centerY: Float,
        scale: Float,
        fill: Color,
        outline: Color
    ) {
        font.data.setScale(scale)
        glyphLayout.setText(font, text)
        val x = centerX - glyphLayout.width * 0.5f
        val y = centerY + glyphLayout.height * 0.5f
        val o = 2.6f
        font.color = outline
        font.draw(batch, text, x - o, y)
        font.draw(batch, text, x + o, y)
        font.draw(batch, text, x, y - o)
        font.draw(batch, text, x, y + o)
        font.draw(batch, text, x, y - o - 1.5f)
        font.color = fill
        font.draw(batch, text, x, y)
    }

    private fun bounceScale(t: Float): Float {
        val p = t.coerceIn(0f, 1f)
        val s = 2.15f
        val u = p - 1f
        return (0.25f + 0.75f * (1f + u * u * ((s + 1f) * u + s))).coerceAtLeast(0.2f)
    }

    private fun enableBlend() {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun disposeTargetIcons() {
        targets.forEach { it.iconTexture?.dispose() }
    }

    override fun resize(width: Int, height: Int) {
        if (::hudCamera.isInitialized && ::camera.isInitialized && targets.isNotEmpty()) {
            configureLayout(width, height, resetCamera = false)
        }
    }

    override fun dispose() {
        disposeTargetIcons()
        if (::scene.isInitialized) scene.dispose()
        if (::batch.isInitialized) batch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
        if (::font.isInitialized) font.dispose()
    }
}
