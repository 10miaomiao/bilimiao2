package com.a10miaomiao.bilimiao.comm.db

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import com.a10miaomiao.bilimiao.comm.db.dao.FilterTagDao
import com.a10miaomiao.bilimiao.comm.db.dao.FilterUpperDao
import com.a10miaomiao.bilimiao.comm.db.dao.FilterWordDao
import com.a10miaomiao.bilimiao.comm.db.entity.FilterTagEntity
import com.a10miaomiao.bilimiao.comm.db.entity.FilterUpperEntity
import com.a10miaomiao.bilimiao.comm.db.entity.FilterWordEntity

@Database(
    entities = [
        FilterTagEntity::class,
        FilterUpperEntity::class,
        FilterWordEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@ConstructedBy(FilterDatabaseConstructor::class)
abstract class FilterDatabase : RoomDatabase() {
    abstract fun filterTagDao(): FilterTagDao
    abstract fun filterUpperDao(): FilterUpperDao
    abstract fun filterWordDao(): FilterWordDao
}

// Room KSP 会为各平台自动生成对应的 actual 实现
@Suppress("KotlinNoActualForExpect")
expect object FilterDatabaseConstructor : RoomDatabaseConstructor<FilterDatabase> {
    override fun initialize(): FilterDatabase
}

expect fun createFilterDatabase(): FilterDatabase
