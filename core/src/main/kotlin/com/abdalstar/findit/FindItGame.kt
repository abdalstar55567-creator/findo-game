package com.abdalstar.findit

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.input.GestureDetector
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.FitViewport

interface GameEventListener {
    fun onLevelCompleted(levelId: Int, score: Int, mistakes: Int, stars: Int)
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
        var found: Boolean = false
    )

    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var scene: Texture
    private lateinit var camera: OrthographicCamera
    private lateinit var viewport: FitViewport
    private lateinit var hudCamera: OrthographicCamera
    private lateinit var hudViewport: FitViewport
    private val targets = mutableListOf<Target>()
    private var score = 0
    private var mistakes = 0
    private var completed = false
    private var hintTarget: Target? = null
    private var hintSeconds = 0f
    private var zoomStart = 1f
    private var isArabic = false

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
            font = BitmapFont().apply { data.setScale(2.1f) }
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
                    camera.position.add(-deltaX * camera.zoom, deltaY * camera.zoom, 0f)
                    clampCamera()
                    camera.update()
                    return true
                }

                override fun zoom(initialDistance: Float, distance: Float): Boolean {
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
        val point = viewport.unproject(Vector2(screenX, screenY))
        // The artwork is drawn above the 150px target tray.
        val artworkY = ((point.y - 150f) * (1080f / 930f)).coerceIn(0f, 1080f)
        // HUD controls are anchored to the top of the scene.
        if (hudPoint.y > 990f) {
            if (hudPoint.x > 1650f) {
                listener?.onExitRequested()
                return
            }
            if (hudPoint.x > 1450f) {
                showHint()
                return
            }
        }
        val target = targets.firstOrNull { !it.found && Vector2.dst(point.x, artworkY, it.x, it.y) <= it.radius }
        if (target != null) {
            target.found = true
            score += 100
            if (hintTarget == target) hintTarget = null
            if (targets.all { it.found }) finishLevel()
        } else {
            mistakes++
            score = (score - 10).coerceAtLeast(0)
        }
    }

    private fun showHint() {
        val next = targets.firstOrNull { !it.found } ?: return
        hintTarget = next
        hintSeconds = 2.5f
        camera.position.set(next.x, 150f + next.y * (930f / 1080f), 0f)
        camera.zoom = 0.8f
        clampCamera()
        camera.update()
    }

    private fun finishLevel() {
        if (completed) return
        completed = true
        score += 500
        val stars = when {
            mistakes <= 1 -> 3
            mistakes <= 4 -> 2
            else -> 1
        }
        listener?.onLevelCompleted(levelId, score, mistakes, stars)
    }

    private fun clampCamera() {
        val halfW = 960f * camera.zoom
        val halfH = 540f * camera.zoom
        camera.position.x = if (halfW * 2f >= 1920f) 960f else camera.position.x.coerceIn(halfW, 1920f - halfW)
        camera.position.y = if (halfH * 2f >= 1080f) 540f else camera.position.y.coerceIn(halfH, 1080f - halfH)
    }

    override fun render() {
        val delta = Gdx.graphics.deltaTime.coerceAtMost(0.05f)
        if (hintSeconds > 0f) {
            hintSeconds -= delta
            if (hintSeconds <= 0f) hintTarget = null
        }
        Gdx.gl.glClearColor(0.035f, 0.075f, 0.13f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        // World scene: reserve the lower 150 logical pixels for the always-visible target list.
        viewport.apply()
        camera.update()
        batch.projectionMatrix = camera.combined
        batch.begin()
        batch.draw(scene, 0f, 150f, 1920f, 930f)
        batch.end()

        shapes.projectionMatrix = camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Line)
        targets.filter { it.found }.forEach { target ->
            val y = 150f + target.y * (930f / 1080f)
            // Thick circular marker: several concentric strokes, never a triangle.
            shapes.color = Color(0.12f, 1f, 0.38f, 1f)
            for (radiusOffset in 0..4) {
                shapes.circle(target.x, y, target.radius + radiusOffset * 2.2f, 48)
            }
        }
        hintTarget?.let {
            shapes.color = Color.YELLOW
            val y = 150f + it.y * (930f / 1080f)
            for (radiusOffset in 0..2) shapes.circle(it.x, y, it.radius + 12f + radiusOffset * 3f, 48)
        }
        shapes.end()

        // Fixed HUD layer, independent from scene zoom and panning.
        hudViewport.apply()
        hudCamera.update()
        batch.projectionMatrix = hudCamera.combined
        shapes.projectionMatrix = hudCamera.combined

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.025f, 0.07f, 0.13f, 1f)
        shapes.rect(0f, 0f, 1920f, 150f)
        shapes.color = Color(0.20f, 0.35f, 0.50f, 1f)
        shapes.rect(0f, 148f, 1920f, 2f)
        val cols = 5
        val cellW = 370f
        val cellH = 62f
        val startX = 18f
        val startY = 10f
        targets.forEachIndexed { index, target ->
            val col = index % cols
            val row = index / cols
            val x = startX + col * 380f
            val y = startY + row * 68f
            shapes.color = if (target.found) Color(0.08f, 0.28f, 0.20f, 1f) else Color(0.10f, 0.16f, 0.25f, 1f)
            shapes.rect(x, y, cellW, cellH)
            shapes.color = if (target.found) Color(0.18f, 0.95f, 0.45f, 1f) else Color(0.38f, 0.52f, 0.68f, 1f)
            shapes.rect(x, y, 5f, cellH)
        }
        shapes.end()

        batch.begin()
        val found = targets.count { it.found }
        font.color = Color.WHITE
        val status = if (isArabic) "المرحلة $levelId | النقاط: $score | عُثر: $found/10 | أخطاء: $mistakes"
                     else "LEVEL $levelId | SCORE: $score | FOUND: $found/10 | MISTAKES: $mistakes"
        font.draw(batch, status, 35f, 1040f)
        font.color = Color.GOLD
        font.draw(batch, if (isArabic) "تلميح" else "HINT", 1570f, 1040f)
        font.draw(batch, if (isArabic) "خروج" else "EXIT", 1770f, 1040f)

        val labelsEn = listOf("Lamp", "Balloons", "Ferris star", "Castle", "Popcorn", "Carousel horse", "Duck", "Bench", "Ball", "Fire hydrant")
        val labelsAr = listOf("المصباح", "البالونات", "نجمة العجلة", "القلعة", "الفشار", "حصان الملاهي", "البطة", "المقعد", "الكرة", "صنبور الحريق")
        targets.forEachIndexed { index, target ->
            val col = index % cols
            val row = index / cols
            val x = startX + col * 380f
            val y = startY + row * 68f
            font.color = if (target.found) Color(0.45f, 1f, 0.65f, 1f) else Color.WHITE
            val marker = if (target.found) "✓" else "○"
            val label = if (isArabic) labelsAr[index] else labelsEn[index]
            font.draw(batch, "$marker  $label", x + 18f, y + 39f)
        }
        if (completed) {
            font.color = Color.GOLD
            font.draw(batch, if (isArabic) "أحسنت! اكتملت المرحلة - اضغط للعودة" else "LEVEL COMPLETE! TAP TO RETURN", 520f, 540f)
        }
        batch.end()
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
