package com.apexapps.safepath

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class ReportSpotActivity : SafePathActivity() {
    private val submission: ReportSubmissionViewModel by viewModels()
    private lateinit var categories: Spinner
    private lateinit var areas: Spinner
    private lateinit var description: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = SpotReportRepository(this)
        val body = showScreen("Report a spot")
        body.addView(text("Category"))
        categories = picker("Choose a category", SpotFields.categories)
        body.addView(categories)

        body.addView(text("Describe the spot"))
        description = EditText(this).apply {
            hint = "Describe what happened or what the spot needs"
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            filters = arrayOf(InputFilter.LengthFilter(SpotFields.maximumDescription))
        }
        body.addView(description)

        val count = text(descriptionHint(0), 13f)
        body.addView(count)
        description.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(value: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(value: CharSequence?, start: Int, before: Int, length: Int) {
                count.text = descriptionHint(value?.length ?: 0)
            }

            override fun afterTextChanged(value: Editable?) = Unit
        })

        body.addView(text("Approximate campus area"))
        areas = picker("Choose a campus area", SpotFields.areas)
        body.addView(areas)
        body.addView(text("Only the area you select is attached to the shared report.", 13f))

        val status = text("", 14f)
        body.addView(status)
        val send = button("Submit report") {
            val category = SpotFields.categories.getOrNull(categories.selectedItemPosition - 1)
            val area = SpotFields.areas.getOrNull(areas.selectedItemPosition - 1)
            val message = description.text.toString()
            if (category == null || area == null) {
                status.text = "Select a category and an approximate campus area."
            } else if (message.trim().length < SpotFields.minimumDescription) {
                description.error = "Enter at least 10 characters."
                description.requestFocus()
            } else {
                submission.submit(repository, category, message, area)
            }
        }
        body.addView(send)
        body.addView(text("Leave names, matric numbers and contact details out of the description.", 13f))
        if (repository.isDemo) body.addView(text("Local demo · use fictional reports.", 13f))

        savedInstanceState?.let {
            description.setText(it.getString("description").orEmpty())
            categories.setSelection(it.getInt("category"))
            areas.setSelection(it.getInt("area"))
        }

        lifecycleScope.launch {
            submission.state.collect { state ->
                val editingAllowed = state != SubmissionState.Sending && state !is SubmissionState.Done
                send.isEnabled = editingAllowed
                categories.isEnabled = editingAllowed
                areas.isEnabled = editingAllowed
                description.isEnabled = editingAllowed
                when (state) {
                    SubmissionState.Idle -> status.text = ""
                    SubmissionState.Sending -> status.text = "Sending report…"
                    is SubmissionState.Failed -> status.text = state.message
                    is SubmissionState.Done -> {
                        setResult(RESULT_OK, Intent().putExtra(CREATED_REPORT_ID, state.reportId))
                        finish()
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("category", categories.selectedItemPosition)
        outState.putInt("area", areas.selectedItemPosition)
        outState.putString("description", description.text.toString())
        super.onSaveInstanceState(outState)
    }

    private fun picker(prompt: String, choices: List<String>): Spinner = Spinner(this).apply {
        contentDescription = prompt
        adapter = ArrayAdapter(
            this@ReportSpotActivity, android.R.layout.simple_spinner_item, listOf(prompt) + choices
        ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
    }

    private fun descriptionHint(length: Int) = "At least 10 characters · $length / 300"

    companion object {
        const val CREATED_REPORT_ID = "created_report_id"
    }
}

internal sealed interface SubmissionState {
    data object Idle : SubmissionState
    data object Sending : SubmissionState
    data class Done(val reportId: String) : SubmissionState
    data class Failed(val message: String) : SubmissionState
}

internal class ReportSubmissionViewModel : ViewModel() {
    private val progress = MutableStateFlow<SubmissionState>(SubmissionState.Idle)
    val state: StateFlow<SubmissionState> = progress

    fun submit(repository: SpotReportRepository, category: String, description: String, area: String) {
        if (progress.value == SubmissionState.Sending || progress.value is SubmissionState.Done) return
        progress.value = SubmissionState.Sending
        viewModelScope.launch {
            try {
                val reportId = repository.create(category, description, area)
                progress.value = SubmissionState.Done(reportId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                progress.value = SubmissionState.Failed(reportError(failure))
            }
        }
    }
}
