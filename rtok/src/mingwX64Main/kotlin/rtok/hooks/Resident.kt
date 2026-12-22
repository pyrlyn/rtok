package rtok.hooks

import rtok.hook.Request

/**
 * Windows actual for the optional resident hook daemon (`rtok hook --serve`).
 * Hook calls run directly on Windows without a background Unix-socket resident.
 */
actual object Resident {
    actual var runner: ((Request) -> ByteArray?)? = null

    actual fun serve() = Unit
}
