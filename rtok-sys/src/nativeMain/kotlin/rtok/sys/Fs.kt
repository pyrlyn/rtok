// Path and file helpers replacing the Rust `fs-kit` crate (pyrlyn/crates) used across rtok.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.posix.*
import rtok.sys.spawn.rtok_cwd_fd
import rtok.sys.spawn.rtok_open_dir_at
import rtok.sys.spawn.rtok_type_at
import rtok.sys.spawn.rtok_unlink_at

/** Path components; a leading "/" is kept as its own component like Rust `Component::RootDir`. */
fun components(path: String): List<String> {
    val out = ArrayList<String>()
    if (path.startsWith("/")) out += "/"
    path.split('/').forEach { if (it.isNotEmpty() && it != ".") out += it }
    return out
}

fun joinComponents(c: List<String>): String =
    when {
        c.isEmpty() -> ""
        c[0] == "/" -> "/" + c.drop(1).joinToString("/")
        else -> c.joinToString("/")
    }

/** Rust `Path::join`: an absolute [rel] replaces [base]. */
fun join(
    base: String,
    rel: String,
): String =
    when {
        rel.startsWith("/") -> rel
        base.isEmpty() -> rel
        base.endsWith("/") -> base + rel
        else -> "$base/$rel"
    }

/** Lexical `base.join(rel)` with `.` and `..` folded (fs-kit `normalize`). */
fun normalize(
    base: String,
    rel: String,
): String {
    val out = ArrayList<String>()
    for (c in components(join(base, rel))) {
        if (c == "..") {
            if (out.isNotEmpty() && out.last() != "/" && out.last() != "..") {
                out.removeAt(out.size - 1)
            } else if (out.isEmpty() || out.last() == "..") {
                out += c
            }
        } else {
            out += c
        }
    }
    return joinComponents(out).ifEmpty { "." }
}

/** realpath(3); null when the path does not exist. */
fun canonicalize(path: String): String? =
    memScoped {
        val buf = allocArray<ByteVar>(PATH_MAX + 1)
        realpath(path, buf)?.toKString()
    }

/** @throws IoException when the working directory is gone (removed under the process) or its path is too long. */
fun cwd(): String =
    memScoped {
        val b = allocArray<ByteVar>(PATH_MAX + 1)
        getcwd(b, (PATH_MAX + 1).convert())?.toKString() ?: throw IoException(ioKind(errno), "getcwd: errno $errno")
    }

/** Canonical when it exists, otherwise lexically normalized against the cwd (fs-kit `canon`). */
fun canon(path: String): String = canonicalize(path) ?: normalize(cwd(), path)

/** Component-wise prefix test (fs-kit `path_starts_with`, Rust `Path::starts_with`). */
fun pathStartsWith(
    path: String,
    prefix: String,
): Boolean {
    val a = components(path)
    val b = components(prefix)
    return a.size >= b.size && a.subList(0, b.size) == b
}

/** Rust `Path::ancestors`: the path itself, then each parent. */
fun ancestors(path: String): List<String> {
    val c = components(path)
    return (c.size downTo 1).map { joinComponents(c.subList(0, it)) }
}

/** Rust `Path::strip_prefix`, component-wise; null when not a prefix. */
fun stripPrefix(
    path: String,
    prefix: String,
): String? {
    val a = components(path)
    val b = components(prefix)
    if (a.size < b.size || a.subList(0, b.size) != b) return null
    return a.drop(b.size).joinToString("/")
}

fun parent(path: String): String? {
    val c = components(path)
    return if (c.size <= 1) null else joinComponents(c.dropLast(1))
}

class IoException(
    val kind: Kind,
    message: String,
) : Exception(message) {
    enum class Kind { NotFound, PermissionDenied, InvalidInput, Other }
}

/** Whole file as UTF-8. */
fun readToString(path: String): String = readBytes(path).decodeToString()

/** Whole file. */
fun readBytes(path: String): ByteArray {
    val f = fopen(path, "rb") ?: throw IoException(if (errno == ENOENT) IoException.Kind.NotFound else IoException.Kind.Other, "$path: errno $errno")
    try {
        val st =
            memScoped {
                val s = alloc<stat>()
                fstat(fileno(f), s.ptr)
                s.st_mode.toInt() and S_IFMT
            }
        if (st == S_IFDIR) throw IoException(IoException.Kind.Other, "$path is a directory")
        return readAllFrom(f)
    } finally {
        fclose(f)
    }
}

