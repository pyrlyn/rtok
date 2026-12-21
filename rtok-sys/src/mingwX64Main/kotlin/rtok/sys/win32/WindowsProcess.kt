@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys.win32

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.UShortVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import platform.windows.CloseHandle
import platform.windows.CreateProcessW
import platform.windows.DWORDVar
import platform.windows.GetExitCodeProcess
import platform.windows.GetLastError
import platform.windows.HANDLE
import platform.windows.PROCESS_INFORMATION
import platform.windows.STARTUPINFOW
import platform.windows.WAIT_OBJECT_0
import platform.windows.WAIT_TIMEOUT
import platform.windows.WaitForSingleObject

/** A native child handle, owned by its caller. Closing the handle does not stop the child. */
internal class WindowsProcess private constructor(private var handle: HANDLE?) : AutoCloseable {
    /** Null means the child is still running after the bounded wait. Exit code is a full Win32 DWORD. */
    fun waitFor(timeoutMillis: Int): UInt? {
        require(timeoutMillis >= 0)
        val child = checkNotNull(handle) { "Process handle is closed" }
        return when (WaitForSingleObject(child, timeoutMillis.toUInt())) {
            WAIT_OBJECT_0 -> memScoped {
                val code = alloc<DWORDVar>()
                if (GetExitCodeProcess(child, code.ptr) == 0) win32Failure("GetExitCodeProcess")
                code.value
            }
            WAIT_TIMEOUT.toUInt() -> null
            else -> win32Failure("WaitForSingleObject")
        }
    }

    override fun close() {
        val child = handle ?: return
        if (CloseHandle(child) == 0) win32Failure("CloseHandle")
        handle = null
    }

    companion object {
        /** Launch a resolved executable directly: no shell, implicit PATH lookup or inherited handles. */
        fun start(
            executable: String,
            arguments: List<String>,
            workingDirectory: String? = null,
        ): WindowsProcess {
            require(isAbsoluteDrivePath(executable)) { "Expected an absolute Windows executable path" }
            require(workingDirectory == null || isAbsoluteDrivePath(workingDirectory)) {
                "Expected an absolute Windows working directory"
            }
            val commandLine = windowsProcessCommandLine(executable, arguments)
            return memScoped {
                // Win32 may modify lpCommandLine, so use an independently allocated mutable buffer.
                val startup = alloc<STARTUPINFOW>()
                val startupBytes = sizeOf<STARTUPINFOW>().toInt()
                val rawStartup = startup.ptr.reinterpret<ByteVar>()
                repeat(startupBytes) { rawStartup[it] = 0 }
                startup.cb = startupBytes.toUInt()
                val process = alloc<PROCESS_INFORMATION>()
                val created = CreateProcessW(
                    executable,
                    wideBuffer(commandLine),
                    null,
                    null,
                    0,
                    0u,
                    null,
                    workingDirectory,
                    startup.ptr,
                    process.ptr,
                )
                if (created == 0) {
                    win32Failure("CreateProcessW")
                }
                if (CloseHandle(process.hThread) == 0) {
                    val error = GetLastError()
                    CloseHandle(process.hProcess)
                    error("CloseHandle failed with Win32 error $error")
                }
                WindowsProcess(checkNotNull(process.hProcess))
            }
        }
    }
}

private fun MemScope.wideBuffer(text: String) = allocArray<UShortVar>(text.length + 1).also { buffer ->
    text.forEachIndexed { index, char -> buffer[index] = char.code.toUShort() }
    buffer[text.length] = 0u
}

private fun isAbsoluteDrivePath(path: String): Boolean =
    path.length >= 3 && (path[0] in 'A'..'Z' || path[0] in 'a'..'z') &&
        path[1] == ':' && path[2] == '\\' && '\u0000' !in path

private fun win32Failure(operation: String): Nothing = error("$operation failed with Win32 error ${GetLastError()}")
