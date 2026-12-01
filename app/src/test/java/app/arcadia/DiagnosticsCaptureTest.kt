package app.arcadia

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Diagnostics capture (v0.1.6): the app's own log sink.
 * Proves the capture records the session events from t=0 into
 * the ring buffer and the live file (flushed per line, so it
 * survives a kill), caps the ring, freezes on stop, and builds
 * a report carrying the app/core/device facts, the staged ROM
 * size + SHA, the audio state and the frame count.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DiagnosticsCaptureTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        DiagnosticsCapture.reset()
        DiagnosticsCapture.liveFile(context).delete()
    }

    @After
    fun tearDown() {
        DiagnosticsCapture.reset()
        DiagnosticsCapture.liveFile(context).delete()
    }

    private fun entry() = GameEntry(
        id = "1",
        fileName = "Sonic The Hedgehog 2.md",
        title = "Sonic The Hedgehog 2",
        system = GameSystem.GENESIS,
        sizeBytes = 1024 * 1024,
        uri = "content://test/sonic.md",
    )

    private fun stagedFile(): File {
        val f = File(context.cacheDir, "diag-test-rom.md")
        f.writeBytes(ByteArray(1024) { 0x41 })
        return f
    }

    @Test
    fun nothingCapturedBeforeArming() {
        DiagnosticsCapture.logI("load Sonic [GENESIS] size=1048576 sha256=abc")
        assertEquals(0, DiagnosticsCapture.eventCount)
        assertFalse(DiagnosticsCapture.hasReport(context))
    }

    @Test
    fun armedCaptureRecordsSessionEventsFromLoad() {
        DiagnosticsCapture.startCapture(context)
        assertEquals(DiagnosticsCapture.State.ARMED, DiagnosticsCapture.state)
        DiagnosticsCapture.beginSession(entry(), stagedFile(), "deadbeef")
        assertEquals(DiagnosticsCapture.State.CAPTURING, DiagnosticsCapture.state)
        DiagnosticsCapture.logI("load Sonic The Hedgehog 2 [Genesis / Mega Drive] staged=/x size=1024 sha256=deadbeef")
        DiagnosticsCapture.noteFrame(1)
        DiagnosticsCapture.logD("frame=1 retro_run returned t=123 new-frame 320x224")
        DiagnosticsCapture.noteFrame(2)
        DiagnosticsCapture.logD("frame=2 retro_run returned t=139 new-frame 320x224")
        DiagnosticsCapture.noteAudio(true, true, 44100, "stereo")
        DiagnosticsCapture.noteAudioSamples(512)
        DiagnosticsCapture.logW("frame=2 slow: 120.0ms")
        DiagnosticsCapture.endSession(2, false)
        assertEquals(DiagnosticsCapture.State.READY, DiagnosticsCapture.state)
        assertTrue(DiagnosticsCapture.eventCount > 0)
        assertTrue(DiagnosticsCapture.hasReport(context))

        val report = DiagnosticsCapture.buildReport(context)
        assertTrue(report.contains("ARCADIA DIAGNOSTICS REPORT"))
        assertTrue(report.contains("0.1.6"))
        assertTrue(report.contains(CoreOptions.CORE_SO_SHA256))
        assertTrue(report.contains("Genesis Plus GX"))
        assertTrue(report.contains("Sonic The Hedgehog 2"))
        assertTrue(report.contains("size=1024 sha256=deadbeef"))
        assertTrue(report.contains("created=true started=true sampleRate=44100"))
        assertTrue(report.contains("samplesWritten=512"))
        assertTrue(report.contains("lastFrame=2"))
        assertTrue(report.contains("frame=1 retro_run returned"))
        assertTrue(report.contains("frame=2 retro_run returned"))
        assertTrue(report.contains("slow: 120.0ms"))
    }

    @Test
    fun liveFileIsFlushedPerLineSoItSurvivesAKill() {
        DiagnosticsCapture.startCapture(context)
        DiagnosticsCapture.beginSession(entry(), stagedFile(), "deadbeef")
        DiagnosticsCapture.logD("frame=1 retro_run returned t=1 new-frame 320x224")
        // The in-memory buffer is gone if the app is killed; the
        // live file is the fallback — it must already hold the line.
        val live = DiagnosticsCapture.liveFile(context)
        assertTrue(live.exists())
        assertTrue(live.readText().contains("frame=1 retro_run returned"))
        DiagnosticsCapture.endSession(1, false)
    }

    @Test
    fun ringCapDropsOldestLinesAndReportsIt() {
        DiagnosticsCapture.startCapture(context)
        DiagnosticsCapture.beginSession(entry(), stagedFile(), "deadbeef")
        for (i in 1..(DiagnosticsCapture.MAX_LINES + 500)) {
            DiagnosticsCapture.logD("frame=$i retro_run returned t=$i new-frame 320x224")
        }
        assertEquals(DiagnosticsCapture.MAX_LINES, DiagnosticsCapture.eventCount)
        val report = DiagnosticsCapture.buildReport(context)
        // 500 frame lines over the cap, plus the 3 header lines
        // armed at capture start, drop first: the oldest kept
        // frame is 501, and the report says how many lines went.
        assertTrue(
            report.contains(
                "oldest lines dropped (ring cap ${DiagnosticsCapture.MAX_LINES})",
            ),
        )
        assertFalse(report.contains("frame=1 retro_run returned"))
        assertFalse(report.contains("frame=500 retro_run returned"))
        assertTrue(report.contains("frame=501 retro_run returned"))
        assertTrue(report.contains("frame=${DiagnosticsCapture.MAX_LINES + 500} retro_run returned"))
        DiagnosticsCapture.endSession(DiagnosticsCapture.MAX_LINES + 500, false)
    }

    @Test
    fun freezeStopsCaptureAndLaterLinesStayOut() {
        DiagnosticsCapture.startCapture(context)
        DiagnosticsCapture.beginSession(entry(), stagedFile(), "deadbeef")
        DiagnosticsCapture.logD("frame=1 retro_run returned t=1 new-frame 320x224")
        val before = DiagnosticsCapture.eventCount
        DiagnosticsCapture.freeze()
        assertEquals(DiagnosticsCapture.State.READY, DiagnosticsCapture.state)
        DiagnosticsCapture.logD("frame=2 retro_run returned t=2 new-frame 320x224")
        assertEquals(before + 1, DiagnosticsCapture.eventCount) // only the freeze line
        val report = DiagnosticsCapture.buildReport(context)
        assertTrue(report.contains("frame=1 retro_run returned"))
        assertFalse(report.contains("frame=2 retro_run returned"))
    }

    @Test
    fun leakedCoreIsRecordedOnStop() {
        DiagnosticsCapture.startCapture(context)
        DiagnosticsCapture.beginSession(entry(), stagedFile(), "deadbeef")
        DiagnosticsCapture.logE("stop Sonic: LEAKING the core instead of dlclosing it")
        DiagnosticsCapture.endSession(30, true)
        val report = DiagnosticsCapture.buildReport(context)
        assertTrue(report.contains("leakedCore=true"))
        assertTrue(report.contains("LEAKING the core"))
        assertTrue(report.contains("lastFrame=30"))
    }
}
