package app.arcadia

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Core load gate (permanent, v0.1.1): the bridge + the vendored
 * cores must actually LOAD on a real arm64 device — not just be
 * present in the APK. v0.1.0-phase1 shipped with the core in the
 * APK and every static check green, yet launching any game failed
 * on Robert's phone with dlopen "library not found", because
 * extractNativeLibs was false and the bridge dlopened a bare file
 * name the linker never searches for inside the APK. v0.1.1
 * fixed both of those and still failed on device: the core file
 * had no "lib" filename prefix, so AOSP's NativeLibrariesIterator
 * skipped it at install (clean install and update alike) and even
 * the absolute-path dlopen found nothing — v0.1.2 renamed it
 * libgenesis_plus_gx_libretro_android.so.
 *
 * Phase 3: both cores load, in sequence in ONE test method —
 * nativeInit short-circuits while a core is already initialised,
 * so two methods could pass spuriously in either order if one
 * left the other core loaded. Each load is followed by a deinit
 * before the next begins.
 *
 * This test runs on an arm64 device/emulator only. It is NOT run
 * in GitHub CI: hosted runners are x86_64 and cannot load an
 * arm64-only .so, and an arm64 emulator image under QEMU on a
 * hosted runner is impractically slow and flaky. CI enforces the
 * host-side equivalents instead — manifest extractNativeLibs=true,
 * both cores present under lib/arm64-v8a with lib-prefixed names,
 * and the bridge binary containing the absolute-path dlopen for
 * both cores (see android.yml) — and this test is the gate to run
 * on a real arm64 device before any release that touches the core
 * load path.
 */
@RunWith(AndroidJUnit4::class)
class CoreLoadTest {

    @Test
    fun bridgeAndBothCoresLoadAndInit() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue("bridge .so did not load", Bridge.ensureLoaded())
        val biosDir = File(context.filesDir, "bios").apply { mkdirs() }
        val libDir = context.applicationInfo.nativeLibraryDir
        for (coreFile in listOf(Cores.GPGX_FILE, Cores.BLASTEM_FILE)) {
            val ok = Bridge.nativeInit(biosDir.absolutePath, libDir, coreFile)
            assertTrue(
                "core $coreFile did not init (nativeLibraryDir=$libDir): " +
                    Bridge.nativeLastError(),
                ok,
            )
            val av = Bridge.nativeGetAvInfo()
            assertTrue("no AV info after $coreFile init", av.size >= 6)
            Bridge.nativeDeinit()
        }
    }
}
