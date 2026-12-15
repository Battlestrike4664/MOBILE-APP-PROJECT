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

// Member A: add, view, edit and delete trusted contacts stored locally in Room.
class TrustedContactsActivity : SafePathActivity() {
    private val contacts by lazy { AppDatabase.get(this).contactDao() }
    private lateinit var contactList: LinearLayout
    private lateinit var formHeading: TextView
    private lateinit var nickname: EditText
    private lateinit var nicknameHelper: TextView
    private lateinit var phone: EditText
    private lateinit var phoneHelper: TextView
    private lateinit var save: Button
    private lateinit var cancel: Button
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
            filters = arrayOf(InputFilter.LengthFilter(ContactValidator.MAX_NICKNAME + 10))
            doAfterTextChanged {
                background = inputFieldBackground(hasError = false)
                nicknameHelper.text = NICKNAME_HELPER
                nicknameHelper.setTextColor(palette.textSecondary)
            }
        }
        formCard.addView(nickname, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        nicknameHelper = TextView(this).apply {
            text = NICKNAME_HELPER
            textSize = 12.5f
            setTextColor(colors.textSecondary)
            setPadding(dp(2), dp(4), dp(2), dp(2))
        }
        formCard.addView(nicknameHelper)

        formCard.addView(fieldLabel("Mobile number").apply { setPadding(0, dp(10), 0, dp(4)) })
        phone = styledEditText("012-345 6789").apply {
            inputType = InputType.TYPE_CLASS_PHONE
            filters = arrayOf(InputFilter.LengthFilter(25))
            doAfterTextChanged {
                background = inputFieldBackground(hasError = false)
                phoneHelper.text = PHONE_HELPER
                phoneHelper.setTextColor(palette.textSecondary)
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

        cancel = outlinedButton("Cancel") { resetForm() }
        formCard.addView(
            cancel,
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) },
        )

        body.addView(
            formCard,
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(14) },
        )

        body.addView(View(this), LinearLayout.LayoutParams(MATCH_PARENT, dp(12), 1f))
        body.addView(footerCaption("Contacts stay on this phone only. They are never uploaded."))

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
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, 0, 0, dp(4))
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
            contactList.addView(
                emptyCard,
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(4) },
            )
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
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colors.textPrimary)
            })
            infoCol.addView(TextView(this).apply {
                text = ContactValidator.format(contact.phone)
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
            card.addView(
                deleteBtn,
                LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(2) },
            )

            contactList.addView(
                card,
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    topMargin = if (index == 0) dp(4) else dp(10)
                },
            )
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
        phone.setText(ContactValidator.format(contact.phone))
        clearFieldErrors()
        updateEditLabels()
        nickname.requestFocus()
        nickname.setSelection(nickname.text.length)
    }

    private fun saveContact() {
        val rawNickname = nickname.text.toString()
        val rawPhone = phone.text.toString()
        val nameErr = ContactValidator.nicknameError(rawNickname)
        val phoneErr = ContactValidator.phoneError(rawPhone)

        if (nameErr != null) {
            nickname.background = inputFieldBackground(hasError = true)
            nicknameHelper.text = nameErr
            nicknameHelper.setTextColor(palette.danger)
            nickname.error = nameErr
        }
        if (phoneErr != null) {
            phone.background = inputFieldBackground(hasError = true)
            phoneHelper.text = phoneErr
            phoneHelper.setTextColor(palette.danger)
            phone.error = phoneErr
        }
        if (nameErr != null) {
            nickname.requestFocus()
            return
        }
        if (phoneErr != null) {
            phone.requestFocus()
            return
        }

        val cleanName = rawNickname.trim()
        val cleanPhone = ContactValidator.normalize(rawPhone)
        val currentId = editingId

        lifecycleScope.launch {
            updatePrimaryButtonEnabled(save, enabled = false)
            updateOutlinedButtonEnabled(cancel, enabled = false)
            try {
                val existing = contacts.findByPhone(cleanPhone)
                if (existing != null && existing.id != currentId) {
                    val dupMsg = "This number is already saved as ${existing.nickname}."
                    phone.background = inputFieldBackground(hasError = true)
                    phoneHelper.text = dupMsg
                    phoneHelper.setTextColor(palette.danger)
                    phone.error = dupMsg
                    phone.requestFocus()
                    return@launch
                }

                val contact = TrustedContact(currentId, cleanName, cleanPhone)
                if (contact.id == 0L) {
                    contacts.insert(contact)
                    message("Contact saved on this phone.")
                } else if (contacts.update(contact) == 0) {
                    message("This contact was already removed.")
                } else {
                    message("Contact updated.")
                }
                resetForm()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message("Could not save the contact. Try again.")
            } finally {
                updatePrimaryButtonEnabled(save, enabled = true)
                updateOutlinedButtonEnabled(cancel, enabled = true)
            }
        }
    }

    private fun requestDeletion(contact: TrustedContact) {
        AlertDialog.Builder(this)
            .setTitle("Delete ${contact.nickname}?")
            .setMessage("This removes the contact from this phone. You can add it again later.")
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
            .show()
    }

    private fun resetForm() {
        editingId = 0L
        nickname.text.clear()
        phone.text.clear()
        clearFieldErrors()
        updateEditLabels()
    }

    private fun clearFieldErrors() {
        nickname.error = null
        phone.error = null
        nickname.background = inputFieldBackground(hasError = false)
        phone.background = inputFieldBackground(hasError = false)
        nicknameHelper.text = NICKNAME_HELPER
        nicknameHelper.setTextColor(palette.textSecondary)
        phoneHelper.text = PHONE_HELPER
        phoneHelper.setTextColor(palette.textSecondary)
    }

    private fun updateEditLabels() {
        val editing = editingId != 0L
        formHeading.text = if (editing) "Edit contact" else "Add a contact"
        save.text = if (editing) "Update contact" else "Save contact"
        cancel.visibility = if (editing) View.VISIBLE else View.GONE
    }

    private fun message(value: String) {
        Toast.makeText(this, value, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val NICKNAME_HELPER = "Who should get your Safe Walk link"
        const val PHONE_HELPER = "Enter a Malaysian mobile number, such as 012-345 6789."
    }
}
