package rtok.sys

fun moveByCopy(
    from: String,
    to: String,
) {
    val meta = symlinkMeta(from)
    if (runCatching { symlinkMeta(to) }.isSuccess) throw IoException(IoException.Kind.Other, "$to: already exists")
    try {
        when (meta.kind) {
            EntryKind.Dir -> cloneTree(from, to)
            EntryKind.Symlink -> copyLink(from, to)
            else -> copyRegularWithTime(from, to, meta.mtimeNanos)
        }
    } catch (e: IoException) {
        if (runCatching { symlinkMeta(to) }.isSuccess) removeTree(to)
        throw e
    }
    removeTree(from)
}

private fun copyRegularWithTime(
    from: String,
    to: String,
    mtimeNanos: Long,
) {
    if (cloneOrCopyFile(from, to) < 0) throw IoException(IoException.Kind.Other, "copy $from failed")
    setModified(to, mtimeNanos)
}
