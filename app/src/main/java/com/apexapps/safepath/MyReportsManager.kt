package com.apexapps.safepath

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReportEdit(
    val reportId: String,
    val description: String,
    val error: String? = null,
)

data class MyReportsState(
    val reports: List<SpotReport> = emptyList(),
    val hasLoaded: Boolean = false,
    val isRefreshing: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val editor: ReportEdit? = null,
)

class MyReportsManager(application: Application) : AndroidViewModel(application) {
    private val repository = SpotReportRepository(application)
    private val _state = MutableStateFlow(MyReportsState())
    val state = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val current = _state.value
        if (current.isRefreshing || current.isSaving) return

        _state.update { it.copy(isRefreshing = true, error = null) }
        viewModelScope.launch {
            try {
                val reports = repository.mine().sortedByDescending { it.createdAtMillis }
                _state.update { it.copy(reports = reports, hasLoaded = true) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _state.update { it.copy(error = "Couldn't load your reports. Try again.") }
            } finally {
                _state.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun edit(reportId: String) {
        val current = _state.value
        if (current.isRefreshing || current.isSaving || current.editor != null) return

        val report = current.reports.firstOrNull { it.id == reportId } ?: return
        _state.update {
            it.copy(editor = ReportEdit(report.id, report.description), error = null)
        }
    }

    fun updateDraft(description: String) {
        _state.update { current ->
            val draft = current.editor ?: return@update current
            if (current.isSaving || draft.description == description) current
            else current.copy(editor = draft.copy(description = description, error = null))
        }
    }

    fun cancelEdit() {
        _state.update { if (it.isSaving) it else it.copy(editor = null) }
    }

    fun saveEdit() {
        val current = _state.value
        val draft = current.editor ?: return
        if (current.isRefreshing || current.isSaving) return

        val updatedDescription = draft.description.trim()
        if (updatedDescription.length !in SpotFields.minimumDescription..SpotFields.maximumDescription) {
            _state.update {
                it.copy(editor = draft.copy(error = "Enter 10 to 300 characters."))
            }
            return
        }

        _state.update { it.copy(isSaving = true, editor = draft.copy(error = null)) }
        viewModelScope.launch {
            try {
                repository.edit(draft.reportId, updatedDescription)
                _state.update { state ->
                    val updated = state.reports.map { report ->
                        if (report.id == draft.reportId) report.copy(description = updatedDescription)
                        else report
                    }
                    state.copy(reports = updated, editor = null)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _state.update {
                    it.copy(editor = draft.copy(error = "Couldn't save the edit. Try again."))
                }
            } finally {
                _state.update { it.copy(isSaving = false) }
            }
        }
    }

    fun delete(reportId: String) {
        val current = _state.value
        if (current.isRefreshing || current.isSaving || current.editor != null) return
        if (current.reports.none { it.id == reportId }) return

        _state.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                repository.delete(reportId)
                _state.update { state ->
                    state.copy(reports = state.reports.filterNot { it.id == reportId })
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _state.update { it.copy(error = "Couldn't confirm the deletion. Try again.") }
            } finally {
                _state.update { it.copy(isSaving = false) }
            }
        }
    }
}
