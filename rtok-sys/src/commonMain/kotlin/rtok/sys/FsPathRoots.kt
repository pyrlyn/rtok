package rtok.sys

/** Whether [c] is a filesystem root component (`/` or a Windows drive root such as `C:/`). */
fun isRootComponent(c: String): Boolean = c == "/" || c.endsWith(":/")

/** Whether [path] is rooted (POSIX `/` or, on Windows, `\`, `C:\`, `C:/`, or UNC `\\`). */
fun isAbsPath(path: String): Boolean =
    when {
        path.startsWith("/") -> true
        !windowsPathSyntax -> false
        else -> path.replace('\\', '/').let { it.startsWith("/") || drivePrefix(it).endsWith(":/") }
    }
