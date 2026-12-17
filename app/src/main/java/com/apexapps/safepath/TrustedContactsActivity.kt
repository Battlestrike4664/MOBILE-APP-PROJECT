package com.apexapps.safepath

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class TrustedContactsActivity : SafePathActivity() {
    private val contacts by lazy { AppDatabase.get(this).contactDao() }
    private lateinit var contactList: LinearLayout
    private lateinit var formHeading: TextView
    private lateinit var nickname: EditText
    private lateinit var phone: EditText
    private lateinit var phoneHelper: TextView
    private lateinit var save: Button
    private lateinit var cancel: Button
    private var deleteDialog: AlertDialog? = null
    private var editingId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val colors = palette

        val body = showScreen("Trusted contacts", R.id.nav_contacts)
        contactList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(contactList)

        val formCard = cardContainer(paddingDp = 16)
        formHeading = TextView(this).apply {
            text = "Add a contact"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colors.textPrimary)
            setPadding(0, 0, 0, dp(10))
        }
        formCard.addView(formHeading)

        formCard.addView(fieldLabel("Nickname"))
        nickname = styledEditText("e.g. Kak Ain").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            filters = arrayOf(InputFilter.LengthFilter(60))
            doAfterTextChanged {
                background = inputFieldBackground(hasError = false)
            }
        }
        formCard.addView(nickname, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        formCard.addView(fieldLabel("Mobile number").apply { setPadding(0, dp(12), 0, dp(4)) })
        phone = styledEditText("012-345 6789").apply {
            inputType = InputType.TYPE_CLASS_PHONE
            filters = arrayOf(InputFilter.LengthFilter(25))
            doAfterTextChanged {
                background = inputFieldBackground(hasError = false)
                phoneHelper.setTextColor(palette.textSecondary)
                phoneHelper.text = PHONE_HELPER
            }
        }
        formCard.addView(phone, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        phoneHelper = TextView(this).apply {
            text = PHONE_HELPER
            textSize = 12.5f
            setTextColor(colors.textSecondary)
            setPadding(dp(2), dp(6), dp(2), dp(14))
        }
        formCard.addView(phoneHelper)

        save = primaryButton("Save contact", ::saveContact)
        formCard.addView(save, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        cancel = outlinedButton("Cancel edit") { resetForm() }
        formCard.addView(cancel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(8)
        })

        body.addView(formCard, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(14)
        })

        body.addView(View(this), LinearLayout.LayoutParams(MATCH_PARENT, dp(12), 1f))
        body.addView(footerCaption("Contacts stay on this phone only."))

        editingId = savedInstanceState?.getLong("contact_id") ?: 0L
        nickname.setText(savedInstanceState?.getString("nickname").orEmpty())
        phone.setText(savedInstanceState?.getString("phone").orEmpty())
        updateEditLabels()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                contacts.observeAll()
                    .catch { renderReadError() }
                    .collect { renderContactList(it) }
            }
        }
    }

    private fun fieldLabel(label: String): TextView = TextView(this).apply {
        text = label
        textSize = 12.5f
        setTextColor(palette.textSecondary)
        setTypeface(Typeface.DEFAULT_BOLD)
        setPadding(0, 0, 0, dp(4))
    }

    override fun onDestroy() {
        deleteDialog?.dismiss()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("contact_id", editingId)
        outState.putString("nickname", nickname.text.toString())
        outState.putString("phone", phone.text.toString())
    }

    private fun renderContactList(items: List<TrustedContact>) {
        val colors = palette
        contactList.removeAllViews()
        if (items.isEmpty()) {
            val emptyCard = cardContainer(paddingDp = 16)
            emptyCard.addView(TextView(this).apply {
                text = "Add someone you trust to get started."
                textSize = 14.5f
                setTextColor(colors.textSecondary)
            })
            contactList.addView(emptyCard, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = dp(4)
            })
            return
        }
        items.forEachIndexed { index, contact ->
            val card = cardContainer(paddingDp = 14).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val infoCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            infoCol.addView(TextView(this).apply {
                text = contact.nickname
                textSize = 15.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(colors.textPrimary)
            })
            infoCol.addView(TextView(this).apply {
                text = contact.phone
                textSize = 13.5f
                setTextColor(colors.textSecondary)
                setPadding(0, dp(2), 0, 0)
            })
            card.addView(infoCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

            val editBtn = ImageButton(this).apply {
                setImageResource(R.drawable.ic_edit)
                imageTintList = ColorStateList.valueOf(colors.primaryText)
                contentDescription = "Edit ${contact.nickname}"
                background = borderlessRipple(colors.rippleOnLight)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                setOnClickListener { editContact(contact) }
            }
            val deleteBtn = ImageButton(this).apply {
                setImageResource(R.drawable.ic_delete)
                imageTintList = ColorStateList.valueOf(colors.danger)
                contentDescription = "Delete ${contact.nickname}"
                background = borderlessRipple(colors.rippleOnLight)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                setOnClickListener { requestDeletion(contact) }
            }
            card.addView(editBtn, LinearLayout.LayoutParams(dp(42), dp(42)))
            card.addView(deleteBtn, LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                marginStart = dp(2)
            })

            contactList.addView(card, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = if (index == 0) dp(4) else dp(10)
            })
        }
    }

    private fun renderReadError() {
        contactList.removeAllViews()
        val errorCard = cardContainer(paddingDp = 16)
        errorCard.addView(TextView(this).apply {
            text = "Could not load contacts. Open Contacts again to retry."
            textSize = 14.5f
            setTextColor(palette.danger)
        })
        contactList.addView(errorCard)
    }

    private fun editContact(contact: TrustedContact) {
        if (!save.isEnabled) return
        editingId = contact.id
        nickname.setText(contact.nickname)
        phone.setText(contact.phone)
        nickname.error = null
        phone.error = null
        nickname.background = inputFieldBackground(hasError = false)
        phone.background = inputFieldBackground(hasError = false)
        phoneHelper.setTextColor(palette.textSecondary)
        phoneHelper.text = PHONE_HELPER
        updateEditLabels()
        nickname.requestFocus()
        nickname.setSelection(nickname.text.length)
    }

    private fun saveContact() {
        val displayName = nickname.text.toString().trim()
        if (displayName.isEmpty()) {
            nickname.background = inputFieldBackground(hasError = true)
            nickname.error = "Enter a nickname."
            nickname.requestFocus()
            return
        }
        val mobileNumber = normalizeMalaysianMobile(phone.text.toString())
        if (mobileNumber == null) {
            phone.background = inputFieldBackground(hasError = true)
            phoneHelper.setTextColor(palette.danger)
            phoneHelper.text = PHONE_HELPER
            phone.error = "Enter a valid Malaysian mobile number."
            phone.requestFocus()
            return
        }

        val contact = TrustedContact(editingId, displayName, mobileNumber)
        lifecycleScope.launch {
            updatePrimaryButtonEnabled(save, false)
            updateOutlinedButtonEnabled(cancel, false)
            try {
                if (contact.id == 0L) {
                    contacts.insert(contact)
                } else if (contacts.update(contact) == 0) {
                    message("This contact was already removed.")
                    resetForm()
                    return@launch
                }
                message("Contact saved.")
                resetForm()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message("Could not save the contact. Try again.")
            } finally {
                updatePrimaryButtonEnabled(save, true)
                updateOutlinedButtonEnabled(cancel, true)
            }
        }
    }

    private fun requestDeletion(contact: TrustedContact) {
        deleteDialog?.dismiss()
        deleteDialog = AlertDialog.Builder(this)
            .setTitle("Delete contact?")
            .setMessage("Remove ${contact.nickname} from this phone?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    try {
                        val deleted = contacts.delete(contact)
                        if (editingId == contact.id) resetForm()
                        message(if (deleted > 0) "Contact deleted." else "Contact already removed.")
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        message("Could not delete the contact. Try again.")
                    }
                }
            }
            .create()
        deleteDialog?.show()
    }

    private fun resetForm() {
        editingId = 0
        nickname.text.clear()
        phone.text.clear()
        nickname.error = null
        phone.error = null
        nickname.background = inputFieldBackground(hasError = false)
        phone.background = inputFieldBackground(hasError = false)
        phoneHelper.setTextColor(palette.textSecondary)
        phoneHelper.text = PHONE_HELPER
        updateEditLabels()
    }

    private fun updateEditLabels() {
        val editing = editingId != 0L
        formHeading.text = if (editing) "Edit contact" else "Add a contact"
        save.text = if (editing) "Save changes" else "Save contact"
        cancel.visibility = if (editing) View.VISIBLE else View.GONE
    }

    private fun message(value: String) {
        Toast.makeText(this, value, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val PHONE_HELPER = "Enter a Malaysian mobile number, such as 012-345 6789."
    }
}
