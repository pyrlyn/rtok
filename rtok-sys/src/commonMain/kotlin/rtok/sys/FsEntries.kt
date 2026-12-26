package rtok.sys

/** What non-following metadata finds at a path: the link itself, never its target. */
enum class EntryKind { File, Dir, Symlink, Other }

/** Non-following metadata about a path; [mtimeNanos] is nanoseconds since the Unix epoch. */
data class Meta(
    val kind: EntryKind,
    val len: Long,
    val blocks: Long,
    val nlink: Long,
    val dev: Long,
    val ino: Long,
    val mtimeNanos: Long,
)

expect fun entryKind(p: String): EntryKind?

expect fun readLink(p: String): String?

expect fun copyFile(
    src: String,
    dest: String,
)

expect fun symlinkMeta(p: String): Meta

expect fun setModified(
    p: String,
    nanos: Long,
)

/** Removes [path] and everything under it; a symlink inside is removed, never followed. @throws IoException if missing. */
fun removeTree(path: String) {
    symlinkMeta(path)
    removeDirAll(path)
}

/** Moves [path] to the user's trash. @throws IoException */
expect fun moveToTrash(path: String)
