package com.abdalstar.findit

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch

/**
 * First milestone: prove that the libGDX engine starts on Android.
 * The next milestone will add the bilingual menu and game scene.
 */
class FindItGame : ApplicationAdapter() {
    private lateinit var batch: SpriteBatch
    private var logo: Texture? = null

    override fun create() {
        batch = SpriteBatch()
        // The app intentionally starts with a clean screen; no external assets are needed yet.
    }

    override fun render() {
        Gdx.gl.glClearColor(0.08f, 0.12f, 0.20f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        batch.begin()
        logo?.let { batch.draw(it, 0f, 0f) }
        batch.end()
    }

    override fun dispose() {
        logo?.dispose()
        batch.dispose()
    }
}
