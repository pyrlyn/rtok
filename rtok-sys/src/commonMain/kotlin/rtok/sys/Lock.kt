package rtok.sys

expect fun tryLockExclusive(path: String): Int?

/**
 * Opens (creating) an owner-only regular lock file at [path], refusing symlinks/reparse points and non-regular files,
 * and takes a non-blocking exclusive lock; null when another process already holds it.
 */
expect fun tryLockPrivateExclusive(path: String): Int?

expect fun lockHeld(path: String): Boolean

expect fun processAlive(pid: Int): Boolean

expect fun lockExclusive(path: String): Int
