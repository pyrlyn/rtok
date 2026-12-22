@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.win32.WindowsProcess
import rtok.sys.win32.captureWindows
import rtok.sys.win32.windowsAbsolutePath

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
        val resolved = resolveExecutable(program)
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

private val LAUNCHABLE = setOf(".COM", ".EXE", ".BAT", ".CMD")

private fun resolveOnPath(program: String): String? {
    val pathVar = env("PATH") ?: return null
    val exts = (env("PATHEXT") ?: ".COM;.EXE;.BAT;.CMD").split(';').filter { it.uppercase() in LAUNCHABLE }
    // An extensionless hit is not launchable: Node ships a shell script `npx` beside `npx.cmd`.
    val names = if (exts.any { program.endsWith(it, ignoreCase = true) }) listOf(program) else exts.map { program + it }
    return pathVar
        .split(';')
        .map { it.removeSurrounding("\"") }
        .filter { it.isNotEmpty() }
        .firstNotNullOfOrNull { dir -> names.map { join(dir, it) }.firstOrNull(::isFile) }
}

/** The absolute path `CreateProcessW` needs for [program]: a bare name is looked up on PATH, a path is made absolute. */
internal fun resolveExecutable(program: String): String {
    val found = if (program.any { it == '\\' || it == '/' || it == ':' }) program else resolveOnPath(program)
    return windowsAbsolutePath(found ?: throw IoException(IoException.Kind.NotFound, "$program: not found on PATH"))
}

fun spawnDetached(
    program: String,
    args: List<String>,
    extraEnv: Map<String, String>,
    stdin: ByteArray,
): Boolean =
    memScoped {
        val resolved = runCatching { resolveExecutable(program) }.getOrNull() ?: return false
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
                    background = true,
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
