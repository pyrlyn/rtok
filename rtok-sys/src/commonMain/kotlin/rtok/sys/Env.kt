package rtok.sys

/** Process environment and identity queries shared by all native targets. */
expect fun homeDir(): String?

expect fun tempDir(): String

expect fun pid(): Int

expect fun env(name: String): String?

expect fun setEnv(
    name: String,
    value: String,
)

expect fun unsetEnv(name: String)
