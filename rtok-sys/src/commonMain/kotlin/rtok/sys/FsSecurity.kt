package rtok.sys

/** Owner-only security, atomic replacement, and link primitives shared by all native targets. */
expect fun createPrivateDir(dir: String)

/** Tightens an existing regular file at [path] to owner-only access; refuses symlinks/reparse points on Windows. */
expect fun restrictPrivateFile(path: String)

/** Creates or replaces [path] with [body] and owner-only access from creation. */
expect fun writePrivateFile(
    path: String,
    body: ByteArray,
)

/** Atomically replaces [dest] with [tmp] on the same volume. */
expect fun replaceFileAtomic(
    tmp: String,
    dest: String,
)

expect fun movePath(
    from: String,
    to: String,
)

/** Returns true when [path] exists and grants access only to the current owner. */
expect fun isOwnerOnly(path: String): Boolean

/** Creates a hard link [link] pointing to existing regular file [target]. */
expect fun createHardLink(
    target: String,
    link: String,
)

/** Creates a symbolic link [link] pointing to [target]. */
expect fun symlink(
    target: String,
    link: String,
)
