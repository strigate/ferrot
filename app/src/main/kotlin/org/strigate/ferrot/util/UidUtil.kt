package org.strigate.ferrot.util

import com.github.f4b6a3.uuid.UuidCreator

object UidUtil {
    private const val UUID_PATTERN =
        "[0-9a-f]{8}-[0-9a-f]{4}-%s[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"
    private val uidPattern = Regex(UUID_PATTERN.format("4") + UUID_PATTERN.format("7"))

    fun isValid(uid: String): Boolean = uidPattern.matches(uid)

    fun generateUid(): String {
        val randomBased = UuidCreator.getRandomBased().toString()
        val timeOrderedEpoch = UuidCreator.getTimeOrderedEpoch().toString()
        return "$randomBased$timeOrderedEpoch"
    }
}
