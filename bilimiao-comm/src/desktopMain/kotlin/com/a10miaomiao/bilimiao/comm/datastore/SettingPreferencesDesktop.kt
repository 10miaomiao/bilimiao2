package com.a10miaomiao.bilimiao.comm.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import okio.Path.Companion.toOkioPath
import java.io.File

actual val appDataStore: DataStore<Preferences> by lazy {
    val dir = File(PlatformProviders.context.filesDirPath)
    PreferenceDataStoreFactory.createWithPath(
        produceFile = { dir.resolve("settings.preferences_pb").toOkioPath() }
    )
}
