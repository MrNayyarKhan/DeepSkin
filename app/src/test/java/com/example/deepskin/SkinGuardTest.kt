package com.example.deepskin

import android.graphics.Bitmap
import android.graphics.Color
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class SkinGuardTest {

    private lateinit var predictor: InferencePredictor

    @Before
    fun setup() {
        predictor = InferencePredictor(null)
        mockkStatic(Bitmap::class)
        mockkStatic(Color::class)
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any(), any()) } returns 0
        every { android.util.Log.e(any(), any(), any()) } returns 0
        every { Bitmap.createScaledBitmap(any(), any(), any(), any()) } answers { firstArg() }
        every { Color.red(any()) } answers { (firstArg<Int>() shr 16) and 0xFF }
        every { Color.green(any()) } answers { (firstArg<Int>() shr 8) and 0xFF }
        every { Color.blue(any()) } answers { firstArg<Int>() and 0xFF }
        every { Color.colorToHSV(any(), any()) } answers {
            val color = firstArg<Int>()
            val hsv = secondArg<FloatArray>()
            val r = ((color shr 16) and 0xFF) / 255f
            val g = ((color shr 8) and 0xFF) / 255f
            val b = (color and 0xFF) / 255f
            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            val delta = max - min

            val hue = when {
                delta == 0f -> 0f
                max == r -> ((g - b) / delta).let { if (it < 0) it + 6 else it } * 60f
                max == g -> (((b - r) / delta) + 2f) * 60f
                else -> (((r - g) / delta) + 4f) * 60f
            }
            val saturation = if (max == 0f) 0f else delta / max

            hsv[0] = hue
            hsv[1] = saturation
            hsv[2] = max
        }
    }

    @Test
    fun `test skin guard REJECTS non-skin image (Blue Color)`() {
        runBlocking {
        val mockBitmap = mockk<Bitmap>()
        every { mockBitmap.width } returns 96
        every { mockBitmap.height } returns 96
        every { mockBitmap.getPixel(any(), any()) } returns Color.BLUE

        val ex = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { predictor.predictEnhanced(mockBitmap) }
        }
        assertEquals(InferencePredictor.NON_SKIN_ERROR_MESSAGE, ex.message)
        }
    }

    @Test
    fun `test skin guard REJECTS random object (Green Color)`() {
        runBlocking {
        val mockBitmap = mockk<Bitmap>()
        every { mockBitmap.width } returns 96
        every { mockBitmap.height } returns 96
        every { mockBitmap.getPixel(any(), any()) } returns Color.GREEN

        val ex = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { predictor.predictEnhanced(mockBitmap) }
        }
        assertEquals(InferencePredictor.NON_SKIN_ERROR_MESSAGE, ex.message)
        }
    }

    @Test
    fun `test skin guard ACCEPTS skin-like image (Beige-Peach Color)`() {
        runBlocking {
        val mockBitmap = mockk<Bitmap>()
        every { mockBitmap.width } returns 96
        every { mockBitmap.height } returns 96
        val skinColor = (0xFF shl 24) or (210 shl 16) or (160 shl 8) or 130
        every { mockBitmap.getPixel(any(), any()) } returns skinColor

        // It should NOT throw an exception for skin images (it will fail later at model inference, which is fine)
        try {
            predictor.predictEnhanced(mockBitmap)
        } catch (e: Exception) {
            // If it's IllegalStateException (Model not loaded), it passed the skin guard!
            if (e is IllegalArgumentException && e.message == InferencePredictor.NON_SKIN_ERROR_MESSAGE) {
                throw AssertionError("Skin guard incorrectly rejected a skin image")
            }
        }
        }
    }
}
