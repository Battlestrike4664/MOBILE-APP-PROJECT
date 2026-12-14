package com.apexapps.safepath

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class SafeWalkActivity : SafePathActivity() {
    private lateinit var tracker: LocationTracker
    private lateinit var contactChoices: RadioGroup
    private lateinit var contactStatus: TextView
    private lateinit var locationStatus: TextView
    private lateinit var linkPreview: TextView
    private lateinit var getLocation: Button
    private lateinit var shareLocation: Button
    private var selectedContactId: Long? = null
    private var locationLink: String? = null

    private val requestLocationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (tracker.hasLocationPermission()) {
            findLocation()
        } else {
            locationStatus.text =
                "Location access was declined. Tap Get my location to retry or allow location in Settings."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tracker = LocationTracker(this)
        val body = showScreen("Safe Walk", R.id.nav_safe_walk)

        body.addView(text("Ready to walk", 24f))
        body.addView(text("Choose a trusted contact and preview a one-time map link."))
        val contactHeading = text("Send to", 18f)
        contactHeading.setPadding(0, dp(20), 0, dp(4))
        body.addView(contactHeading)
        contactStatus = text("Loading contacts…")
        body.addView(contactStatus)
        contactChoices = RadioGroup(this)
        body.addView(contactChoices)

        getLocation = button("Get my location") {
            if (tracker.hasLocationPermission()) {
                findLocation()
            } else {
                requestLocationPermission.launch(arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ))
            }
        }
        getLocation.isEnabled = false
        body.addView(getLocation)

        locationStatus = text(START_STATUS, 14f)
        body.addView(locationStatus)
        linkPreview = text("", 14f).apply {
            setTextIsSelectable(true)
            visibility = View.GONE
        }
        body.addView(linkPreview)

        shareLocation = button("Share my location") { openSharesheet() }.apply {
            isEnabled = false
        }
        body.addView(shareLocation)
        body.addView(text("Choose the app and recipient in the phone’s share sheet. SafePath keeps this link on the screen until you leave.", 14f))

        val contactDao = AppDatabase.get(this).contactDao()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                contactDao.observeAll().collect { renderContacts(it) }
            }
        }
    }

    override fun onStop() {
        tracker.cancel()
        clearPreview(START_STATUS)
        super.onStop()
    }

    private fun renderContacts(contacts: List<TrustedContact>) {
        contactChoices.removeAllViews()
        if (contacts.none { it.id == selectedContactId }) {
            selectedContactId = null
            tracker.cancel()
            clearPreview(START_STATUS)
        }

        contactStatus.text = if (contacts.isEmpty()) {
            "Add a trusted contact in Contacts to start."
        } else {
            "Choose your intended recipient."
        }

        for (contact in contacts) {
            val choice = RadioButton(this).apply {
                id = View.generateViewId()
                text = "${contact.nickname}\n${contact.phone}"
                contentDescription = "Select ${contact.nickname}"
            }
            contactChoices.addView(choice)
            if (contact.id == selectedContactId) contactChoices.check(choice.id)
            choice.setOnClickListener {
                if (selectedContactId != contact.id) {
                    selectedContactId = contact.id
                    tracker.cancel()
                    clearPreview(START_STATUS)
                }
            }
        }
        getLocation.isEnabled = selectedContactId != null
    }

    private fun findLocation() {
        if (selectedContactId == null) return
        clearPreview("Finding your current location…")
        getLocation.isEnabled = false
        tracker.requestPosition { position ->
            getLocation.isEnabled = selectedContactId != null
            if (position == null) {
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
            locationStatus.text = "Location ready · $permission$estimate"
            locationLink = link
            linkPreview.text = link
            linkPreview.visibility = View.VISIBLE
            shareLocation.isEnabled = true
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

    private fun clearPreview(status: String) {
        locationLink = null
        linkPreview.text = ""
        linkPreview.visibility = View.GONE
        shareLocation.isEnabled = false
        getLocation.isEnabled = selectedContactId != null
        locationStatus.text = status
    }

    private companion object {
        const val START_STATUS = "Location permission is requested when you tap Get my location."
    }
}
