// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.core

import android.content.ComponentCallbacks2
import org.junit.Assert.*
import org.junit.Test

class HardwareGateTest {
    private val compact = DeviceCapabilities(4_000_000_000L, 4_000_000_000L, 0)

    @Test fun motoGBaselineUsesCompactSequentialBudget() {
        val tier = HardwareGate.resolveTier(compact)
        assertEquals(HardwareTier.TIER_4GB_COMPACT, tier)
        assertEquals(2048, tier.contextTokens)
        assertEquals(2, tier.cpuThreads)
        assertEquals(1_100_000_000L, tier.maxModelBytes)
    }

    @Test fun memoryPressurePolicyCancelsAndUnloadsOnlyAtActionableLevels() {
        assertFalse(MemoryPressurePolicy.shouldCancelInference(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        assertFalse(MemoryPressurePolicy.shouldUnloadEngine(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        assertTrue(MemoryPressurePolicy.shouldCancelInference(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertTrue(MemoryPressurePolicy.shouldUnloadEngine(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertTrue(MemoryPressurePolicy.shouldCancelInference(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        assertTrue(MemoryPressurePolicy.shouldUnloadEngine(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        assertTrue(MemoryPressurePolicy.shouldCancelInference(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertFalse(MemoryPressurePolicy.shouldUnloadEngine(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertTrue(MemoryPressurePolicy.shouldCancelInference(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
        assertTrue(MemoryPressurePolicy.shouldUnloadEngine(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
    }

    @Test fun heatStorageAndModelCeilingsAreEnforced() {
        assertTrue(HardwareGate.canLoadModel(compact, 1_100_000_000L))
        assertFalse(HardwareGate.canLoadModel(compact, 1_100_000_001L))
        assertFalse(HardwareGate.canLoadModel(compact, 0))
        assertFalse(HardwareGate.canLoadModel(compact, -1))
        assertFalse(HardwareGate.canLoadModel(compact.copy(thermalStatus = 3), 1_000_000_000L))
        assertFalse(HardwareGate.canLoadModel(compact.copy(thermalStatus = 4), 1_000_000_000L))
        assertFalse(HardwareGate.canLoadModel(compact.copy(freeStorageBytes = 1_100_000_000L), 1_000_000_000L))
    }

    @Test fun largerTierDoesNotChangeCompactDefaults() {
        assertEquals(HardwareTier.TIER_8GB_STANDARD,
            HardwareGate.resolveTier(compact.copy(totalRamBytes = 8_000_000_000L)))
        assertEquals(HardwareTier.TIER_4GB_COMPACT, HardwareGate.resolveTier(compact))
    }
}
