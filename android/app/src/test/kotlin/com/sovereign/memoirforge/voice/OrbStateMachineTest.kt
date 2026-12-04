// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class OrbTransitionTest(private val from: OrbState, private val to: OrbState) {
    @Test fun transitionMatchesSequentialContract() {
        val machine = OrbStateMachine()
        when (from) {
            OrbState.IDLE -> Unit
            OrbState.LISTENING -> machine.transition(OrbState.LISTENING)
            OrbState.EVALUATING -> {
                machine.transition(OrbState.LISTENING)
                machine.transition(OrbState.EVALUATING)
            }
            OrbState.SPEAKING -> {
                machine.transition(OrbState.LISTENING)
                machine.transition(OrbState.EVALUATING)
                machine.transition(from)
            }
            OrbState.DISTILL -> {
                machine.transition(OrbState.LISTENING)
                machine.transition(OrbState.EVALUATING)
                machine.transition(OrbState.SPEAKING)
                machine.transition(OrbState.DISTILL)
            }
        }
        val permitted = when (from) {
            OrbState.IDLE -> setOf(OrbState.LISTENING)
            OrbState.LISTENING -> setOf(OrbState.EVALUATING)
            OrbState.EVALUATING -> setOf(OrbState.LISTENING, OrbState.SPEAKING)
            OrbState.SPEAKING -> setOf(OrbState.LISTENING, OrbState.DISTILL, OrbState.IDLE)
            OrbState.DISTILL -> setOf(OrbState.IDLE)
        }
        if (to in permitted) {
            machine.transition(to)
            assertEquals(to, machine.state.value)
        } else {
            assertThrows(IllegalArgumentException::class.java) { machine.transition(to) }
            assertEquals(from, machine.state.value)
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0} -> {1}")
        fun cases(): List<Array<OrbState>> = OrbState.entries.flatMap { from -> OrbState.entries.map { arrayOf(from, it) } }
    }
}

class OrbStateMachineTest {
    @Test fun fullCaptureEvaluateSpeakDistillCycleReturnsToIdle() {
        val machine = OrbStateMachine()
        listOf(OrbState.LISTENING, OrbState.EVALUATING, OrbState.SPEAKING, OrbState.DISTILL, OrbState.IDLE)
            .forEach { machine.transition(it) }
        assertEquals(OrbState.IDLE, machine.state.value)
    }

    @Test fun bargeInOnlyRunsWhileSpeaking() {
        val machine = OrbStateMachine()
        assertThrows(IllegalStateException::class.java) { machine.bargeIn() }
        machine.transition(OrbState.LISTENING)
        machine.transition(OrbState.EVALUATING)
        machine.transition(OrbState.SPEAKING)
        machine.bargeIn()
        assertEquals(OrbState.LISTENING, machine.state.value)
    }

    @Test fun cancellationIsExplicitAndReturnsToIdle() {
        val machine = OrbStateMachine()
        machine.transition(OrbState.LISTENING)
        machine.transition(OrbState.EVALUATING)
        machine.cancel()
        assertEquals(OrbState.IDLE, machine.state.value)
    }
}
