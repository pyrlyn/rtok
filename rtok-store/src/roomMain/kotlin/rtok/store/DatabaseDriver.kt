package rtok.store

import db.DbDriver
import db.room.RoomDbDriver

internal actual val platformStoreDatabaseDriver: DbDriver = RoomDbDriver
