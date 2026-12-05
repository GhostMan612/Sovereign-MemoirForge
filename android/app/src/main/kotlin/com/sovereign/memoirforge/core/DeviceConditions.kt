// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.core

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.StatFs

fun interface DeviceConditions {
    fun capabilities(): DeviceCapabilities
}

class AndroidDeviceConditions(context: Context) : DeviceConditions {
    private val application = context.applicationContext

    override fun capabilities(): DeviceCapabilities {
        val memory = ActivityManager.MemoryInfo()
        application.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        val storage = StatFs(application.filesDir.absolutePath)
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            application.getSystemService(PowerManager::class.java).currentThermalStatus
        } else {
            // No PowerManager thermal API before Android Q; 0 (THERMAL_STATUS_NONE/unknown) is reported.
            0
        }
        return DeviceCapabilities(memory.totalMem, storage.availableBytes, thermal)
    }
}
