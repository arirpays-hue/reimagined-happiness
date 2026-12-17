package com.cybercity.app

import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cybercity.app.engine.GameController
import com.cybercity.app.engine.GlWorldRenderer
import com.cybercity.app.model.ActiveModalSheet
import com.cybercity.app.ui.CyberHudOverlay
import com.cybercity.app.ui.GangsAndMapSheet
import com.cybercity.app.ui.RipperdocSheet
import com.cybercity.app.ui.VendorShopSheet

class MainActivity : ComponentActivity() {

    private lateinit var gameController: GameController
    private var glSurfaceView: GLSurfaceView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        gameController = GameController(applicationContext)

        val cyberColorScheme = darkColorScheme(
            primary = Color(0xFF00E5FF),
            secondary = Color(0xFFFF007F),
            tertiary = Color(0xFFFFEA00),
            background = Color(0xFF070A12),
            surface = Color(0xFF0D1322)
        )

        setContent {
            MaterialTheme(colorScheme = cyberColorScheme) {
                val ui by gameController.uiState.collectAsState()

                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            GLSurfaceView(ctx).apply {
                                setEGLContextClientVersion(3)
                                setRenderer(GlWorldRenderer(gameController))
                                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                                glSurfaceView = this
                            }
                        }
                    )

                    CyberHudOverlay(ui = ui, controller = gameController)

                    when (ui.activeModal) {
                        ActiveModalSheet.RIPPERDOC -> RipperdocSheet(ui = ui, controller = gameController)
                        ActiveModalSheet.SHOP -> VendorShopSheet(ui = ui, controller = gameController)
                        ActiveModalSheet.GANGS_AND_MAP -> GangsAndMapSheet(ui = ui, controller = gameController)
                        ActiveModalSheet.NONE -> Unit
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        glSurfaceView?.onResume()
    }

    override fun onPause() {
        gameController.saveGameNow()
        glSurfaceView?.onPause()
        super.onPause()
    }
}
