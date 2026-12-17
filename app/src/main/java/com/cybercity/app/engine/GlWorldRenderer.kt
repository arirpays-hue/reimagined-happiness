package com.cybercity.app.engine

import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.cybercity.app.model.CharacterRole
import com.cybercity.app.model.SecurityNodeType
import com.cybercity.app.model.WeatherType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

class GlWorldRenderer(
    private val controller: GameController
) : GLSurfaceView.Renderer {

    private var programId = 0
    private var uMvpLoc = 0
    private var uModelLoc = 0
    private var uColorLoc = 0
    private var uEmissiveLoc = 0
    private var uFogColorLoc = 0
    private var uFogDensityLoc = 0
    private var uCamPosLoc = 0
    private var uScannerTintLoc = 0

    private var cubeVbo = 0
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastTimeNs = System.nanoTime()
    private var animTime = 0f

    // 36 vertices * 6 floats (pos xyz + normal xyz) for a unit cube centered at origin [-0.5, 0.5]
    private val cubeVertices = floatArrayOf(
        // Front (+Z)
        -0.5f,-0.5f, 0.5f, 0f,0f,1f,  0.5f,-0.5f, 0.5f, 0f,0f,1f,  0.5f, 0.5f, 0.5f, 0f,0f,1f,
        -0.5f,-0.5f, 0.5f, 0f,0f,1f,  0.5f, 0.5f, 0.5f, 0f,0f,1f, -0.5f, 0.5f, 0.5f, 0f,0f,1f,
        // Back (-Z)
         0.5f,-0.5f,-0.5f, 0f,0f,-1f, -0.5f,-0.5f,-0.5f, 0f,0f,-1f, -0.5f, 0.5f,-0.5f, 0f,0f,-1f,
         0.5f,-0.5f,-0.5f, 0f,0f,-1f, -0.5f, 0.5f,-0.5f, 0f,0f,-1f,  0.5f, 0.5f,-0.5f, 0f,0f,-1f,
        // Left (-X)
        -0.5f,-0.5f,-0.5f,-1f,0f,0f, -0.5f,-0.5f, 0.5f,-1f,0f,0f, -0.5f, 0.5f, 0.5f,-1f,0f,0f,
        -0.5f,-0.5f,-0.5f,-1f,0f,0f, -0.5f, 0.5f, 0.5f,-1f,0f,0f, -0.5f, 0.5f,-0.5f,-1f,0f,0f,
        // Right (+X)
         0.5f,-0.5f, 0.5f, 1f,0f,0f,  0.5f,-0.5f,-0.5f, 1f,0f,0f,  0.5f, 0.5f,-0.5f, 1f,0f,0f,
         0.5f,-0.5f, 0.5f, 1f,0f,0f,  0.5f, 0.5f,-0.5f, 1f,0f,0f,  0.5f, 0.5f, 0.5f, 1f,0f,0f,
        // Top (+Y)
        -0.5f, 0.5f, 0.5f, 0f,1f,0f,  0.5f, 0.5f, 0.5f, 0f,1f,0f,  0.5f, 0.5f,-0.5f, 0f,1f,0f,
        -0.5f, 0.5f, 0.5f, 0f,1f,0f,  0.5f, 0.5f,-0.5f, 0f,1f,0f, -0.5f, 0.5f,-0.5f, 0f,1f,0f,
        // Bottom (-Y)
        -0.5f,-0.5f,-0.5f, 0f,-1f,0f, 0.5f,-0.5f,-0.5f, 0f,-1f,0f,  0.5f,-0.5f, 0.5f, 0f,-1f,0f,
        -0.5f,-0.5f,-0.5f, 0f,-1f,0f, 0.5f,-0.5f, 0.5f, 0f,-1f,0f, -0.5f,-0.5f, 0.5f, 0f,-1f,0f
    )

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        val vs = """
            #version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            uniform mat4 uMvp;
            uniform mat4 uModel;
            out vec3 vNormal;
            out vec3 vWorldPos;
            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = mat3(uModel) * aNormal;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """.trimIndent()

        val fs = """
            #version 300 es
            precision mediump float;
            in vec3 vNormal;
            in vec3 vWorldPos;
            uniform vec3 uColor;
            uniform float uEmissive;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCamPos;
            uniform float uScannerTint;
            out vec4 fragColor;
            void main() {
                vec3 n = normalize(vNormal);
                vec3 lightDir = normalize(vec3(0.45, 0.85, 0.3));
                float diff = max(dot(n, lightDir), 0.25);
                vec3 base = uColor * mix(diff, 1.35, uEmissive);
                float dist = length(vWorldPos - uCamPos);
                float fogFactor = clamp(exp(-pow(dist * uFogDensity, 1.45)), 0.0, 1.0);
                vec3 lit = mix(uFogColor, base, fogFactor);
                if (uScannerTint > 0.01) {
                    float scanLine = 0.08 * sin(vWorldPos.y * 8.0);
                    lit = mix(lit, vec3(0.0, 0.85, 0.95) * (0.45 + scanLine), uScannerTint * 0.28);
                }
                fragColor = vec4(lit, 1.0);
            }
        """.trimIndent()

        programId = linkProgram(compileShader(GLES30.GL_VERTEX_SHADER, vs), compileShader(GLES30.GL_FRAGMENT_SHADER, fs))
        uMvpLoc = GLES30.glGetUniformLocation(programId, "uMvp")
        uModelLoc = GLES30.glGetUniformLocation(programId, "uModel")
        uColorLoc = GLES30.glGetUniformLocation(programId, "uColor")
        uEmissiveLoc = GLES30.glGetUniformLocation(programId, "uEmissive")
        uFogColorLoc = GLES30.glGetUniformLocation(programId, "uFogColor")
        uFogDensityLoc = GLES30.glGetUniformLocation(programId, "uFogDensity")
        uCamPosLoc = GLES30.glGetUniformLocation(programId, "uCamPos")
        uScannerTintLoc = GLES30.glGetUniformLocation(programId, "uScannerTint")

        val vboArr = IntArray(1)
        GLES30.glGenBuffers(1, vboArr, 0)
        cubeVbo = vboArr[0]
        val fb: FloatBuffer = ByteBuffer.allocateDirect(cubeVertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(cubeVertices)
        fb.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, cubeVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, cubeVertices.size * 4, fb, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 68f, aspect, 0.25f, 240f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastTimeNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
        lastTimeNs = now
        animTime += dt

        controller.stepFrame(dt)

        val clock = controller.clockAndMissions.clock
        val dayFactor = computeDayLightFactor(clock.hourFloat)
        val fogR = 0.03f + dayFactor * 0.22f
        val fogG = 0.04f + dayFactor * 0.28f
        val fogB = 0.09f + dayFactor * 0.36f
        val fogDensity = when (clock.weather) {
            WeatherType.CLEAR -> 0.0065f
            WeatherType.HAZE -> 0.0095f
            WeatherType.NEON_RAIN -> 0.0115f
            WeatherType.CYBER_FOG -> 0.0155f
        }

        GLES30.glClearColor(fogR, fogG, fogB, 1.0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        GLES30.glUseProgram(programId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, cubeVbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)

        val inVehicle = controller.vehiclePhysics.activeVehicle != null
        val yaw = controller.playerYawRad
        val pitch = controller.playerPitchRad
        val camX: Float
        val camY: Float
        val camZ: Float
        val lookX: Float
        val lookY: Float
        val lookZ: Float

        if (inVehicle) {
            camX = controller.playerX - sin(yaw) * 8.2f
            camY = 3.6f
            camZ = controller.playerZ + cos(yaw) * 8.2f
            lookX = controller.playerX + sin(yaw) * 6.0f
            lookY = 1.4f
            lookZ = controller.playerZ - cos(yaw) * 6.0f
        } else {
            camX = controller.playerX
            camY = controller.playerY + 1.65f
            camZ = controller.playerZ
            lookX = camX + sin(yaw) * cos(pitch)
            lookY = camY + sin(pitch)
            lookZ = camZ - cos(yaw) * cos(pitch)
        }

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES30.glUniform3f(uFogColorLoc, fogR, fogG, fogB)
        GLES30.glUniform1f(uFogDensityLoc, fogDensity)
        GLES30.glUniform3f(uCamPosLoc, camX, camY, camZ)
        GLES30.glUniform1f(uScannerTintLoc, if (controller.quickhackEngine.scannerActive) 1.0f else 0.0f)

        // 1. Ground plane
        drawBox(0f, -0.25f, 0f, 230f, 0.5f, 230f, 0f, 0.06f, 0.07f, 0.10f, 0.0f)

        // 2. Neon Roads & Center Lane Stripes
        for (road in controller.world.roads) {
            drawBox(road.cx, 0.02f, road.cz, road.halfW * 2f, 0.06f, road.halfD * 2f, 0f, 0.09f, 0.10f, 0.14f, 0.05f)
            val isVertical = road.halfD > road.halfW
            drawBox(
                road.cx, 0.06f, road.cz,
                if (isVertical) 0.25f else road.halfW * 2f,
                0.04f,
                if (isVertical) road.halfD * 2f else 0.25f,
                0f, 0.0f, 0.8f, 0.95f, 0.85f
            )
        }

        // 3. Streamed City Skyscrapers & Glowing Neon Strips
        val buildings = controller.world.getVisibleBuildings(camX, camZ, 130f)
        for (b in buildings) {
            drawBox(b.cx, b.height * 0.5f, b.cz, b.halfW * 2f, b.height, b.halfD * 2f, 0f, b.bodyR, b.bodyG, b.bodyB, 0.05f)
            drawBox(b.cx, b.height + 0.35f, b.cz, b.halfW * 2.04f, 0.65f, b.halfD * 2.04f, 0f, b.neonR, b.neonG, b.neonB, 1.0f)
            val midH = (b.height * 0.55f).coerceAtLeast(4f)
            drawBox(b.cx, midH, b.cz, b.halfW * 2.05f, 0.45f, b.halfD * 2.05f, 0f, b.neonR, b.neonG, b.neonB, 0.95f)
        }

        // 4. Ripperdoc Clinics & Vendor Beacons
        val pulse = 0.65f + 0.35f * sin(animTime * 4f)
        for (clinic in controller.catalog.ripperdocs) {
            val (r, g, b) = hexToRgb(clinic.colorHex)
            drawBox(clinic.x, 2.2f, clinic.z, 3.6f, 4.4f, 3.6f, 0f, 0.12f, 0.16f, 0.22f, 0.1f)
            drawBox(clinic.x, 4.6f, clinic.z, 3.9f, 0.45f, 3.9f, 0f, r, g, b, 1.0f)
            drawBox(clinic.x, 14f, clinic.z, 0.5f * pulse, 28f, 0.5f * pulse, animTime, r, g, b, 1.0f)
        }
        for (vendor in controller.catalog.vendors) {
            val (r, g, b) = hexToRgb(vendor.colorHex)
            drawBox(vendor.x, 1.9f, vendor.z, 3.2f, 3.8f, 3.2f, 0f, 0.14f, 0.14f, 0.18f, 0.1f)
            drawBox(vendor.x, 4.0f, vendor.z, 3.5f, 0.4f, 3.5f, 0f, r, g, b, 1.0f)
            drawBox(vendor.x, 11f, vendor.z, 0.38f, 22f, 0.38f, -animTime, r, g, b, 0.95f)
        }

        // 5. Security Nodes (Cameras, Turrets, ATMs)
        for (node in controller.aiDirector.securityNodes) {
            val (r, g, b) = when {
                node.isDisabled -> Triple(0.35f, 0.35f, 0.35f)
                node.isFriendly -> Triple(0.05f, 1.0f, 0.45f)
                node.type == SecurityNodeType.ATM_SAFE -> if (node.isLooted) Triple(0.3f, 0.3f, 0.3f) else Triple(1.0f, 0.85f, 0.1f)
                node.type == SecurityNodeType.TURRET -> Triple(1.0f, 0.2f, 0.2f)
                else -> Triple(0.0f, 0.9f, 1.0f)
            }
            val scale = if (node.type == SecurityNodeType.ATM_SAFE) 1.1f else 0.75f
            drawBox(node.x, node.y, node.z, scale, scale * 1.4f, scale, animTime * 0.5f, r, g, b, 0.85f)
        }

        // 6. Vehicles (with neon underglow & police lightbars)
        val sirenBlue = (sin(animTime * 14f) > 0f)
        for (v in controller.vehiclePhysics.vehicles) {
            if (v.health <= 0f) continue
            val (r, g, b) = hexToRgb(v.def.colorHex)
            val isBike = v.def.type.name == "MOTORCYCLE"
            val w = if (isBike) 0.95f else 2.2f
            val h = if (isBike) 1.1f else 1.35f
            val len = if (isBike) 2.5f else 4.5f
            drawBox(v.x, h * 0.5f, v.z, w, h, len, v.yaw, r, g, b, 0.35f)
            drawBox(v.x, 0.12f, v.z, w * 1.08f, 0.14f, len * 1.04f, v.yaw, r, g, b, 1.0f)
            if (v.isPoliceChaser || v.def.type.name == "POLICE_INTERCEPTOR") {
                drawBox(
                    v.x, h + 0.22f, v.z, 1.2f, 0.24f, 0.4f, v.yaw,
                    if (sirenBlue) 0.1f else 1.0f, 0.15f, if (sirenBlue) 1.0f else 0.15f, 1.0f
                )
            }
        }

        // 7. Characters / Enemies / NCPD / SWAT / MaxTac / Drones
        for (e in controller.aiDirector.entities) {
            if (!e.isAlive) continue
            val (r, g, b) = hexToRgb(e.def.colorHex)
            val emissive = if (e.isMissionTarget || e.def.role == CharacterRole.MAXTAC || e.def.role == CharacterRole.GANG_BOSS) 0.85f else 0.35f
            if (e.def.role == CharacterRole.DRONE) {
                val bob = sin(animTime * 5f + e.uid) * 0.25f
                drawBox(e.x, e.y + bob, e.z, 1.1f, 0.55f, 1.1f, animTime * 2f, r, g, b, 0.95f)
            } else {
                val scale = if (e.def.role == CharacterRole.GANG_BOSS || e.def.role == CharacterRole.MAXTAC) 1.28f else 1.0f
                drawBox(e.x, 0.95f * scale, e.z, 0.72f * scale, 1.75f * scale, 0.58f * scale, e.yaw, r, g, b, emissive)
                drawBox(e.x, 1.95f * scale, e.z, 0.45f * scale, 0.35f * scale, 0.45f * scale, e.yaw, 1f, 0.95f, 0.9f, 0.9f)
            }
        }

        // 8. Ground Loot Drops
        for (drop in controller.combat.groundLoot) {
            if (!drop.active) continue
            drawBox(drop.x, 0.7f, drop.z, 0.42f, 1.1f, 0.42f, animTime * 2.5f, 1.0f, 0.85f, 0.1f, 1.0f)
        }

        // 9. Pooled Projectile Tracers
        for (p in controller.combat.projectiles) {
            if (!p.active) continue
            drawBox(p.x, p.y, p.z, 0.18f, 0.18f, 0.55f, atan2(p.vx, -p.vz), p.r, p.g, p.b, 1.0f)
        }

        // 10. Quickhack Beams
        for (beam in controller.quickhackEngine.activeBeams) {
            val mx = (beam.sx + beam.tx) * 0.5f
            val my = (beam.sy + beam.ty) * 0.5f
            val mz = (beam.sz + beam.tz) * 0.5f
            val len = sqrt((beam.tx - beam.sx).pow(2) + (beam.ty - beam.sy).pow(2) + (beam.tz - beam.sz).pow(2))
            drawBox(mx, my, mz, 0.12f, 0.12f, len, atan2(beam.tx - beam.sx, -(beam.tz - beam.sz)), beam.r, beam.g, beam.b, 1.0f)
        }

        // 11. Active Waypoint Beacon
        val ui = controller.uiState.value
        if (ui.waypointX != null && ui.waypointZ != null) {
            drawBox(ui.waypointX, 22f, ui.waypointZ, 0.75f, 44f, 0.75f, animTime * 2f, 1.0f, 0.92f, 0.0f, 1.0f)
        }

        // 12. Rain streaks in NEON_RAIN weather
        if (clock.weather == WeatherType.NEON_RAIN) {
            for (i in 0 until 24) {
                val angle = i * 0.26f
                val dist = 5f + (i % 5) * 4f
                val rx = camX + cos(angle) * dist
                val rz = camZ + sin(angle) * dist
                val ry = 14f - ((animTime * 22f + i * 2.3f) % 14f)
                drawBox(rx, ry, rz, 0.03f, 0.9f, 0.03f, 0f, 0.45f, 0.85f, 1.0f, 0.9f)
            }
        }

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        yawRad: Float,
        r: Float, g: Float, b: Float,
        emissive: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (yawRad != 0f) {
            Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
        }
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES30.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uColorLoc, r, g, b)
        GLES30.glUniform1f(uEmissiveLoc, emissive)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 36)
    }

    private fun computeDayLightFactor(hour: Float): Float {
        return when {
            hour in 7f..17f -> 1.0f
            hour in 5f..7f -> (hour - 5f) / 2f
            hour in 17f..19.5f -> 1f - ((hour - 17f) / 2.5f)
            else -> 0.0f
        }
    }

    private fun hexToRgb(hex: String): Triple<Float, Float, Float> {
        return try {
            val c = Color.parseColor(hex)
            Triple(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
        } catch (_: Exception) {
            Triple(0f, 0.9f, 1f)
        }
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        return shader
    }

    private fun linkProgram(vs: Int, fs: Int): Int {
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }
}
