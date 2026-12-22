package rtok.sys

/** Descriptor and file-mode helpers shared by all native targets. */
expect fun readPrefix(
    path: String,
    limit: Long,
): ByteArray?

expect fun cloneOrCopyFile(
    from: String,
    to: String,
): Int

expect fun fileMode(p: String): Int?

/** Sets POSIX mode bits on [path]; no-op on Windows where ACLs are managed by [restrictPrivateFile] and [writePrivateFile]. */
expect fun setFileMode(
    path: String,
    mode: Int,
)

/** Everything readable from [fd] until EOF (stdin = 0). */
expect fun readFd(fd: Int): ByteArray

/** Writes all of [bytes] to [fd] (stdout = 1, stderr = 2), flushing stdio first; false on write failure. */
expect fun tryWriteFd(
    fd: Int,
    bytes: ByteArray,
): Boolean

/** Writes all of [bytes] to [fd] (stdout = 1, stderr = 2), flushing stdio first. */
expect fun writeFd(
    fd: Int,
    bytes: ByteArray,
)

/** Reads at most [limit] bytes from [fd] (stdin = 0). */
expect fun readFdBounded(
    fd: Int,
    limit: Long,
): ByteArray

/** True once stdin (fd 0) has bytes or reached EOF, false after [timeoutMs] with neither. */
expect fun stdinReadable(timeoutMs: Int): Boolean
