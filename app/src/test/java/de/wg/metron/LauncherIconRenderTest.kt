// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Draws the adaptive launcher icon as a launcher would: the 108 dp layers with the outer 18 dp cut off,
 * masked round and square, at 192 px and 48 px, and the monochrome layer on light and dark ground.
 * `make render` writes the images to app/build/outputs/roborazzi/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherIconRenderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun drawable(id: Int): Drawable = ContextCompat.getDrawable(context, id)!!.mutate()

    /** The icon at [size] px; the layers are 108/72 of the visible size, centred. */
    private fun icon(size: Int, round: Boolean, layer: Int, ground: Int, tint: Int? = null): Bitmap {
        val full = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(full)
        canvas.drawColor(ground)
        val layerSize = size * 108 / 72
        val offset = (size - layerSize) / 2
        drawable(layer).apply {
            tint?.let { setTint(it) }
            setBounds(offset, offset, offset + layerSize, offset + layerSize)
            draw(canvas)
        }
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val masked = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val mask = Path().apply {
            val r = RectF(0f, 0f, size.toFloat(), size.toFloat())
            if (round) addOval(r, Path.Direction.CW) else addRoundRect(r, size * 0.2f, size * 0.2f, Path.Direction.CW)
        }
        masked.drawPath(mask, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        masked.drawBitmap(full, 0f, 0f, paint)
        return out
    }

    private fun save(bitmap: Bitmap, name: String) = bitmap.captureRoboImage("build/outputs/roborazzi/$name.png")

    @Test
    fun launcherIcon() {
        val ground = ContextCompat.getColor(context, R.color.ic_launcher_background)
        for (size in listOf(192, 48)) {
            for (round in listOf(true, false)) {
                val bitmap = icon(size, round, R.drawable.ic_launcher_foreground, ground)
                // The symbol is drawn: some pixels carry the accent colour.
                assertTrue(countNot(bitmap, ground) > size * size / 20)
                save(bitmap, "icon-$size-" + if (round) "round" else "square")
            }
        }
    }

    @Test
    fun monochromeLayer() {
        save(icon(192, true, R.drawable.ic_launcher_monochrome, Color.parseColor("#E8DEF8"), Color.parseColor("#1D192B")), "icon-mono-light")
        save(icon(192, true, R.drawable.ic_launcher_monochrome, Color.parseColor("#1D192B"), Color.parseColor("#E8DEF8")), "icon-mono-dark")
        save(icon(48, true, R.drawable.ic_launcher_monochrome, Color.parseColor("#1D192B"), Color.parseColor("#E8DEF8")), "icon-mono-dark-48")
    }

    private fun countNot(bitmap: Bitmap, color: Int): Int {
        var n = 0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            val p = bitmap.getPixel(x, y)
            if (Color.alpha(p) > 0 && p != color) n++
        }
        return n
    }
}