/** Everything from [f]'s position to its end. */
internal fun readAllFrom(f: CPointer<FILE>): ByteArray {
    val chunks = ArrayList<ByteArray>()
    memScoped {
        val buf = allocArray<ByteVar>(65536)
        while (true) {
            val n = fread(buf, 1u, 65536u, f).toInt()
            if (n <= 0) break
            chunks += buf.readBytes(n)
        }
    }
    // A read error must not pass for a short file.
    if (ferror(f) != 0) throw IoException(IoException.Kind.Other, "read failed: errno $errno")
    val total = chunks.sumOf { it.size }
    val out = ByteArray(total)
    var p = 0
    for (c in chunks) {
        c.copyInto(out, p)
        p += c.size
    }
    return out
}

fun writeString(
    path: String,
    text: String,
) = writeBytes(path, text.encodeToByteArray())

/** Create or truncate [path] with [b]. */
fun writeBytes(
    path: String,
    b: ByteArray,
) {
    val f = fopen(path, "wb") ?: throw IoException(IoException.Kind.Other, "$path: errno $errno")
    // A full disk shows as a short fwrite or as a failed flush in fclose; either leaves a truncated file.
    val wrote = b.isEmpty() || b.usePinned { fwrite(it.addressOf(0), 1u, b.size.convert(), f) }.toInt() == b.size
    val err = errno
    val closed = fclose(f) == 0
    val failure =
        when {
            !wrote -> "short write, errno $err"
            !closed -> "close failed, errno $errno"
            else -> null
        }
    if (failure != null) throw IoException(IoException.Kind.Other, "$path: $failure")
}

/** `OpenOptions::new().write(true).create_new(true)` then `write_all`: fails when [path] exists. */
fun createNewBytes(
    path: String,
    b: ByteArray,
) {
    val f = fopen(path, "wbx") ?: throw IoException(IoException.Kind.Other, "$path: errno $errno")
    // As in [writeBytes], a full disk can surface only in the flush fclose does; ignored, a truncated file passed as
    // written. The file is new and ours, so a failed one is removed rather than left to block the name.
    val wrote = b.isEmpty() || b.usePinned { fwrite(it.addressOf(0), 1u, b.size.convert(), f) }.toInt() == b.size
    val err = errno
    val closed = fclose(f) == 0
    val failure =
        when {
            !wrote -> "short write, errno $err"
            !closed -> "close failed, errno $errno"
            else -> null
        }
    if (failure != null) {
        unlink(path)
        throw IoException(IoException.Kind.Other, "$path: $failure")
    }
}

/** Rust `Path::is_file`: exists (following links) and is a regular file. */
fun isFile(p: String): Boolean =
    memScoped {
        val st = alloc<stat>()
        stat(p, st.ptr) == 0 && (st.st_mode.toInt() and S_IFMT) == S_IFREG
    }

fun removeFile(p: String) {
    if (unlink(p) != 0) throw IoException(if (errno == ENOENT) IoException.Kind.NotFound else IoException.Kind.Other, "$p: errno $errno")
}

/** `std::env::set_current_dir`. */
fun setCwd(p: String) {
    if (chdir(p) != 0) throw IoException(IoException.Kind.Other, "$p: errno $errno")
}

/**
 * `fs::create_dir_all`: [dir] and its missing parents (mode 0755 before the umask). An existing directory, or a
 * link to one, is fine. @throws IoException when a component cannot be made or is not a directory
 */
fun createDirAll(dir: String) {
    if (dir.isEmpty() || isDir(dir) || mkdir(dir, DIR_MODE.convert()) == 0) return
    var err = errno
    if (err == ENOENT) {
        parent(dir)?.let(::createDirAll)
        err = if (mkdir(dir, DIR_MODE.convert()) == 0) 0 else errno
    }
    // Another process may have made it in between; EEXIST alone would also accept a file in the way.
    if (err != 0 && !isDir(dir)) throw IoException(ioKind(err), "create dir $dir: errno $err")
}

