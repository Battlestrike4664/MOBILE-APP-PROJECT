package com.apexapps.safepath

import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.max

data class SafePathPalette(
    val darkMode: Boolean,
    val screenBg: Int,
    val surface: Int,
    val border: Int,
    val inputBorder: Int,
    val primary: Int,
    val primaryDisabled: Int,
    val primarySoft: Int,
    val primaryText: Int,
    val onPrimary: Int,
    val danger: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val navBarBg: Int,
    val navDivider: Int,
    val rippleOnLight: Int,
    val rippleOnPrimary: Int,
)

// Member A: shared screen shell, palette, and bottom navigation bar.
abstract class SafePathActivity : ComponentActivity() {
    protected val palette: SafePathPalette
        get() {
            val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            return if (isDark) {
                SafePathPalette(
                    darkMode = true,
                    screenBg = Color.rgb(18, 24, 23),
                    surface = Color.rgb(28, 38, 36),
                    border = Color.rgb(46, 62, 59),
                    inputBorder = Color.rgb(61, 81, 77),
                    primary = Color.rgb(15, 131, 126),
                    primaryDisabled = Color.rgb(46, 82, 80),
                    primarySoft = Color.rgb(26, 58, 55),
                    primaryText = Color.rgb(126, 216, 206),
                    onPrimary = Color.WHITE,
                    danger = Color.rgb(242, 122, 114),
                    textPrimary = Color.rgb(241, 245, 244),
                    textSecondary = Color.rgb(159, 177, 173),
                    navBarBg = Color.rgb(24, 33, 31),
                    navDivider = Color.rgb(42, 56, 53),
                    rippleOnLight = Color.argb(36, 126, 216, 206),
                    rippleOnPrimary = Color.argb(48, 255, 255, 255),
                )
            } else {
                SafePathPalette(
                    darkMode = false,
                    screenBg = Color.rgb(251, 248, 243),
                    surface = Color.WHITE,
                    border = Color.rgb(230, 226, 220),
                    inputBorder = Color.rgb(208, 207, 202),
                    primary = Color.rgb(11, 107, 103),
                    primaryDisabled = Color.rgb(141, 187, 185),
                    primarySoft = Color.rgb(217, 237, 236),
                    primaryText = Color.rgb(11, 107, 103),
                    onPrimary = Color.WHITE,
                    danger = Color.rgb(184, 38, 29),
                    textPrimary = Color.rgb(24, 35, 46),
                    textSecondary = Color.rgb(93, 102, 111),
                    navBarBg = Color.WHITE,
                    navDivider = Color.rgb(234, 230, 223),
                    rippleOnLight = Color.argb(28, 11, 107, 103),
                    rippleOnPrimary = Color.argb(48, 255, 255, 255),
                )
            }
        }

