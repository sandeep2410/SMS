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
 * Lightweight animated cosmic sky background supporting multiple swipeable themes.
 * Default theme (`galaxy`) is a pure OLED death-black sky (#000000) filled with
 * crisp twinkling stars, subtle 4-point sparkles, parallax tilt, and shooting stars.
 * Zero external dependencies.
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
        val colorIdx: Int,
        val sparkle: Boolean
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
        val glow3: Int,
        val hasGlow: Boolean,
        val starPalette: IntArray,
        val meteorColor: Int
    )

    private val bgPaint = Paint(Paint.DITHER_FLAG)
    private val nebulaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }
    private val meteorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }
    private val fadePaint = Paint()

    private val stars = ArrayList<Star>(STAR_COUNT)
    private var meteor: ShootingStar? = null
    private var bgShader: Shader? = null
    private var nebula1: Shader? = null
    private var nebula2: Shader? = null
    private var nebula3: Shader? = null

    private var themeId: String = AppPrefs.THEME_GALAXY
    private var activeSpec: ThemeSpec = specFor(AppPrefs.THEME_GALAXY)
    private var fadeAlpha = 0f // brief velvet fade when switching themes

    private var tiltX = 0f
    private var tiltY = 0f
    private var burstEnergy = 0f
    private var lastFrameMs = 0L
    private var nextMeteorMs = 3000L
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
            val depth = 0.25f + rng.nextFloat() * 0.95f
            stars.add(
                Star(
                    x = rng.nextFloat(),
                    y = rng.nextFloat(),
                    radius = (0.55f + rng.nextFloat() * 1.95f) * depth,
                    speed = (0.0025f + rng.nextFloat() * 0.009f) * depth,
                    phase = rng.nextFloat() * 6.283f,
                    depth = depth,
                    colorIdx = idx % 5,
                    sparkle = idx % 14 == 0 && depth > 0.72f
                )
            )
        }
    }

    private fun specFor(id: String): ThemeSpec = when (id) {
        AppPrefs.THEME_NEBULA -> ThemeSpec(
            bgColors = intArrayOf(
                Color.parseColor("#030510"),
                Color.parseColor("#0B1130"),
                Color.parseColor("#1A1042"),
                Color.parseColor("#060718")
            ),
            bgStops = floatArrayOf(0f, 0.36f, 0.72f, 1f),
            glow1 = Color.parseColor("#4438BDF8"),
            glow2 = Color.parseColor("#4A8B5CF6"),
            glow3 = Color.parseColor("#34F472B6"),
            hasGlow = true,
            starPalette = intArrayOf(
                Color.WHITE,
                Color.parseColor("#BAE6FD"),
                Color.parseColor("#DDD6FE"),
                Color.parseColor("#FBCFE8"),
                Color.parseColor("#7DD3FC")
            ),
            meteorColor = Color.parseColor("#E0F2FE")
        )
        AppPrefs.THEME_AURORA -> ThemeSpec(
            bgColors = intArrayOf(
                Color.parseColor("#000405"),
                Color.parseColor("#031317"),
                Color.parseColor("#041F1E"),
                Color.parseColor("#010608")
            ),
            bgStops = floatArrayOf(0f, 0.35f, 0.68f, 1f),
            glow1 = Color.parseColor("#4810B981"),
            glow2 = Color.parseColor("#3E06B6D4"),
            glow3 = Color.parseColor("#3634D399"),
            hasGlow = true,
            starPalette = intArrayOf(
                Color.WHITE,
                Color.parseColor("#A7F3D0"),
                Color.parseColor("#99F6E4"),
                Color.parseColor("#CFFAFE"),
                Color.parseColor("#6EE7B7")
            ),
            meteorColor = Color.parseColor("#A7F3D0")
        )
        AppPrefs.THEME_CRIMSON -> ThemeSpec(
            bgColors = intArrayOf(
                Color.parseColor("#040103"),
                Color.parseColor("#16050D"),
                Color.parseColor("#240A12"),
                Color.parseColor("#090306")
            ),
            bgStops = floatArrayOf(0f, 0.38f, 0.72f, 1f),
            glow1 = Color.parseColor("#44E11D48"),
            glow2 = Color.parseColor("#3CF97316"),
            glow3 = Color.parseColor("#34BE123C"),
            hasGlow = true,
            starPalette = intArrayOf(
                Color.WHITE,
                Color.parseColor("#FECDD3"),
                Color.parseColor("#FED7AA"),
                Color.parseColor("#FDE68A"),
                Color.parseColor("#FDA4AF")
            ),
            meteorColor = Color.parseColor("#FED7AA")
        )
        AppPrefs.THEME_OCEAN -> ThemeSpec(
            bgColors = intArrayOf(
                Color.parseColor("#000208"),
                Color.parseColor("#031024"),
                Color.parseColor("#052036"),
                Color.parseColor("#01060D")
            ),
            bgStops = floatArrayOf(0f, 0.4f, 0.74f, 1f),
            glow1 = Color.parseColor("#420EA5E9"),
            glow2 = Color.parseColor("#402DD4BF"),
            glow3 = Color.parseColor("#303B82F6"),
            hasGlow = true,
            starPalette = intArrayOf(
                Color.WHITE,
                Color.parseColor("#BAE6FD"),
                Color.parseColor("#99F6E4"),
                Color.parseColor("#67E8F9"),
                Color.parseColor("#93C5FD")
            ),
            meteorColor = Color.parseColor("#67E8F9")
        )
        AppPrefs.THEME_GOLD -> ThemeSpec(
            bgColors = intArrayOf(
                Color.parseColor("#000000"),
                Color.parseColor("#080603"),
                Color.parseColor("#0F0B04"),
                Color.parseColor("#000000")
            ),
            bgStops = floatArrayOf(0f, 0.42f, 0.72f, 1f),
            glow1 = Color.parseColor("#2EFBBF24"),
            glow2 = Color.parseColor("#22F59E0B"),
            glow3 = Color.parseColor("#1EFDE68A"),
            hasGlow = true,
            starPalette = intArrayOf(
                Color.parseColor("#FFFBEB"),
                Color.parseColor("#FDE68A"),
                Color.parseColor("#FCD34D"),
                Color.WHITE,
                Color.parseColor("#FED7AA")
            ),
            meteorColor = Color.parseColor("#FDE68A")
        )
        else -> ThemeSpec( // Pure OLED Death Black sky + crisp twinkling stars
            bgColors = intArrayOf(
                Color.BLACK,
                Color.BLACK,
                Color.parseColor("#020206"),
                Color.BLACK
            ),
            bgStops = floatArrayOf(0f, 0.45f, 0.78f, 1f),
            glow1 = Color.TRANSPARENT,
            glow2 = Color.TRANSPARENT,
            glow3 = Color.TRANSPARENT,
            hasGlow = false,
            starPalette = intArrayOf(
                Color.WHITE,
                Color.parseColor("#F8FAFC"),
                Color.parseColor("#DCEBFF"),
                Color.parseColor("#FFF6D6"),
                Color.parseColor("#C7D2FE")
            ),
            meteorColor = Color.WHITE
        )
    }

    fun setTheme(mode: String, animate: Boolean = false) {
        val changed = mode != themeId
        themeId = mode
        activeSpec = specFor(mode)
        rebuildShaders(width, height)
        if (changed && animate) {
            fadeAlpha = 0.65f
            burstEnergy = 0.72f
            spawnMeteor()
        }
        invalidate()
    }

    private fun rebuildShaders(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val spec = activeSpec
        bgShader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            spec.bgColors,
            spec.bgStops,
            Shader.TileMode.CLAMP
        )
        if (spec.hasGlow) {
            nebula1 = RadialGradient(
                w * 0.22f, h * 0.22f, w * 0.78f,
                intArrayOf(spec.glow1, Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            nebula2 = RadialGradient(
                w * 0.82f, h * 0.50f, w * 0.72f,
                intArrayOf(spec.glow2, Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            nebula3 = RadialGradient(
                w * 0.42f, h * 0.85f, w * 0.68f,
                intArrayOf(spec.glow3, Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
        } else {
            nebula1 = null
            nebula2 = null
            nebula3 = null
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
        burstEnergy = 1f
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
            y = Random.nextFloat() * h * 0.35f,
            vx = w * 0.90f,
            vy = h * 0.36f,
            alpha = 1f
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
        val density = resources.displayMetrics.density

        if (burstEnergy > 0f) {
            burstEnergy = (burstEnergy - dt * 1.15f).coerceAtLeast(0f)
        }
        if (fadeAlpha > 0f) {
            fadeAlpha = (fadeAlpha - dt * 2.2f).coerceAtLeast(0f)
        }

        // 1. Sky backdrop (pure #000000 for Black Stars default)
        if (activeSpec.hasGlow) {
            bgPaint.shader = bgShader
            canvas.drawRect(0f, 0f, w, h, bgPaint)
        } else {
            canvas.drawColor(Color.BLACK)
        }

        // 2. Drifting nebula / aurora / glow ribbons
        val px = tiltX * 18f
        val py = tiltY * 18f
        if (activeSpec.hasGlow) {
            nebula1?.let { sh ->
                canvas.save()
                canvas.translate(px + sin(tSec * 0.25f) * 18f, py + sin(tSec * 0.18f) * 12f)
                nebulaPaint.shader = sh
                canvas.drawRect(-60f, -60f, w + 60f, h + 60f, nebulaPaint)
                canvas.restore()
            }
            nebula2?.let { sh ->
                canvas.save()
                canvas.translate(-px * 0.8f + sin(tSec * 0.2f + 1.5f) * 20f, py * 0.6f)
                nebulaPaint.shader = sh
                canvas.drawRect(-60f, -60f, w + 60f, h + 60f, nebulaPaint)
                canvas.restore()
            }
            nebula3?.let { sh ->
                canvas.save()
                canvas.translate(px * 0.5f, -py * 0.7f + sin(tSec * 0.22f + 3f) * 14f)
                nebulaPaint.shader = sh
                canvas.drawRect(-60f, -60f, w + 60f, h + 60f, nebulaPaint)
                canvas.restore()
            }
        }

        // 3. Crisp twinkling stars (160 stars for rich deep-space sky)
        val speedBoost = 1f + burstEnergy * 9f
        val palette = activeSpec.starPalette
        for (s in stars) {
            s.y -= s.speed * speedBoost * dt
            if (s.y < -0.02f) {
                s.y = 1.02f
                s.x = Random.nextFloat()
            }
            val twinkle = 0.28f + 0.72f * ((sin(tSec * 2.1f + s.phase) + 1f) * 0.5f)
            val sx = s.x * w + tiltX * 28f * s.depth
            val sy = s.y * h + tiltY * 28f * s.depth
            val alpha = ((twinkle + burstEnergy * 0.35f).coerceIn(0f, 1f) * 255).toInt()
            val starColor = palette[s.colorIdx % palette.size]
            val r = s.radius * density * (1f + burstEnergy * 0.35f)
            starPaint.color = starColor
            starPaint.alpha = alpha
            canvas.drawCircle(sx, sy, r, starPaint)

            if (s.sparkle && twinkle > 0.62f) {
                val len = r * 3.4f
                sparklePaint.color = starColor
                sparklePaint.alpha = (alpha * 0.65f).toInt()
                sparklePaint.strokeWidth = 0.9f * density
                canvas.drawLine(sx - len, sy, sx + len, sy, sparklePaint)
                canvas.drawLine(sx, sy - len, sx, sy + len, sparklePaint)
            }
        }

        // 4. Shooting star
        if (meteor == null && now >= nextMeteorMs) {
            spawnMeteor()
            nextMeteorMs = now + 4500L + Random.nextLong(5000L)
        }
        meteor?.let { m ->
            m.x += m.vx * dt
            m.y += m.vy * dt
            m.alpha -= dt * 1.4f
            if (m.alpha <= 0f || m.x > w + 140f || m.y > h + 140f) {
                meteor = null
            } else {
                meteorPaint.color = activeSpec.meteorColor
                meteorPaint.alpha = (m.alpha * 235).toInt()
                meteorPaint.strokeWidth = 2.0f * density
                canvas.drawLine(m.x, m.y, m.x - m.vx * 0.11f, m.y - m.vy * 0.11f, meteorPaint)
            }
        }

        // 5. Soft fade settle on theme swipe
        if (fadeAlpha > 0f) {
            fadePaint.color = Color.BLACK
            fadePaint.alpha = (fadeAlpha * 110).toInt()
            canvas.drawRect(0f, 0f, w, h, fadePaint)
        }
    }

    companion object {
        private const val STAR_COUNT = 160
        private const val FRAME_MS = 33L // ~30 fps for silky motion & low battery use
    }
}
