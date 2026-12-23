@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys.win32

import kotlinx.cinterop.*
import platform.windows.*

private const val STANDARD_HANDLE_COUNT = 3
private const val HANDLE_LIST_ATTRIBUTE = 0x00020002uL
private const val DRIVE_PATH_PREFIX_LENGTH = 3

/** A native child handle, owned by its caller. Closing the handle does not stop the child. */
internal class WindowsProcess private constructor(
    private var handle: HANDLE?,
) : AutoCloseable {
    val pid: Int get() = GetProcessId(checkNotNull(handle) { "Process handle is closed" }).toInt()

    /** Null means the child is still running after the bounded wait. Exit code is a full Win32 DWORD. */
    fun waitFor(timeoutMillis: Int): UInt? {
        require(timeoutMillis >= 0)
        val child = checkNotNull(handle) { "Process handle is closed" }
        return when (WaitForSingleObject(child, timeoutMillis.toUInt())) {
            WAIT_OBJECT_0 -> {
                memScoped {
                    val code = alloc<DWORDVar>()
                    if (GetExitCodeProcess(child, code.ptr) == 0) win32Failure("GetExitCodeProcess")
                    code.value
                }
            }

            WAIT_TIMEOUT.toUInt() -> {
                null
            }

            else -> {
                win32Failure("WaitForSingleObject")
            }
        }
    }

    fun terminate() {
        val child = checkNotNull(handle) { "Process handle is closed" }
        if (TerminateProcess(child, 1u) == 0) {
            val code = GetLastError()
            if (waitFor(0) == null) error("TerminateProcess failed with Win32 error $code")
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
            val commandLine = validateLaunch(executable, arguments, workingDirectory)
            return memScoped {
                // Win32 may modify lpCommandLine, so use an independently allocated mutable buffer.
                val startup = alloc<STARTUPINFOW>()
                val startupBytes = sizeOf<STARTUPINFOW>().toInt()
                val rawStartup = startup.ptr.reinterpret<ByteVar>()
                repeat(startupBytes) { rawStartup[it] = 0 }
                startup.cb = startupBytes.toUInt()
                val process = alloc<PROCESS_INFORMATION>()
                val created =
                    CreateProcessW(
                        applicationPath(executable),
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
                process.closeThreadAndOwnChild()
            }
        }

        /**
         * Only standard handles listed in STARTUPINFOEXW may be inherited by this child. A [background] child gets its own
         * hidden console and group, so closing our console or Ctrl+C there does not take it down.
         */
        fun startRedirected(
            executable: String,
            arguments: List<String>,
            workingDirectory: String?,
            stdin: HANDLE,
            outputs: List<HANDLE>,
            environment: Map<String, String>,
            background: Boolean = false,
        ): WindowsProcess {
            require(outputs.size == 2)
            val commandLine = validateLaunch(executable, arguments, workingDirectory)
            val env = windowsEnvironment(environment)
            val backgroundFlags = if (background) CREATE_NO_WINDOW or CREATE_NEW_PROCESS_GROUP else 0
            return memScoped {
                val startup = alloc<STARTUPINFOEXW>()
                val bytes = sizeOf<STARTUPINFOEXW>().toInt()
                val raw = startup.ptr.reinterpret<ByteVar>()
                repeat(bytes) { raw[it] = 0 }
                startup.StartupInfo.cb = bytes.toUInt()
                startup.StartupInfo.dwFlags = STARTF_USESTDHANDLES.toUInt()
                startup.StartupInfo.hStdInput = stdin
                startup.StartupInfo.hStdOutput = outputs[0]
                startup.StartupInfo.hStdError = outputs[1]
                val list = createHandleListAttribute(stdin, outputs)
                try {
                    startup.lpAttributeList = list
                    val process = alloc<PROCESS_INFORMATION>()
                    if (CreateProcessW(
                            applicationPath(executable),
                            wideBuffer(commandLine),
                            null,
                            null,
                            1,
                            (EXTENDED_STARTUPINFO_PRESENT or CREATE_UNICODE_ENVIRONMENT or backgroundFlags).toUInt(),
                            env?.let { wideBuffer(it) },
                            workingDirectory,
                            startup.StartupInfo.ptr,
                            process.ptr,
                        ) == 0
                    ) {
                        win32Failure("CreateProcessW")
                    }
                    process.closeThreadAndOwnChild()
                } finally {
                    DeleteProcThreadAttributeList(list)
                }
            }
        }

        private fun MemScope.createHandleListAttribute(
            stdin: HANDLE,
            outputs: List<HANDLE>,
        ): LPPROC_THREAD_ATTRIBUTE_LIST {
            val length = alloc<SIZE_TVar>()
            length.value = 0u
            InitializeProcThreadAttributeList(null, 1u, 0u, length.ptr)
            if (length.value == 0uL) win32Failure("InitializeProcThreadAttributeList(size)")
            val list: LPPROC_THREAD_ATTRIBUTE_LIST = allocArray<LongVar>((length.value.toLong() + 7) / 8).reinterpret()
            if (InitializeProcThreadAttributeList(list, 1u, 0u, length.ptr) == 0) {
                win32Failure("InitializeProcThreadAttributeList")
            }
            val handles = allocArray<CPointerVarOf<HANDLE>>(STANDARD_HANDLE_COUNT)
            handles[0] = stdin
            handles[1] = outputs[0]
            handles[2] = outputs[1]
            if (UpdateProcThreadAttribute(
                    list,
                    0u,
                    HANDLE_LIST_ATTRIBUTE, // PROC_THREAD_ATTRIBUTE_HANDLE_LIST
                    handles,
                    (sizeOf<CPointerVarOf<HANDLE>>() * STANDARD_HANDLE_COUNT).toULong(),
                    null,
                    null,
                ) == 0
            ) {
                DeleteProcThreadAttributeList(list)
                win32Failure("UpdateProcThreadAttribute")
            }
            return list
        }

        /** The program CreateProcessW loads: cmd.exe for a batch file, taken from the system directory and never from PATH. */
        private fun MemScope.applicationPath(executable: String): String {
            if (!isBatchFile(executable)) return executable
            val directory = allocArray<UShortVar>(MAX_PATH)
            val length = GetSystemDirectoryW(directory, MAX_PATH.toUInt())
            if (length == 0u || length >= MAX_PATH.toUInt()) win32Failure("GetSystemDirectoryW")
            return directory.toKStringFromUtf16() + "\\cmd.exe"
        }

        private fun validateLaunch(
            executable: String,
            arguments: List<String>,
            workingDirectory: String?,
        ): String {
            require(isAbsoluteDrivePath(executable)) { "Expected an absolute Windows executable path" }
            require(workingDirectory == null || isAbsoluteDrivePath(workingDirectory)) {
                "Expected an absolute Windows working directory"
            }
            return windowsProcessCommandLine(executable, arguments)
        }

        private fun PROCESS_INFORMATION.closeThreadAndOwnChild(): WindowsProcess {
            if (CloseHandle(hThread) == 0) {
                val error = GetLastError()
                CloseHandle(hProcess)
                error("CloseHandle failed with Win32 error $error")
            }
            return WindowsProcess(checkNotNull(hProcess))
        }
    }
}

internal fun MemScope.wideBuffer(text: String) =
    allocArray<UShortVar>(text.length + 1).also { buffer ->
        text.forEachIndexed { index, char -> buffer[index] = char.code.toUShort() }
        buffer[text.length] = 0u
    }

private fun isAbsoluteDrivePath(path: String): Boolean =
    path.length >= DRIVE_PATH_PREFIX_LENGTH && (path[0] in 'A'..'Z' || path[0] in 'a'..'z') &&
        path[1] == ':' && path[2] == '\\' && '\u0000' !in path

internal fun win32Failure(operation: String): Nothing = error("$operation failed with Win32 error ${GetLastError()}")
