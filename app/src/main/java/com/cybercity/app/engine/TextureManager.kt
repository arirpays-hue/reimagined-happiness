package com.cybercity.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLUtils

class TextureManager(private val context: Context) {

    var whiteTex: Int = 0
        private set
    var buildingTex: Int = 0
        private set
    var roadTex: Int = 0
        private set
    var groundTex: Int = 0
        private set
    var vehicleTex: Int = 0
        private set
    var characterTex: Int = 0
        private set
    var cyberPanelTex: Int = 0
        private set

    fun initOnGlThread() {
        whiteTex = createSolidTexture(Color.WHITE)
        buildingTex = loadAssetTexture("building_facade", Color.rgb(30, 38, 52))
        roadTex = loadAssetTexture("road_asphalt", Color.rgb(24, 28, 36))
        groundTex = loadAssetTexture("ground_concrete", Color.rgb(36, 42, 50))
        vehicleTex = loadAssetTexture("vehicle_chassis", Color.rgb(185, 192, 204))
        characterTex = loadAssetTexture("character_armor", Color.rgb(112, 120, 134))
        cyberPanelTex = loadAssetTexture("cyber_panel", Color.rgb(66, 76, 92))
    }

    /**
     * Checks assets/textures/<baseName> with .jpg -> .webp -> .png priority,
     * so dropping Nano Banana .jpg textures into assets/textures/ overrides the bundled PNGs automatically.
     */
    private fun loadAssetTexture(baseName: String, fallbackColor: Int): Int {
        val candidates = listOf(
            "textures/$baseName.jpg",
            "textures/$baseName.jpeg",
            "textures/$baseName.webp",
            "textures/$baseName.png"
        )
        for (path in candidates) {
            try {
                context.assets.open(path).use { stream ->
                    val opts = BitmapFactory.Options().apply { inScaled = false }
                    val bmp = BitmapFactory.decodeStream(stream, null, opts)
                    if (bmp != null) {
                        val texId = uploadBitmap(bmp)
                        bmp.recycle()
                        return texId
                    }
                }
            } catch (_: Exception) {
                // Try next extension
            }
        }
        return createSolidTexture(fallbackColor)
    }

    private fun createSolidTexture(argbColor: Int): Int {
        val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(argbColor)
        val texId = uploadBitmap(bmp)
        bmp.recycle()
        return texId
    }

    private fun uploadBitmap(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return texId
    }
}
