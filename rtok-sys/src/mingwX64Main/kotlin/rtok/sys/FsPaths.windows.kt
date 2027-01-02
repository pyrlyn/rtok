@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import platform.windows.INVALID_FILE_ATTRIBUTES
import rtok.sys.win32.*
import rtok.sys.winfs.rtok_win_GetFileAttributesW

internal actual val windowsPathSyntax: Boolean = true

private fun isWinAbsolute(p: String): Boolean {
    val n = p.replace('/', '\\')
    return n.startsWith("\\\\") || n.startsWith("\\") || isDriveRooted(n)
}

actual fun join(
    base: String,
    rel: String,
): String =
    when {
        rel.isEmpty() -> {
            base
        }

        isWinAbsolute(rel) || base.isEmpty() -> {
            rel
        }

        else -> {
            val b = base.trimEnd('/', '\\')
            val sep = if ('\\' in base && '/' !in base) "\\" else "/"
            if (b.isEmpty()) rel else "$b$sep$rel"
        }
    }

actual fun parent(path: String): String? {
    val norm = path.replace('/', '\\')
    return when {
        path.isEmpty() -> null
        isDriveRooted(norm) || norm.startsWith("\\\\") -> runCatching { windowsParent(norm) }.getOrNull()?.let { path.substring(0, it.length) }
        else -> relativeParent(path)
    }
}

private fun relativeParent(path: String): String? {
    val trimmed = path.trimEnd('/', '\\')
    val idx = trimmed.lastIndexOfAny(charArrayOf('/', '\\'))
    return when {
        trimmed.isEmpty() || trimmed == "." || idx < 0 -> null
        idx == 0 -> path.substring(0, 1)
        else -> trimmed.substring(0, idx)
    }
}

actual fun fileName(path: String): String? {
    val norm = path.replace('/', '\\').trimEnd('\\')
    val isDriveOnly = norm.length == 2 && norm[0].uppercaseChar() in 'A'..'Z' && norm[1] == ':'
    val isUncRoot = norm.startsWith("\\\\") && runCatching { windowsParent(norm) }.getOrNull() == null
    return if (norm.isEmpty() || isDriveOnly || isUncRoot) {
        null
    } else {
        norm.substringAfterLast('\\').takeIf { it.isNotEmpty() && it != "." && it != ".." }
    }
}

actual fun exists(path: String): Boolean = path.isNotEmpty() && '\u0000' !in path && rtok_win_GetFileAttributesW(path) != INVALID_FILE_ATTRIBUTES

actual fun canonicalize(path: String): String? = if (path.isEmpty() || '\u0000' in path) null else runCatching { windowsCanonicalPath(path) }.getOrNull()

private fun normForCompare(path: String): List<String> {
    val parts = path.replace('/', '\\').split('\\').filter { it.isNotEmpty() && it != "." }
    if (parts.isEmpty()) return emptyList()
    val first = parts[0]
    val canonicalFirst = if (first.length == 2 && first[0].uppercaseChar() in 'A'..'Z' && first[1] == ':') first.uppercase() else first
    return listOf(canonicalFirst) + parts.drop(1)
}

actual fun samePath(
    a: String,
    b: String,
): Boolean = a == b || normForCompare(a) == normForCompare(b)

actual fun isDir(p: String): Boolean = p.isNotEmpty() && '\u0000' !in p && runCatching { windowsPathInfo(p, followReparse = true)?.directory }.getOrNull() == true

actual fun isUnwalkableRoot(
    root: String,
    home: String?,
): Boolean {
    val r = if (root.isEmpty()) null else canonicalize(root) ?: runCatching { windowsAbsolutePath(root) }.getOrNull()
    val h = if (home.isNullOrEmpty()) null else canonicalize(home) ?: runCatching { windowsAbsolutePath(home) }.getOrNull()
    return r == null || parent(r) == null || (h != null && samePath(h, r))
}
