@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import rtok.sys.winfs.rtok_win_GetModuleFileNameW
import rtok.sys.winfs.rtok_win_parent_pid

private const val MAX_EXE_CHARS = 32768

fun parentOf(pid: Int): Int? = if (pid <= 0) null else rtok_win_parent_pid(pid.toUInt()).takeIf { it > 0 }

fun processAncestors(
    pid: Int,
    max: Int,
): List<Int> {
    val chain = ArrayList<Int>()
    var at = pid
    while (chain.size < max) {
        val p = parentOf(at)?.takeIf { it > 0 && it != pid && it !in chain } ?: break
        chain += p
        at = p
    }
    return chain
}

fun currentExe(): String? =
    memScoped {
        var capacity = 512
        while (capacity <= MAX_EXE_CHARS) {
            val buf = allocArray<UShortVar>(capacity)
            val n = rtok_win_GetModuleFileNameW(buf, capacity.toUInt()).toInt()
            if (n == 0) return@memScoped null
            if (n < capacity) return@memScoped buf.toKStringFromUtf16()
            capacity *= 2
        }
        null
    }
