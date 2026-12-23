package rtok.hooks

import rtok.hook.Request

/** Optional resident hook daemon (`rtok hook --serve`). POSIX serves a private Unix socket; Windows runs hooks directly. */
expect object Resident {
    var runner: ((Request) -> ByteArray?)?

    fun serve()
}