private const val DIR_MODE = 0x1ed // 0o755

fun exists(path: String) = access(path, F_OK) == 0

/**
 * `rm -rf` without a shell: [path] and everything under it. A symlink is removed, never followed, so its target
 * survives; nothing at [path] is not an error, and an entry that vanishes meanwhile is skipped.
 * @throws IoException when an entry cannot be removed, or for `/`, `.` and `..`, which `rm` refuses too
 */
fun removeDirAll(path: String) {
    if (path.isEmpty()) return
    // A trailing slash would make the stat follow a symlink root into its target.
    val root = path.trimEnd('/')
    if (root.isEmpty() || root.substringAfterLast('/') in DOT_DIRS) throw IoException(IoException.Kind.InvalidInput, "refusing to remove $path")
    removeAt(rtok_cwd_fd(), root, root)
}

private val DOT_DIRS = setOf(".", "..")

/**
 * Removes [name] in the directory open at [dirFd]; [shown] names it in errors. Directories are entered through
 * descriptors opened with `O_NOFOLLOW`: one swapped for a symlink mid-walk is unlinked, not followed out of the
 * tree (the race behind CVE-2022-21658 in Rust's `remove_dir_all`).
 */
private fun removeAt(
    dirFd: Int,
    name: String,
    shown: String,
) {
    val type = rtok_type_at(dirFd, name)
    if (type < 0) return failUnlessGone("stat", shown, errno)
    var asDir = 0
    if (type == S_IFDIR) {
        val fd = rtok_open_dir_at(dirFd, name)
        if (fd >= 0) {
            removeContents(fd, shown)
            asDir = 1
        } else {
            val err = errno
            // ELOOP or ENOTDIR: replaced by a link or a file since the stat, so it goes as one below.
            if (err != ELOOP && err != ENOTDIR) return failUnlessGone("open dir", shown, err)
        }
    }
    if (rtok_unlink_at(dirFd, name, asDir) != 0) failUnlessGone("remove", shown, errno)
}

/** Throws for [err] unless it says the entry is gone already, as a concurrent removal leaves it. */
private fun failUnlessGone(
    op: String,
    path: String,
    err: Int,
) {
    if (err != ENOENT) throw IoException(ioKind(err), "$op $path: errno $err")
}

/** Removes every entry of the directory open at [fd], then closes it. */
private fun removeContents(
    fd: Int,
    shown: String,
) {
    val dir =
        fdopendir(fd) ?: run {
            val err = errno
            close(fd)
            throw IoException(ioKind(err), "read dir $shown: errno $err")
        }
    try {
        // Names first: entries unlinked while readdir runs may be skipped or repeated.
        val names = ArrayList<String>()
        while (true) {
            val e = readdir(dir) ?: break
            val n = e.pointed.d_name.toKString()
            if (n != "." && n != "..") names += n
        }
        for (n in names) removeAt(fd, n, "$shown/$n")
    } finally {
        closedir(dir)
    }
}

/** `$TMPDIR` without trailing slashes; `/tmp` when it is unset, empty, the root or not a directory. */
fun tempDir(): String =
    getenv("TMPDIR")
        ?.toKString()
        ?.trimEnd('/')
        ?.takeIf { it.isNotEmpty() && isDir(it) } ?: "/tmp"

/**
 * A new private directory under [tempDir] named `<prefix>XXXXXX` (mkdtemp(3): a random name, mode 0700). Files
 * made inside it cannot be pre-created or swapped for a symlink by another user. @throws IoException
 */
fun createTempDir(prefix: String): String =
    memScoped {
        val template = "${tempDir()}/${prefix}XXXXXX"
        mkdtemp(template.cstr.getPointer(this))?.toKString() ?: run {
            val err = errno
            throw IoException(ioKind(err), "mkdtemp $template: errno $err")
        }
    }

/** Runs [block] on the path of a new file [name] holding [bytes] inside a fresh [createTempDir]; both go afterwards. */
fun <T> withTempFile(
    prefix: String,
    name: String,
    bytes: ByteArray,
    block: (String) -> T,
): T {
    val dir = createTempDir(prefix)
    try {
        val path = join(dir, name)
        writeBytes(path, bytes)
        return block(path)
    } finally {
        runCatching { removeDirAll(dir) }
    }
}

