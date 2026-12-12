package app.lugha.tv.link

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * A chat bubble: a rounded body with a small tail at a bottom corner — bottom-left for a received message,
 * bottom-right for one the player sent, the way phone chats draw them. The tail sits in [tail] px of the side
 * padding, so the text never runs over it.
 */
class ChatBubble(color: Int, private val radius: Float, private val tail: Float, private val sent: Boolean) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
    private val path = Path()
    private val tailPath = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val body = RectF(b.left + if (sent) 0f else tail, b.top.toFloat(), b.right - if (sent) tail else 0f, b.bottom.toFloat())
        path.reset()
        path.addRoundRect(body, radius, radius, Path.Direction.CW)
        // The tail: from the body's bottom edge out to the outer corner, curving back up into the side. Joined to the
        // body as one shape, so the part they share is neither left out nor painted twice.
        val y = body.bottom
        val path = tailPath.apply { reset() }
        if (sent) {
            path.moveTo(body.right - radius, y)
            path.quadTo(body.right, y, b.right.toFloat(), y)
            path.quadTo(body.right, y - tail * 0.3f, body.right, y - radius * 1.2f)
            path.lineTo(body.right - radius, y - radius * 1.2f)
        } else {
            path.moveTo(body.left + radius, y)
            path.quadTo(body.left, y, b.left.toFloat(), y)
            path.quadTo(body.left, y - tail * 0.3f, body.left, y - radius * 1.2f)
            path.lineTo(body.left + radius, y - radius * 1.2f)
        }
        path.close()
        this.path.op(path, Path.Op.UNION)
        canvas.drawPath(this.path, paint)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
