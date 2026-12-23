package rtok.sys

/** Filesystem / OS error with a cross-platform kind, matching Rust's `std::io::ErrorKind` subset. */
class IoException(
    val kind: Kind,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    enum class Kind { NotFound, PermissionDenied, InvalidInput, Other }
}
