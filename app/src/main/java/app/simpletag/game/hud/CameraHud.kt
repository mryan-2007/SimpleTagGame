package app.simpletag.game.hud

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import app.simpletag.game.R
import app.simpletag.game.preferences.LocalSettings
import kotlin.math.hypot
import kotlin.math.roundToInt

data class HudReadout(
    val health: Int = 100,
    val detectedName: String? = null,
    val killFeed: List<String> = emptyList(),
    val enemyUntil: Long = 0,
    val hitUntil: Long = 0,
    val flashUntil: Long = 0
)

class CameraHud(
    context: Context,
    private val settings: LocalSettings,
    private val weapon: PreviewWeapon,
    private val useControl: (Control) -> Unit,
    private val selectControl: (Control) -> Unit
) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val safe = Rect()
    private val buttons = Control.entries.associateWith { ControlButton(it).also(::addView) }
    private val placements = Control.entries.associateWith(settings::placement).toMutableMap()
    private val tacticalYellow = 0xFFFFD942.toInt()
    private val red = 0xFFFF464F.toInt()
    private var torchAvailable = false
    private var torchOn = false
    private var zoom = 1
    private var editing = false
    private var selected = Control.FIRE
    var frozenAt: Long? = null
    private var readout = HudReadout()

    fun update(readout: HudReadout) {
        this.readout = readout
        refresh()
    }

    fun insets(left: Int, top: Int, right: Int, bottom: Int) {
        safe.set(left, top, right, bottom)
        layoutControls()
        invalidate()
    }

    fun scope(value: Int) {
        zoom = value
        buttons.getValue(Control.SCOPE).contentDescription = context.getString(R.string.hud_scope, value)
        refresh()
    }

    fun torch(available: Boolean, on: Boolean) {
        torchAvailable = available
        torchOn = on
        refresh()
    }

    fun edit(enabled: Boolean, control: Control) {
        editing = enabled
        selected = control
        refresh()
    }

    fun resizeSelected(size: Int) {
        val placement = placements.getValue(selected).copy(size = size)
        placements[selected] = placement
        settings.place(selected, placement)
        layoutControls()
    }

    fun resetControls() {
        settings.resetControls()
        Control.entries.forEach { placements[it] = settings.placement(it) }
        layoutControls()
    }

    fun refresh() {
        buttons.forEach { (control, button) ->
            button.isEnabled = editing || control != Control.TORCH || torchAvailable
            button.contentDescription = when (control) {
                Control.SCOPE -> context.getString(R.string.hud_scope, zoom)
                Control.TORCH -> context.getString(if (editing || torchAvailable) R.string.hud_torch else R.string.torch_unavailable)
                else -> context.getString(control.label())
            }
            button.invalidate()
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutControls()
    }

    private fun px(dp: Number) = dp.toFloat() * density

    private fun layoutControls() {
        for ((control, button) in buttons) {
            val placement = placements.getValue(control)
            val d = px(control.diameter * placement.size / 100f).roundToInt()
            val spanX = (width - safe.left - safe.right - d - px(24)).coerceAtLeast(0f)
            val spanY = (height - safe.top - safe.bottom - d - px(24)).coerceAtLeast(0f)
            val params = button.layoutParams
            if (params.width != d || params.height != d) {
                button.layoutParams = LayoutParams(d, d)
            }
            button.translationX = safe.left + px(12) + spanX * placement.x
            button.translationY = safe.top + px(12) + spanY * placement.y
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        val real = SystemClock.uptimeMillis()
        val now = frozenAt ?: real
        val reload = weapon.update(now)
        super.dispatchDraw(canvas)
        val centerX = width / 2f
        val centerY = height / 2f
        val bottom = height - safe.bottom - px(16)
        val right = width - safe.right - px(14)
        val top = safe.top + px(28)
        val ammoColor = if (weapon.rounds == 0) red else Color.WHITE
        text(canvas, "${weapon.rounds}/${PreviewWeapon.CAPACITY}", right, top, 22f, ammoColor, Paint.Align.RIGHT)
        text(canvas, "∞", right, top + px(20), 20f, Color.WHITE, Paint.Align.RIGHT)
        readout.detectedName?.let { text(canvas, it, centerX, top, 18f, Color.WHITE) }
        val menu = buttons.getValue(Control.MENU)
        readout.killFeed.takeLast(3).forEachIndexed { index, entry ->
            val x = menu.x.coerceIn(px(12), (width - safe.right - px(180)).coerceAtLeast(px(12)))
            val y = (menu.y + menu.height + px(17)).coerceAtMost(height - safe.bottom - px(56))
            text(canvas, entry, x, y + index * px(16), 13f, Color.WHITE, Paint.Align.LEFT)
        }
        if (real < readout.enemyUntil) {
            text(canvas, "ENEMY ELIMINATED", centerX, centerY - px(36), 19f, Color.WHITE)
        }

        val healthWidth = px(33)
        for (i in 0..3) {
            val left = centerX - px(70) + i * px(36)
            val fraction = ((readout.health - i * 25) / 25f).coerceIn(0f, 1f)
            fill(0xB5000000.toInt())
            canvas.drawRect(left, bottom - px(19), left + healthWidth, bottom - px(12), paint)
            paint.color = if (real < readout.flashUntil && real / 65 % 2 == 0L) 0x55FFD942 else tacticalYellow
            canvas.drawRect(left, bottom - px(19), left + healthWidth * fraction, bottom - px(12), paint)
        }
        text(canvas, "${readout.health}/100", centerX, bottom + px(3), 14f, Color.WHITE)
        if (reload != null) {
            fill(0xB5000000.toInt())
            canvas.drawRect(centerX - px(45), centerY + px(25), centerX + px(45), centerY + px(30), paint)
            paint.color = Color.WHITE
            canvas.drawRect(centerX - px(45), centerY + px(25), centerX + px(90 * reload - 45),
                centerY + px(30), paint)
        }

        canvas.save()
        canvas.translate(centerX, centerY)
        canvas.scale(density, density)
        reticle(canvas, Color.BLACK, 3.5f)
        reticle(canvas, if (real < readout.hitUntil) red else Color.WHITE, 1.5f)
        canvas.restore()
        if (real < maxOf(readout.hitUntil, readout.enemyUntil, readout.flashUntil) ||
            (frozenAt == null && (reload != null || weapon.cooldown(now) > 0f))) {
            buttons.getValue(Control.FIRE).postInvalidateOnAnimation()
            postInvalidateOnAnimation()
        }
    }

    private fun reticle(canvas: Canvas, color: Int, width: Float) {
        stroke(color, width)
        when (settings.reticle) {
            Reticle.PLUS -> {
                canvas.drawLine(-7f, 0f, 7f, 0f, paint)
                canvas.drawLine(0f, -7f, 0f, 7f, paint)
            }
            Reticle.DOT, Reticle.CIRCLED_DOT -> {
                if (settings.reticle == Reticle.CIRCLED_DOT) canvas.drawCircle(0f, 0f, 7f, paint)
                fill(color)
                canvas.drawCircle(0f, 0f, 0.8f + width / 2, paint)
            }
            Reticle.THREE_LINE -> {
                canvas.drawLine(-9f, 0f, -3f, 0f, paint)
                canvas.drawLine(3f, 0f, 9f, 0f, paint)
                canvas.drawLine(0f, 3f, 0f, 9f, paint)
            }
        }
    }

    private fun fill(color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
    }

    private fun stroke(color: Int, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = color
    }

    private fun text(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
                     color: Int, align: Paint.Align = Paint.Align.CENTER) {
        paint.textAlign = align
        paint.textSize = px(size)
        paint.typeface = Typeface.DEFAULT_BOLD
        stroke(Color.BLACK, px(2))
        canvas.drawText(value, x, y, paint)
        fill(color)
        canvas.drawText(value, x, y, paint)
    }

    private inner class ControlButton(private val control: Control) : View(context) {
        private var startX = 0f
        private var startY = 0f
        private var originX = 0f
        private var originY = 0f
        private var dragging = false
        private val slop = ViewConfiguration.get(context).scaledTouchSlop

        init {
            id = when (control) {
                Control.MENU -> R.id.hud_menu
                Control.TORCH -> R.id.hud_torch
                Control.SCOPE -> R.id.hud_scope
                Control.RELOAD -> R.id.hud_reload
                Control.FIRE -> R.id.hud_fire
            }
            isFocusable = true
            isSoundEffectsEnabled = false
            setOnClickListener {
                if (editing) selectControl(control) else useControl(control)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!editing && control == Control.FIRE && isEnabled) {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) performClick()
                return true
            }
            if (!editing) return super.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    originX = translationX
                    originY = translationY
                    dragging = false
                    selectControl(control)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    if (hypot(dx, dy) > slop) dragging = true
                    if (dragging) {
                        val spanX = (this@CameraHud.width - safe.left - safe.right - width - px(24)).coerceAtLeast(1f)
                        val spanY = (this@CameraHud.height - safe.top - safe.bottom - height - px(24)).coerceAtLeast(1f)
                        val placement = placements.getValue(control)
                        placements[control] = placement.copy(
                            x = ((originX + dx - safe.left - px(12)) / spanX).coerceIn(0f, 1f),
                            y = ((originY + dy - safe.top - px(12)) / spanY).coerceIn(0f, 1f)
                        )
                        layoutControls()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) settings.place(control, placements.getValue(control)) else performClick()
                }
                MotionEvent.ACTION_CANCEL -> {
                    placements[control] = settings.placement(control)
                    layoutControls()
                }
            }
            return true
        }

        override fun drawableStateChanged() {
            super.drawableStateChanged()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val cooldown = weapon.cooldown(frozenAt ?: SystemClock.uptimeMillis())
            val pressedAlpha = if (isPressed || (control == Control.FIRE && cooldown > 0.65f)) 0.55f else 1f
            val opacity = if (!isEnabled) 0.35f else settings.opacity / 100f * pressedAlpha
            val level = (opacity * 255).roundToInt()
            canvas.save()
            canvas.scale(width / 48f, height / 48f)
            fill(Color.argb((level * 0.60f).roundToInt(), 0, 0, 0))
            outline(canvas, 2f)
            val highlighted = (editing && selected == control) || isFocused ||
                (control == Control.TORCH && torchOn)
            val ink = if (highlighted) tacticalYellow else Color.WHITE
            stroke((ink and 0xFFFFFF) or (level shl 24), 1.25f)
            outline(canvas, 2f)
            if (control == Control.FIRE && cooldown > 0f) {
                stroke(tacticalYellow, 2.3f)
                canvas.drawArc(3f, 3f, 45f, 45f, -90f, 360f * cooldown, false, paint)
            }
            paint.color = (ink and 0xFFFFFF) or (level shl 24)
            paint.strokeWidth = 1.5f
            when (control) {
                Control.MENU -> for (y in 18..30 step 6) canvas.drawLine(14f, y.toFloat(), 34f, y.toFloat(), paint)
                Control.TORCH -> {
                    canvas.drawRoundRect(20f, 22f, 28f, 35f, 1f, 1f, paint)
                    canvas.drawRect(16f, 15f, 32f, 21f, paint)
                    canvas.drawLine(18f, 11f, 20f, 13f, paint)
                    canvas.drawLine(30f, 11f, 28f, 13f, paint)
                    canvas.drawLine(24f, 10f, 24f, 12f, paint)
                }
                Control.SCOPE -> {
                    canvas.drawCircle(24f, 17f, 6f, paint)
                    canvas.drawLine(24f, 9f, 24f, 14f, paint)
                    canvas.drawLine(16f, 17f, 21f, 17f, paint)
                    canvas.drawLine(27f, 17f, 32f, 17f, paint)
                    paint.style = Paint.Style.FILL
                    paint.textAlign = Paint.Align.CENTER
                    paint.textSize = 11f
                    canvas.drawText("${zoom}×", 24f, 36f, paint)
                }
                Control.RELOAD -> {
                    canvas.drawRoundRect(18f, 13f, 30f, 34f, 2f, 2f, paint)
                    canvas.drawLine(17f, 34f, 31f, 34f, paint)
                    canvas.drawLine(22f, 18f, 22f, 29f, paint)
                    canvas.drawLine(26f, 18f, 26f, 29f, paint)
                }
                Control.FIRE -> {
                    canvas.rotate(32f, 24f, 24f)
                    canvas.drawRoundRect(21f, 15f, 27f, 34f, 2.8f, 2.8f, paint)
                    canvas.drawLine(21f, 24f, 27f, 24f, paint)
                    canvas.drawLine(20f, 34f, 28f, 34f, paint)
                }
            }
            canvas.restore()
        }

        private fun outline(canvas: Canvas, inset: Float) {
            if (control == Control.MENU) {
                canvas.drawRoundRect(inset, inset, 48f - inset, 48f - inset, 5f, 5f, paint)
            } else {
                canvas.drawCircle(24f, 24f, 24f - inset, paint)
            }
        }
    }
}

fun Control.label() = when (this) {
    Control.MENU -> R.string.hud_menu
    Control.TORCH -> R.string.hud_torch
    Control.SCOPE -> R.string.hud_scope
    Control.RELOAD -> R.string.hud_reload
    Control.FIRE -> R.string.hud_fire
}