    protected fun showScreen(
        title: String,
        selectedTab: Int = 0,
        showBack: Boolean = false,
    ): LinearLayout {
        val colors = palette
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(colors.screenBg)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(if (showBack) 8 else 16), dp(12), dp(12), dp(10))
            setBackgroundColor(colors.screenBg)
        }
        if (showBack) {
            val backButton = ImageButton(this).apply {
                setImageResource(R.drawable.ic_back)
                imageTintList = ColorStateList.valueOf(colors.textPrimary)
                contentDescription = "Navigate back"
                background = borderlessRipple(colors.rippleOnLight)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setOnClickListener { finish() }
            }
            header.addView(
                backButton,
                LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(4) },
            )
        }
        val heading = TextView(this).apply {
            text = title
            textSize = 22f
            setTextColor(colors.textPrimary)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(if (showBack) 0 else 4), dp(2), dp(8), dp(2))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                isAccessibilityHeading = true
            }
        }
        header.addView(heading, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        root.addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val bodyFrame = FrameLayout(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(24))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            isVerticalScrollBarEnabled = false
            addView(content, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        bodyFrame.addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(bodyFrame, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        var navContainer: LinearLayout? = null
        if (selectedTab != 0) {
            val container = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(colors.navBarBg)
            }
            val divider = View(this).apply { setBackgroundColor(colors.navDivider) }
            container.addView(divider, LinearLayout.LayoutParams(MATCH_PARENT, dp(1)))

            val tabs = layoutInflater.inflate(R.layout.view_bottom_navigation, container, false)
            container.addView(tabs)

            // Member A standalone branch: only Contacts is present; other tabs belong to Members C, D, E on main.
            val tabItems = listOf(
                Triple(R.id.nav_spots, R.drawable.ic_nav_spots, "Spots belongs to Member D (see main branch)."),
                Triple(R.id.nav_safe_walk, R.drawable.ic_nav_safe_walk, "Safe Walk belongs to Member C (see main branch)."),
                Triple(R.id.nav_my_reports, R.drawable.ic_nav_my_reports, "My reports belongs to Member E (see main branch)."),
                Triple(R.id.nav_contacts, R.drawable.ic_nav_contacts, ""),
            )
            tabItems.forEach { (tabId, iconRes, notice) ->
                tabs.findViewById<Button>(tabId).apply {
                    val active = tabId == selectedTab
                    isSelected = active
                    typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(if (active) colors.primaryText else colors.textSecondary)
                    setCompoundDrawables(null, navIconDrawable(iconRes, active, colors), null, null)
                    setOnClickListener {
                        if (tabId != selectedTab && notice.isNotEmpty()) {
                            Toast.makeText(this@SafePathActivity, notice, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            root.addView(container, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            navContainer = container
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            header.setPadding(
                dp(if (showBack) 8 else 16) + bars.left,
                dp(12) + bars.top,
                dp(12) + bars.right,
                dp(10),
            )
            if (navContainer != null) {
                navContainer.setPadding(bars.left, 0, bars.right, bars.bottom)
                bodyFrame.setPadding(bars.left, 0, bars.right, max(0, ime.bottom - bars.bottom))
            } else {
                bodyFrame.setPadding(bars.left, 0, bars.right, max(bars.bottom, ime.bottom))
            }
            insets
        }

        setContentView(root)
        return content
    }

    private fun navIconDrawable(iconRes: Int, active: Boolean, colors: SafePathPalette): Drawable {
        val pillWidth = dp(56)
        val pillHeight = dp(28)
        val iconSize = dp(20)
        val pillBg = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(if (active) colors.primarySoft else Color.TRANSPARENT)
        }
        val rawIcon = requireNotNull(ContextCompat.getDrawable(this, iconRes)).mutate()
        DrawableCompat.setTint(rawIcon, if (active) colors.primaryText else colors.textSecondary)
        val layer = LayerDrawable(arrayOf(pillBg, rawIcon))
        val hInset = (pillWidth - iconSize) / 2
        val vInset = (pillHeight - iconSize) / 2
        layer.setLayerInset(1, hInset, vInset, hInset, vInset)
        layer.setBounds(0, 0, pillWidth, pillHeight)
        return layer
    }

    protected fun footerCaption(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 12.5f
        gravity = Gravity.CENTER_HORIZONTAL
        setTextColor(palette.textSecondary)
        setPadding(dp(8), dp(14), dp(8), dp(8))
    }

    protected fun primaryButton(label: String, onClick: () -> Unit): Button {
        val colors = palette
        return Button(this).apply {
            text = label
            textSize = 15f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colors.onPrimary)
            minHeight = dp(50)
            minimumHeight = dp(50)
            stateListAnimator = null
            setPadding(dp(20), dp(12), dp(20), dp(12))
            background = primaryButtonBackground(enabled = true)
            setOnClickListener { onClick() }
        }
    }

    protected fun updatePrimaryButtonEnabled(button: Button, enabled: Boolean) {
        button.isEnabled = enabled
        button.background = primaryButtonBackground(enabled)
    }

    private fun primaryButtonBackground(enabled: Boolean): Drawable {
        val colors = palette
        val shape = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(if (enabled) colors.primary else colors.primaryDisabled)
        }
        return if (enabled) {
            RippleDrawable(ColorStateList.valueOf(colors.rippleOnPrimary), shape, null)
        } else {
            shape
        }
    }

    protected fun outlinedButton(label: String, onClick: () -> Unit): Button {
        val colors = palette
        return Button(this).apply {
            text = label
            textSize = 14.5f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colors.primaryText)
            minHeight = dp(46)
            minimumHeight = dp(46)
            stateListAnimator = null
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = outlinedButtonBackground(enabled = true)
            setOnClickListener { onClick() }
        }
    }

    protected fun updateOutlinedButtonEnabled(button: Button, enabled: Boolean) {
        val colors = palette
        button.isEnabled = enabled
        button.alpha = if (enabled) 1f else 0.45f
        button.setTextColor(colors.primaryText)
        button.background = outlinedButtonBackground(enabled)
    }

    private fun outlinedButtonBackground(enabled: Boolean): Drawable {
        val colors = palette
        val shape = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(colors.surface)
            setStroke(dp(1), if (enabled) colors.primary else colors.border)
        }
        return RippleDrawable(ColorStateList.valueOf(colors.rippleOnLight), shape, null)
    }

    protected fun cardContainer(
        fillColor: Int = palette.surface,
        strokeColor: Int = palette.border,
        strokeWidthDp: Int = 1,
        cornerDp: Int = 16,
        paddingDp: Int = 16,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val pad = dp(paddingDp)
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            cornerRadius = dp(cornerDp).toFloat()
            setColor(fillColor)
            if (strokeWidthDp > 0) setStroke(dp(strokeWidthDp), strokeColor)
        }
    }

    protected fun styledEditText(hintText: String, singleLine: Boolean = true): EditText {
        val colors = palette
        return EditText(this).apply {
            hint = hintText
            textSize = 15f
            setTextColor(colors.textPrimary)
            setHintTextColor(colors.textSecondary)
            setSingleLine(singleLine)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = inputFieldBackground(hasError = false)
        }
    }

    protected fun inputFieldBackground(hasError: Boolean = false): Drawable {
        val colors = palette
        return GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(colors.surface)
            setStroke(
                if (hasError) dp(2) else dp(1),
                if (hasError) colors.danger else colors.inputBorder,
            )
        }
    }

    protected fun borderlessRipple(rippleColor: Int): Drawable {
        val mask = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask)
    }

    protected fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
