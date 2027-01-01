package com.graphos.app.data

import android.content.Context
import com.graphos.app.runtime.RuntimeManager
import com.graphos.app.storage.StorageManager

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val settingsStore = SettingsStore(appContext)
    val runtimeManager = RuntimeManager(appContext)
    val storageManager = StorageManager(appContext)
}
