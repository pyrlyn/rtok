package rtok.cli

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import rtok.sys.createDirAll
import rtok.sys.readToString
import rtok.sys.writeString

/** A config whose Windsurf app is a folder in [home] and whose MCP file lives there too. */
private fun windsurfHome(home: String): String {
    val h = home.replace('\\', '/')
    createDirAll("$home/Windsurf.app")
    writeString(
        "$home/config.toml",
        "[setup]\nbackup = false\n[setup.paths]\nwindsurf = \"$h/Windsurf.app\"\n[setup.windsurf]\nconfig_path = \"$h/mcp_config.json\"\n",
    )
    return "$home/mcp_config.json"
}

class AgentsCliSpec :
    FunSpec({
        tags(Cli)
        test("install, info and uninstall write and read Windsurf's MCP entry") {
            withHome("agents-install") { home ->
                val file = windsurfHome(home)
                val dry = cli("agents", "install", "windsurf", "--dry-run", "--no-restart")
                dry.code shouldBe 0
                dry.out shouldContain "Desktop: Windsurf — dry run, nothing written"
                val ran = cli("agents", "install", "windsurf", "--no-restart")
                ran.code shouldBe 0
                ran.out shouldContain "Desktop: Windsurf\n"
                readToString(file) shouldContain "\"rtok\""
                cli("agents", "install", "windsurf", "--no-restart").out shouldContain "Desktop: Windsurf — already installed"
                val info = cli("agents", "info", "windsurf")
                info.out shouldContain "  app     $home/Windsurf.app"
                info.out shouldContain "✓ mcp"
                val json = cli("agents", "info", "windsurf", "--json")
                json.code shouldBe 0
                json.out shouldContain "\"host\": \"windsurf\""
                json.out shouldContain "\"present\": true"
                json.out shouldContain "\"entry\": \"present\""
                cli("agents", "list", "--json").out shouldContain "\"kind\": \"desktop\""
                cli("agents", "update", "--no-restart").out shouldContain "Desktop: Windsurf — already current"
                cli("agents", "remove", "windsurf", "--no-restart").code shouldBe 0
                readToString(file) shouldNotContain "\"rtok\""
            }
        }
        test("unknown hosts, --stat without --dry-run and a bad --source are refused") {
            withHome("agents-refuse") { home ->
                windsurfHome(home)
                cli("agents", "install", "nope").also {
                    it.code shouldBe 1
                    it.err shouldContain "unknown host: nope"
                }
                cli("agents", "install", "windsurf", "--stat").err shouldContain "--stat requires --dry-run"
                cli("agents", "update", "--source", "ftp").err shouldContain "--source: expected one of github, local, marketplace"
                cli("agents", "info", "nope").err shouldContain "unknown host: nope"
            }
        }
        test("list prints a block per host app") {
            withHome("agents-list") { home ->
                windsurfHome(home)
                val out = cli("agents", "list").out
                out shouldContain "Desktop: Windsurf\n"
                out shouldContain "CLI: Codex"
                out shouldContain "  plugins\n"
            }
        }
        test("outdated and update --check report no plugins; an unknown host is refused") {
            withHome("agents-outdated") { home ->
                writeString("$home/config.toml", "[setup]\nbackup = false\n")
                cli("agents", "outdated").also {
                    it.code shouldBe 0
                    it.out shouldBe "no rtok plugins installed\n"
                }
                cli("agents", "update", "--check").out shouldBe "no rtok plugins installed\n"
                cli("agents", "outdated", "--json", "--exit-code").also {
                    it.code shouldBe 0
                    it.out shouldContain "\"outdated\":[],\"installed\":0}"
                }
                cli("agents", "outdated", "nope").err shouldContain "unknown host: nope"
            }
        }
        test("sessions on an empty store: nothing is running, an empty JSON list") {
            withHome("agents-sessions") { home ->
                writeString("$home/config.toml", "[core]\ndb_path = \"${home.replace('\\', '/')}/rtok.db\"\n")
                cli("agents", "sessions").also {
                    it.code shouldBe 0
                    it.out shouldContain "nothing is running\n"
                }
                cli("agents", "sessions", "--all").out shouldContain "no sessions\n"
                cli("agents", "sessions", "--json").out shouldBe "[]\n"
            }
        }
        test("usage on an empty store, its JSON, and refused flags") {
            withHome("agents-usage") {
                cli("agents", "usage", "--source", "rtok", "--tz", "UTC").out shouldBe "rtok agents usage: through rtok, no usage recorded (UTC)\n"
                cli("agents", "usage", "--source", "rtok", "--tz", "UTC", "--json").out shouldContain "\"source\": \"rtok\""
                cli("agents", "usage", "--daily", "--monthly").code shouldBe 2
                cli("agents", "usage", "--source", "rtok", "--tz", "Mars/Base").also {
                    it.code shouldBe 1
                    it.err shouldContain "agents.usage.tz `Mars/Base`"
                }
            }
        }
        test("whoami, inbox and status outside an agent session; send without a recipient") {
            withHome("agents-messages") { home ->
                writeString("$home/config.toml", "[core]\ndb_path = \"${home.replace('\\', '/')}/rtok.db\"\n")
                cli("agents", "whoami").err shouldContain "not inside an agent session"
                cli("agents", "inbox").err shouldContain "not inside an agent session; pass an agent id"
                cli("agents", "send", "abcd").err shouldContain "usage: rtok agents send"
                cli("agents", "show", "abcd").err shouldContain "no agent id starts with \"abcd\""
            }
        }
    })
