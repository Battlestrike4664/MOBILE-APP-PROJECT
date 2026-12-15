package com.apexapps.safepath

// Member A: checks, normalizes, and formats trusted contact input before it reaches Room.
object ContactValidator {
    const val MAX_NICKNAME = 30

    // Returns an error message, or null when the nickname is valid.
    fun nicknameError(input: String): String? {
        val name = input.trim()
        return when {
            name.isEmpty() -> "Enter a nickname."
            name.length > MAX_NICKNAME -> "Keep the nickname under $MAX_NICKNAME characters."
            else -> null
        }
    }

    // Returns an error message, or null when the number is a valid Malaysian mobile number.
    fun phoneError(input: String): String? {
        if (input.isBlank()) return "Enter a mobile number."
        if (input.any { !it.isDigit() && it !in "+- " }) {
            return "Use digits only, such as 012-345 6789."
        }
        val local = normalize(input)
        val valid = local.startsWith("01") && local.length in 10..11
        return if (valid) null else "Enter a Malaysian mobile number, such as 012-345 6789."
    }

    // "+60 12-345 6789" becomes "0123456789". This canonical form is stored in Room.
    fun normalize(input: String): String {
        val digits = input.filter { it.isDigit() }
        return if (digits.startsWith("60")) "0" + digits.drop(2) else digits
    }

    // "0123456789" -> "012-345 6789", "01123456789" -> "011-2345 6789".
    fun format(local: String): String = when (local.length) {
        10 -> "${local.substring(0, 3)}-${local.substring(3, 6)} ${local.substring(6)}"
        11 -> "${local.substring(0, 3)}-${local.substring(3, 7)} ${local.substring(7)}"
        else -> local
    }
}
