package com.a10miaomiao.bilimiao.comm.db

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

actual fun createFilterDatabase(): FilterDatabase {
    val dbPath = "${PlatformProviders.context.filesDirPath}/filter_db"
    return Room.databaseBuilder<FilterDatabase>(
        name = dbPath,
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
