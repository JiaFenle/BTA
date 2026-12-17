package com.jiafenle.bta

import android.app.Application
import com.jiafenle.bta.data.FsAccess
import com.jiafenle.bta.data.SettingsStore
import com.jiafenle.bta.priv.PrivilegeManager
import com.jiafenle.bta.priv.ShizukuBridge

class BtaApp : Application() {

    lateinit var settings: SettingsStore
        private set
    lateinit var privilege: PrivilegeManager
        private set
    lateinit var fs: FsAccess
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = SettingsStore(this)
        privilege = PrivilegeManager(this)
        fs = FsAccess { privilege.shell() }
        ShizukuBridge.init()
    }

    companion object {
        lateinit var instance: BtaApp
            private set
    }
}
