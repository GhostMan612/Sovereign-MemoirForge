// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import com.sovereign.memoirforge.voice.OrbState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

/**
 * M-09 leg (3) + m-16's all-states leg: the command-loop gate decision the
 * MemoirViewModel loop applies, pinned for every OrbState. The loop runs a
 * command (including an export) only when shouldRun() is true; otherwise it
 * emits busyHint(orb) — via onBusy(orb) — on _busyHints and performs no
 * write, so an export issued while the orb is SPEAKING is hinted, not
 * silently dropped and not written. Driving the loop itself still needs
 * Robolectric (AndroidViewModel needs an Application, and this repo has no
 * Robolectric); this pins the decision the loop applies, including the
 * delete-while-busy case from M-04.
 *
 * Merged from main's M-09 suite and P9's m-16 suite (add/add on rebase):
 * every test from both sides is kept.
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

    @Test fun busyHintIsNullIfAndOnlyIfIdle() {
        for (orb in OrbState.entries) {
            if (orb == OrbState.IDLE) assertNull(CommandGate.busyHint(orb))
            else assertEquals("Voice Orb is busy — tap Stop to interrupt", CommandGate.busyHint(orb))
        }
    }

    @Test fun shouldRunIsTrueIfAndOnlyIfIdle() {
        for (orb in OrbState.entries) {
            assertEquals(orb == OrbState.IDLE, CommandGate.shouldRun(orb))
        }
    }

    @Test fun onBusyMatchesBusyHintForEveryState() {
        for (orb in OrbState.entries) {
            assertEquals(CommandGate.busyHint(orb), CommandGate.onBusy(orb))
        }
    }

    @Test fun burstOfBusyCommandsStillYieldsAtLeastOneHint() = runTest {
        // The loop's flow shape: buffer-1, tryEmit. A replay-0 SharedFlow
        // drops tryEmit while nobody is collecting, so the collector — the
        // UI in production — must be attached before the burst; calling
        // first() on the bare flow would hang instead of proving anything
        // about the gate (runTest then times out with
        // UncompletedCoroutinesError).
        val hints = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val received = mutableListOf<String>()
        backgroundScope.launch { hints.collect { received += it } }
        runCurrent()
        repeat(5) { CommandGate.onBusy(OrbState.SPEAKING)?.let { hints.tryEmit(it) } }
        runCurrent()
        assertEquals("Voice Orb is busy — tap Stop to interrupt", received.first())
    }

    @Test fun deleteWhileOrbBusySurfacesTheHintInsteadOfDroppingSilently() = runTest {
        // Drives the exact decision the ViewModel command loop makes for a
        // delete issued while the orb is busy: the command does not run, and
        // the hint reaches the flow.
        val hints = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val received = mutableListOf<String>()
        backgroundScope.launch { hints.collect { received += it } }
        runCurrent()
        var ran = false
        val orb = OrbState.SPEAKING
        if (CommandGate.shouldRun(orb)) {
            ran = true
        } else {
            CommandGate.onBusy(orb)?.let { hints.tryEmit(it) }
        }
        runCurrent()
        assertFalse(ran)
        assertEquals("Voice Orb is busy — tap Stop to interrupt", received.first())
    }
}
