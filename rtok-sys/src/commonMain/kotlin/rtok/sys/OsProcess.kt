package rtok.sys

/** Process control, stdio, and CSPRNG helpers shared by all native targets. */
expect fun releaseLock(fd: Int)

expect fun terminateProcess(
    pid: Int,
    force: Boolean,
)

expect fun bootSeconds(): Long?

expect fun isTty(fd: Int): Boolean

expect fun flushStdout()

expect fun writeStdout(bytes: ByteArray)

expect fun readStdinChunk(buf: ByteArray): Int

expect fun ignoreSigpipe()

expect fun mkdirExclusive(path: String): Boolean

expect fun randomBytes(count: Int): ByteArray
