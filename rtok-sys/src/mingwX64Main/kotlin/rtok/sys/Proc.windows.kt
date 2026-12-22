@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.win32.WindowsProcess
import rtok.sys.win32.captureWindows

/** What a finished child printed and how it ended. [exitCode] is null when terminated without an exit code. */
class Captured(
    val stdout: ByteArray,
    val stderr: ByteArray,
    val exitCode: Int?,
)

fun exitCode(c: Captured): Int = c.exitCode ?: 1

/** Runs [program] with [args] (no shell) via Win32 `CreateProcessW` and captures its output. */
class ProgressRunner(
    @Suppress("unused") private val label: String,
    private val program: String,
    private val args: List<String>,
) {
    private var stdinPath: String? = null
    private var timeoutMs: Long? = null
    private var quiet = false
    private var dir: String? = null
    private val extraEnv = mutableMapOf<String, String>()

    fun stdinFile(path: String) = apply { stdinPath = path }

    fun timeout(ms: Long) = apply { timeoutMs = ms }

    fun cwd(path: String) = apply { dir = path }

    fun quiet() = apply { quiet = true }

    fun env(
        key: String,
        value: String,
    ) = apply { extraEnv[key] = value }

    fun runCapped(cap: Long): Pair<Captured, Long> {
        val resolved = if ('\\' in program || '/' in program) program else resolveOnPath(program) ?: program
        val res =
            captureWindows(
                executable = resolved,
                arguments = args,
                workingDirectory = dir,
                cap = cap.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                timeoutMillis = timeoutMs?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt(),
                stdinFile = stdinPath,
                environment = extraEnv,
            )
        return Captured(res.stdout, res.stderr, res.exitCode.toInt()) to res.dropped
    }
}

private fun resolveOnPath(program: String): String? {
    val pathVar = env("PATH") ?: return null
    val exts = (env("PATHEXT") ?: ".EXE;.CMD;.BAT;.COM").split(';').filter { it.isNotEmpty() }
    val hasExt = '.' in (fileName(program) ?: program)
    return pathVar
        .split(';')
        .filter { it.isNotEmpty() }
        .firstNotNullOfOrNull { dir ->
            val candidates = if (hasExt) listOf(join(dir, program)) else exts.map { join(dir, program + it) }
            candidates.firstOrNull(::isFile)
        }
}

fun spawnDetached(
    program: String,
    args: List<String>,
    extraEnv: Map<String, String>,
    stdin: ByteArray,
): Boolean =
    memScoped {
        val resolved = if ('\\' in program || '/' in program) program else resolveOnPath(program) ?: return false
        val nullSa =
            alloc<SECURITY_ATTRIBUTES>().apply {
                nLength = sizeOf<SECURITY_ATTRIBUTES>().toUInt()
                bInheritHandle = 1
            }
        val nul = CreateFileW("NUL", GENERIC_WRITE.toUInt(), (FILE_SHARE_READ or FILE_SHARE_WRITE).toUInt(), nullSa.ptr, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt(), null)
        if (nul == INVALID_HANDLE_VALUE || nul == null) return false
        val readPipe = alloc<HANDLEVar>()
        val writePipe = alloc<HANDLEVar>()
        if (CreatePipe(readPipe.ptr, writePipe.ptr, nullSa.ptr, 0u) == 0) {
            CloseHandle(nul)
            return false
        }
        SetHandleInformation(writePipe.value, HANDLE_FLAG_INHERIT.toUInt(), 0u)
        val started =
            runCatching {
                WindowsProcess.startRedirected(
                    executable = resolved,
                    arguments = args,
                    workingDirectory = null,
                    stdin = readPipe.value!!,
                    outputs = listOf(nul, nul),
                    environment = extraEnv,
                )
            }.getOrNull()
        CloseHandle(readPipe.value)
        CloseHandle(nul)
        if (started != null && stdin.isNotEmpty()) {
            runCatching { writeHandleAll(writePipe.value!!, "stdin", stdin) }
        }
        CloseHandle(writePipe.value)
        started?.close()
        started != null
    }
