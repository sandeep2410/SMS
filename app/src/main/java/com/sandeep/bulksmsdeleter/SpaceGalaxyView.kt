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
 * Lightweight animated Space Galaxy background with soft nebula clouds,
 * twinkling stars, gentle phone-tilt parallax, shooting stars, and a
 * burst effect triggered on phone shake. Zero external dependencies.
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
        val color: Int
    )

    private data class ShootingStar(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var alpha: Float
    )

    private val bgPaint = Paint(Paint.DITHER_FLAG)
    private val nebulaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val meteorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }

    private val stars = ArrayList<Star>(STAR_COUNT)
    private var meteor: ShootingStar? = null
    private var bgShader: Shader? = null
    private var nebula1: Shader? = null
    private var nebula2: Shader? = null
    private var nebula3: Shader? = null

    private var tiltX = 0f
    private var tiltY = 0f
    private var burstEnergy = 0f
    private var lastFrameMs = 0L
    private var nextMeteorMs = 3500L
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
        val palette = intArrayOf(
            Color.parseColor("#FFFFFF"),
            Color.parseColor("#E0F2FE"),
            Color.parseColor("#C4B5FD"),
            Color.parseColor("#FDE68A"),
            Color.parseColor("#7DD3FC")
        )
        repeat(STAR_COUNT) {
            val depth = 0.3f + rng.nextFloat() * 0.9f
            stars.add(
                Star(
                    x = rng.nextFloat(),
                    y = rng.nextFloat(),
                    radius = (0.7f + rng.nextFloat() * 2.1f) * depth,
                    speed = (0.004f + rng.nextFloat() * 0.010f) * depth,
                    phase = rng.nextFloat() * 6.283f,
                    depth = depth,
                    color = palette[rng.nextInt(palette.size)]
                )
            )
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        bgShader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(
                Color.parseColor("#050816"),
                Color.parseColor("#0D1538"),
                Color.parseColor("#1B1445"),
                Color.parseColor("#090C24")
            ),
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        nebula1 = RadialGradient(
            w * 0.2f, h * 0.22f, w * 0.75f,
            intArrayOf(Color.parseColor("#3B38BDF8"), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        nebula2 = RadialGradient(
            w * 0.82f, h * 0.52f, w * 0.72f,
            intArrayOf(Color.parseColor("#428B5CF6"), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        nebula3 = RadialGradient(
            w * 0.38f, h * 0.86f, w * 0.65f,
            intArrayOf(Color.parseColor("#2EF472B6"), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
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
            x = Random.nextFloat() * w * 0.6f,
            y = Random.nextFloat() * h * 0.35f,
            vx = w * 0.85f,
            vy = h * 0.38f,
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

        if (burstEnergy > 0f) {
            burstEnergy = (burstEnergy - dt * 1.1f).coerceAtLeast(0f)
        }

        // 1. Deep cosmos backdrop
        bgPaint.shader = bgShader
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // 2. Soft drifting nebula glows
        val px = tiltX * 18f
        val py = tiltY * 18f
        canvas.save()
        canvas.translate(px + sin(tSec * 0.25f) * 14f, py + sin(tSec * 0.18f) * 10f)
        nebulaPaint.shader = nebula1
        canvas.drawRect(-60f, -60f, w + 60f, h + 60f, nebulaPaint)
        canvas.restore()

        canvas.save()
        canvas.translate(-px * 0.8f + sin(tSec * 0.2f + 1.5f) * 16f, py * 0.6f)
        nebulaPaint.shader = nebula2
        canvas.drawRect(-60f, -60f, w + 60f, h + 60f, nebulaPaint)
        canvas.restore()

        canvas.save()
        canvas.translate(px * 0.5f, -py * 0.7f + sin(tSec * 0.22f + 3f) * 12f)
        nebulaPaint.shader = nebula3
        canvas.drawRect(-60f, -60f, w + 60f, h + 60f, nebulaPaint)
        canvas.restore()

        // 3. Twinkling floating stars with shake burst boost
        val speedBoost = 1f + burstEnergy * 9f
        val density = resources.displayMetrics.density
        for (s in stars) {
            s.y -= s.speed * speedBoost * dt
            if (s.y < -0.02f) {
                s.y = 1.02f
                s.x = Random.nextFloat()
            }
            val twinkle = 0.45f + 0.55f * ((sin(tSec * 2.2f + s.phase) + 1f) * 0.5f)
            val sx = s.x * w + tiltX * 26f * s.depth
            val sy = s.y * h + tiltY * 26f * s.depth
            val alpha = ((twinkle + burstEnergy * 0.35f).coerceIn(0f, 1f) * 255).toInt()
            starPaint.color = s.color
            starPaint.alpha = alpha
            canvas.drawCircle(sx, sy, s.radius * density * (1f + burstEnergy * 0.35f), starPaint)
        }

        // 4. Shooting star
        if (meteor == null && now >= nextMeteorMs) {
            spawnMeteor()
            nextMeteorMs = now + 5000L + Random.nextLong(5000L)
        }
        meteor?.let { m ->
            m.x += m.vx * dt
            m.y += m.vy * dt
            m.alpha -= dt * 1.45f
            if (m.alpha <= 0f || m.x > w + 120f || m.y > h + 120f) {
                meteor = null
            } else {
                meteorPaint.color = Color.WHITE
                meteorPaint.alpha = (m.alpha * 220).toInt()
                meteorPaint.strokeWidth = 2.2f * density
                canvas.drawLine(m.x, m.y, m.x - m.vx * 0.10f, m.y - m.vy * 0.10f, meteorPaint)
            }
        }
    }

    companion object {
        private const val STAR_COUNT = 92
        private const val FRAME_MS = 33L // ~30 fps for silky motion with minimal battery drain
    }
}
