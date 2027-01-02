@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.GetCurrentProcessId
import rtok.sys.win32.isDriveRooted
import rtok.sys.winfs.rtok_win_GetEnvironmentVariableW
import rtok.sys.winfs.rtok_win_GetTempPathW

private const val INITIAL_ENV_CAPACITY = 256
private const val MAX_WIN_WIDE_CHARS = 32768
private const val TEMP_PATH_CAPACITY = 512
private const val DRIVE_ROOT_LEN = 3

actual fun env(name: String): String? {
    if (name.isEmpty() || '\u0000' in name) return null
    return memScoped {
        var capacity = INITIAL_ENV_CAPACITY
        while (capacity <= MAX_WIN_WIDE_CHARS) {
            val buf = allocArray<UShortVar>(capacity)
            val n = rtok_win_GetEnvironmentVariableW(name, buf, capacity.toUInt()).toInt()
            if (n == 0) return@memScoped null
            if (n < capacity) return@memScoped buf.toKStringFromUtf16()
            capacity = n + 1
        }
        null
    }
}

actual fun setEnv(
    name: String,
    value: String,
) {
    require(name.isNotEmpty() && '\u0000' !in name && '\u0000' !in value) { "Invalid environment variable" }
    check(platform.windows.SetEnvironmentVariableW(name, value) != 0) { "SetEnvironmentVariableW $name failed" }
}

private const val WIN_ERROR_ENVVAR_NOT_FOUND = 203u

actual fun unsetEnv(name: String) {
    require(name.isNotEmpty() && '\u0000' !in name) { "Invalid environment variable name" }
    if (platform.windows.SetEnvironmentVariableW(name, null) == 0) {
        val err = platform.windows.GetLastError()
        check(err == WIN_ERROR_ENVVAR_NOT_FOUND) { "SetEnvironmentVariableW unset $name failed: error $err" }
    }
}

actual fun homeDir(): String? {
    val drive = env("HOMEDRIVE")
    val path = env("HOMEPATH")
    val combined = if (!drive.isNullOrEmpty() && !path.isNullOrEmpty()) drive + path else null
    return env("HOME")?.takeIf { it.isNotEmpty() }
        ?: env("USERPROFILE")?.takeIf { it.isNotEmpty() }
        ?: combined
}

private fun trimTempDir(raw: String): String? {
    val norm = raw.replace('/', '\\')
    val trimmed = if (norm.length == DRIVE_ROOT_LEN && isDriveRooted(norm)) norm else norm.trimEnd('\\')
    return trimmed.takeIf { it.isNotEmpty() && isDir(it) }
}

actual fun tempDir(): String {
    for (key in listOf("TMPDIR", "TMP", "TEMP")) {
        val v = env(key)?.let(::trimTempDir)
        if (v != null) return v
    }
    return memScoped {
        val buf = allocArray<UShortVar>(TEMP_PATH_CAPACITY)
        val n = rtok_win_GetTempPathW(TEMP_PATH_CAPACITY.toUInt(), buf).toInt()
        if (n in 1 until TEMP_PATH_CAPACITY) trimTempDir(buf.toKStringFromUtf16()) else null
    } ?: error("Cannot determine Windows temporary directory")
}

actual fun pid(): Int = GetCurrentProcessId().toInt()
