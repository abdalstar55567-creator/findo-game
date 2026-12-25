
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
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.FitViewport
import java.io.StringWriter
import java.io.PrintWriter
import java.util.Locale

data class HiddenItem(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val relX: Float,
    val relY: Float,
    val radius: Float = 52f,
    var found: Boolean = false
)

interface GameEventListener {
    fun onLevelCompleted(levelId: Int, score: Int, mistakes: Int, stars: Int)
    fun onExitRequested()
}

class FindItGame(
    private val levelId: Int = 1,
    private val listener: GameEventListener? = null
) : ApplicationAdapter() {

    private val worldWidth = 1920f
    private val worldHeight = 1080f

    private lateinit var worldCamera: OrthographicCamera
    private lateinit var worldViewport: FitViewport
    private lateinit var hudCamera: OrthographicCamera
    private lateinit var hudViewport: FitViewport

    private lateinit var batch: SpriteBatch
    private lateinit var shapeRenderer: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var sceneTexture: Texture

    private var startupError: String? = null
    private var errorSaved = false

    private val isArabic: Boolean
        get() = Locale.getDefault().language.startsWith("ar")

    private val items = mutableListOf<HiddenItem>()
    private var score = 0
    private var mistakes = 0
    private var completed = false
    private var completionNotified = false

    private var pinchStartZoom = 1f
    private var isPinching = false
    private var hintItem: HiddenItem? = null
    private var hintTimer = 0f
    private var feedbackTimer = 0f
    private var feedbackText = ""

    private val tmpVec = Vector3()

    private fun captureError(error: Throwable) {
        if (startupError != null) return

        val writer = StringWriter()
        error.printStackTrace(PrintWriter(writer))
        startupError = writer.toString()

        try {
            Gdx.app.error("FINDO_CRASH", startupError, error)
            Gdx.files.local("findo-error.txt").writeString(
                startupError ?: "Unknown error",
                false
            )
            errorSaved = true
        } catch (_: Throwable) {
            errorSaved = false
        }
    }

    override fun create() {
        try {
            worldCamera = OrthographicCamera()
            worldViewport = FitViewport(worldWidth, worldHeight, worldCamera)
            worldCamera.position.set(worldWidth / 2f, worldHeight / 2f, 0f)
            worldCamera.update()

            hudCamera = OrthographicCamera()
            hudViewport = FitViewport(worldWidth, worldHeight, hudCamera)
            hudCamera.position.set(worldWidth / 2f, worldHeight / 2f, 0f)
            hudCamera.update()

            batch = SpriteBatch()
            shapeRenderer = ShapeRenderer()
            font = BitmapFont().apply {
                color = Color.WHITE
                data.setScale(2.1f)
            }

            sceneTexture = Texture(Gdx.files.internal("amusement_park.png"))
            loadItemsForLevel(levelId)

            val gestureDetector =
                GestureDetector(object : GestureDetector.GestureAdapter() {

                    override fun touchDown(
                        x: Float,
                        y: Float,
                        pointer: Int,
                        button: Int
                    ): Boolean {
                        pinchStartZoom = worldCamera.zoom
                        return false
                    }

                    override fun tap(
                        x: Float,
                        y: Float,
                        count: Int,
                        button: Int
                    ): Boolean {
                        try {
                            if (completed) {
                                listener?.onExitRequested()
                            } else {
                                handleHudOrWorldTap(x, y)
                            }
                        } catch (error: Throwable) {
                            captureError(error)
                        }
                        return true
                    }

                    override fun pan(
                        x: Float,
                        y: Float,
                        deltaX: Float,
                        deltaY: Float
                    ): Boolean {
                        if (isPinching) return false

                        worldCamera.translate(
                            -deltaX * worldCamera.zoom *
                                (worldWidth / Gdx.graphics.width.coerceAtLeast(1)),
                            deltaY * worldCamera.zoom *
                                (worldHeight / Gdx.graphics.height.coerceAtLeast(1))
                        )
                        clampCamera()
                        return true
                    }

                    override fun zoom(
                        initialDistance: Float,
                        distance: Float
                    ): Boolean {
                        if (distance <= 0f || initialDistance <= 0f) {
                            return false
                        }

                        isPinching = true
                        val targetZoom =
                            pinchStartZoom * (initialDistance / distance)

                        worldCamera.zoom =
                            MathUtils.clamp(targetZoom, 0.45f, 1.0f)

                        clampCamera()
                        return true
                    }

                    override fun pinch(
                        initialPointer1: Vector2?,
                        initialPointer2: Vector2?,
                        pointer1: Vector2?,
                        pointer2: Vector2?
                    ): Boolean {
                        return false
                    }

                    override fun pinchStop() {
                        isPinching = false
                        pinchStartZoom = worldCamera.zoom
                    }
                })

            Gdx.input.inputProcessor = InputMultiplexer(gestureDetector)

            Gdx.app.log("FINDO", "Game initialized. Level: $levelId")

        } catch (error: Throwable) {
            captureError(error)
        }
    }

    private fun loadItemsForLevel(id: Int) {
        items.clear()

        items.addAll(
            listOf(
                HiddenItem("wheel_star", "Ferris Star", "نجمة العجلة", 0.400f, 0.765f),
                HiddenItem("balloons", "Balloons", "بالونات ملونة", 0.250f, 0.640f),
                HiddenItem("popcorn_cart", "Popcorn Cart", "عربة الفشار", 0.615f, 0.420f),
                HiddenItem("carousel_horse", "Carousel Horse", "حصان الدوامة", 0.805f, 0.485f),
                HiddenItem("white_duck", "White Duck", "البطة البيضاء", 0.210f, 0.165f),
                HiddenItem("front_bench", "Front Bench", "المقعد الأمامي", 0.510f, 0.180f),
                HiddenItem("beach_ball", "Beach Ball", "كرة الشاطئ", 0.880f, 0.105f),
                HiddenItem("fire_hydrant", "Fire Hydrant", "صنبور الإطفاء", 0.960f, 0.080f),
                HiddenItem("lamp_post", "Lamp Post", "عمود الإنارة", 0.515f, 0.420f),
                HiddenItem("castle_tower", "Castle Tower", "برج القلعة", 0.600f, 0.735f)
            )
        )
    }

    private fun handleHudOrWorldTap(screenX: Float, screenY: Float) {
        tmpVec.set(screenX, screenY, 0f)
        hudViewport.unproject(tmpVec)

        val hudX = tmpVec.x
        val hudY = tmpVec.y

        if (hudY >= worldHeight - 88f) {
            if (hudX in 1600f..1760f) {
                triggerHint()
                return
            }

            if (hudX in 1775f..1905f) {
                listener?.onExitRequested()
                return
            }

            return
        }

        tmpVec.set(screenX, screenY, 0f)
        worldViewport.unproject(tmpVec)

        val wx = tmpVec.x
        val wy = tmpVec.y

        val hit = items.firstOrNull { item ->
            !item.found &&
                Vector2.dst(
                    wx,
                    wy,
                    item.relX * worldWidth,
                    item.relY * worldHeight
                ) <= item.radius
        }

        if (hit != null) {
            hit.found = true
            score += 100

            if (hintItem == hit) {
                hintItem = null
                hintTimer = 0f
            }

            feedbackText = "+100"
            feedbackTimer = 1f
            checkCompletion()
        } else {
            mistakes++
            score = (score - 10).coerceAtLeast(0)
            feedbackText = "-10"
            feedbackTimer = 0.8f
        }
    }

    private fun triggerHint() {
        val next = items.firstOrNull { !it.found } ?: return

        hintItem = next
        hintTimer = 2.5f

        worldCamera.position.set(
            next.relX * worldWidth,
            next.relY * worldHeight,
            0f
        )

        clampCamera()
    }

    private fun checkCompletion() {
        if (items.all { it.found }) {
            completed = true
            score += 500

            val stars = when {
                mistakes <= 1 -> 3
                mistakes <= 4 -> 2
                else -> 1
            }

            if (!completionNotified) {
                completionNotified = true
                listener?.onLevelCompleted(
                    levelId,
                    score,
                    mistakes,
                    stars
                )
            }
        }
    }

    private fun clampCamera() {
        val halfW =
            worldViewport.worldWidth * worldCamera.zoom / 2f
        val halfH =
            worldViewport.worldHeight * worldCamera.zoom / 2f

        worldCamera.position.x = MathUtils.clamp(
            worldCamera.position.x,
            halfW,
            worldWidth - halfW
        )

        worldCamera.position.y = MathUtils.clamp(
            worldCamera.position.y,
            halfH,
            worldHeight - halfH
        )

        worldCamera.update()
    }

    override fun render() {
        try {
            if (startupError != null) {
                renderErrorScreen()
                return
            }

            val dt = Gdx.graphics.deltaTime

            if (hintTimer > 0f) {
                hintTimer -= dt
                if (hintTimer <= 0f) hintItem = null
            }

            if (feedbackTimer > 0f) {
                feedbackTimer -= dt
            }

            Gdx.gl.glClearColor(0.08f, 0.1f, 0.14f, 1f)
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

            worldViewport.apply()
            batch.projectionMatrix = worldCamera.combined

            batch.begin()
            batch.draw(sceneTexture, 0f, 0f, worldWidth, worldHeight)
            batch.end()

            shapeRenderer.projectionMatrix = worldCamera.combined
            shapeRenderer.begin(ShapeRenderer.ShapeType.Line)

            for (item in items) {
                if (item.found) {
                    shapeRenderer.color = Color.GREEN
                    shapeRenderer.circle(
                        item.relX * worldWidth,
                        item.relY * worldHeight,
                        item.radius * 0.75f,
                        32
                    )
                }
            }

            hintItem?.let { item ->
                shapeRenderer.color = Color.YELLOW
                val pulse = 1f + 0.15f * MathUtils.sin(hintTimer * 10f)

                shapeRenderer.circle(
                    item.relX * worldWidth,
                    item.relY * worldHeight,
                    item.radius * pulse,
                    36
                )
            }

            shapeRenderer.end()

            hudViewport.apply()
            shapeRenderer.projectionMatrix = hudCamera.combined

            shapeRenderer.begin(ShapeRenderer.ShapeType.Filled)
            shapeRenderer.color = Color(0f, 0f, 0f, 0.65f)
            shapeRenderer.rect(0f, worldHeight - 86f, worldWidth, 86f)

            shapeRenderer.color = Color(0.18f, 0.45f, 0.85f, 0.9f)
            shapeRenderer.rect(1600f, worldHeight - 74f, 160f, 60f)

            shapeRenderer.color = Color(0.75f, 0.2f, 0.2f, 0.9f)
            shapeRenderer.rect(1775f, worldHeight - 74f, 130f, 60f)
            shapeRenderer.end()

            batch.projectionMatrix = hudCamera.combined
            batch.begin()

            val foundCount = items.count { it.found }
            val statusText =
                "L$levelId | Score: $score | Found: $foundCount/${items.size} | Mistakes: $mistakes"

            font.draw(batch, statusText, 24f, worldHeight - 28f)
            font.draw(batch, "HINT", 1642f, worldHeight - 30f)
            font.draw(batch, "EXIT", 1806f, worldHeight - 30f)

            if (feedbackTimer > 0f) {
                font.draw(
                    batch,
                    feedbackText,
                    worldWidth / 2f - 40f,
                    worldHeight - 105f
                )
            }

            if (completed) {
                font.draw(
                    batch,
                    "LEVEL COMPLETE! Tap to continue",
                    worldWidth / 2f - 310f,
                    worldHeight / 2f
                )
            }

            batch.end()

        } catch (error: Throwable) {
            captureError(error)
        }
    }

    private fun renderErrorScreen() {
        Gdx.gl.glClearColor(0.12f, 0.02f, 0.02f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        if (!::batch.isInitialized || !::font.isInitialized) return

        val errorLines = (startupError ?: "Unknown error")
            .lines()
            .filter { it.isNotBlank() }
            .take(12)

        batch.projectionMatrix = hudCamera.combined
        batch.begin()

        font.color = Color.YELLOW
        font.draw(batch, "FINDO - DIAGNOSTIC ERROR", 40f, 1000f)

        font.color = Color.WHITE
        font.draw(batch, "Please take a screenshot and send it.", 40f, 940f)

        var y = 860f
        for (line in errorLines) {
            val shortLine = line.take(115)
            font.draw(batch, shortLine, 40f, y)
            y -= 55f
        }

        font.color = Color.LIGHT_GRAY
        font.draw(
            batch,
            if (errorSaved) "Log saved: findo-error.txt" else "Log could not be saved",
            40f,
            80f
        )

        batch.end()
    }

    override fun resize(width: Int, height: Int) {
        try {
            if (startupError != null) return
            worldViewport.update(width, height, false)
            hudViewport.update(width, height, true)
            clampCamera()
        } catch (error: Throwable) {
            captureError(error)
        }
    }

    override fun dispose() {
        if (::batch.isInitialized) batch.dispose()
        if (::shapeRenderer.isInitialized) shapeRenderer.dispose()
        if (::font.isInitialized) font.dispose()
        if (::sceneTexture.isInitialized) sceneTexture.dispose()
    }
}
