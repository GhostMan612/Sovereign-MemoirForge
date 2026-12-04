// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.core

enum class HardwareTier(
    val maxModelBytes: Long,
    val contextTokens: Int,
    val cpuThreads: Int,
    val allowConcurrentSttAndLlm: Boolean
) {
    TIER_4GB_COMPACT(
        maxModelBytes = 1_100_000_000L,
        contextTokens = 2048,
        cpuThreads = 2,
        allowConcurrentSttAndLlm = false
    ),
    TIER_8GB_STANDARD(
        maxModelBytes = 2_400_000_000L,
        contextTokens = 4096,
        cpuThreads = 4,
        allowConcurrentSttAndLlm = true
    )
}

data class DeviceCapabilities(
    val totalRamBytes: Long,
    val freeStorageBytes: Long,
    val thermalStatus: Int
)

object HardwareGate {
    private const val SIX_GB_BYTES = 6_000_000_000L
    private const val THERMAL_STATUS_SEVERE = 3

    fun resolveTier(capabilities: DeviceCapabilities): HardwareTier {
        return if (capabilities.totalRamBytes < SIX_GB_BYTES) {
            HardwareTier.TIER_4GB_COMPACT
        } else {
            HardwareTier.TIER_8GB_STANDARD
        }
    }

    fun canLoadModel(capabilities: DeviceCapabilities, modelSizeBytes: Long): Boolean {
        val tier = resolveTier(capabilities)
        if (modelSizeBytes <= 0) return false
        if (capabilities.thermalStatus >= THERMAL_STATUS_SEVERE) return false
        if (modelSizeBytes > tier.maxModelBytes) return false
        return capabilities.freeStorageBytes >= modelSizeBytes + 512_000_000L
    }
}
