// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import com.sovereign.memoirforge.voice.OrbState
import org.junit.Assert.*
import org.junit.Test

/**
 * M-09 leg (3) + m-16's all-states leg: the command-loop gate decision the
 * MemoirViewModel loop applies, pinned for every OrbState. The loop runs a
 * command (including an export) only when shouldRun() is true; otherwise it
 * emits busyHint(orb) on _busyHints and performs no write — so an export
 * issued while the orb is SPEAKING is hinted, not silently dropped and not
 * written. Driving the loop itself still needs Robolectric (AndroidViewModel
 * needs an Application, and this repo has no Robolectric); this pins the
 * decision the loop applies.
 */
class CommandGateTest {
    @Test fun gateRunsOnlyWhenIdle() {
        assertTrue(CommandGate.shouldRun(OrbState.IDLE))
        OrbState.entries.filter { it != OrbState.IDLE }.forEach { orb ->
            assertFalse("Export must not run while the orb is $orb", CommandGate.shouldRun(orb))
        }
    }

    @Test fun busyHintIsNullOnlyWhenIdle() {
        assertNull(CommandGate.busyHint(OrbState.IDLE))
        OrbState.entries.filter { it != OrbState.IDLE }.forEach { orb ->
            assertEquals("Voice Orb is busy — tap Stop to interrupt", CommandGate.busyHint(orb))
        }
    }
}
