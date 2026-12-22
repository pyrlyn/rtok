package rtok.sys

import rtok.sys.win32.WindowsRecursiveLock

actual class RecursiveLock {
    private val impl = WindowsRecursiveLock()

    actual fun lock() = impl.lock()

    actual fun unlock() = impl.unlock()
}
