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
        // Ten clearly visible objects in the supplied amusement-park illustration.
        targets += Target("lamp", 100f, 690f, 62f)
        targets += Target("balloons", 470f, 650f, 68f)
        targets += Target("ferris_star", 780f, 820f, 65f)
        targets += Target("castle", 1150f, 790f, 75f)
        targets += Target("popcorn", 1190f, 440f, 66f)
        targets += Target("carousel_horse", 1510f, 465f, 66f)
        targets += Target("duck", 410f, 175f, 55f)
        targets += Target("bench", 900f, 205f, 75f)
        targets += Target("ball", 1680f, 180f, 58f)
        targets += Target("fire_hydrant", 1830f, 175f, 58f)
    }

    private fun handleTap(screenX: Float, screenY: Float) {
        if (completed) {
            listener?.onExitRequested()
            return
        }
        val point = viewport.unproject(Vector2(screenX, screenY))
        // HUD controls are anchored to the top of the scene.
        if (point.y > 990f) {
            if (point.x > 1650f) {
                listener?.onExitRequested()
                return
            }
            if (point.x > 1450f) {
                showHint()
                return
            }
        }
        val target = targets.firstOrNull { !it.found && Vector2.dst(point.x, point.y, it.x, it.y) <= it.radius }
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
        camera.position.set(next.x, next.y, 0f)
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
        viewport.apply()
        camera.update()
        batch.projectionMatrix = camera.combined
        batch.begin()
        batch.draw(scene, 0f, 0f, 1920f, 1080f)
        batch.end()

        shapes.projectionMatrix = camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = Color.GOLD
        targets.filter { it.found }.forEach { shapes.circle(it.x, it.y, it.radius, 3) }
        hintTarget?.let {
            shapes.color = Color.YELLOW
            shapes.circle(it.x, it.y, it.radius + 14f, 4)
        }
        shapes.end()

        // Draw a readable top HUD in scene coordinates.
        batch.begin()
        font.color = Color.WHITE
        val found = targets.count { it.found }
        val status = if (isArabic) "المرحلة $levelId | النقاط: $score | عُثر: $found/10 | أخطاء: $mistakes"
                     else "LEVEL $levelId | SCORE: $score | FOUND: $found/10 | MISTAKES: $mistakes"
        font.draw(batch, status, 35f, 1040f)
        font.color = Color.GOLD
        font.draw(batch, if (isArabic) "تلميح" else "HINT", 1570f, 1040f)
        font.draw(batch, if (isArabic) "خروج" else "EXIT", 1770f, 1040f)
        if (completed) {
            font.color = Color.GOLD
            font.draw(batch, if (isArabic) "أحسنت! اكتملت المرحلة - اضغط للعودة" else "LEVEL COMPLETE! TAP TO RETURN", 520f, 540f)
        }
        batch.end()
    }

    override fun resize(width: Int, height: Int) {
        if (::viewport.isInitialized) viewport.update(width, height, true)
    }



    override fun dispose() {
        if (::scene.isInitialized) scene.dispose()
        if (::batch.isInitialized) batch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
        if (::font.isInitialized) font.dispose()
    }
}
