package rtok.sys

/** Path manipulation and metadata queries shared by all native targets. */
expect fun join(
    base: String,
    rel: String,
): String

expect fun parent(path: String): String?

expect fun fileName(path: String): String?

expect fun exists(path: String): Boolean

expect fun canonicalize(path: String): String?

expect fun samePath(
    a: String,
    b: String,
): Boolean

expect fun isDir(p: String): Boolean

expect fun isUnwalkableRoot(
    root: String,
    home: String?,
): Boolean
