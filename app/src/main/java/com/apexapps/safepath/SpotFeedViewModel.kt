package com.apexapps.safepath

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SpotFilter(val title: String, val category: String? = null) {
    ALL("All"),
    LIGHTING("Lighting", "Poor lighting"),
    ISOLATED("Isolated", "Isolated path"),
    HARASSMENT("Harassment", "Harassment or following"),
    OTHER("Other", "Other")
}

enum class SpotOrder {
    NEWEST,
    MOST_CONFIRMED
}

data class SpotFeedUiState(
    val reports: List<SpotReport> = emptyList(),
    val filter: SpotFilter = SpotFilter.ALL,
    val order: SpotOrder = SpotOrder.NEWEST,
    val cached: Boolean = false,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val postedReportId: String? = null,
    val pendingConfirmations: Set<String> = emptySet(),
    val confirmations: Set<String> = emptySet()
) {
    val visibleReports: List<SpotReport>
        get() {
            val selectedCategory = filter.category
            val filtered = if (selectedCategory == null) reports else reports.filter {
                it.category == selectedCategory
            }
            return when (order) {
                SpotOrder.NEWEST -> filtered.sortedByDescending { it.createdAtMillis }
                SpotOrder.MOST_CONFIRMED -> filtered.sortedWith(
                    compareByDescending<SpotReport> { it.confirmCount }
                        .thenByDescending { it.createdAtMillis }
                )
            }
        }
}

class SpotFeedViewModel(private val repository: SpotReportRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(SpotFeedUiState())
    private val messageChannel = Channel<String>(Channel.BUFFERED)
    private var feedJob: Job? = null

    val state = mutableState.asStateFlow()
    val messages = messageChannel.receiveAsFlow()
    val isDemo: Boolean get() = repository.isDemo

    fun startFeed() {
        if (feedJob?.isActive == true) return
        mutableState.update { current ->
            current.copy(loading = current.reports.isEmpty(), failed = false)
        }
        feedJob = viewModelScope.launch {
            repository.feed()
                .catch {
                    mutableState.update { current -> current.copy(loading = false, failed = true) }
                }
                .collect { feed ->
                    mutableState.update { current ->
                        current.copy(
                            reports = feed.reports,
                            cached = feed.cached,
                            loading = false,
                            failed = false
                        )
                    }
                }
        }
    }

    fun stopFeed() {
        feedJob?.cancel()
        feedJob = null
    }

    fun refreshFeed() {
        stopFeed()
        startFeed()
    }

    fun filterBy(filter: SpotFilter) {
        mutableState.update { it.copy(filter = filter) }
    }

    fun sortBy(order: SpotOrder) {
        mutableState.update { it.copy(order = order) }
    }

    fun reportPosted(reportId: String) {
        mutableState.update {
            it.copy(filter = SpotFilter.ALL, order = SpotOrder.NEWEST, postedReportId = reportId)
        }
    }

    fun confirm(reportId: String) {
        val current = mutableState.value
        if (current.pendingConfirmations.contains(reportId) || current.confirmations.contains(reportId)) return
        mutableState.update { it.copy(pendingConfirmations = it.pendingConfirmations + reportId) }
        viewModelScope.launch {
            try {
                val added = repository.confirm(reportId)
                mutableState.update { it.copy(confirmations = it.confirmations + reportId) }
                if (!added) messageChannel.send("You already confirmed this spot.")
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                messageChannel.send("Couldn’t confirm this spot. Check the connection and try again.")
            } finally {
                mutableState.update { it.copy(pendingConfirmations = it.pendingConfirmations - reportId) }
            }
        }
    }
}
