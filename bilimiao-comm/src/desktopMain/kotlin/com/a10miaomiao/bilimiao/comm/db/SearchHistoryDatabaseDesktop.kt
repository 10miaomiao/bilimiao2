package com.a10miaomiao.bilimiao.comm.db

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import java.io.File

actual fun createSearchHistoryDatabase(): SearchHistoryDatabase {
    val dbFile = File(PlatformProviders.context.filesDirPath, "PreventKeyWord_db2")
    return Room.databaseBuilder<SearchHistoryDatabase>(
        name = dbFile.absolutePath,
    ).setDriver(BundledSQLiteDriver()).build()
}
