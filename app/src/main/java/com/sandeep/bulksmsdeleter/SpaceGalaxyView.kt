package com.sandeep.bulksmsdeleter

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin
import kotlin.random.Random

/**
 * Refined, calm animated sky backdrop for optional cosmic themes:
 * - Black Starlight (`galaxy`): OLED #000000 with delicate micro-stars
 * - Midnight Sapphire (`midnight`): deep architectural navy with soft steel glow
 * - Slate Pine (`pine`): mineral charcoal with whisper-quiet sage light
 * Zero loud neon or cartoonish visuals.
 */
class SpaceGalaxyView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class Star(
        var x: Float,
        var y: Float,
        val radius: Float,
        val speed: Float,
        val phase: Float,
        val depth: Float,
        val colorIdx: Int
    )

    private data class ShootingStar(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var alpha: Float
    )

    private data class ThemeSpec(
        val bgColors: IntArray,
        val bgStops: FloatArray,
        val glow1: Int,
        val glow2: Int,
        val hasGlow: Boolean,
        val starPalette: IntArray,
        val meteorColor: Int
    )

    private val bgPaint = Paint(Paint.DITHER_FLAG)
    private val nebulaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val meteorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val fadePaint = Paint()

    private val stars = ArrayList<Star>(STAR_COUNT)
    private var meteor: ShootingStar? = null
    private var bgShader: Shader? = null
    private var nebula1: Shader? = null
    private var nebula2: Shader? = null

    private var themeId: String = AppPrefs.THEME_GALAXY
    private var activeSpec: ThemeSpec = specFor(AppPrefs.THEME_GALAXY)
    private var fadeAlpha = 0f

    private var tiltX = 0f
    private var tiltY = 0f
    private var burstEnergy = 0f
    private var lastFrameMs = 0L
    private var nextMeteorMs = 7000L
    private var running = true

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            invalidate()
            postDelayed(this, FRAME_MS)
        }
    }

    init {
        val rng = Random(42)
        repeat(STAR_COUNT) { idx ->
            val depth = 0.25f + rng.nextFloat() * 0.85f
            stars.add(
                Star(
                    x = rng.nextFloat(),
                    y = rng.nextFloat(),
                    radius = (0.45f + rng.nextFloat() * 1.3f) * depth,
                    speed = (0.0018f + rng.nextFloat() * 0.0055f) * depth,
                    phase = rng.nextFloat() * 6.283f,
                    depth = depth,
                    colorIdx = idx % 4
                )
            )
        }
    }

    private fun specFor(id: String): ThemeSpec = when (id) {
        AppPrefs.THEME_MIDNIGHT -> ThemeSpec(
            bgColors = intArrayOf(Color.parseColor("#04070E"), Color.parseColor("#0A1221"), Color.parseColor("#050912")),
            bgStops = floatArrayOf(0f, 0.5f, 1f),
            glow1 = Color.parseColor("#245E81B5"),
            glow2 = Color.parseColor("#1D384F75"),
            hasGlow = true,
            starPalette = intArrayOf(Color.parseColor("#E6ECF5"), Color.parseColor("#BDD0EB"), Color.parseColor("#9DB2D1"), Color.WHITE),
            meteorColor = Color.parseColor("#DCE6F5")
        )
        AppPrefs.THEME_PINE -> ThemeSpec(
            bgColors = intArrayOf(Color.parseColor("#040908"), Color.parseColor("#0B1412"), Color.parseColor("#050A09")),
            bgStops = floatArrayOf(0f, 0.5f, 1f),
            glow1 = Color.parseColor("#22608279"),
            glow2 = Color.parseColor("#1C3B544D"),
            hasGlow = true,
            starPalette = intArrayOf(Color.parseColor("#E4EEEC"), Color.parseColor("#B5CFC8"), Color.parseColor("#93B3AA"), Color.WHITE),
            meteorColor = Color.parseColor("#DCECE8")
        )
        else -> ThemeSpec( // Calm OLED Black Starlight
            bgColors = intArrayOf(Color.BLACK, Color.BLACK, Color.BLACK),
            bgStops = floatArrayOf(0f, 0.5f, 1f),
            glow1 = Color.TRANSPARENT,
            glow2 = Color.TRANSPARENT,
            hasGlow = false,
            starPalette = intArrayOf(Color.parseColor("#E8EAEE"), Color.parseColor("#CBD2DE"), Color.parseColor("#E6DEC8"), Color.WHITE),
            meteorColor = Color.parseColor("#EAECEF")
        )
    }

    fun setTheme(mode: String, animate: Boolean = false) {
        val changed = mode != themeId
        themeId = mode
        activeSpec = specFor(mode)
        rebuildShaders(width, height)
        if (changed && animate) {
            fadeAlpha = 0.5f
            burstEnergy = 0.35f
        }
        invalidate()
    }

    private fun rebuildShaders(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val s = activeSpec
        bgShader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), s.bgColors, s.bgStops, Shader.TileMode.CLAMP)
        if (s.hasGlow) {
            nebula1 = RadialGradient(w * 0.18f, h * 0.2f, w * 0.85f, intArrayOf(s.glow1, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            nebula2 = RadialGradient(w * 0.84f, h * 0.72f, w * 0.8f, intArrayOf(s.glow2, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        } else {
            nebula1 = null
            nebula2 = null
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShaders(w, h)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        lastFrameMs = SystemClock.uptimeMillis()
        post(frameRunnable)
    }

    override fun onDetachedFromWindow() {
        running = false
        removeCallbacks(frameRunnable)
        super.onDetachedFromWindow()
    }

    fun setTilt(ax: Float, ay: Float) {
        tiltX = (-ax / 9.8f).coerceIn(-1f, 1f)
        tiltY = (ay / 9.8f).coerceIn(-1f, 1f)
    }

    fun triggerBurst() {
        burstEnergy = 0.75f
        spawnMeteor()
    }

    fun pauseAnimation() {
        running = false
        removeCallbacks(frameRunnable)
    }

    fun resumeAnimation() {
        if (running) return
        running = true
        lastFrameMs = SystemClock.uptimeMillis()
        post(frameRunnable)
    }

    private fun spawnMeteor() {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        meteor = ShootingStar(
            x = Random.nextFloat() * w * 0.55f,
            y = Random.nextFloat() * h * 0.3f,
            vx = w * 0.82f,
            vy = h * 0.32f,
            alpha = 0.9f
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameMs).coerceIn(1L, 80L)) / 1000f
        lastFrameMs = now
        val tSec = now / 1000f
        val d = resources.displayMetrics.density

        if (burstEnergy > 0f) burstEnergy = (burstEnergy - dt * 1.1f).coerceAtLeast(0f)
        if (fadeAlpha > 0f) fadeAlpha = (fadeAlpha - dt * 2.4f).coerceAtLeast(0f)

        if (activeSpec.hasGlow) {
            bgPaint.shader = bgShader
            canvas.drawRect(0f, 0f, w, h, bgPaint)
        } else {
            canvas.drawColor(Color.BLACK)
        }

        val px = tiltX * 12f
        val py = tiltY * 12f
        nebula1?.let { sh ->
            canvas.save()
            canvas.translate(px + sin(tSec * 0.16f) * 10f, py)
            nebulaPaint.shader = sh
            canvas.drawRect(-40f, -40f, w + 40f, h + 40f, nebulaPaint)
            canvas.restore()
        }
        nebula2?.let { sh ->
            canvas.save()
            canvas.translate(-px * 0.7f, py * 0.5f + sin(tSec * 0.14f) * 10f)
            nebulaPaint.shader = sh
            canvas.drawRect(-40f, -40f, w + 40f, h + 40f, nebulaPaint)
            canvas.restore()
        }

        val speedBoost = 1f + burstEnergy * 6f
        val palette = activeSpec.starPalette
        for (s in stars) {
            s.y -= s.speed * speedBoost * dt
            if (s.y < -0.02f) {
                s.y = 1.02f
                s.x = Random.nextFloat()
            }
            val twinkle = 0.25f + 0.65f * ((sin(tSec * 1.4f + s.phase) + 1f) * 0.5f)
            val sx = s.x * w + tiltX * 18f * s.depth
            val sy = s.y * h + tiltY * 18f * s.depth
            starPaint.color = palette[s.colorIdx % palette.size]
            starPaint.alpha = ((twinkle + burstEnergy * 0.25f).coerceIn(0f, 0.9f) * 255).toInt()
            canvas.drawCircle(sx, sy, s.radius * d, starPaint)
        }

        if (meteor == null && now >= nextMeteorMs) {
            spawnMeteor()
            nextMeteorMs = now + 8000L + Random.nextLong(6000L)
        }
        meteor?.let { m ->
            m.x += m.vx * dt
            m.y += m.vy * dt
            m.alpha -= dt * 1.5f
            if (m.alpha <= 0f || m.x > w + 120f || m.y > h + 120f) {
                meteor = null
            } else {
                meteorPaint.color = activeSpec.meteorColor
                meteorPaint.alpha = (m.alpha * 180).toInt()
                meteorPaint.strokeWidth = 1.3f * d
                canvas.drawLine(m.x, m.y, m.x - m.vx * 0.09f, m.y - m.vy * 0.09f, meteorPaint)
            }
        }

        if (fadeAlpha > 0f) {
            fadePaint.color = Color.BLACK
            fadePaint.alpha = (fadeAlpha * 100).toInt()
            canvas.drawRect(0f, 0f, w, h, fadePaint)
        }
    }

    companion object {
        private const val STAR_COUNT = 120
        private const val FRAME_MS = 33L
    }
}
