package dev.aladins.focustube.feature.channels

import androidx.compose.foundation.text.input.TextFieldState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Channel
import dev.aladins.focustube.domain.model.ChannelQuery
import dev.aladins.focustube.domain.model.QuotaStatus
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.usecase.FollowChannelUseCase
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything Add channel (09) shows. */
data class AddChannelUiState(
    val results: List<Channel> = emptyList(),
    /** Ids of channels the current persona already has. */
    val followedIds: Set<String> = emptySet(),
    val personaName: String = "",
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val error: AppError? = null,
    val quota: QuotaStatus? = null
) {
    /** "Added": the current persona already has it. */
    fun isAdded(channel: Channel): Boolean = channel.id in followedIds

    val isLimitReached: Boolean get() = quota?.isExhausted == true || error == AppError.QuotaExceeded
}

/**
 * Add channel (09): a link or @handle is looked up for 1 unit; words are searched (101 units,
 * remembered for 30 days). "Add" adds the channel to the current persona only and, if nobody had
 * it yet, saves its first uploads (2 units).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddChannelViewModel @Inject constructor(
    private val channels: ChannelRepository,
    private val personas: PersonaRepository,
    private val followChannel: FollowChannelUseCase,
    quota: QuotaRepository
) : ViewModel() {
    /** The search field's text. */
    val query = TextFieldState()

    private val local = MutableStateFlow(AddChannelUiState())

    private val current = personas.observeCurrent().filterNotNull()

    val uiState: StateFlow<AddChannelUiState> =
        combine(
            local,
            current.flatMapLatest { persona -> channels.observeFollowedIds(persona.id).map { persona.name to it } },
            quota.observeToday().onStart<QuotaStatus?> { emit(null) }
        ) { l, (name, followed), q ->
            l.copy(followedIds = followed, personaName = name, quota = q)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddChannelUiState())

    fun onSearch() {
        val parsed = ChannelQuery.parse(query.text.toString()) ?: return
        local.update { it.copy(isSearching = true, error = null) }
        viewModelScope.launch {
            when (val result = channels.find(parsed)) {
                is AppResult.Success -> local.update {
                    it.copy(isSearching = false, hasSearched = true, results = result.value)
                }

                is AppResult.Failure -> local.update {
                    it.copy(isSearching = false, hasSearched = true, error = result.error)
                }
            }
        }
    }

    /** Adds [channel] to the current persona. */
    fun onAdd(channel: Channel) {
        viewModelScope.launch {
            val persona = current.first()
            val result = followChannel(persona.id, channel.id)
            local.update { it.copy(error = (result as? AppResult.Failure)?.error) }
        }
    }
}
