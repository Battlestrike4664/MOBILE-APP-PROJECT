package com.apexapps.safepath

import android.app.AlertDialog
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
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
        val colors = palette

        refresh = textActionButton("Refresh", colors.primaryText) { manager.refresh() }
        val content = showScreen(
            title = "My reports",
            selectedTab = R.id.nav_my_reports,
            headerAction = refresh,
        )

        progress = ProgressBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(8)
            }
            visibility = View.GONE
        }
        content.addView(progress)

        status = TextView(this).apply {
            textSize = 14f
            setTextColor(colors.textSecondary)
            setPadding(dp(2), dp(6), dp(2), dp(6))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        content.addView(status)

        buildEditor(content)

        reportList = verticalLayout()
        content.addView(reportList)

        content.addView(View(this), LinearLayout.LayoutParams(MATCH_PARENT, dp(12), 1f))
        content.addView(footerCaption("Only you can edit or delete these reports."))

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
        val colors = palette
        editorPanel = cardContainer(
            fillColor = colors.surface,
            strokeColor = colors.primary,
            strokeWidthDp = 2,
            cornerDp = 16,
            paddingDp = 16,
        ).apply { visibility = View.GONE }

        editorPanel.addView(TextView(this).apply {
            text = "Edit description"
            textSize = 17f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(colors.textPrimary)
        })
        editorPanel.addView(TextView(this).apply {
            text = "Describe the spot in 10 to 300 characters. Leave out names."
            textSize = 13f
            setTextColor(colors.textSecondary)
            setPadding(0, dp(4), 0, dp(10))
        })

        description = styledEditText("Describe the spot", singleLine = false).apply {
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            filters = arrayOf(InputFilter.LengthFilter(SpotFields.maximumDescription))
            doAfterTextChanged {
                background = inputFieldBackground(hasError = false)
                manager.updateDraft(it?.toString().orEmpty())
            }
        }
        editorPanel.addView(description, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        editStatus = TextView(this).apply {
            textSize = 13f
            setTextColor(colors.danger)
            setPadding(dp(2), dp(6), dp(2), dp(4))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        editorPanel.addView(editStatus)

        val actions = horizontalLayout().apply {
            setPadding(0, dp(10), 0, 0)
        }
        cancelEdit = outlinedButton("Cancel") { manager.cancelEdit() }
        saveEdit = primaryButton("Save changes") { manager.saveEdit() }
        actions.addView(cancelEdit, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8)
        })
        actions.addView(saveEdit, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        editorPanel.addView(actions)

        parent.addView(editorPanel, cardLayoutParams())
    }

    private fun render(state: MyReportsState) {
        val colors = palette
        val busy = state.isRefreshing || state.isSaving
        progress.isVisible = busy
        refresh.isEnabled = !busy && state.editor == null
        refresh.alpha = if (refresh.isEnabled) 1f else 0.4f
        refresh.text = if (state.error != null) "Try again" else "Refresh"

        val statusMessage = when {
            state.error != null -> state.error
            state.isRefreshing && !state.hasLoaded -> "Loading your reports…"
            state.hasLoaded && state.reports.isEmpty() -> "You haven’t posted any reports yet."
            else -> ""
        }
        status.text = statusMessage
        status.setTextColor(if (state.error != null) colors.danger else colors.textSecondary)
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
        description.background = inputFieldBackground(hasError = editor.error != null)
        updatePrimaryButtonEnabled(saveEdit, !busy)
        updateOutlinedButtonEnabled(cancelEdit, !busy)
        editStatus.text = editor.error.orEmpty()
        editStatus.isVisible = editor.error != null
    }

    private fun reportCard(report: SpotReport, actionsEnabled: Boolean): View {
        val colors = palette
        val card = cardContainer(paddingDp = 16)

        val heading = horizontalLayout().apply { gravity = Gravity.CENTER_VERTICAL }
        heading.addView(categoryBadge(report.category), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        heading.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        heading.addView(TextView(this).apply {
            text = relativeTime(report.createdAtMillis)
            textSize = 12.5f
            setTextColor(colors.textSecondary)
        })
        card.addView(heading)

        card.addView(TextView(this).apply {
            text = report.description
            textSize = 15.5f
            setTextColor(colors.textPrimary)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(12), 0, dp(12))
        })

        val actions = horizontalLayout().apply { gravity = Gravity.CENTER_VERTICAL }
        val confirmations = when (report.confirmCount) {
            0L -> "No confirmations"
            1L -> "1 person said Me too"
            else -> "${report.confirmCount} people said Me too"
        }
        actions.addView(
            TextView(this).apply {
                text = confirmations
                textSize = 13f
                setTextColor(colors.textSecondary)
            },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
        )
        actions.addView(
            textActionButton("Edit", colors.primaryText) {
                manager.edit(report.id)
                editorPanel.post {
                    description.requestRectangleOnScreen(Rect(0, 0, description.width, description.height))
                }
            }.apply {
                isEnabled = actionsEnabled
                alpha = if (actionsEnabled) 1f else 0.4f
                contentDescription = "Edit ${report.category} report"
            },
            actionLayoutParams(),
        )
        actions.addView(
            textActionButton("Delete", colors.danger) { confirmDelete(report) }.apply {
                isEnabled = actionsEnabled
                alpha = if (actionsEnabled) 1f else 0.4f
                contentDescription = "Delete ${report.category} report"
            },
            actionLayoutParams(),
        )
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

    private fun cardLayoutParams() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
        topMargin = dp(12)
    }

    private fun actionLayoutParams() = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)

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
