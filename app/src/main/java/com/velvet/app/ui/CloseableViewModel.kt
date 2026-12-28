package com.velvet.app.ui

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * A ViewModel created manually with `remember(...)` inside a composable (no
 * ViewModelStore owner). Its coroutines run in [scope] and stop when the screen
 * leaves composition and calls [close]. Without this, every visited artist,
 * album, category or playlist page would keep its Room collectors and in-flight
 * work alive until the activity is destroyed.
 */
abstract class CloseableViewModel : ViewModel() {
    protected val scope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun close() {
        scope.cancel()
    }

    override fun onCleared() {
        close()
    }
}
