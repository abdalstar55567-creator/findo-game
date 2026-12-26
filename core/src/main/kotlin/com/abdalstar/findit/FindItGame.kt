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
import com.badlogic.gdx.utils.viewport.FitViewport
import kotlin.math.cos
import kotlin.math.sin

interface GameEventListener {
    fun onLevelCompleted(levelId: Int, breakdown: ScoreBreakdown)
    fun onExitRequested()
}

/** First playable Findo scene. Coordinates are in the 1920x1080 artwork space. */
class FindItGame(
    private val levelId: Int = 1,
    private val listener: GameEventListener? = null
) : ApplicationAdapter() {

    private data class Target(
        val id: String,
        val x: Float,
        val y: Float,
        val radius: Float = 58f,
        var found: Boolean = false,
        var foundAnim: Float = 0f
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

    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var glyphLayout: GlyphLayout
    private lateinit var scene: Texture
    private lateinit var camera: OrthographicCamera
    private lateinit var viewport: FitViewport
    private lateinit var hudCamera: OrthographicCamera
    private lateinit var hudViewport: FitViewport

    private val targets = mutableListOf<Target>()
    private val popups = mutableListOf<ScorePopup>()
    private val particles = mutableListOf<Particle>()
    private val ripples = mutableListOf<TapRipple>()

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
    private var isArabic = false

    // Shared HUD bounds for drawing and hit testing (1920x1080 HUD space).
    private val hudBarMinY = 972f
    private val scorePillRect = Rectangle(22f, 986f, 295f, 74f)
    private val starsPillRect = Rectangle(335f, 986f, 224f, 74f)
    private val foundPillRect = Rectangle(577f, 986f, 180f, 74f)
    private val mistakePillRect = Rectangle(775f, 986f, 138f, 74f)
    private val hintBtnRect = Rectangle(1432f, 986f, 256f, 74f)
    private val exitBtnRect = Rectangle(1706f, 986f, 192f, 74f)

    // Cartoon color palette
    private val outlineDark = Color(0.08f, 0.14f, 0.25f, 1f)
    private val goldTop = Color(1f, 0.89f, 0.24f, 1f)
    private val goldDeep = Color(0.95f, 0.62f, 0.08f, 1f)
    private val goldOutline = Color(0.32f, 0.18f, 0.04f, 1f)
    private val starEmptyFill = Color(0.20f, 0.30f, 0.45f, 1f)
    private val starEmptyLip = Color(0.13f, 0.20f, 0.32f, 1f)
    private val creamFill = Color(1f, 0.96f, 0.86f, 1f)
    private val navyPill = Color(0.09f, 0.20f, 0.36f, 1f)
    private val navyPillLip = Color(0.05f, 0.11f, 0.21f, 1f)
    private val greenBright = Color(0.20f, 0.88f, 0.46f, 1f)
    private val greenLip = Color(0.09f, 0.54f, 0.28f, 1f)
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
            isArabic = java.util.Locale.getDefault().language == "ar"
            camera = OrthographicCamera()
            viewport = FitViewport(1920f, 1080f, camera)
            viewport.apply(true)
            hudCamera = OrthographicCamera()
            hudViewport = FitViewport(1920f, 1080f, hudCamera)
            hudViewport.apply(true)
            hudCamera.position.set(960f, 540f, 0f)
            hudCamera.update()
            camera.position.set(960f, 540f, 0f)
            camera.update()

            batch = SpriteBatch()
            shapes = ShapeRenderer()
            font = BitmapFont().apply {
                data.setScale(2.1f)
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            }
            glyphLayout = GlyphLayout()
            scene = Texture(Gdx.files.internal("amusement_park.png"))
            createTargets()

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
                    if (completed) return true
                    camera.position.add(-deltaX * camera.zoom, deltaY * camera.zoom, 0f)
                    clampCamera()
                    camera.update()
                    return true
                }

                override fun zoom(initialDistance: Float, distance: Float): Boolean {
                    if (completed) return true
                    if (initialDistance > 0f) {
                        camera.zoom = (zoomStart * initialDistance / distance).coerceIn(0.65f, 1.8f)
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
            createTargets()
            camera.zoom = 1f
            camera.position.set(960f, 540f, 0f)
            clampCamera()
            camera.update()
            zoomStart = 1f
        }
    }

    private fun createTargets() {
        targets.clear()
        // Coordinates refer to the 1920x1080 artwork, before the bottom target tray is reserved.
        targets += Target("lamp", 105f, 755f, 62f)
        targets += Target("balloons", 405f, 690f, 68f)
        targets += Target("ferris_star", 805f, 790f, 65f)
        targets += Target("castle", 1260f, 800f, 75f)
        targets += Target("popcorn", 1110f, 535f, 66f)
        targets += Target("carousel_horse", 1650f, 525f, 66f)
        targets += Target("duck", 405f, 210f, 55f)
        targets += Target("bench", 970f, 315f, 75f)
        targets += Target("ball", 1560f, 190f, 58f)
        targets += Target("fire_hydrant", 1790f, 180f, 58f)
    }

    private fun handleTap(screenX: Float, screenY: Float) {
        if (completed) {
            listener?.onExitRequested()
            return
        }
        val hudPoint = hudViewport.unproject(Vector2(screenX, screenY))
        // The fixed bottom tray is informational and must not count as a wrong tap.
        if (hudPoint.y < 150f) return

        // Top HUD controls are anchored independently of zoom/pan.
        if (hudPoint.y >= hudBarMinY) {
            when {
                exitBtnRect.contains(hudPoint.x, hudPoint.y) -> listener?.onExitRequested()
                hintBtnRect.contains(hudPoint.x, hudPoint.y) -> showHint()
            }
            return
        }

        val point = viewport.unproject(Vector2(screenX, screenY))
        val worldY = point.y
        // The artwork is drawn above the 150px target tray.
        val artworkY = ((worldY - 150f) * (1080f / 930f)).coerceIn(0f, 1080f)

        val target = targets.firstOrNull { !it.found && Vector2.dst(point.x, artworkY, it.x, it.y) <= it.radius }
        if (target != null) {
            target.found = true
            target.foundAnim = 0.001f
            score += ScoringSystem.TARGET_POINTS
            scorePulseAnim = 0.42f
            val targetWorldY = artworkToWorldY(target.y)
            spawnPopup(
                text = "+${ScoringSystem.TARGET_POINTS}",
                x = target.x,
                y = targetWorldY + 42f,
                bgColor = goldTop,
                lipColor = goldDeep,
                textColor = goldOutline,
                isPenalty = false,
                isHudSpace = false,
                duration = 1.15f
            )
            spawnStarBurst(target.x, targetWorldY, isHudSpace = false, count = 14)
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
            ripples += TapRipple(point.x, worldY)
            spawnPopup(
                text = "-${ScoringSystem.MISTAKE_PENALTY}",
                x = point.x,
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
        hintSeconds = 2.8f
        camera.position.set(next.x, artworkToWorldY(next.y), 0f)
        camera.zoom = 0.8f
        clampCamera()
        camera.update()

        spawnPopup(
            text = "-${ScoringSystem.HINT_PENALTY}",
            x = hintBtnRect.x + hintBtnRect.width * 0.5f,
            y = hintBtnRect.y - 34f,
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

        // Launch a big celebratory burst of cartoon stars & confetti across the HUD.
        spawnConfettiBurst(64)
        camera.zoom = 1f
        camera.position.set(960f, 540f, 0f)
        camera.update()

        listener?.onLevelCompleted(levelId, breakdown)
    }

    private fun artworkToWorldY(artworkY: Float): Float = 150f + artworkY * (930f / 1080f)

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
        popups += ScorePopup(
            text = text,
            x = x.coerceIn(90f, 1830f),
            y = y.coerceIn(200f, 990f),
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
            val startX = MathUtils.random(120f, 1800f)
            val startY = MathUtils.random(820f, 1140f)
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
        val halfW = 960f * camera.zoom
        val halfH = 540f * camera.zoom
        camera.position.x = if (halfW * 2f >= 1920f) 960f else camera.position.x.coerceIn(halfW, 1920f - halfW)
        camera.position.y = if (halfH * 2f >= 1080f) 540f else camera.position.y.coerceIn(halfH, 1080f - halfH)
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

        Gdx.gl.glClearColor(0.035f, 0.075f, 0.13f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        // 1) World scene layer (artwork above the 150px bottom tray).
        viewport.apply()
        camera.update()
        batch.projectionMatrix = camera.combined
        batch.begin()
        batch.draw(scene, 0f, 150f, 1920f, 930f)
        batch.end()

        enableBlend()
        shapes.projectionMatrix = camera.combined

        // Found circular markers (kept thick & circular per v0.7.4, enhanced with cartoon pop).
        renderFoundMarkersAndHint()
        renderWrongTapRipples()
        renderParticles(isHudSpace = false)
        renderPopups(isHudSpace = false)

        // 2) Fixed HUD layer, independent from zoom and panning.
        hudViewport.apply()
        hudCamera.update()
        batch.projectionMatrix = hudCamera.combined
        shapes.projectionMatrix = hudCamera.combined

        renderTopCartoonHud()
        renderBottomTargetTray()
        if (completed) {
            renderCompletionSunburst()
        }
        renderPopups(isHudSpace = true)
        renderParticles(isHudSpace = true)
    }

    private fun renderFoundMarkersAndHint() {
        shapes.begin(ShapeRenderer.ShapeType.Line)
        targets.filter { it.found }.forEach { target ->
            val y = artworkToWorldY(target.y)
            val scale = if (target.foundAnim < 1f) bounceScale(target.foundAnim) else 1f
            val r = target.radius * scale
            // Dark cartoon outer ring for crisp contrast against bright park art.
            shapes.color = Color(0.04f, 0.25f, 0.12f, 0.9f)
            for (offset in 0..2) {
                shapes.circle(target.x, y, r + 9f + offset * 1.8f, 48)
            }
            // Thick bright green circular marker (never a triangle).
            shapes.color = Color(0.16f, 1f, 0.44f, 1f)
            for (offset in 0..4) {
                shapes.circle(target.x, y, r + offset * 2.1f, 48)
            }
        }
        hintTarget?.let { target ->
            val y = artworkToWorldY(target.y)
            val pulse = 1f + sin(elapsedTime * 7f) * 0.08f
            shapes.color = Color(1f, 0.88f, 0.18f, 0.95f)
            for (offset in 0..3) {
                shapes.circle(target.x, y, (target.radius + 14f) * pulse + offset * 2.5f, 48)
            }
        }
        shapes.end()

        // Cute tiny white/gold twinkle stars around found markers
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        targets.filter { it.found }.forEach { target ->
            val y = artworkToWorldY(target.y)
            val r = target.radius + 12f
            val twinkle = 0.7f + 0.3f * sin(elapsedTime * 4.5f + target.x * 0.05f)
            drawCartoonStar(target.x + r * 0.72f, y + r * 0.72f, 11f * twinkle, goldTop, goldOutline, outlineScale = 1.28f)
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

    private fun renderTopCartoonHud() {
        val found = targets.count { it.found }
        val projected = ScoringSystem.projectedStars(mistakes, hintsUsed, targets.size)

        // Subtle dark gradient-like top scrim so cartoon pills pop cleanly against sky/castle.
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.03f, 0.08f, 0.16f, 0.42f)
        shapes.rect(0f, hudBarMinY, 1920f, 108f)

        // 1) Score Pill (bounces gold on +100, shakes red on -10 / -50)
        val scoreShakeX = if (scorePenaltyAnim > 0f) sin(elapsedTime * 62f) * (scorePenaltyAnim / 0.4f) * 10f else 0f
        val scoreScale = if (scorePulseAnim > 0f) 1f + sin((scorePulseAnim / 0.42f).coerceIn(0f, 1f) * MathUtils.PI) * 0.14f else 1f
        val scoreBg = if (scorePenaltyAnim > 0f) Color(0.55f, 0.12f, 0.18f, 1f) else navyPill
        val scoreBorder = when {
            scorePenaltyAnim > 0f -> coralBright
            scorePulseAnim > 0f -> goldTop
            else -> Color(1f, 0.80f, 0.22f, 1f)
        }
        drawScaledPill(
            scorePillRect,
            scoreScale,
            scoreShakeX,
            scoreBg,
            navyPillLip,
            scoreBorder
        )
        drawCartoonStar(
            cx = scorePillRect.x + 48f + scoreShakeX,
            cy = scorePillRect.y + scorePillRect.height * 0.5f + 2f,
            outerRadius = 24f * scoreScale,
            fill = goldTop,
            outline = goldOutline,
            outlineScale = 1.24f
        )

        // 2) Live 3 Cartoon Stars Bar
        drawCartoonPill(
            starsPillRect.x, starsPillRect.y, starsPillRect.width, starsPillRect.height,
            28f, navyPill, navyPillLip, Color(0.32f, 0.56f, 0.86f, 1f), highlightAlpha = 0.14f
        )
        val starAnimScale = if (starChangeAnim > 0f) 1f + sin((starChangeAnim / 0.55f).coerceIn(0f, 1f) * MathUtils.PI) * 0.22f else 1f
        for (i in 0 until ScoringSystem.MAX_STARS) {
            val isCenter = i == 1
            val cx = starsPillRect.x + 52f + i * 60f
            val cy = starsPillRect.y + starsPillRect.height * 0.5f + if (isCenter) 5f else -1f
            val radius = (if (isCenter) 25f else 21f) * (if (i == projected) starAnimScale else 1f)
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

        // 3) Found Counter Pill (green circle + drawn checkmark)
        drawCartoonPill(
            foundPillRect.x, foundPillRect.y, foundPillRect.width, foundPillRect.height,
            28f, navyPill, navyPillLip, greenBright, highlightAlpha = 0.12f
        )
        shapes.color = outlineDark
        shapes.circle(foundPillRect.x + 42f, foundPillRect.y + 39f, 22f, 24)
        shapes.color = greenBright
        shapes.circle(foundPillRect.x + 42f, foundPillRect.y + 39f, 18f, 24)
        shapes.color = Color.WHITE
        drawCheckmark(foundPillRect.x + 42f, foundPillRect.y + 38f, 10f, 5f)

        // 4) Mistakes Counter Pill (coral circle + drawn X)
        drawCartoonPill(
            mistakePillRect.x, mistakePillRect.y, mistakePillRect.width, mistakePillRect.height,
            28f, navyPill, navyPillLip, if (mistakes > 0) coralBright else Color(0.36f, 0.48f, 0.64f, 1f), highlightAlpha = 0.12f
        )
        shapes.color = outlineDark
        shapes.circle(mistakePillRect.x + 40f, mistakePillRect.y + 39f, 21f, 24)
        shapes.color = if (mistakes > 0) coralBright else Color(0.36f, 0.48f, 0.64f, 1f)
        shapes.circle(mistakePillRect.x + 40f, mistakePillRect.y + 39f, 17f, 24)
        shapes.color = Color.WHITE
        drawCross(mistakePillRect.x + 40f, mistakePillRect.y + 39f, 8f, 4.5f)

        // 5) Chunky 3D Cartoon HINT (-50) Button
        val hintPress = if (hintBtnAnim > 0f) sin(hintBtnAnim / 0.32f * MathUtils.PI) * 5f else 0f
        drawCartoonPill(
            hintBtnRect.x, hintBtnRect.y - hintPress, hintBtnRect.width, hintBtnRect.height,
            26f, Color(1f, 0.78f, 0.16f, 1f), Color(0.76f, 0.45f, 0.04f, 1f), outlineDark, highlightAlpha = 0.28f
        )
        // Drawn lightbulb icon inside Hint button
        drawLightbulbIcon(hintBtnRect.x + 44f, hintBtnRect.y + 38f - hintPress)

        // 6) Chunky 3D Cartoon EXIT Button
        drawCartoonPill(
            exitBtnRect.x, exitBtnRect.y, exitBtnRect.width, exitBtnRect.height,
            26f, coralBright, coralLip, outlineDark, highlightAlpha = 0.22f
        )
        shapes.color = outlineDark
        drawCross(exitBtnRect.x + 44f, exitBtnRect.y + 39f, 12f, 8f)
        shapes.color = Color.WHITE
        drawCross(exitBtnRect.x + 44f, exitBtnRect.y + 39f, 11f, 4.5f)
        shapes.end()

        // Bold cartoon-outlined numbers & ASCII labels on top of pills/buttons
        batch.begin()
        drawOutlinedText(
            text = "$score",
            centerX = scorePillRect.x + 178f + scoreShakeX,
            centerY = scorePillRect.y + 40f,
            scale = 2.65f * scoreScale,
            fill = if (scorePenaltyAnim > 0f) Color(1f, 0.85f, 0.85f, 1f) else goldTop,
            outline = outlineDark
        )
        drawOutlinedText(
            text = "$found/${targets.size}",
            centerX = foundPillRect.x + 116f,
            centerY = foundPillRect.y + 40f,
            scale = 2.25f,
            fill = Color.WHITE,
            outline = outlineDark
        )
        drawOutlinedText(
            text = "$mistakes",
            centerX = mistakePillRect.x + 95f,
            centerY = mistakePillRect.y + 40f,
            scale = 2.25f,
            fill = if (mistakes > 0) Color(1f, 0.72f, 0.74f, 1f) else Color.WHITE,
            outline = outlineDark
        )
        drawOutlinedText(
            text = "HINT -${ScoringSystem.HINT_PENALTY}",
            centerX = hintBtnRect.x + 154f,
            centerY = hintBtnRect.y + 40f - hintPress,
            scale = 1.95f,
            fill = Color.WHITE,
            outline = goldOutline
        )
        drawOutlinedText(
            text = "EXIT",
            centerX = exitBtnRect.x + 122f,
            centerY = exitBtnRect.y + 40f,
            scale = 2.0f,
            fill = Color.WHITE,
            outline = coralLip
        )
        batch.end()
    }

    private fun renderBottomTargetTray() {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.03f, 0.08f, 0.16f, 1f)
        shapes.rect(0f, 0f, 1920f, 150f)
        shapes.color = Color(0.28f, 0.48f, 0.72f, 1f)
        shapes.rect(0f, 146f, 1920f, 4f)

        val cols = 5
        val cellW = 368f
        val cellH = 60f
        val startX = 18f
        val startY = 12f
        targets.forEachIndexed { index, target ->
            val col = index % cols
            val row = index / cols
            val x = startX + col * 380f
            val y = startY + row * 66f
            drawCartoonPill(
                x = x,
                y = y,
                w = cellW,
                h = cellH,
                r = 16f,
                fill = if (target.found) Color(0.09f, 0.34f, 0.22f, 1f) else Color(0.11f, 0.19f, 0.31f, 1f),
                lip = if (target.found) Color(0.04f, 0.18f, 0.12f, 1f) else Color(0.06f, 0.11f, 0.19f, 1f),
                outline = if (target.found) greenBright else Color(0.32f, 0.48f, 0.66f, 1f),
                highlightAlpha = 0.08f,
                lipOffset = 4f
            )
            val cx = x + 30f
            val cy = y + cellH * 0.5f + 2f
            if (target.found) {
                shapes.color = greenBright
                shapes.circle(cx, cy, 15f, 20)
                shapes.color = Color.WHITE
                drawCheckmark(cx, cy - 1f, 8f, 4f)
            } else {
                shapes.color = Color(0.24f, 0.36f, 0.52f, 1f)
                shapes.circle(cx, cy, 13f, 20)
                shapes.color = Color(0.12f, 0.20f, 0.32f, 1f)
                shapes.circle(cx, cy, 8f, 20)
            }
        }
        shapes.end()

        batch.begin()
        val labelsEn = listOf("Lamp", "Balloons", "Ferris star", "Castle", "Popcorn", "Carousel horse", "Duck", "Bench", "Ball", "Fire hydrant")
        val labelsAr = listOf("المصباح", "البالونات", "نجمة العجلة", "القلعة", "الفشار", "حصان الملاهي", "البطة", "المقعد", "الكرة", "صنبور الحريق")
        font.data.setScale(1.85f)
        targets.forEachIndexed { index, target ->
            val col = index % cols
            val row = index / cols
            val x = startX + col * 380f
            val y = startY + row * 66f
            font.color = if (target.found) Color(0.55f, 1f, 0.72f, 1f) else Color.WHITE
            val label = if (isArabic) labelsAr[index] else labelsEn[index]
            font.draw(batch, label, x + 58f, y + 40f)
        }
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
                // Cute mini floating star beside +100 popup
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
                // Tumbling cartoon confetti rectangle
                shapes.color = fill
                shapes.rect(pt.x - pt.size * 0.5f, pt.y - pt.size * 0.25f, pt.size * 0.5f, pt.size * 0.25f, pt.size, pt.size * 0.55f, 1f, 1f, pt.rotation)
            }
        }
        shapes.end()
    }

    private fun renderCompletionSunburst() {
        val fadeIn = (celebrateTime / 0.4f).coerceIn(0f, 1f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        // Soft dim backdrop behind Android's cartoon completion card.
        shapes.color = Color(0.03f, 0.08f, 0.17f, 0.52f * fadeIn)
        shapes.rect(0f, 0f, 1920f, 1080f)

        // Rotating golden cartoon sunburst rays centered behind the celebration card.
        val cx = 960f
        val cy = 545f
        val rayCount = 12
        val rayLength = 760f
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
        drawCartoonPill(cx - w * 0.5f, cy - h * 0.5f, w, h, 28f * scale, fill, lip, outline, highlightAlpha = 0.16f)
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
        lipOffset: Float = 6f,
        borderThickness: Float = 4f
    ) {
        val radius = r.coerceAtMost(minOf(w, h) * 0.5f)
        // Outer dark bottom lip (classic 3D comic button shadow)
        shapes.color = outline
        drawRoundedRect(x - borderThickness, y - lipOffset - borderThickness, w + borderThickness * 2f, h + borderThickness * 2f, radius + borderThickness)
        shapes.color = lip
        drawRoundedRect(x, y - lipOffset, w, h, radius)
        // Main outline & body
        shapes.color = outline
        drawRoundedRect(x - borderThickness, y - borderThickness, w + borderThickness * 2f, h + borderThickness * 2f, radius + borderThickness)
        shapes.color = fill
        drawRoundedRect(x, y, w, h, radius)
        // Glossy top cartoon highlight strip
        if (highlightAlpha > 0f) {
            shapes.color = Color(1f, 1f, 1f, highlightAlpha)
            val pad = radius * 0.5f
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
        shapes.circle(cx, cy + 5f, 17f, 20)
        shapes.rect(cx - 9f, cy - 17f, 18f, 11f)
        shapes.color = Color(1f, 0.96f, 0.45f, 1f)
        shapes.circle(cx, cy + 5f, 13f, 20)
        shapes.color = Color.WHITE
        shapes.circle(cx - 4f, cy + 9f, 4f, 10)
        shapes.color = Color(0.75f, 0.80f, 0.88f, 1f)
        shapes.rect(cx - 6f, cy - 14f, 12f, 7f)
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

    override fun resize(width: Int, height: Int) {
        if (::viewport.isInitialized) viewport.update(width, height, true)
        if (::hudViewport.isInitialized) hudViewport.update(width, height, true)
    }

    override fun dispose() {
        if (::scene.isInitialized) scene.dispose()
        if (::batch.isInitialized) batch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
        if (::font.isInitialized) font.dispose()
    }
}
