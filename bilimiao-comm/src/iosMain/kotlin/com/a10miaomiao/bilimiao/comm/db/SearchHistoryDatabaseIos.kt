package com.a10miaomiao.bilimiao.comm.db

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

actual fun createSearchHistoryDatabase(): SearchHistoryDatabase {
    val dbPath = "${PlatformProviders.context.filesDirPath}/PreventKeyWord_db2"
    return Room.databaseBuilder<SearchHistoryDatabase>(
        name = dbPath,
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
