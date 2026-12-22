package rtok.sys.win32

private const val EXTENDED_PREFIX_LEN = 4
private const val DRIVE_ROOT_LEN = 3
private const val EXTENDED_DRIVE_ROOT_LEN = 7
private const val EXTENDED_UNC_PREFIX_LEN = 8

/** Only DOS drive / UNC filesystem names; reject Win32 device namespaces. */
internal fun checkFilesystemPath(path: String) {
    require(path.isNotEmpty() && '\u0000' !in path) { "Invalid Windows path" }
    val name = path.replace('/', '\\')
    require(!name.startsWith("\\\\.\\") && !name.startsWith("\\??\\")) { "Device paths are not supported" }
    if (name.startsWith("\\\\?\\")) {
        require(name.startsWith("\\\\?\\UNC\\", ignoreCase = true) || isDriveRooted(name.drop(EXTENDED_PREFIX_LEN))) {
            "Only extended drive and UNC paths are supported"
        }
    }
}

internal fun isDriveRooted(path: String): Boolean = path.length >= DRIVE_ROOT_LEN && path[0].uppercaseChar() in 'A'..'Z' && path[1] == ':' && path[2] == '\\'

/** Lexical root/parent of an absolute path; UNC shares are roots, not their servers. */
internal fun windowsParent(path: String): String? {
    checkFilesystemPath(path)
    val name = path.replace('/', '\\')
    val root =
        when {
            name.startsWith("\\\\?\\UNC\\", ignoreCase = true) -> uncRootEnd(name, EXTENDED_UNC_PREFIX_LEN)
            name.startsWith("\\\\?\\") -> if (isDriveRooted(name.drop(EXTENDED_PREFIX_LEN))) EXTENDED_DRIVE_ROOT_LEN else error("Invalid extended drive path")
            name.startsWith("\\\\") -> uncRootEnd(name, 2)
            isDriveRooted(name) -> DRIVE_ROOT_LEN
            else -> throw IllegalArgumentException("An absolute drive or UNC path is required")
        }
    var end = name.length
    while (end > root && name[end - 1] == '\\') end--
    if (end <= root) return null
    val separator = name.lastIndexOf('\\', end - 1)
    return if (separator < root) name.substring(0, root) else name.substring(0, separator)
}

internal fun uncRootEnd(
    name: String,
    offset: Int,
): Int {
    val serverEnd = name.indexOf('\\', offset)
    require(serverEnd > offset) { "UNC path requires a server and share" }
    val shareEnd = name.indexOf('\\', serverEnd + 1).let { if (it == -1) name.length else it }
    require(shareEnd > serverEnd + 1) { "UNC path requires a share" }
    return if (shareEnd == name.length) shareEnd else shareEnd + 1
}
