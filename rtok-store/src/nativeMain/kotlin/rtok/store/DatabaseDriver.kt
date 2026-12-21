package rtok.store

import db.Db
import db.DbDriver

/** Installs the same SQLite adapter for all RTOK stores in this process. */
fun installStoreDatabaseDriver() = Db.installIfAbsent(platformStoreDatabaseDriver)

internal expect val platformStoreDatabaseDriver: DbDriver
