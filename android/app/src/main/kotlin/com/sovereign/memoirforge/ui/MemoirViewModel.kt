// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sovereign.memoirforge.MemoirApplication
import com.sovereign.memoirforge.core.MemoirStudio
import com.sovereign.memoirforge.core.StudioState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MemoirViewModel(application: Application) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(StudioState())
    val state = _state.asStateFlow()
    private data class Command(val onSuccess: () -> Unit, val action: suspend MemoirStudio.() -> Unit)
    private val commands = Channel<Command>(Channel.UNLIMITED)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val opened = (application as MemoirApplication).openStudio()
                opened.initialize()
                launch { opened.state.collect { _state.value = it } }
                for (command in commands) {
                    command.action.invoke(opened)
                    if (opened.state.value.error == null) withContext(Dispatchers.Main) { command.onSuccess() }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _state.value = StudioState(loading = false, error = failure.message ?: "Cannot open the private vault")
            }
        }
    }

    fun run(onSuccess: () -> Unit = {}, action: suspend MemoirStudio.() -> Unit) {
        commands.trySend(Command(onSuccess, action))
    }

    override fun onCleared() { commands.close() }
}
