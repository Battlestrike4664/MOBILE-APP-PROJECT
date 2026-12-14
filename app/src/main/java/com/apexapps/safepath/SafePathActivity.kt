package com.apexapps.safepath

import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity

abstract class SafePathActivity : ComponentActivity() {
    protected fun showScreen(title: String, selectedTab: Int = 0): LinearLayout {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val heading = text(title, 25f).apply {
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(20), dp(14), dp(20), dp(10))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                isAccessibilityHeading = true
            }
        }
        root.addView(heading)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(2), dp(20), dp(20))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        if (selectedTab != 0) {
            val tabs = layoutInflater.inflate(R.layout.view_bottom_navigation, root, false)
            root.addView(tabs)
            val routes = listOf(
                R.id.nav_spots to SpotListActivity::class.java,
                R.id.nav_safe_walk to SafeWalkActivity::class.java,
                R.id.nav_my_reports to MyReportsActivity::class.java,
                R.id.nav_contacts to TrustedContactsActivity::class.java,
            )
            routes.forEach { (tabId, destination) ->
                tabs.findViewById<Button>(tabId).apply {
                    isSelected = tabId == selectedTab
                    if (isSelected) {
                        setTypeface(typeface, Typeface.BOLD)
                        val tint = android.util.TypedValue()
                        if (theme.resolveAttribute(android.R.attr.colorAccent, tint, true)) {
                            setTextColor(tint.data)
                        }
                    }
                    setOnClickListener {
                        if (tabId != selectedTab) {
                            startActivity(Intent(this@SafePathActivity, destination).apply {
                                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            })
                        }
                    }
                }
            }
        }

        setContentView(root)
        return content
    }

    protected fun text(value: String, size: Float = 16f): TextView = TextView(this).apply {
        text = value
        textSize = size
        setPadding(0, dp(4), 0, dp(4))
    }

    protected fun button(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    protected fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
