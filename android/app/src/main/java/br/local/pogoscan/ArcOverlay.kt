package br.local.pogoscan

import android.content.Context
import android.graphics.*
import android.hardware.input.InputManager
import android.os.Build
import android.view.*

/** Separate, cropped, input-transparent surface. Its bottom never intersects the card. */
internal class ArcOverlay(private val context: Context, private val wm: WindowManager) {
    private var visible: View? = null
    fun hide() {
        visible?.let { if (it.isAttachedToWindow) runCatching { wm.removeViewImmediate(it) } }
        visible = null
    }

    fun show(width: Int, maxBottom: Int, x0: Int, y0: Int, angle: Double, state: ArcState, level: String) {
        hide()
        val radius = width * 439f / 1080
        val cx = width * .5f
        val cy = width * .55f
        val padding = context.dp(14)
        val originY = (cy - radius).toInt() - padding
        val originX = (cx - radius).toInt() - padding
        val h = minOf((cy + padding).toInt(), maxBottom-y0) - originY
        if (h < padding*3 || width < 2*padding || originX < 0 || originY < 0) return
        val rightEdge = width - originX
        val dot = LevelArc.point(width,angle)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val view = object : View(context) {
            override fun onDraw(canvas: Canvas) {
                canvas.translate(-originX.toFloat(), -originY.toFloat())
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = context.dp(3).toFloat()
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = Color.parseColor(if (state==ArcState.DIVERGENT) "#FF9958" else "#F5CF5B")
                canvas.drawArc(cx-radius,cy-radius,cx+radius,cy+radius,180f,angle.toFloat(),false,paint)
                val x = dot.first.toFloat()
                val y = dot.second.toFloat()
                canvas.drawCircle(x,y,context.dp(10).toFloat(),paint)
                if (state == ArcState.CONFIRMED) {
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(x,y,context.dp(4).toFloat(),paint)
                }
                val txt = "Nível $level"
                paint.style = Paint.Style.FILL
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = context.dp(14).toFloat()
                paint.typeface = Typeface.DEFAULT_BOLD
                val span = paint.measureText(txt) / 2 + context.dp(7)
                if (span*2 >= rightEdge-originX) return
                val px = (x + (cx-x)*.32f).coerceIn(originX + span, rightEdge-span)
                val py = (y + context.dp(28)).coerceAtMost((originY+h-context.dp(14)).toFloat())
                paint.color = Color.parseColor("#10231F")
                val dy = context.dp(13).toFloat()
                canvas.drawRoundRect(px-span,py-dy,px+span,py+dy,dy,dy,paint)
                paint.color = Color.WHITE
                canvas.drawText(txt,px,py-(paint.descent()+paint.ascent())/2,paint)
            }
        }
        val params = WindowManager.LayoutParams(rightEdge-originX, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            setFitInsetsTypes(0)
            x = x0 + originX
            y = y0 + originY
            alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                minOf(.76f, context.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch) else .76f
        }
        runCatching { wm.addView(view,params) }.onSuccess {
            visible=view
            view.post {
                if (view.isAttachedToWindow && visible === view) {
                    val position = IntArray(2)
                    view.getLocationOnScreen(position)
                    if (position[1] + view.height > maxBottom) hide()
                }
            }
        }
    }
}
