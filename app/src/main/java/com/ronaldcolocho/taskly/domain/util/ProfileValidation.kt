package com.ronaldcolocho.taskly.domain.util

import java.util.Locale

enum class ProfileField { NAME, USERNAME, PHONE }

class ProfileFieldException(val field: ProfileField, message: String) : IllegalArgumentException(message)

private val usernamePattern = Regex("[a-z0-9][a-z0-9_]{2,23}")
private val phonePattern = Regex("\\+?[0-9 ()-]+")

fun normalizeUsername(raw: String): String = raw.trim().removePrefix("@").lowercase(Locale.ROOT)

fun isValidUsername(username: String): Boolean = usernamePattern.matches(username)

fun validateProfileName(name: String) {
    if (name.length !in 1..80 || name.any(Char::isISOControl)) {
        throw ProfileFieldException(ProfileField.NAME, "Escribe un nombre de 1 a 80 caracteres.")
    }
}

fun validateProfileUsername(username: String) {
    if (!isValidUsername(username)) {
        throw ProfileFieldException(
            ProfileField.USERNAME,
            "Usa de 3 a 24 letras, números o guiones bajos. Empieza con una letra o un número."
        )
    }
}

fun validateProfilePhone(raw: String): String {
    val phone = raw.trim()
    val normalized = normalizePhone(phone)
    if (phone.isNotEmpty() && (!phonePattern.matches(phone) || normalized.length != 8)) {
        throw ProfileFieldException(ProfileField.PHONE, "Escribe un teléfono de 8 dígitos de El Salvador.")
    }
    return normalized
}
