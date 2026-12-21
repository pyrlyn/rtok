@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.win32probe

import kotlinx.cinterop.UShortVar
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.toKString
import platform.windows.CloseHandle
import platform.windows.CreateEventW
import platform.windows.ExitProcess
import platform.windows.GetCurrentDirectoryW
import platform.windows.GetCurrentProcessId
import platform.windows.GetModuleFileNameW
import platform.windows.OpenEventW
import platform.windows.SetEvent
import platform.windows.WAIT_OBJECT_0
import platform.windows.WaitForSingleObject
import rtok.sys.win32.WindowsProcess

private const val CHILD_EXIT = 0x81234567u
private const val WAIT_15S = 15_000
private const val SYNCHRONIZE = 0x00100000u

private val fixture = listOf("", "two words", "quote\"value", "trailing slash \\", "Ж中 🚀", "& echo no shell")

fun main(args: Array<String>) {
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
}

private fun currentDirectory(): String =
    memScoped {
        val buf = allocArray<UShortVar>(32768)
        val size = GetCurrentDirectoryW(32768u, buf)
        check(size in 1u..32767u)
        buf.toKString()
    }
