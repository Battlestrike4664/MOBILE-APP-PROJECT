package com.apexapps.safepath

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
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
    private var optionsMenu: PopupMenu? = null
    private val reportResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val reportId = result.data?.getStringExtra(ReportSpotActivity.CREATED_REPORT_ID)
            if (reportId != null) {
                viewModel.reportPosted(reportId)
                (rows.parent?.parent as? ScrollView)?.smoothScrollTo(0, 0)
                Toast.makeText(this, "Report posted.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass == SpotFeedViewModel::class.java)
                return SpotFeedViewModel(SpotReportRepository(applicationContext)) as T
            }
        })[SpotFeedViewModel::class.java]

        val colors = palette
        val optionsButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_more_vert)
            imageTintList = ColorStateList.valueOf(colors.textPrimary)
            contentDescription = "Spot list options"
            background = borderlessRipple(colors.rippleOnLight)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { openOptionsMenu(it) }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        }

        val fab = buildReportFab()
        val body = showScreen(
            title = "SafePath UNIMAS",
            selectedTab = R.id.nav_spots,
            headerAction = optionsButton,
            floatingAction = fab,
        )

        val filterBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(4))
        }
        SpotFilter.entries.forEach { filter ->
            val chip = Button(this).apply {
                text = filter.title
                textSize = 13.5f
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                minHeight = dp(36)
                minimumHeight = dp(36)
                stateListAnimator = null
                setPadding(dp(16), dp(7), dp(16), dp(7))
                setOnClickListener { viewModel.filterBy(filter) }
            }
            chips[filter] = chip
            filterBar.addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                marginEnd = dp(8)
            })
        }
        body.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(filterBar, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        })

        status = TextView(this).apply {
            textSize = 13f
            setTextColor(colors.textSecondary)
            setPadding(dp(2), dp(8), dp(2), dp(2))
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

    private fun buildReportFab(): View {
        val colors = palette
        val shape = GradientDrawable().apply {
            cornerRadius = dp(28).toFloat()
            setColor(colors.primary)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            elevation = dp(6).toFloat()
            setPadding(dp(18), dp(13), dp(20), dp(13))
            background = RippleDrawable(ColorStateList.valueOf(colors.rippleOnPrimary), shape, null)
            contentDescription = "Report a spot"
            addView(
                ImageView(this@SpotListActivity).apply {
                    setImageResource(R.drawable.ic_add)
                    imageTintList = ColorStateList.valueOf(colors.onPrimary)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },
                LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) },
            )
            addView(
                TextView(this@SpotListActivity).apply {
                    text = "Report a spot"
                    textSize = 14.5f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(colors.onPrimary)
                },
            )
            setOnClickListener {
                reportResult.launch(Intent(this@SpotListActivity, ReportSpotActivity::class.java))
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

    override fun onDestroy() {
        optionsMenu?.dismiss()
        super.onDestroy()
    }

    private fun openOptionsMenu(anchor: View) {
        optionsMenu?.dismiss()
        optionsMenu = PopupMenu(this, anchor).apply {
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
        val colors = palette
        chips.forEach { (filter, chip) ->
            val selected = state.filter == filter
            chip.isSelected = selected
            chip.setTypeface(if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
            chip.setTextColor(if (selected) colors.onPrimary else colors.textPrimary)
            val shape = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(if (selected) colors.primary else colors.surface)
                if (!selected) setStroke(dp(1), colors.border)
            }
            chip.background = RippleDrawable(
                ColorStateList.valueOf(if (selected) colors.rippleOnPrimary else colors.rippleOnLight),
                shape,
                null,
            )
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
            rows.addView(
                outlinedButton("Retry") { viewModel.refreshFeed() },
                LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(8) },
            )
        }
        visibleReports.forEach { report ->
            rows.addView(
                spotCard(report, state),
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    topMargin = dp(12)
                },
            )
        }
    }

    private fun spotCard(report: SpotReport, state: SpotFeedUiState): View {
        val colors = palette
        val card = cardContainer(paddingDp = 16)

        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val badge = categoryBadge(report.category)
        summary.addView(badge, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        summary.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val ageLabel = if (report.id == state.postedReportId) "New report" else formatAge(report.createdAtMillis)
        val age = TextView(this).apply {
            text = ageLabel
            textSize = 12.5f
            setTextColor(if (report.id == state.postedReportId) colors.primaryText else colors.textSecondary)
            if (report.id == state.postedReportId) setTypeface(Typeface.DEFAULT_BOLD)
        }
        summary.addView(age, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        card.addView(summary)

        val descriptionView = TextView(this).apply {
            text = report.description
            textSize = 15.5f
            setTextColor(colors.textPrimary)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(12), 0, dp(14))
        }
        card.addView(descriptionView)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val area = TextView(this).apply {
            text = report.area
            textSize = 13f
            setTextColor(colors.textSecondary)
        }
        actions.addView(area, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        val confirming = report.id in state.pendingConfirmations
        val confirmed = report.id in state.confirmations
        val label = when {
            confirming -> "Confirming…"
            confirmed -> "Confirmed · ${report.confirmCount}"
            else -> "Me too · ${report.confirmCount}"
        }
        val confirmShape = GradientDrawable().apply {
            cornerRadius = dp(999).toFloat()
            setColor(if (confirmed) colors.primarySoft else colors.surface)
            if (!confirmed) setStroke(dp(1), colors.border)
        }
        val confirmButton = Button(this).apply {
            text = label
            textSize = 13f
            isAllCaps = false
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(colors.primaryText)
            minWidth = 0
            minimumWidth = 0
            minHeight = dp(34)
            minimumHeight = dp(34)
            stateListAnimator = null
            setPadding(dp(14), dp(6), dp(14), dp(6))
            isEnabled = !confirming && !confirmed
            background = if (isEnabled) {
                RippleDrawable(ColorStateList.valueOf(colors.rippleOnLight), confirmShape, null)
            } else {
                confirmShape
            }
            setOnClickListener { viewModel.confirm(report.id) }
        }
        actions.addView(confirmButton, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        card.addView(actions)
        return card
    }

    private fun formatAge(timestamp: Long): String {
        val now = System.currentTimeMillis()
        if (timestamp <= 0 || now - timestamp < DateUtils.MINUTE_IN_MILLIS) return "Just now"
        return DateUtils.getRelativeTimeSpanString(
            timestamp,
            now,
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    }
}
