// Port of src/proxy/noise.rs (T432): terminal noise out of tool results and user text blocks before the
// request goes upstream, through the store's cleaner. Pure and fail-open: an unparseable or already clean
// body is forwarded as it arrived, so the prompt cache keeps hitting.
package rtok.proxy

import rtok.modes.stripPleasantries
import rtok.plugin.sdk.*
import rtok.store.Sanitize
import rtok.store.SerdeJson

object Noise {
    fun strip(
        dialect: ToolResults,
        original: ByteArray,
    ): ByteArray {
        val body = SerdeJson.parse(original.decodeToString()) ?: return original
        val req = WireRequest(dialect, body)
        var changed = false
        // Paths are resolved against the current body, so each ref is cleaned in turn.
        for (r in req.toolResults()) {
            val (clean, noise) = Sanitize.strings(r.content, Sanitize::terminalNoise)
            val (out, polite) = Sanitize.strings(clean, ::stripPleasantries)
            if (noise || polite) {
                r.content = out
                changed = true
            }
        }
        // User text blocks keep their wording; only terminal escapes and invisible characters leave.
        for (r in req.liveBlobs()) {
            val (clean, noise) = Sanitize.strings(r.content, Sanitize::terminalNoise)
            if (noise) {
                r.content = clean
                changed = true
            }
        }
        return if (changed) SerdeJson.encode(req.body).encodeToByteArray() else original
    }
}
