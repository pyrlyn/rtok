@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.store

import kotlinx.cinterop.convert
import platform.posix.chmod

private const val WORLD_READABLE_MODE = 0x1a4u // 0o644

internal actual fun loosenFileForTest(path: String) {
    check(chmod(path, WORLD_READABLE_MODE.convert()) == 0) { "chmod failed on $path" }
}
