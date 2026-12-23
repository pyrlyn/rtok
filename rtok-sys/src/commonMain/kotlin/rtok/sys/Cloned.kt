package rtok.sys

/** What [cloneTree] did with the regular files it met: [cloned] share blocks with the source, [copied] went in full. */
data class Cloned(
    val cloned: Long = 0,
    val copied: Long = 0,
)

fun cloneTree(
    src: String,
    dest: String,
): Cloned {
    var cloned = 0L
    var copied = 0L

    fun walk(
        from: String,
        to: String,
    ) {
        createDirAll(to)
        for (name in readDir(from)) {
            val f = join(from, name)
            val t = join(to, name)
            val meta = symlinkMeta(f)
            when (meta.kind) {
                EntryKind.Dir -> {
                    walk(f, t)
                }

                EntryKind.Symlink -> {
                    copyLink(f, t)
                }

                EntryKind.Other -> {
                    Unit
                }

                EntryKind.File -> {
                    when (cloneOrCopyFile(f, t)) {
                        1 -> cloned++
                        0 -> copied++
                        else -> throw IoException(IoException.Kind.Other, "clone $f failed")
                    }
                    setModified(t, meta.mtimeNanos)
                }
            }
        }
    }
    if (symlinkMeta(src).kind != EntryKind.Dir) throw IoException(IoException.Kind.Other, "$src: not a directory")
    walk(src, dest)
    return Cloned(cloned, copied)
}

internal fun copyLink(
    from: String,
    to: String,
) {
    val target = readLink(from) ?: throw IoException(IoException.Kind.Other, "readlink $from failed")
    symlink(target, to)
}