fun pid(): Int = getpid()

/** Entry names of a directory (no `.`/`..`), unsorted like `std::fs::read_dir`; every failure reads as NotFound. */
fun listDir(path: String): List<String> = openDir(path) { IoException.Kind.NotFound }

/** `read_dir(p).into_iter().flatten()`: the entry names, or none when the directory cannot be read. */
fun listDirOrEmpty(path: String): List<String> = runCatching { listDir(path) }.getOrDefault(emptyList())

/** [listDir] whose failure carries the errno's kind (`io::Error::kind`), for walks that tell a denied read apart. */
fun readDir(path: String): List<String> = openDir(path, ::ioKind)

private fun openDir(
    path: String,
    kind: (Int) -> IoException.Kind,
): List<String> {
    val d = opendir(path) ?: throw IoException(kind(errno), "cannot read dir $path")
    val out = ArrayList<String>()
    try {
        while (true) {
            val e = readdir(d) ?: break
            val n = e.pointed.d_name.toKString()
            if (n != "." && n != "..") out += n
        }
    } finally {
        closedir(d)
    }
    return out
}

/** `io::Error::kind` of an errno. */
fun ioKind(err: Int): IoException.Kind =
    when (err) {
        ENOENT, ENOTDIR -> IoException.Kind.NotFound
        EACCES, EPERM -> IoException.Kind.PermissionDenied
        EINVAL -> IoException.Kind.InvalidInput
        else -> IoException.Kind.Other
    }

/** `$HOME`, as `std::env::home_dir` reads it first. */
fun homeDir(): String? =
    platform.posix
        .getenv("HOME")
        ?.toKString()
        ?.takeIf { it.isNotEmpty() }

/** A root no walk may cover: the filesystem root or the home directory (fs-kit `is_unwalkable_root`). */
fun isUnwalkableRoot(
    root: String,
    home: String?,
): Boolean {
    val r = canon(root)
    return parent(r) == null || (home != null && canon(home) == r)
}

/** fs-kit `same_path` on Unix: component-wise equality (`/a//b/` = `/a/b`), no disk access. */
fun samePath(
    a: String,
    b: String,
): Boolean = a == b || components(a) == components(b)

/** stat(2)-backed queries; null / false when the path does not exist. */
fun isDir(p: String): Boolean =
    memScoped {
        val st = alloc<stat>()
        stat(p, st.ptr) == 0 && (st.st_mode.toInt() and S_IFMT) == S_IFDIR
    }

fun fileLen(p: String): Long? =
    memScoped {
        val st = alloc<stat>()
        if (stat(p, st.ptr) == 0) st.st_size else null
    }

fun fileMode(p: String): Int? =
    memScoped {
        val st = alloc<stat>()
        if (stat(p, st.ptr) == 0) st.st_mode.toInt() and 0x1ff else null
    }

/** The stat field holding mtime differs per libc (`st_mtimespec` on Darwin, `st_mtim` on glibc). */
internal expect fun mtimeNanos(st: stat): Long

/** `(mtime in nanoseconds since the epoch, size)`, as Rust `metadata().modified()` / `len()` give them; null when missing. */
fun fileStat(p: String): Pair<Long, Long>? =
    memScoped {
        val st = alloc<stat>()
        if (stat(p, st.ptr) != 0) null else mtimeNanos(st) to st.st_size
    }

/** Write [text] to stderr unbuffered (stdout stays Kotlin's `print`). */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
fun eprint(text: String) {
    platform.posix.fputs(text, platform.posix.stderr)
    platform.posix.fflush(platform.posix.stderr)
}

/** Everything readable from [fd] until EOF (stdin = 0); a read interrupted by a signal is retried, not taken for EOF. */
fun readFd(fd: Int): ByteArray {
    val out = Bytes()
    val buf = ByteArray(65536)
    while (true) {
        val n = buf.usePinned { read(fd, it.addressOf(0), buf.size.convert()) }.toInt()
        when {
            n > 0 -> out.write(buf, n)
            n == 0 || errno != EINTR -> break
        }
    }
    return out.toByteArray()
}

