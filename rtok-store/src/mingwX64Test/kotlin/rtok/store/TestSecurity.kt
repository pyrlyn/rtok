@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.store

import rtok.sys.winfs.rtok_win_apply_sddl

internal actual fun loosenFileForTest(path: String) {
    val err = rtok_win_apply_sddl(path, "D:P(A;;FA;;;OW)(A;;FR;;;WD)")
    check(err == 0u) { "rtok_win_apply_sddl failed with Win32 error $err on $path" }
}
