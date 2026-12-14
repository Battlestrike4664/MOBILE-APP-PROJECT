package com.apexapps.safepath

import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class SpotListActivity : SafePathActivity() {
    private lateinit var viewModel: SpotFeedViewModel
    private lateinit var status: TextView
    private lateinit var rows: LinearLayout
    private val chips = mutableMapOf<SpotFilter, Button>()
    private val reportResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val reportId = result.data?.getStringExtra(ReportSpotActivity.CREATED_REPORT_ID)
            if (reportId != null) {
                viewModel.reportPosted(reportId)
                Toast.makeText(this, "Report posted.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val darkMode: Boolean
        get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
    private val accentColor: Int
        get() = if (darkMode) Color.rgb(153, 223, 208) else Color.rgb(16, 99, 91)
    private val mutedColor: Int
        get() = if (darkMode) Color.rgb(191, 209, 205) else Color.rgb(71, 91, 86)
    private val cardColor: Int
        get() = if (darkMode) Color.rgb(30, 46, 43) else Color.WHITE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass == SpotFeedViewModel::class.java)
                return SpotFeedViewModel(SpotReportRepository(applicationContext)) as T
            }
        })[SpotFeedViewModel::class.java]

        val body = showScreen("SafePath UNIMAS", R.id.nav_spots)
        val heading = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val spotsTitle = text("Spots", 20f).apply { setTypeface(typeface, Typeface.BOLD) }
        heading.addView(spotsTitle, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val reportButton = button("Report a spot") {
            reportResult.launch(Intent(this, ReportSpotActivity::class.java))
        }.apply { isAllCaps = false }
        heading.addView(reportButton, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        val optionsButton = Button(this).apply {
            text = "⋮"
            textSize = 22f
            contentDescription = "Spot list options"
            setPadding(0, 0, 0, 0)
            minWidth = 0
            minimumWidth = 0
            setOnClickListener { openOptionsMenu(it) }
        }
        heading.addView(optionsButton, LinearLayout.LayoutParams(dp(48), WRAP_CONTENT).apply {
            marginStart = dp(3)
        })
        body.addView(heading)

        val filterBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        SpotFilter.entries.forEach { filter ->
            val chip = button(filter.title) { viewModel.filterBy(filter) }.apply {
                isAllCaps = false
            }
            chips[filter] = chip
            filterBar.addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                marginEnd = dp(6)
            })
        }
        body.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(filterBar, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        })

        status = text("", 14f).apply {
            setTextColor(mutedColor)
            setPadding(0, dp(8), 0, 0)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        body.addView(status)
        rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(rows)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch {
                    viewModel.messages.collect { message ->
                        Toast.makeText(this@SpotListActivity, message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.startFeed()
    }

    override fun onStop() {
        viewModel.stopFeed()
        super.onStop()
    }

    private fun openOptionsMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Newest first").setOnMenuItemClickListener {
                viewModel.sortBy(SpotOrder.NEWEST)
                true
            }
            menu.add("Most confirmed").setOnMenuItemClickListener {
                viewModel.sortBy(SpotOrder.MOST_CONFIRMED)
                true
            }
            menu.add("Refresh spots").setOnMenuItemClickListener {
                viewModel.refreshFeed()
                true
            }
            show()
        }
    }

    private fun render(state: SpotFeedUiState) {
        chips.forEach { (filter, chip) ->
            val selected = state.filter == filter
            chip.isSelected = selected
            chip.backgroundTintList = ColorStateList.valueOf(if (selected) accentColor else cardColor)
            chip.setTextColor(when {
                selected && darkMode -> Color.rgb(19, 40, 35)
                selected -> Color.WHITE
                else -> accentColor
            })
        }

        val visibleReports = state.visibleReports
        val notices = buildList {
            if (viewModel.isDemo) add("Demo mode · fictional reports")
            if (state.cached) add("Showing cached reports. Updates may be out of date.")
            if (state.loading) add("Loading spots…")
            if (state.failed) add("Couldn’t load the latest spots.")
            if (!state.loading && !state.failed && visibleReports.isEmpty()) {
                add(if (state.filter == SpotFilter.ALL) "No reports yet." else "No reports in this category.")
            }
        }
        status.text = notices.joinToString("\n")
        status.visibility = if (notices.isEmpty()) View.GONE else View.VISIBLE

        rows.removeAllViews()
        if (state.failed) {
            rows.addView(button("Retry") { viewModel.refreshFeed() }.apply { isAllCaps = false })
        }
        visibleReports.forEach { report ->
            rows.addView(spotCard(report, state), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = dp(10)
            })
        }
    }

    private fun spotCard(report: SpotReport, state: SpotFeedUiState): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(cardColor)
                setStroke(dp(1), if (darkMode) Color.rgb(50, 71, 65) else Color.rgb(217, 231, 226))
            }
        }
        val summary = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val icon = ImageView(this).apply {
            setImageResource(categoryIcon(report.category))
            imageTintList = ColorStateList.valueOf(accentColor)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        summary.addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) })
        val title = text(report.category, 16f).apply { setTypeface(typeface, Typeface.BOLD) }
        summary.addView(title, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val ageLabel = if (report.id == state.postedReportId) "New report" else formatAge(report.createdAtMillis)
        val age = text(ageLabel, 12f).apply { setTextColor(mutedColor) }
        summary.addView(age, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        card.addView(summary)
        card.addView(text(report.description, 15f).apply { setPadding(0, dp(9), 0, 0) })

        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val area = text(report.area, 13f).apply { setTextColor(mutedColor) }
        actions.addView(area, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val confirming = report.id in state.pendingConfirmations
        val confirmed = report.id in state.confirmations
        val label = when {
            confirming -> "Confirming…"
            confirmed -> "Confirmed · ${report.confirmCount}"
            else -> "Me too · ${report.confirmCount}"
        }
        val confirmButton = button(label) { viewModel.confirm(report.id) }.apply {
            isAllCaps = false
            isEnabled = !confirming && !confirmed
        }
        actions.addView(confirmButton, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        card.addView(actions)
        return card
    }

    private fun categoryIcon(category: String): Int = when (category) {
        SpotFilter.LIGHTING.category -> android.R.drawable.ic_menu_day
        SpotFilter.ISOLATED.category -> android.R.drawable.ic_menu_compass
        SpotFilter.HARASSMENT.category -> android.R.drawable.ic_dialog_alert
        else -> android.R.drawable.ic_menu_info_details
    }

    private fun formatAge(timestamp: Long): String {
        val now = System.currentTimeMillis()
        if (timestamp <= 0 || now - timestamp < DateUtils.MINUTE_IN_MILLIS) return "Just now"
        return DateUtils.getRelativeTimeSpanString(timestamp, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }
}
