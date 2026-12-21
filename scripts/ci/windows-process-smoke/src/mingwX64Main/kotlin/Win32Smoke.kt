@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.win32probe

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.win32.captureWindows
import rtok.sys.win32.WindowsProcess

private const val CHILD_EXIT = 0x81234567u
private const val WAIT_15S = 15_000
private const val SYNCHRONIZE = 0x00100000u

private val fixture = listOf("", "two words", "quote\"value", "trailing slash \\", "Ж中 🚀", "& echo no shell")

fun main(args: Array<String>) {

    if (args.firstOrNull() == "--write") {
        writePattern(STD_OUTPUT_HANDLE, 0x41)
        writePattern(STD_ERROR_HANDLE, 0x42)
        ExitProcess(CHILD_EXIT)
        return
    }
    if (args.firstOrNull() == "--slow") {
        Sleep(20_000u)
        ExitProcess(95u)
        return
    }

    if (args.firstOrNull() == "--child") {
        if (args.size != 3 + fixture.size || args.drop(3) != fixture) ExitProcess(91u)
        if (!currentDirectory().equals(args[2], ignoreCase = true)) ExitProcess(92u)
        val event = OpenEventW(SYNCHRONIZE, 0, args[1]) ?: run {
            ExitProcess(93u)
            return
        }
        val wait = WaitForSingleObject(event, WAIT_15S.toUInt())
        CloseHandle(event)
        ExitProcess(if (wait == WAIT_OBJECT_0) CHILD_EXIT else 94u)
        return
    }

    val executable = memScoped {
        val buf = allocArray<UShortVar>(32768)
        val size = GetModuleFileNameW(null, buf, 32768u)
        check(size in 1u..32767u) { "Cannot resolve the running test program" }
        buf.toKString()
    }
    val eventName = "Local\\rtok-process-${GetCurrentProcessId()}"
    // The event is deliberately not inheritable; the child opens it independently by name.
    val event = checkNotNull(CreateEventW(null, 1, 0, eventName))
    try {
        val cwd = currentDirectory()
        WindowsProcess.start(executable, listOf("--child", eventName, cwd) + fixture, cwd).use { child ->
            check(child.waitFor(0) == null) { "Child completed before its gate was signalled" }
            check(SetEvent(event) != 0)
            check(child.waitFor(WAIT_15S) == CHILD_EXIT) { "Child lost argv, cwd, or DWORD exit status" }
            check(child.waitFor(0) == CHILD_EXIT) { "Re-reading exit status changed its value" }
            child.close()
            check(runCatching { child.waitFor(0) }.exceptionOrNull() is IllegalStateException)
        }
        val nonexistent = executable + ".missing"
        check(runCatching { WindowsProcess.start(nonexistent, emptyList()) }.exceptionOrNull()?.message?.contains("CreateProcessW") == true)
        check(runCatching { WindowsProcess.start("relative.exe", emptyList()) }.exceptionOrNull() is IllegalArgumentException)
        check(runCatching { WindowsProcess.start(executable, listOf("bad\u0000arg")) }.exceptionOrNull() is IllegalArgumentException)
    } finally {
        CloseHandle(event)
    }
    println("PASS Win32 child process: argv, cwd, wait, DWORD exit, cleanup, launch rejection")

    val capture = captureWindows(executable, listOf("--write"), cap = 300_000, timeoutMillis = WAIT_15S)
    check(capture.stdout.size == 131_072 && capture.stdout.all { it == 0x41.toByte() })
    check(capture.stderr.size == 131_072 && capture.stderr.all { it == 0x42.toByte() })
    check(capture.exitCode == CHILD_EXIT && capture.dropped == 0L)
    val limited = captureWindows(executable, listOf("--write"), cap = 31, timeoutMillis = WAIT_15S)
    check(limited.exitCode == CHILD_EXIT)
    check(limited.stdout.size + limited.stderr.size == 31)
    check(limited.dropped == 262_144L - 31)
    check(runCatching {
        captureWindows(executable, listOf("--slow"), timeoutMillis = 200)
    }.exceptionOrNull()?.message?.contains("timed out") == true)
    println("PASS Win32 redirected pipes: stdout, stderr, capped output, timeout")

}

private fun currentDirectory(): String =
    memScoped {
        val buf = allocArray<UShortVar>(32768)
        val size = GetCurrentDirectoryW(32768u, buf)
        check(size in 1u..32767u)
        buf.toKString()
    }


private fun writePattern(stream: UInt, byte: Byte) = memScoped {
    val handle = checkNotNull(GetStdHandle(stream))
    val payload = ByteArray(8192) { byte }
    val n = alloc<DWORDVar>()
    repeat(16) {
        check(payload.usePinned { WriteFile(handle, it.addressOf(0), payload.size.toUInt(), n.ptr, null) } != 0)
        check(n.value == payload.size.toUInt())
    }
}
