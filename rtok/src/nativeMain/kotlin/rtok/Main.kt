package rtok

import rtok.cli.run
import rtok.otel.i
import rtok.store.installStoreDatabaseDriver
import rtok.trace.Trace

/** Wires the adapters (including the platform SQLite driver) and the `config validate` rules check once, then runs the CLI. */
fun main(args: Array<String>) {
    installStoreDatabaseDriver()
    rtok.plugins.cmd.Rules
        .installValidateCheck()
    val code =
        Trace.span("rtok") {
            run(args).also { Trace.annotate(listOf(i("process.exit.code", it.toLong()))) }
        }
    Trace.flush()
    kotlin.system.exitProcess(code)
}
