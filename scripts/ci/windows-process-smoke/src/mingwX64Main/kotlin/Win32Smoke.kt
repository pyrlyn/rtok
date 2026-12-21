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

    if (args.firstOrNull() == "--input-env") {
        memScoped {
            val varName = "RTOK_CAPTEST"
            val chars = allocArray<UShortVar>(64)
            if (GetEnvironmentVariableW(varName, chars, 64u) == 0u || chars.toKString() != "Ж中 🚀") {
                ExitProcess(96u)
            }
            val input = checkNotNull(GetStdHandle(STD_INPUT_HANDLE))
            val read = alloc<DWORDVar>()
            val buf = ByteArray(4)
            val readOk = buf.usePinned { ReadFile(input, it.addressOf(0), 4u, read.ptr, null) } != 0
            ExitProcess(if (readOk && read.value == 4u && buf.contentEquals(byteArrayOf(1, 2, 3, 65))) CHILD_EXIT else 97u)
        }
        return
    }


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
        // Kotlin/Native's main can receive a narrow CRT argv. Inspect the actual UTF-16
        // process arguments to test Unicode independently of the child runtime's encoding.
        val wide = processArguments()
        if (wide.size != 3 + fixture.size || wide.drop(3) != fixture) ExitProcess(91u)
        if (args.size != wide.size || fixture.indices.any { i ->
                fixture[i].all { it.code < 128 } && args[3 + i] != wide[3 + i]
            }) ExitProcess(90u)
        if (!currentDirectory().equals(wide[2], ignoreCase = true)) ExitProcess(92u)
        val event = OpenEventW(SYNCHRONIZE, 0, wide[1]) ?: run {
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
            val exit = child.waitFor(WAIT_15S)
            check(exit == CHILD_EXIT) {
                "Child exit $exit (expected $CHILD_EXIT; 90=narrow argv, 91=wide argv, " +
                    "92=cwd, 93=open event, 94=wait, null=timeout)"
            }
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


    val tempInput = memScoped {
        val buf = allocArray<UShortVar>(32768)
        check(GetTempFileNameW(currentDirectory(), "rtk", 0u, buf) != 0u)
        buf.toKString()
    }
    try {
        val file = CreateFileW(tempInput, GENERIC_WRITE.toUInt(), 0u, null, TRUNCATE_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt(), null)
        check(file != null && file != INVALID_HANDLE_VALUE)
        try { writeBlock(file, byteArrayOf(1, 2, 3, 65)) } finally { CloseHandle(file) }
        val redirected = captureWindows(
            executable,
            listOf("--input-env"),
            stdinFile = tempInput,
            environment = mapOf("RTOK_CAPTEST" to "old", "rtok_captest" to "Ж中 🚀"),
            timeoutMillis = WAIT_15S,
        )
        check(redirected.exitCode == CHILD_EXIT)
        check(redirected.stderr.isEmpty() && redirected.stdout.isEmpty())
    } finally {
        check(DeleteFileW(tempInput) != 0)
    }
    println("PASS Win32 child input file and Unicode environment")

}

private fun processArguments(): List<String> = memScoped {
    val count = alloc<IntVar>()
    val argv = checkNotNull(CommandLineToArgvW(GetCommandLineW(), count.ptr))
    try {
        List(count.value - 1) { i -> checkNotNull(argv[i + 1]).toKString() }
    } finally {
        LocalFree(argv)
    }
}

private fun currentDirectory(): String =
    memScoped {
        val buf = allocArray<UShortVar>(32768)
        val size = GetCurrentDirectoryW(32768u, buf)
        check(size in 1u..32767u)
        buf.toKString()
    }


private fun writePattern(stream: UInt, byte: Byte) {
    val handle = checkNotNull(GetStdHandle(stream))
    val payload = ByteArray(8192) { byte }
    repeat(16) { writeBlock(handle, payload) }
}

private fun writeBlock(handle: HANDLE, payload: ByteArray) = memScoped {
    val n = alloc<DWORDVar>()
    check(payload.usePinned { WriteFile(handle, it.addressOf(0), payload.size.toUInt(), n.ptr, null) } != 0)
    check(n.value == payload.size.toUInt())
}
