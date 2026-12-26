package rtok.store

import db.*
import rtok.sys.removeDirAll
import kotlin.test.*

/** The store reaches SQLite only through `Db.driver`; a wrapping driver sees every connection the store opens. */
class DriverTest {
    @Test fun theStoreOpensConnectionsThroughTheConfiguredDriver() {
        val real = Db.driver
        val opened = ArrayList<String>()
        Db.driver =
            object : DbDriver {
                override fun open(path: String) = real.open(path).also { opened += path }

                override fun version() = real.version()
            }
        try {
            Store.openInMemory().use { assertEquals(0, it.countCalls()) }
        } finally {
            Db.driver = real
        }
        assertEquals(listOf(":memory:"), opened)
    }

    @Test fun thePlatformDriverReopensMigratedWalWithFtsIndex() {
        val path = tmpDir("sqlite-driver")
        try {
            Store.open("$path/rtok.db").use { store ->
                assertEquals("wal", store.conn { it.stringOf("PRAGMA journal_mode") })
                assertEquals(1L, store.conn { it.longOf("PRAGMA foreign_keys") })
                store.upsertNote("rtok", "decision", "Portable SQLite", "native driver persists searchable notes")
            }
            Store.open("$path/rtok.db").use { store ->
                assertEquals(0, store.migrate())
                assertEquals("Portable SQLite", store.searchNotes("searchable", 1u).single().title)
            }
        } finally {
            removeDirAll(path)
        }
    }
}
