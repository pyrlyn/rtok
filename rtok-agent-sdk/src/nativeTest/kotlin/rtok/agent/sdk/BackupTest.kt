@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.agent.sdk

import kotlinx.cinterop.convert

import rtok.sys.EntryKind
import rtok.sys.createDirAll
import rtok.sys.entryKind
import rtok.sys.fileMode
import rtok.sys.join
import rtok.sys.listDir
import rtok.sys.pid
import rtok.sys.readToString
import rtok.sys.removeDirAll
import rtok.sys.symlink
import rtok.sys.tempDir
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

private fun tmp(name: String): String {
    val dir = join(tempDir(), "rtok-agent-sdk-backup-$name-${pid()}")
    removeDirAll(dir)
    createDirAll(dir)
    return dir
}

private const val OWNER_RW = 0x180 // 0o600
private const val OWNER_R = 0x100 // 0o400

class BackupTest {
    @Test
    fun writeKeepsTheModeOfTheFileItReplacesAndOfItsBackup() {
        val dir = tmp("mode")
        for ((name, mode) in listOf("private.json" to OWNER_RW, "readonly.json" to OWNER_R)) {
            val path = join(dir, name)
            writeString(path, "{}")
            assertEquals(0, platform.posix.chmod(path, mode.convert()))
            write(Apply(backup = true), path, "{\"a\":1}", "+ a")
            assertEquals("{\"a\":1}", readToString(path))
            assertEquals(mode, fileMode(path))
            val bak = listDir(join(dir, BACKUP_DIR)).single { it.startsWith("$name.bak-") }
            val backupPath = join(join(dir, BACKUP_DIR), bak)
            assertEquals(mode, fileMode(backupPath))
            assertEquals("{}", readToString(backupPath))
        }
        assertEquals(listOf(BACKUP_DIR, "private.json", "readonly.json"), listDir(dir).sorted())
        removeDirAll(dir)
    }

    @Test
    fun writeKeepsASymlinkedConfigAndWritesItsTarget() {
        val dir = tmp("link")
        val real = join(dir, "real.json")
        val link = join(dir, "cfg.json")
        writeString(real, "{}")
        symlink(real, link)
        write(Apply(), link, "{\"a\":1}", "+ a")
        assertEquals(EntryKind.Symlink, entryKind(link))
        assertEquals("{\"a\":1}", readToString(real))
        assertEquals(listOf("cfg.json", "real.json"), listDir(dir).sorted())
        removeDirAll(dir)
    }

    @Test
    fun backupAtSkipsASlotTakenMeanwhile() {
        val dir = tmp("slot")
        val cfg = join(dir, "settings.json")
        val baks = join(dir, BACKUP_DIR)
        createDirAll(baks)
        // Not a regular file, so the slot count does not skip it and the create must step past it.
        createDirAll(join(baks, "settings.json.bak-7"))
        writeString(cfg, "one")
        val first = assertNotNull(backupAt(cfg, 7uL))
        writeString(cfg, "two")
        val second = assertNotNull(backupAt(cfg, 7uL))
        assertEquals(join(baks, "settings.json.bak-7-1"), first)
        assertEquals("one", readToString(first))
        assertEquals("two", readToString(second))
        removeDirAll(dir)
    }
}
