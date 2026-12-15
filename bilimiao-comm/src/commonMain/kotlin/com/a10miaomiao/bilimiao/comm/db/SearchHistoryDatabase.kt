package com.a10miaomiao.bilimiao.comm.db

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import com.a10miaomiao.bilimiao.comm.db.dao.SearchHistoryDao
import com.a10miaomiao.bilimiao.comm.db.entity.SearchHistoryEntity

@Database(
    entities = [SearchHistoryEntity::class],
    version = 1,
    exportSchema = false,
)
@ConstructedBy(SearchHistoryDatabaseConstructor::class)
abstract class SearchHistoryDatabase : RoomDatabase() {
    abstract fun searchHistoryDao(): SearchHistoryDao
}

// Room KSP 会为各平台自动生成对应的 actual 实现
@Suppress("KotlinNoActualForExpect")
expect object SearchHistoryDatabaseConstructor : RoomDatabaseConstructor<SearchHistoryDatabase> {
    override fun initialize(): SearchHistoryDatabase
}

expect fun createSearchHistoryDatabase(): SearchHistoryDatabase
