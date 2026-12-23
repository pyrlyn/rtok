package rtok.sys

import platform.posix._SC_NPROCESSORS_ONLN
import platform.posix.sysconf

/** Online CPU count, at least 1 (Rust `available_parallelism`). */
actual fun availableParallelism(): Int = sysconf(_SC_NPROCESSORS_ONLN).toInt().coerceAtLeast(1)
