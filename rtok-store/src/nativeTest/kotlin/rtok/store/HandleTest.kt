package rtok.store

import db.*
import rtok.sys.*
import kotlin.test.*

class HandleTest {
    @Test fun freshStoreIsOwnerOnly() {
        val base = tmpDir("private-store")
        val db = join(join(base, "home"), "rtok.db")
        Store.open(db).close()
        val priv = isOwnerOnly(join(base, "home")) to isOwnerOnly(db)
        removeDirAll(base)
        assertEquals(true to true, priv)
    }

    @Test fun existingReadableDbIsTightened() {
        val base = tmpDir("private-existing")
        val db = join(base, "rtok.db")
        Store.open(db).close()
        loosenFileForTest(db)
        assertFalse(isOwnerOnly(db), "test fixture must loosen permissions before reopening")
        Store.open(db).close()
        val priv = isOwnerOnly(db)
        removeDirAll(base)
        assertTrue(priv)
    }

    @Test fun archiveFilesAreOwnerOnly() {
        val base = tmpDir("private-archive")
        val archiveDir = join(base, "archive")
        val (p, created) = writeArchiveFile(archiveDir, "abc", "x".encodeToByteArray())
        assertTrue(created)
        assertTrue(isOwnerOnly(p))
        assertTrue(isOwnerOnly(archiveDir))
        assertFalse(writeArchiveFile(archiveDir, "abc", "x".encodeToByteArray()).second)
        removeDirAll(base)
    }

    @Test fun migrationsUseDieselVersionsAndAreIdempotent() {
        val base = tmpDir("migrate")
        val db = "$base/rtok.db"
        Store.open(db).use { s ->
            val versions = s.conn { it.query("SELECT version FROM __diesel_schema_migrations ORDER BY version") { r -> r.string(0) } }
            assertEquals(EMBEDDED_MIGRATIONS.size, versions.size)
            assertEquals("0001", versions.first())
            assertTrue(versions.all { Regex("\\d{4}").matches(it) })
            assertEquals(0, s.migrate())
        }
        removeDirAll(base)
    }

    @Test fun legacyBookkeepingIsBridged() {
        val s = Store.openInMemory()
        s.conn { Migrations.revertToLegacyBookkeeping(it) }
        assertEquals(0, s.migrate(), "every legacy name maps to an applied version")
        assertEquals(EMBEDDED_MIGRATIONS.size.toLong(), s.conn { it.longOf("SELECT count(*) FROM __diesel_schema_migrations") })
    }

    @Test fun anOldStoreMigratesForward() {
        val db = Db.open(":memory:")
        db.exec("PRAGMA foreign_keys = ON")
        Migrations.runBefore(db, "0015")
        assertEquals(14L, db.longOf("SELECT count(*) FROM __diesel_schema_migrations"))
        assertTrue(Migrations.hasPending(db))
        assertEquals(EMBEDDED_MIGRATIONS.size - 14, Migrations.runPending(db))
        assertFalse(Migrations.hasPending(db))
        db.close()
    }

    @Test fun kvPrefixIsLiteralAndOrdered() {
        val dir = tmpDir("t419-kv-prefix")
        Store.open("$dir/rtok.db").use { s ->
            listOf("plugin:a_b:2" to "two", "plugin:a_b:1" to "one", "plugin:axb:1" to "other", "plugin:a%b:1" to "pct", "plugin:A_B:1" to "upper", "other" to "x").forEach { (k, v) -> s.kvSet(k, v) }
            assertEquals(listOf("plugin:a_b:1" to "one", "plugin:a_b:2" to "two"), s.kvPrefix("plugin:a_b:"))
            assertEquals(1, s.kvPrefix("plugin:a%b:").size)
            assertTrue(s.kvPrefix("nothing:").isEmpty())
            s.kvSet("other", "y")
            assertEquals("y", s.kvGet("other"))
            s.kvDelete("other")
            assertNull(s.kvGet("other"))
        }
        removeDirAll(dir)
    }

    /** A file without auto-vacuum, as SQLite builds with the stock default (0) created it. The bundled SQLite defaults to 1, so it is spelled out. */
    private fun preT352(db: String) {
        Db.open(db).use { it.exec("PRAGMA auto_vacuum = NONE; CREATE TABLE t (x INTEGER)") }
    }

    @Test fun anExistingStoreConvertsOnce() {
        val dir = tmpDir("t352-convert")
        val db = "$dir/old.db"
        preT352(db)
        Store.open(db).use { s ->
            assertEquals(0, s.autoVacuumMode())
            assertTrue(s.convertToIncrementalVacuum())
            assertEquals(2, s.autoVacuumMode())
            assertFalse(s.convertToIncrementalVacuum())
        }
        removeDirAll(dir)
    }

    @Test fun housekeepingConvertsAPreT352Store() {
        val dir = tmpDir("t352-housekeeping")
        val db = "$dir/rtok.db"
        preT352(db)
        assertEquals(0, Store.open(db).use { it.autoVacuumMode() })
        assertEquals(emptyList(), Store.housekeeping(RetentionJob(db, 30u, 3u)))
        assertEquals(2, Store.open(db).use { it.autoVacuumMode() })
        removeDirAll(dir)
    }

    @Test fun retentionScoreAndRankBlend() {
        assertEquals(1.0, retentionScore(true, 0, 1000.0, null))
        assertTrue(retentionScore(false, 0, 0.0, null) - 0.5 < 1e-9)
        assertTrue(rankBlend(0, 1.0) > rankBlend(1, 1.0))
        assertEquals("\"a\" \"b\"\"c\"", ftsPhraseQuery(" a  b\"c "))
        assertNull(ftsPhraseQuery("  "))
    }
}