/** Writes all of [bytes] to [fd] (stdout = 1), flushing stdio first so ordering holds; false on write failure. */
fun tryWriteFd(
    fd: Int,
    bytes: ByteArray,
): Boolean {
    fflush(null)
    var off = 0
    bytes.usePinned { p ->
        while (off < bytes.size) {
            val n = write(fd, p.addressOf(off), (bytes.size - off).convert()).toInt()
            when {
                n > 0 -> off += n
                n == 0 || !retryWrite(fd) -> return false
            }
        }
    }
    return true
}

/** Writes all of [bytes] to [fd] (stdout = 1), flushing stdio first so ordering holds. */
fun writeFd(
    fd: Int,
    bytes: ByteArray,
) {
    tryWriteFd(fd, bytes)
}

/**
 * Whether a failed write is worth another try: a signal interrupted it, or [fd] is non-blocking (a host can hand
 * over such a stdout) and has room again. Anything else drops the rest.
 */
private fun retryWrite(fd: Int): Boolean = errno == EINTR || ((errno == EAGAIN || errno == EWOULDBLOCK) && waitWritable(fd))

/** Blocks until [fd] takes more bytes; false when poll itself fails. */
private fun waitWritable(fd: Int): Boolean =
    memScoped {
        val p = alloc<pollfd>()
        p.fd = fd
        p.events = POLLOUT.convert()
        var r: Int
        do {
            r = poll(p.ptr, 1u, -1)
        } while (r < 0 && errno == EINTR)
        r >= 0
    }

/** At most [limit] bytes from the start of [path]; null when it cannot be opened or read (a directory, say). */
fun readPrefix(
    path: String,
    limit: Long,
): ByteArray? {
    val f = fopen(path, "rb") ?: return null
    try {
        val out = ArrayList<ByteArray>()
        var left = limit
        memScoped {
            val buf = allocArray<ByteVar>(65536)
            while (left > 0) {
                val n = fread(buf, 1u, minOf(left, 65536L).toULong(), f).toInt()
                if (n <= 0) break
                out += buf.readBytes(n)
                left -= n
            }
        }
        if (ferror(f) != 0) return null
        val all = ByteArray(out.sumOf { it.size })
        var p = 0
        for (c in out) {
            c.copyInto(all, p)
            p += c.size
        }
        return all
    } finally {
        fclose(f)
    }
}

/** Appends [text] to [path], creating it (Rust `OpenOptions::new().create(true).append(true)`). */
fun appendString(
    path: String,
    text: String,
) {
    val f = platform.posix.fopen(path, "a") ?: throw IoException(IoException.Kind.Other, "cannot open $path")
    val wrote = platform.posix.fputs(text, f) >= 0
    val err = errno
    val closed = platform.posix.fclose(f) == 0
    val failure =
        when {
            !wrote -> "append failed, errno $err"
            !closed -> "close failed, errno $errno"
            else -> null
        }
    if (failure != null) throw IoException(IoException.Kind.Other, "$path: $failure")
}

/** Reads at most [limit] bytes from file descriptor [fd] (Rust `Read::take(limit).read_to_end`). */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
fun readFdBounded(
    fd: Int,
    limit: Long,
): ByteArray {
    val out = Bytes()
    val buf = ByteArray(64 * 1024)
    var left = limit
    while (left > 0) {
        val want = minOf(buf.size.toLong(), left).toInt()
        val n = buf.usePinned { platform.posix.read(fd, it.addressOf(0), want.convert()) }.toInt()
        if (n < 0) {
            if (platform.posix.errno == platform.posix.EINTR) continue
            throw IoException(IoException.Kind.Other, "read errno ${platform.posix.errno}")
        }
        if (n == 0) break
        out.write(buf, n)
        left -= n
    }
    return out.toByteArray()
}

/** Last component, like Rust's `Path::file_name` (`None` for `..` and the root). */
fun fileName(path: String): String? = components(path).lastOrNull()?.takeIf { it != ".." && it != "/" && it != "." }

/** Rust's `Path::extension`: text after the last `.` of the file name, none for `.hidden` or `name.`-less names. */
fun extension(path: String): String? {
    val name = fileName(path) ?: return null
    val dot = name.lastIndexOf('.')
    return if (dot <= 0) null else name.substring(dot + 1)
}
