@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.demon

import rtok.sys.processAlive
import rtok.sys.sleepMillis
import rtok.sys.terminateProcess

/** The process table as the verbs see it; an interface so tests record signals instead of sending them. */
interface Procs {
    /** True while [pid] is a live process; never true for 0 or a negative pid (a process group). */
    fun alive(pid: Int): Boolean

    fun term(pid: Int)

    fun kill(pid: Int)

    /** Unix seconds the machine booted, or null when nothing tells. */
    fun bootTime(): Long?

    fun pause(ms: Long)
}

/** The real process table. */
object OsProcs : Procs {
    override fun alive(pid: Int) = processAlive(pid)

    override fun term(pid: Int) {
        terminateProcess(pid, force = false)
    }

    override fun kill(pid: Int) {
        terminateProcess(pid, force = true)
    }

    override fun bootTime(): Long? = bootSeconds()

    override fun pause(ms: Long) {
        if (ms > 0) sleepMillis(ms)
    }
}

/** `/proc/stat` `btime` on Linux, `sysctl -n kern.boottime` on macOS, uptime on Windows. */
internal fun bootSeconds(): Long? = rtok.sys.bootSeconds()

internal fun parseBootTime(s: String): Long? = s.substringAfter("sec = ", "").takeWhile { it.isDigit() }.toLongOrNull()
