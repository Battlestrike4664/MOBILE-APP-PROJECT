package com.apexapps.safepath

import android.app.AlertDialog
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class TrustedContactsActivity : SafePathActivity() {
    private val contacts by lazy { AppDatabase.get(this).contactDao() }
    private lateinit var contactList: LinearLayout
    private lateinit var formHeading: TextView
    private lateinit var nickname: EditText
    private lateinit var phone: EditText
    private lateinit var save: Button
    private lateinit var cancel: Button
    private var editingId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val body = showScreen("Trusted contacts", R.id.nav_contacts)
        contactList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(contactList)
        formHeading = text("Add a contact", 20f)
        body.addView(formHeading)

        nickname = EditText(this).apply {
            hint = "Nickname"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine(true)
            filters = arrayOf(InputFilter.LengthFilter(60))
        }
        body.addView(nickname)
        phone = EditText(this).apply {
            hint = "Mobile number"
            inputType = InputType.TYPE_CLASS_PHONE
            setSingleLine(true)
            filters = arrayOf(InputFilter.LengthFilter(25))
        }
        body.addView(phone)
        body.addView(text("Enter a Malaysian mobile number, such as 012-345 6789.", 14f))
        save = button("Save contact", ::saveContact)
        body.addView(save)
        cancel = button("Cancel edit") { resetForm() }
        body.addView(cancel)
        body.addView(text("Contacts stay on this phone only.", 14f))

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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("contact_id", editingId)
        outState.putString("nickname", nickname.text.toString())
        outState.putString("phone", phone.text.toString())
    }

    private fun renderContactList(items: List<TrustedContact>) {
        contactList.removeAllViews()
        if (items.isEmpty()) {
            contactList.addView(text("Add someone you trust to get started."))
            return
        }
        items.forEach { contact ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            card.addView(text(contact.nickname, 18f))
            card.addView(text(contact.phone))
            val actions = LinearLayout(this)
            actions.addView(button("Edit") { editContact(contact) }, actionLayout())
            actions.addView(button("Delete") { requestDeletion(contact) }, actionLayout())
            card.addView(actions)
            contactList.addView(card)
        }
    }

    private fun renderReadError() {
        contactList.removeAllViews()
        contactList.addView(text("Could not load contacts. Open Contacts again to retry."))
    }

    private fun actionLayout() = LinearLayout.LayoutParams(
        0,
        LinearLayout.LayoutParams.WRAP_CONTENT,
        1f,
    )

    private fun editContact(contact: TrustedContact) {
        if (!save.isEnabled) return
        editingId = contact.id
        nickname.setText(contact.nickname)
        phone.setText(contact.phone)
        nickname.error = null
        phone.error = null
        updateEditLabels()
        nickname.requestFocus()
        nickname.setSelection(nickname.text.length)
    }

    private fun saveContact() {
        val displayName = nickname.text.toString().trim()
        if (displayName.isEmpty()) {
            nickname.error = "Enter a nickname."
            nickname.requestFocus()
            return
        }
        val mobileNumber = normalizeMalaysianMobile(phone.text.toString())
        if (mobileNumber == null) {
            phone.error = "Enter a valid Malaysian mobile number."
            phone.requestFocus()
            return
        }

        val contact = TrustedContact(editingId, displayName, mobileNumber)
        lifecycleScope.launch {
            save.isEnabled = false
            cancel.isEnabled = false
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
                save.isEnabled = true
                cancel.isEnabled = true
            }
        }
    }

    private fun requestDeletion(contact: TrustedContact) {
        AlertDialog.Builder(this)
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
            .show()
    }

    private fun resetForm() {
        editingId = 0
        nickname.text.clear()
        phone.text.clear()
        nickname.error = null
        phone.error = null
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
}
