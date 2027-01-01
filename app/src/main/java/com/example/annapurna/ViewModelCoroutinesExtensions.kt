package com.example.annapurna

import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Bridges a LiveData into a StateFlow for Java callers. Collection of
 * the LiveData stops shortly after the last subscriber leaves instead
 * of running for the whole ViewModel lifetime, and restarts with the
 * latest value when a subscriber returns. Callers must cache the
 * returned flow: building a new one per call would restart collection
 * and lose the current value.
 */
fun <T> LiveData<T>.toStateFlow(viewModel: ViewModel, initialValue: T): StateFlow<T> {
    return this.asFlow().stateIn(
        scope = viewModel.viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = initialValue
    )
}
