package com.apexapps.safepath

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class SafeWalkActivity : SafePathActivity() {
    private lateinit var tracker: LocationTracker
    private lateinit var contactChoices: LinearLayout
    private lateinit var contactStatus: TextView
    private lateinit var locationTitle: TextView
    private lateinit var locationStatus: TextView
    private lateinit var linkPreview: TextView
    private lateinit var getLocation: Button
    private lateinit var shareLocation: Button
    private var currentContacts: List<TrustedContact> = emptyList()
    private var selectedContactId: Long? = null
    private var locationLink: String? = null

    private val requestLocationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (tracker.hasLocationPermission()) {
            findLocation()
        } else {
            locationTitle.text = "Location permission needed"
            locationStatus.text =
                "Location access was declined. Tap Get my location to retry or allow location in Settings."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tracker = LocationTracker(this)
        if (savedInstanceState != null && savedInstanceState.containsKey(KEY_SELECTED_CONTACT_ID)) {
            selectedContactId = savedInstanceState.getLong(KEY_SELECTED_CONTACT_ID)
        }
        val colors = palette
        val body = showScreen("Safe Walk", R.id.nav_safe_walk)

        val heroCard = cardContainer(
            fillColor = colors.primary,
            strokeWidthDp = 0,
            cornerDp = 18,
            paddingDp = 20,
        )
        heroCard.addView(TextView(this).apply {
            text = "Ready to walk"
            textSize = 22f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(colors.onPrimary)
        })
        heroCard.addView(TextView(this).apply {
            text = "Pick who should get a map link to where you are right now."
            textSize = 14.5f
            setTextColor(Color.argb(235, 255, 255, 255))
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(8), 0, 0)
        })
        body.addView(heroCard, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(4)
        })

        val (gpsBanner, gpsTitle, gpsSubtitle) = infoBanner(
            iconRes = R.drawable.ic_location_pin,
            titleText = "GPS ready",
            subtitleText = START_STATUS,
        )
        locationTitle = gpsTitle
        locationStatus = gpsSubtitle
        locationStatus.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        body.addView(gpsBanner, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(14)
        })

        linkPreview = TextView(this).apply {
            textSize = 13f
            setTextColor(colors.primaryText)
            setTextIsSelectable(true)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(colors.surface)
                setStroke(dp(1), colors.primary)
            }
            visibility = View.GONE
        }
        body.addView(linkPreview, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(10)
        })

        body.addView(sectionLabel("Send to"))

        contactStatus = TextView(this).apply {
            text = "Loading contacts…"
            textSize = 13.5f
            setTextColor(colors.textSecondary)
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        body.addView(contactStatus)

        contactChoices = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(contactChoices)

        body.addView(View(this), LinearLayout.LayoutParams(MATCH_PARENT, dp(16), 1f))

        getLocation = outlinedButton("Get my location") {
            if (tracker.hasLocationPermission()) {
                findLocation()
            } else {
                requestLocationPermission.launch(arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ))
            }
        }
        updateOutlinedButtonEnabled(getLocation, false)
        body.addView(getLocation, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        shareLocation = primaryButton("Share my location") { openSharesheet() }
        updatePrimaryButtonEnabled(shareLocation, false)
        body.addView(shareLocation, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(10)
        })

        body.addView(footerCaption("Opens your phone share sheet. SafePath does not upload your walk."))

        val contactDao = AppDatabase.get(this).contactDao()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                contactDao.observeAll()
                    .catch { renderContactReadError() }
                    .collect { renderContacts(it) }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        selectedContactId?.let { outState.putLong(KEY_SELECTED_CONTACT_ID, it) }
    }

    override fun onStop() {
        tracker.cancel()
        clearPreview("GPS ready", START_STATUS)
        super.onStop()
    }

    private fun renderContactReadError() {
        currentContacts = emptyList()
        selectedContactId = null
        contactChoices.removeAllViews()
        contactStatus.text = "Could not load contacts. Open Contacts to retry."
        contactStatus.setTextColor(palette.danger)
        contactStatus.visibility = View.VISIBLE
        updateOutlinedButtonEnabled(getLocation, false)
    }

    private fun renderContacts(contacts: List<TrustedContact>) {
        currentContacts = contacts
        contactChoices.removeAllViews()
        if (contacts.none { it.id == selectedContactId }) {
            selectedContactId = null
            tracker.cancel()
            clearPreview("GPS ready", START_STATUS)
        }

        val colors = palette
        if (contacts.isEmpty()) {
            contactStatus.visibility = View.GONE
            val emptyCard = cardContainer(paddingDp = 16)
            emptyCard.addView(TextView(this).apply {
                text = "Add a trusted contact in Contacts to start."
                textSize = 14.5f
                setTextColor(colors.textSecondary)
            })
            contactChoices.addView(emptyCard, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        } else {
            contactStatus.visibility = View.GONE
            contacts.forEachIndexed { index, contact ->
                val selected = contact.id == selectedContactId
                contactChoices.addView(
                    buildContactCard(contact, selected),
                    LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                        if (index > 0) topMargin = dp(10)
                    },
                )
            }
        }
        updateOutlinedButtonEnabled(getLocation, selectedContactId != null)
    }

    private fun buildContactCard(contact: TrustedContact, selected: Boolean): View {
        val colors = palette
        val shape = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(colors.surface)
            setStroke(if (selected) dp(2) else dp(1), if (selected) colors.primary else colors.border)
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            contentDescription = "Select ${contact.nickname}"
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = RippleDrawable(ColorStateList.valueOf(colors.rippleOnLight), shape, null)
        }

        val radioOuter = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                this.shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), if (selected) colors.primary else colors.inputBorder)
            }
        }
        if (selected) {
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    this.shape = GradientDrawable.OVAL
                    setColor(colors.primary)
                }
            }
            radioOuter.addView(dot, FrameLayout.LayoutParams(dp(10), dp(10), Gravity.CENTER))
        }
        card.addView(radioOuter, LinearLayout.LayoutParams(dp(20), dp(20)).apply {
            marginEnd = dp(14)
        })

        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(this).apply {
            text = contact.nickname
            textSize = 15.5f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(colors.textPrimary)
        })
        textCol.addView(TextView(this).apply {
            text = contact.phone
            textSize = 13.5f
            setTextColor(colors.textSecondary)
            setPadding(0, dp(2), 0, 0)
        })
        card.addView(textCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        card.setOnClickListener {
            if (selectedContactId != contact.id) {
                selectedContactId = contact.id
                tracker.cancel()
                clearPreview("GPS ready", START_STATUS)
                renderContacts(currentContacts)
            }
        }
        return card
    }

    private fun findLocation() {
        if (selectedContactId == null) return
        clearPreview("Finding location…", "Requesting a fresh GPS fix…")
        updateOutlinedButtonEnabled(getLocation, false)
        tracker.requestPosition { position ->
            updateOutlinedButtonEnabled(getLocation, selectedContactId != null)
            if (position == null) {
                locationTitle.text = "Location unavailable"
                locationStatus.text =
                    "A location fix is unavailable. Turn on Location, then try again."
                return@requestPosition
            }

            val link = Uri.Builder()
                .scheme("https")
                .authority("www.google.com")
                .path("/maps/search/")
                .appendQueryParameter("api", "1")
                .appendQueryParameter("query", "${position.latitude},${position.longitude}")
                .build()
                .toString()
            val permission = if (position.precisePermission) "Precise permission" else "Approximate location"
            val estimate = position.accuracyMeters?.let { " · accuracy about ${it.roundToInt()} m" }.orEmpty()
            locationTitle.text = "Location ready"
            locationStatus.text = "$permission$estimate"
            locationLink = link
            linkPreview.text = link
            linkPreview.visibility = View.VISIBLE
            updatePrimaryButtonEnabled(shareLocation, true)
        }
    }

    private fun openSharesheet() {
        val link = locationLink ?: return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "I'm on my way. Here is my location: $link")
        }
        try {
            startActivity(Intent.createChooser(shareIntent, "Share my location"))
        } catch (_: ActivityNotFoundException) {
            locationStatus.text = "No sharing app is available. You can copy the map link."
        }
    }

    private fun clearPreview(title: String, statusText: String) {
        locationLink = null
        linkPreview.text = ""
        linkPreview.visibility = View.GONE
        updatePrimaryButtonEnabled(shareLocation, false)
        updateOutlinedButtonEnabled(getLocation, selectedContactId != null)
        locationTitle.text = title
        locationStatus.text = statusText
    }

    private companion object {
        const val START_STATUS = "Location permission is only asked when you start."
        const val KEY_SELECTED_CONTACT_ID = "selected_contact_id"
    }
}
