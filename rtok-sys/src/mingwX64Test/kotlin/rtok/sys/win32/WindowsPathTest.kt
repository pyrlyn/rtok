@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys.win32

import kotlinx.cinterop.*
import platform.windows.*
import kotlin.test.*

private const val TEST_PAYLOAD_BYTES = 3
private const val TEST_TEMP_CAPACITY = 512
private const val SYMLINK_ALLOW_UNPRIVILEGED = 2u

class WindowsPathTest {
    @Test
    fun unicodeMetadataCanonicalizationAndSymlinkBoundary() {
        val temp =
            memScoped {
                val buf = allocArray<UShortVar>(TEST_TEMP_CAPACITY)
                val count = GetTempPathW(TEST_TEMP_CAPACITY.toUInt(), buf)
                assertTrue(count in 1u until TEST_TEMP_CAPACITY.toUInt())
                buf.toKStringFromUtf16().trimEnd('\\')
            }
        val path = "$temp\\rtok-winpath-${GetCurrentProcessId()}-проба"
        assertTrue(CreateDirectoryW(path, null) != 0 || GetLastError() == ERROR_ALREADY_EXISTS.toUInt())
        try {
            val file = "$path\\файл.txt"
            val handle = CreateFileW(file, GENERIC_WRITE.toUInt(), 0u, null, CREATE_ALWAYS.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt(), null)
            assertNotEquals(INVALID_HANDLE_VALUE, handle)
            try {
                val data = byteArrayOf(1, 2, TEST_PAYLOAD_BYTES.toByte())
                memScoped {
                    val written = alloc<DWORDVar>()
                    data.usePinned { pinned ->
                        assertTrue(WriteFile(handle, pinned.addressOf(0), TEST_PAYLOAD_BYTES.toUInt(), written.ptr, null) != 0)
                    }
                    assertEquals(TEST_PAYLOAD_BYTES.toUInt(), written.value)
                }
            } finally {
                CloseHandle(handle)
            }
            try {
                val info = assertNotNull(windowsPathInfo(file))
                assertEquals(TEST_PAYLOAD_BYTES.toLong(), info.size)
                assertFalse(info.directory)
                assertTrue(info.modifiedEpochNanos > 0)
                assertTrue(assertNotNull(windowsCanonicalPath(file)).endsWith("файл.txt"))
                val link = "$path\\link.txt"
                val linked = CreateSymbolicLinkW(link, file, SYMLINK_ALLOW_UNPRIVILEGED)
                assertTrue(linked.toInt() != 0, "CreateSymbolicLinkW: ${GetLastError()}")
                try {
                    assertTrue(assertNotNull(windowsPathInfo(link)).reparsePoint)
                    assertFalse(assertNotNull(windowsPathInfo(link, followReparse = true)).reparsePoint)
                    assertEquals(TEST_PAYLOAD_BYTES.toLong(), assertNotNull(windowsPathInfo(link, followReparse = true)).size)
                    assertTrue(assertNotNull(windowsCanonicalPath(link)).endsWith("файл.txt"))
                } finally {
                    DeleteFileW(link)
                }
                assertNull(windowsPathInfo("$path\\missing"))
                assertNull(windowsCanonicalPath("$path\\missing"))
            } finally {
                DeleteFileW(file)
            }
        } finally {
            RemoveDirectoryW(path)
        }
    }
}
