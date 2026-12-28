package com.velvet.app.ui.category

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.velvet.app.data.AppContainer
import com.velvet.app.ui.CloseableViewModel
import com.velvet.core.BrowsePage
import com.velvet.core.CategoryItem
import kotlinx.coroutines.launch

data class CategoryUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val page: BrowsePage? = null,
)

/** Category browse state (A2): loads the mood/genre browse page by browseId + params. */
class CategoryViewModel(
    private val container: AppContainer,
    private val seed: CategoryItem,
) : CloseableViewModel() {
    var state by mutableStateOf(CategoryUiState())
        private set

    init {
        load()
    }

    fun load() {
        state = state.copy(loading = true, error = null)
        scope.launch {
            try {
                state = state.copy(
                    loading = false,
                    page = container.youTube.browsePage(seed.browseId, seed.params),
                )
            } catch (e: Exception) {
                state = state.copy(
                    loading = false,
                    error = "Could not load this category. Check your connection and try again.",
                )
            }
        }
    }
}
