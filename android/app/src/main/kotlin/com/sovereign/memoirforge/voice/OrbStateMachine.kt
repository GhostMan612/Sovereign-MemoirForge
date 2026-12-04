// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class OrbStateMachine {
    private val _state = MutableStateFlow(OrbState.IDLE)
    val state = _state.asStateFlow()

    @Synchronized
    fun transition(next: OrbState) {
        require(next in allowed.getValue(_state.value)) { "Invalid orb transition: ${_state.value} -> $next" }
        _state.value = next
    }

    @Synchronized
    fun cancel() { _state.value = OrbState.IDLE }

    @Synchronized
    fun bargeIn() {
        check(_state.value == OrbState.SPEAKING)
        _state.value = OrbState.LISTENING
    }

    companion object {
        val allowed = mapOf(
            OrbState.IDLE to setOf(OrbState.LISTENING),
            OrbState.LISTENING to setOf(OrbState.EVALUATING),
            OrbState.EVALUATING to setOf(OrbState.LISTENING, OrbState.SPEAKING),
            OrbState.SPEAKING to setOf(OrbState.LISTENING, OrbState.DISTILL, OrbState.IDLE),
            OrbState.DISTILL to setOf(OrbState.IDLE)
        )
    }
}
