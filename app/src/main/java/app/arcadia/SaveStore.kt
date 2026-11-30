package app.arcadia

import java.io.File

/**
 * Save-state + battery-save storage, one folder per game under the
 * app-private saves root. Pure naming (unit-tested) plus thin IO.
 *
 * Layout: <root>/<gameId>/state0.bin   (save state slot 0)
 *         <root>/<gameId>/sram.bin    (cartridge SRAM, RETRO_MEMORY_SAVE_RAM)
 *         <root>/<gameId>/bram.bin    (Sega CD backup RAM, RETRO_MEMORY_SYSTEM_RAM)
 *         <root>/<gameId>/rtc.bin     (RTC, RETRO_MEMORY_RTC)
 */
object SaveStore {

    const val STATE_FILE = "state0.bin"
    const val SRAM_FILE = "sram.bin"
    const val BRAM_FILE = "bram.bin"
    const val RTC_FILE = "rtc.bin"

    fun dirFor(root: File, gameId: String): File = File(root, gameId)

    fun fileFor(root: File, gameId: String, fileName: String): File =
        File(dirFor(root, gameId), fileName)

    fun write(root: File, gameId: String, fileName: String, data: ByteArray): Boolean {
        return try {
            val dir = dirFor(root, gameId)
            if (!dir.exists()) dir.mkdirs()
            fileFor(root, gameId, fileName).writeBytes(data)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun read(root: File, gameId: String, fileName: String): ByteArray? {
        return try {
            val f = fileFor(root, gameId, fileName)
            if (f.exists()) f.readBytes() else null
        } catch (_: Exception) {
            null
        }
    }

    fun exists(root: File, gameId: String, fileName: String): Boolean =
        fileFor(root, gameId, fileName).exists()
}
