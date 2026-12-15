package com.a10miaomiao.bilimiao.comm.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import okio.Path.Companion.toPath

actual val appDataStore: DataStore<Preferences> by lazy {
    PreferenceDataStoreFactory.createWithPath(
        produceFile = { "${PlatformProviders.context.filesDirPath}/settings.preferences_pb".toPath() },
    )
}
