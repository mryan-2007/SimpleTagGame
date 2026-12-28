package app.simpletag.game.navigation

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import app.simpletag.game.R
import kotlin.math.min

class LogoView(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val white = context.getColor(R.color.tag_white)
    private val red = context.getColor(R.color.tag_red)
    private val wordmark = context.getString(R.string.app_name)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width, height).toFloat()
        val x = width / 2f
        val y = height / 2f - size * 0.13f
        val radius = size * 0.19f
        paint.color = white
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = size * 0.012f
        canvas.drawCircle(x, y, radius, paint)
        val inner = radius * 0.65f
        val outer = radius * 1.35f
        canvas.drawLine(x - outer, y, x - inner, y, paint)
        canvas.drawLine(x + inner, y, x + outer, y, paint)
        canvas.drawLine(x, y - outer, x, y - inner, paint)
        canvas.drawLine(x, y + inner, x, y + outer, paint)

        paint.style = Paint.Style.FILL
        paint.color = red
        canvas.drawCircle(x, y, size * 0.036f, paint)
        paint.color = white
        paint.textSize = size * 0.20f
        canvas.drawText(wordmark, x, y + size * 0.48f, paint)
    }
}
