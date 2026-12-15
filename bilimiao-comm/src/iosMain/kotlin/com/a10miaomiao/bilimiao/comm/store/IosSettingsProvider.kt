package com.a10miaomiao.bilimiao.comm.store

import platform.Foundation.NSUserDefaults

class IosSettingsProvider : SettingsProvider {
    private val defaults: NSUserDefaults
        get() = NSUserDefaults.standardUserDefaults

    override fun getString(key: String, defaultValue: String): String {
        return defaults.stringForKey(key) ?: defaultValue
    }

    override fun getInt(key: String, defaultValue: Int): Int {
        return if (defaults.objectForKey(key) != null) {
            defaults.integerForKey(key).toInt()
        } else {
            defaultValue
        }
    }

    override fun edit(): SettingsEditor = object : SettingsEditor {
        private val pendingStrings = mutableMapOf<String, String>()
        private val pendingInts = mutableMapOf<String, Int>()

        override fun putString(key: String, value: String): SettingsEditor {
            pendingStrings[key] = value
            return this
        }

        override fun putInt(key: String, value: Int): SettingsEditor {
            pendingInts[key] = value
            return this
        }

        override fun apply() {
            pendingStrings.forEach { (k, v) -> defaults.setObject(v, forKey = k) }
            pendingInts.forEach { (k, v) -> defaults.setInteger(v.toLong(), forKey = k) }
            defaults.synchronize()
        }
    }
}
