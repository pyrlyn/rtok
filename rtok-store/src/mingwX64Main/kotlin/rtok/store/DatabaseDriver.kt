package rtok.store

import db.DbDriver
import db.native.NativeDbDriver

internal actual val platformStoreDatabaseDriver: DbDriver = NativeDbDriver
