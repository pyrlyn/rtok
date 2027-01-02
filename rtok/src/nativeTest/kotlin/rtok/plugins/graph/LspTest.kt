package rtok.plugins.graph

import rtok.sys.createDirAll
import rtok.sys.createTempDir
import rtok.sys.join
import rtok.sys.pid
import rtok.sys.removeDirAll
import rtok.sys.tempDir
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LspTest {
    @Test fun kindNameFollowsTheLspSymbolKindNumbers() {
        for ((k, n) in listOf(5L to "class", 6L to "method", 10L to "enum", 11L to "interface", 12L to "function", 13L to "variable", 23L to "struct", 99L to "symbol")) {
            assertEquals(n, LspWire.kindName(k), "SymbolKind $k")
        }
    }

    @Test fun dartPubspecRootPicksDartLanguageServer() {
        val dir = join(tempDir(), "rtok-lsp-dart-${pid()}")
        removeDirAll(dir)
        createDirAll(join(dir, "lib"))
        writeString(join(dir, "pubspec.yaml"), "name: dart_gate\n")
        val main = join(dir, "lib/main.dart")
        writeString(main, "void main() {}\n")
        assertEquals(LspServer("dart", listOf("language-server")), Lsp.pick(dir))
        val ws = Lsp.workspaceOf(main)
        assertTrue(rtok.sys.samePath(dir, ws), "expected=$dir actual=$ws")
        removeDirAll(dir)
    }

    @Test fun fileUriUsesForwardSlashes() {
        val dir = join(tempDir(), "rtok-uri-${pid()}")
        createDirAll(dir)
        val uri = LspWire.fileUri(dir)
        removeDirAll(dir)
        assertTrue(uri.startsWith("file://"), uri)
        assertFalse('\\' in uri, uri)
        assertTrue(LspWire.pathFromFileUri(uri).isNotEmpty())
    }

    @Test fun pathFromFileUriKeepsUnixRoot() = assertEquals("/tmp/a", LspWire.pathFromFileUri("file:///tmp/a"))

    @Test fun fileUriEncodesSpaces() {
        val encoded = LspWire.percentEncodePath("C:/Users/Ivan Tuhai/proj/a.rs")
        assertContains(encoded, "%20")
        assertFalse(' ' in encoded)
        assertTrue(encoded.startsWith("C:"), encoded)
        assertContains(LspWire.pathFromFileUri("file:///$encoded"), "Ivan Tuhai")
    }

    @Test fun pathFromFileUriDecodesPercent20() = assertEquals("/tmp/My Docs/a.rs", LspWire.pathFromFileUri("file:///tmp/My%20Docs/a.rs"))

    @Test fun fileUriEncodesHashAndQuestionInPath() {
        val encoded = LspWire.percentEncodePath("C:/tmp/a#b?.rs")
        assertContains(encoded, "%23")
        assertContains(encoded, "%3F")
        assertContains(LspWire.pathFromFileUri("file:///$encoded"), "a#b?.rs")
    }

    @Test fun miseShimIsNotAnInstalledServer() {
        assertTrue(Lsp.isMiseShim("/home/runner/.local/share/mise/shims/rust-analyzer"))
        assertFalse(Lsp.isMiseShim("/home/runner/.rustup/toolchains/stable/bin/rust-analyzer"))
    }

    @Test fun rustupProxyMatchesTheRustupBinarySize() {
        val dir = join(tempDir(), "rtok-ra-proxy-${pid()}")
        removeDirAll(dir)
        createDirAll(dir)
        val analyzer = join(dir, "rust-analyzer")
        writeString(join(dir, "rustup"), "proxy")
        writeString(analyzer, "proxy")
        assertTrue(Lsp.isRustupProxy(analyzer))
        writeString(analyzer, "a real rust-analyzer binary")
        assertFalse(Lsp.isRustupProxy(analyzer))
        removeDirAll(dir)
    }
}
