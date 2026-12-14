package com.apexapps.safepath

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class MyReportsActivity : SafePathActivity() {
    private val manager: MyReportsManager by viewModels()

    private lateinit var progress: ProgressBar
    private lateinit var status: TextView
    private lateinit var refresh: Button
    private lateinit var editorPanel: LinearLayout
    private lateinit var description: EditText
    private lateinit var editStatus: TextView
    private lateinit var saveEdit: Button
    private lateinit var cancelEdit: Button
    private lateinit var reportList: LinearLayout
    private var displayedList: ListPresentation? = null
    private var deleteDialog: AlertDialog? = null
    private var visited = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = showScreen("My reports", R.id.nav_my_reports)

        progress = ProgressBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            visibility = View.GONE
        }
        content.addView(progress)
        status = text("").apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        content.addView(status)
        refresh = button("Refresh") { manager.refresh() }
        content.addView(refresh)
        buildEditor(content)

        reportList = verticalLayout()
        content.addView(reportList)
        content.addView(text("Only you can edit or delete these reports.", 14f).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(18), 0, dp(8))
        })

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                manager.state.collect { render(it) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (visited && manager.state.value.editor == null) manager.refresh()
        visited = true
    }

    override fun onDestroy() {
        deleteDialog?.dismiss()
        super.onDestroy()
    }

    private fun buildEditor(parent: LinearLayout) {
        editorPanel = card().apply { visibility = View.GONE }
        editorPanel.addView(text("Edit description", 19f).apply { setTypeface(typeface, Typeface.BOLD) })
        editorPanel.addView(text("Describe the spot in 10 to 300 characters. Leave out names.", 14f))

        description = EditText(this).apply {
            hint = "Describe the spot"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            filters = arrayOf(InputFilter.LengthFilter(SpotFields.maximumDescription))
            doAfterTextChanged { manager.updateDraft(it?.toString().orEmpty()) }
        }
        editorPanel.addView(description)
        editStatus = text("", 14f).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        editorPanel.addView(editStatus)

        val actions = horizontalLayout()
        cancelEdit = button("Cancel") { manager.cancelEdit() }
        saveEdit = button("Save changes") { manager.saveEdit() }
        actions.addView(cancelEdit, actionLayoutParams())
        actions.addView(saveEdit, actionLayoutParams())
        editorPanel.addView(actions)

        parent.addView(editorPanel, cardLayoutParams())
    }

    private fun render(state: MyReportsState) {
        val busy = state.isRefreshing || state.isSaving
        progress.isVisible = busy
        refresh.isEnabled = !busy && state.editor == null
        refresh.text = if (state.error != null) "Try again" else "Refresh"

        val statusMessage = when {
            state.error != null -> state.error
            state.isRefreshing && !state.hasLoaded -> "Loading your reports…"
            state.hasLoaded && state.reports.isEmpty() -> "You haven’t posted any reports yet."
            else -> ""
        }
        status.text = statusMessage
        status.isVisible = statusMessage.isNotEmpty()
        renderEditor(state.editor, busy)

        val listPresentation = ListPresentation(state.reports, !busy && state.editor == null)
        if (displayedList != listPresentation) {
            reportList.removeAllViews()
            for (report in listPresentation.reports) {
                reportList.addView(reportCard(report, listPresentation.actionsEnabled), cardLayoutParams())
            }
            displayedList = listPresentation
        }
    }

    private fun renderEditor(editor: ReportEdit?, busy: Boolean) {
        editorPanel.isVisible = editor != null
        if (editor == null) return

        if (description.text.toString() != editor.description) {
            description.setText(editor.description)
            description.setSelection(description.length())
        }
        description.isEnabled = !busy
        saveEdit.isEnabled = !busy
        cancelEdit.isEnabled = !busy
        editStatus.text = editor.error.orEmpty()
        editStatus.isVisible = editor.error != null
    }

    private fun reportCard(report: SpotReport, actionsEnabled: Boolean): View {
        val card = card()
        val heading = horizontalLayout()
        heading.addView(text(report.category, 17f).apply {
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        heading.addView(text(relativeTime(report.createdAtMillis), 13f))
        card.addView(heading)
        card.addView(text(report.description).apply { setPadding(0, dp(7), 0, dp(8)) })

        val actions = horizontalLayout().apply { gravity = Gravity.CENTER_VERTICAL }
        val confirmations = when (report.confirmCount) {
            0L -> "No confirmations"
            1L -> "1 person said Me too"
            else -> "${report.confirmCount} people said Me too"
        }
        actions.addView(
            text(confirmations, 13f),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        actions.addView(button("Edit") {
            manager.edit(report.id)
            editorPanel.post {
                description.requestRectangleOnScreen(Rect(0, 0, description.width, description.height))
            }
        }.apply {
            isEnabled = actionsEnabled
            contentDescription = "Edit ${report.category} report"
        }, actionLayoutParams())
        actions.addView(button("Delete") { confirmDelete(report) }.apply {
            isEnabled = actionsEnabled
            contentDescription = "Delete ${report.category} report"
        }, actionLayoutParams())
        card.addView(actions)
        return card
    }

    private fun confirmDelete(report: SpotReport) {
        deleteDialog?.dismiss()
        deleteDialog = AlertDialog.Builder(this)
            .setTitle("Delete this report?")
            .setMessage("This removes the report from the Spots feed.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ -> manager.delete(report.id) }
            .create()
        deleteDialog?.show()
    }

    private fun card() = verticalLayout().apply {
        val padding = dp(12)
        setPadding(padding, padding, padding, padding)
        val attrs = obtainStyledAttributes(intArrayOf(android.R.attr.colorAccent))
        val accent = try { attrs.getColor(0, Color.GRAY) } finally { attrs.recycle() }
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), (accent and 0x00ffffff) or 0x55000000)
            setColor(Color.TRANSPARENT)
        }
    }

    private fun cardLayoutParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = dp(10) }

    private fun actionLayoutParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    )

    private fun verticalLayout() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
    }

    private fun horizontalLayout() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
    }

    private fun relativeTime(timeMillis: Long): String {
        if (timeMillis <= 0L) return "Just now"
        return DateUtils.getRelativeTimeSpanString(
            timeMillis,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    }

    private data class ListPresentation(
        val reports: List<SpotReport>,
        val actionsEnabled: Boolean,
    )
}
