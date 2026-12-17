package com.apexapps.safepath

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class ReportSpotActivity : SafePathActivity() {
    private val submission: ReportSubmissionViewModel by viewModels()
    private lateinit var description: EditText
    private lateinit var areaBannerTitle: TextView
    private lateinit var areaBannerSubtitle: TextView
    private lateinit var status: TextView
    private lateinit var send: Button

    private val categoryTiles = mutableMapOf<String, Triple<LinearLayout, ImageView, TextView>>()
    private val areaChips = mutableMapOf<String, Button>()
    private var selectedCategory: String? = SpotFields.categories.first()
    private var selectedArea: String? = null
    private var editingAllowed = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = SpotReportRepository(this)
        val colors = palette

        savedInstanceState?.let {
            selectedCategory = it.getString("category")
            selectedArea = it.getString("area")
        }

        val body = showScreen("Report a spot", showBack = true)

        body.addView(sectionLabel("Category").apply { setPadding(dp(2), dp(6), 0, dp(8)) })
        body.addView(buildCategoryGrid())

        body.addView(sectionLabel("Describe the spot"))
        description = styledEditText("Describe what happened or what the spot needs", singleLine = false).apply {
            minLines = 4
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            filters = arrayOf(InputFilter.LengthFilter(SpotFields.maximumDescription))
        }
        body.addView(description, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val counterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(6), dp(2), dp(4))
        }
        val hintText = TextView(this).apply {
            text = "At least 10 characters. Please do not include names."
            textSize = 12f
            setTextColor(colors.textSecondary)
        }
        val countText = TextView(this).apply {
            text = descriptionCount(0)
            textSize = 12f
            setTextColor(colors.textSecondary)
        }
        counterRow.addView(hintText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8)
        })
        counterRow.addView(countText, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        body.addView(counterRow)

        description.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(value: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(value: CharSequence?, start: Int, before: Int, length: Int) {
                countText.text = descriptionCount(value?.length ?: 0)
                description.background = inputFieldBackground(hasError = false)
            }
            override fun afterTextChanged(value: Editable?) = Unit
        })

        body.addView(sectionLabel("Approximate campus area"))
        body.addView(buildAreaPicker())

        val (banner, bannerTitle, bannerSubtitle) = infoBanner(
            iconRes = R.drawable.ic_location_pin,
            titleText = "Choose a campus area",
            subtitleText = "Only the area you select is attached to this report.",
        )
        areaBannerTitle = bannerTitle
        areaBannerSubtitle = bannerSubtitle
        body.addView(banner, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(12)
        })

        body.addView(View(this), LinearLayout.LayoutParams(MATCH_PARENT, dp(16), 1f))

        status = TextView(this).apply {
            textSize = 13.5f
            setTextColor(colors.danger)
            setPadding(dp(2), dp(4), dp(2), dp(8))
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        body.addView(status)

        send = primaryButton("Submit report") {
            val category = selectedCategory
            val area = selectedArea
            val message = description.text.toString()
            if (category == null || area == null) {
                showStatus("Select a category and an approximate campus area.", isError = true)
            } else if (message.trim().length < SpotFields.minimumDescription) {
                description.background = inputFieldBackground(hasError = true)
                description.error = "Enter at least 10 characters."
                description.requestFocus()
            } else {
                submission.submit(repository, category, message, area)
            }
        }
        body.addView(send, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        body.addView(footerCaption("Reports are anonymous. No names or matric numbers are collected."))
        if (repository.isDemo) {
            body.addView(footerCaption("Local demo · use fictional reports.").apply {
                setPadding(dp(8), 0, dp(8), dp(4))
            })
        }

        savedInstanceState?.let {
            description.setText(it.getString("description").orEmpty())
        }
        refreshSelections()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                submission.state.collect { state ->
                    editingAllowed = state != SubmissionState.Sending && state !is SubmissionState.Done
                    updatePrimaryButtonEnabled(send, editingAllowed)
                    description.isEnabled = editingAllowed
                    refreshSelections()
                    when (state) {
                        SubmissionState.Idle -> {
                            status.text = ""
                            status.visibility = View.GONE
                        }
                        SubmissionState.Sending -> showStatus("Sending report…", isError = false)
                        is SubmissionState.Failed -> showStatus(state.message, isError = true)
                        is SubmissionState.Done -> {
                            setResult(RESULT_OK, Intent().putExtra(CREATED_REPORT_ID, state.reportId))
                            finish()
                        }
                    }
                }
            }
        }
    }

    private fun buildCategoryGrid(): LinearLayout {
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val items = listOf(
            SpotFields.categories[0] to R.drawable.ic_cat_lighting,
            SpotFields.categories[1] to R.drawable.ic_cat_isolated,
            SpotFields.categories[2] to R.drawable.ic_cat_harassment,
            SpotFields.categories[3] to R.drawable.ic_cat_other,
        )
        items.chunked(2).forEachIndexed { rowIndex, rowItems ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowItems.forEachIndexed { colIndex, (category, iconRes) ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    setPadding(dp(10), dp(14), dp(10), dp(14))
                    minimumHeight = dp(86)
                }
                val icon = ImageView(this).apply {
                    setImageResource(iconRes)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
                val label = TextView(this).apply {
                    text = category
                    textSize = 13.5f
                    gravity = Gravity.CENTER
                    setPadding(0, dp(8), 0, 0)
                }
                tile.addView(icon, LinearLayout.LayoutParams(dp(24), dp(24)))
                tile.addView(label, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                tile.setOnClickListener {
                    if (!editingAllowed) return@setOnClickListener
                    selectedCategory = category
                    refreshSelections()
                }
                categoryTiles[category] = Triple(tile, icon, label)
                row.addView(
                    tile,
                    LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                        if (colIndex == 0) marginEnd = dp(10)
                    },
                )
            }
            grid.addView(
                row,
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    if (rowIndex > 0) topMargin = dp(10)
                },
            )
        }
        return grid
    }

    private fun buildAreaPicker(): LinearLayout {
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val rows = listOf(
            SpotFields.areas.take(3),
            SpotFields.areas.drop(3),
        )
        rows.forEachIndexed { rowIndex, rowAreas ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowAreas.forEachIndexed { colIndex, area ->
                val chip = Button(this).apply {
                    text = area
                    textSize = 13f
                    isAllCaps = false
                    minWidth = 0
                    minimumWidth = 0
                    minHeight = dp(38)
                    minimumHeight = dp(38)
                    stateListAnimator = null
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    setOnClickListener {
                        if (!editingAllowed) return@setOnClickListener
                        selectedArea = area
                        refreshSelections()
                    }
                }
                areaChips[area] = chip
                row.addView(
                    chip,
                    LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                        if (colIndex > 0) marginStart = dp(8)
                    },
                )
            }
            container.addView(
                row,
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    if (rowIndex > 0) topMargin = dp(8)
                },
            )
        }
        return container
    }

    private fun refreshSelections() {
        val colors = palette
        categoryTiles.forEach { (category, views) ->
            val (tile, icon, label) = views
            val active = category == selectedCategory
            tile.isSelected = active
            tile.isEnabled = editingAllowed
            val shape = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(if (active) colors.primarySoft else colors.surface)
                setStroke(if (active) dp(2) else dp(1), if (active) colors.primary else colors.border)
            }
            tile.background = RippleDrawable(ColorStateList.valueOf(colors.rippleOnLight), shape, null)
            icon.imageTintList = ColorStateList.valueOf(if (active) colors.primaryText else colors.textSecondary)
            label.setTextColor(if (active) colors.primaryText else colors.textPrimary)
            label.setTypeface(if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
        }

        areaChips.forEach { (area, chip) ->
            val active = area == selectedArea
            chip.isSelected = active
            chip.isEnabled = editingAllowed
            chip.setTextColor(if (active) colors.onPrimary else colors.textPrimary)
            chip.setTypeface(if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
            val shape = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(if (active) colors.primary else colors.surface)
                if (!active) setStroke(dp(1), colors.border)
            }
            chip.background = RippleDrawable(
                ColorStateList.valueOf(if (active) colors.rippleOnPrimary else colors.rippleOnLight),
                shape,
                null,
            )
        }

        val chosen = selectedArea
        if (chosen != null) {
            areaBannerTitle.text = "Location set · $chosen"
            areaBannerSubtitle.text = "Only this approximate campus area is attached to this report."
            if (selectedCategory != null && ::status.isInitialized && submission.state.value == SubmissionState.Idle) {
                showStatus("", isError = false)
            }
        } else {
            areaBannerTitle.text = "Choose a campus area"
            areaBannerSubtitle.text = "Only the area you select is attached to this report."
        }
    }

    private fun showStatus(message: String, isError: Boolean) {
        val colors = palette
        status.text = message
        status.setTextColor(if (isError) colors.danger else colors.primaryText)
        status.visibility = if (message.isEmpty()) View.GONE else View.VISIBLE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("category", selectedCategory)
        outState.putString("area", selectedArea)
        outState.putString("description", description.text.toString())
        super.onSaveInstanceState(outState)
    }

    private fun descriptionCount(length: Int) = "$length / ${SpotFields.maximumDescription}"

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
