package com.abdalstar.findit

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.FitViewport
import com.badlogic.gdx.input.GestureDetector
import java.util.Locale

/** Phase 5: first playable hidden-object scene (Amusement Park). */
class FindItGame : ApplicationAdapter() {
    private data class Target(val en: String, val ar: String, val x: Float, val y: Float, var found: Boolean = false)

    private val worldW = 1920f
    private val worldH = 1080f
    private lateinit var camera: OrthographicCamera
    private lateinit var viewport: FitViewport
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var scene: Texture
    private var zoom = 1f
    private var score = 0
    private var mistakes = 0
    private var completed = false
    private val arabic get() = Locale.getDefault().language == "ar"
    private val targets = mutableListOf(
        Target("Ferris wheel star", "نجمة العجلة", .400f, .765f),
        Target("Colorful balloons", "بالونات ملونة", .250f, .640f),
        Target("Popcorn cart", "عربة الفشار", .615f, .420f),
        Target("Carousel horse", "حصان الدوّامة", .805f, .485f),
        Target("White duck", "البطة البيضاء", .210f, .165f),
        Target("Front bench", "المقعد الأمامي", .510f, .180f),
        Target("Beach ball", "كرة الشاطئ", .880f, .105f),
        Target("Red fire hydrant", "صنبور الإطفاء الأحمر", .960f, .080f),
        Target("Black lamp post", "عمود الإنارة الأسود", .515f, .420f),
        Target("Castle tower", "برج القلعة", .600f, .735f)
    )

    override fun create() {
        camera = OrthographicCamera()
        viewport = FitViewport(worldW, worldH, camera)
        camera.position.set(worldW / 2f, worldH / 2f, 0f)
        batch = SpriteBatch()
        shapes = ShapeRenderer()
        font = BitmapFont().apply { data.setScale(1.8f) }
        scene = Texture(Gdx.files.internal("amusement_park.png"))
        val gestures = GestureDetector(object : GestureDetector.GestureListener {
            override fun touchDown(x: Float, y: Float, pointer: Int, button: Int) = false
            override fun tap(x: Float, y: Float, count: Int, button: Int): Boolean {
                val p = viewport.unproject(Vector2(x, y))
                if (p.y < 65f || p.y > 900f) return true
                val hit = targets.firstOrNull { !it.found &&
                    kotlin.math.abs(p.x - it.x * worldW) < 70f / zoom &&
                    kotlin.math.abs(p.y - it.y * worldH) < 70f / zoom }
                if (hit != null) {
                    hit.found = true
                    score += 100
                    if (targets.all { it.found }) { completed = true; score += 500 }
                } else mistakes++
                return true
            }
            override fun longPress(x: Float, y: Float) = false
            override fun fling(vx: Float, vy: Float, button: Int) = false
            override fun pan(x: Float, y: Float, dx: Float, dy: Float): Boolean {
                if (zoom < 1f) { camera.position.add(-dx * zoom, dy * zoom, 0f); clampCamera() }
                return true
            }
            override fun panStop(x: Float, y: Float, pointer: Int, button: Int) = false
            override fun zoom(initialDistance: Float, distance: Float): Boolean {
                zoom = (zoom * initialDistance / distance).coerceIn(0.45f, 1f)
                camera.zoom = zoom
                clampCamera()
                return true
            }
          
          override fun pinch(
                initialPointer1: Vector2,
                    initialPointer2: Vector2,
                        pointer1: Vector2,
                            pointer2: Vector2
          ): Boolean {
                return true
          }
          
          )
           override fun pinchStop() = Unit
        })
        Gdx.input.inputProcessor = InputMultiplexer(gestures)
    }

    private fun clampCamera() {
        val halfW = worldW * camera.zoom / 2f
        val halfH = worldH * camera.zoom / 2f
        camera.position.x = camera.position.x.coerceIn(halfW, worldW - halfW)
        camera.position.y = camera.position.y.coerceIn(halfH, worldH - halfH)
        camera.update()
    }

    override fun resize(width: Int, height: Int) { viewport.update(width, height, true) }

    override fun render() {
        Gdx.gl.glClearColor(.035f, .075f, .14f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        viewport.apply()
        camera.update()
        batch.projectionMatrix = camera.combined
        batch.begin()
        batch.draw(scene, 0f, 0f, worldW, worldH)
        font.color.set(com.badlogic.gdx.graphics.Color.WHITE)
        font.draw(batch, if (arabic) "فايندو  |  مدينة الملاهي" else "FINDO  |  AMUSEMENT PARK", 45f, 1035f)
        font.draw(batch, if (arabic) "تم العثور: ${targets.count { it.found }} / 10     النقاط: $score" else "Found: ${targets.count { it.found }} / 10     Score: $score", 45f, 985f)
        val remaining = targets.filter { !it.found }
        val shown = remaining.take(5)
        shown.forEachIndexed { i, t -> font.draw(batch, "${i + 1}. ${if (arabic) t.ar else t.en}", 55f + (i % 2) * 900f, 160f - (i / 2) * 42f) }
        if (completed) font.draw(batch, if (arabic) "أحسنت! أكملت المرحلة  +500" else "WELL DONE! LEVEL COMPLETE  +500", 560f, 250f)
        batch.end()

        shapes.projectionMatrix = camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color.set(com.badlogic.gdx.graphics.Color.GOLD)
        targets.filter { it.found }.forEach { shapes.circle(it.x * worldW, it.y * worldH, 42f, 32) }
        shapes.end()

        // Keep the mistake count visible without introducing a timer.
        batch.begin()
        font.draw(batch, if (arabic) "الأخطاء: $mistakes" else "Mistakes: $mistakes", 1510f, 1035f)
        batch.end()
    }

    override fun dispose() { batch.dispose(); shapes.dispose(); font.dispose(); scene.dispose() }
}
