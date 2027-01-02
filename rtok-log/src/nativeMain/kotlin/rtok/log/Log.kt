package rtok.log

import rtok.sys.appendPrivateString
import rtok.sys.createDirAll
import rtok.sys.exists
import rtok.sys.fileLen
import rtok.sys.releaseLock
import rtok.sys.removeFile
import rtok.sys.replaceFileAtomic
import rtok.sys.tryLockPrivateExclusive
import rtok.sys.unixNow
import rtok.sys.writeBytes

private const val SECS_PER_DAY = 86_400L
private const val UNIX_TO_CIVIL_DAYS = 719_468L
private const val DAYS_PER_ERA = 146_097L
private val LEVELS = listOf("error", "warn", "info", "debug")

data class FileLog(
    val path: String,
    val maxBytes: Long,
    val files: Int,
    val level: String,
)

fun now(): Long = unixNow()

fun enabled(
    floor: String,
    level: String,
): Boolean = rank(level) <= rank(floor)

private fun rank(level: String) = LEVELS.indexOfFirst { it.equals(level, ignoreCase = true) }.coerceAtLeast(0)

private fun p2(n: Long) = n.toString().padStart(2, '0')

fun stamp(secs: Long): String {
    val days = secs.floorDiv(SECS_PER_DAY)
    val rem = secs.mod(SECS_PER_DAY)
    val z = days + UNIX_TO_CIVIL_DAYS
    val era = Math.floorDiv(z, DAYS_PER_ERA)
    val doe = Math.floorMod(z, DAYS_PER_ERA)
    val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    val y = era * 400 + yoe + (if (m <= 2) 1 else 0)
    return "${y.toString().padStart(4, '0')}-${p2(m)}-${p2(d)} ${p2(rem / 3600)}:${p2(rem % 3600 / 60)}:${p2(rem % 60)}"
}

private object Math {
    fun floorDiv(
        a: Long,
        b: Long,
    ) = a.floorDiv(b)

    fun floorMod(
        a: Long,
        b: Long,
    ) = a.mod(b)
}

fun line(
    secs: Long,
    level: String,
    source: String,
    name: String,
    message: String,
): String {
    fun flat(s: String) = s.replace('\n', ' ').replace('\r', ' ')
    return "${stamp(secs)} ${flat(level)} ${flat(source)}/${flat(name)}: ${flat(message)}"
}

fun errorPath(logPath: String): String {
    val sep = maxOf(logPath.lastIndexOf('/'), logPath.lastIndexOf('\\'))
    return if (sep < 0) "errors.log" else "${logPath.substring(0, sep)}/errors.log"
}

fun append(
    log: FileLog,
    level: String,
    source: String,
    name: String,
    message: String,
) = appendSplit(log, null, level, source, name, message)

fun appendSplit(
    main: FileLog,
    errors: String?,
    level: String,
    source: String,
    name: String,
    message: String,
) {
    val text = line(now(), level, source, name, message)
    if (enabled(main.level, level)) runCatching { writeLine(main, text) }
    if (level.equals("error", ignoreCase = true) && errors != null) {
        runCatching { writeLine(FileLog(errors, main.maxBytes, main.files, "error"), text) }
    }
}

class LogIoException(
    msg: String,
    cause: Throwable? = null,
) : Exception(msg, cause)

fun writeLine(
    log: FileLog,
    text: String,
) {
    parentOf(log.path)?.let { mkdirs(it) }
    val bytes = (text + "\n").encodeToByteArray()
    if (over(log, bytes.size.toLong())) runCatching { rotateIfOver(log, bytes.size.toLong()) }
    try {
        appendPrivateString(log.path, text + "\n")
    } catch (e: rtok.sys.IoException) {
        throw LogIoException("write ${log.path}: ${e.message}", e)
    }
}

fun rotatedPath(
    path: String,
    i: Int,
) = "$path.$i"

internal fun fileSize(path: String): Long = fileLen(path) ?: -1L

private fun over(
    log: FileLog,
    incoming: Long,
): Boolean {
    val len = fileSize(log.path).coerceAtLeast(0)
    return len > 0 && len + incoming > log.maxBytes
}

internal fun rotateIfOver(
    log: FileLog,
    incoming: Long,
) {
    val lockFd = tryLockPrivateExclusive("${log.path}.rotate.lock") ?: throw LogIoException("rotation lock busy")
    try {
        if (over(log, incoming)) rotate(log.path, log.files)
    } finally {
        releaseLock(lockFd)
    }
}

private fun rotate(
    path: String,
    files: Int,
) {
    if (files == 0) {
        writeBytes(path, ByteArray(0))
        return
    }
    runCatching { removeFile(rotatedPath(path, files)) }
    for (i in files - 1 downTo 1) {
        val from = rotatedPath(path, i)
        if (exists(from)) runCatching { replaceFileAtomic(from, rotatedPath(path, i + 1)) }
    }
    try {
        replaceFileAtomic(path, rotatedPath(path, 1))
    } catch (e: rtok.sys.IoException) {
        throw LogIoException("rename: ${e.message}", e)
    }
}

internal fun parentOf(path: String): String? = rtok.sys.parent(path)

internal fun mkdirs(dir: String) = runCatching { createDirAll(dir) }.let { Unit }
