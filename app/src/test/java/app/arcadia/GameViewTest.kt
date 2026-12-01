package app.arcadia

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * GameView draw proof (v0.1.7): onDraw increments the counter
 * the diagnostics capture reads, and the first draw logs the
 * view's measured size — so a capture can tell "the view never
 * drew" from "the view drew black".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GameViewTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        DiagnosticsCapture.reset()
    }

    @After
    fun tearDown() {
        DiagnosticsCapture.reset()
    }

    private fun entry() = GameEntry(
        id = "1",
        fileName = "Sonic The Hedgehog 2.md",
        title = "Sonic The Hedgehog 2",
        system = GameSystem.GENESIS,
        sizeBytes = 1024 * 1024,
        uri = "content://test/sonic.md",
    )

    private fun stagedFile(): java.io.File {
        val f = java.io.File(context.cacheDir, "gameview-test-rom.md")
        f.writeBytes(ByteArray(1024) { 0x41 })
        return f
    }

    @Test
    fun onDrawIncrementsCounterAndLogsFirstDrawSize() {
        DiagnosticsCapture.startCapture(context)
        // Arming alone does not start capturing — beginSession
        // does, and the first-draw line only lands in the
        // capture while capturing.
        DiagnosticsCapture.beginSession(entry(), stagedFile(), "deadbeef")
        val view = GameView(context)
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1280, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(896, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 1280, 896)
        val bitmap = Bitmap.createBitmap(1280, 896, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        view.draw(Canvas(bitmap))
        assertEquals(2, DiagnosticsCapture.viewDraws)
        assertEquals(1280, DiagnosticsCapture.viewWidth)
        assertEquals(896, DiagnosticsCapture.viewHeight)
        val report = DiagnosticsCapture.buildReport(context)
        assertTrue(report.contains("gameview first onDraw 1280x896"))
        assertTrue(report.contains("GameView: draws=2 size=1280x896"))
    }
}
