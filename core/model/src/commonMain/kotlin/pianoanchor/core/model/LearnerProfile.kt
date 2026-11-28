package pianoanchor.core.model

import kotlin.time.Instant

/** The longest learner name, in characters: it has to fit a large picker button and a Settings row on a phone. */
public const val PROFILE_NAME_MAX_LENGTH: Int = 30

/**
 * One learner of the phone: [name] is what the picker and Settings show, [createdAt] orders the learners (oldest
 * first). Every learner has their own attempts, reviews, skill states and practice settings; pianos and latency
 * calibration are shared. [name] is [trimmed][toProfileName]: 1 to [PROFILE_NAME_MAX_LENGTH] characters, not blank.
 * [updatedAt] is when the name was last set (the creation time until a rename): the sync merge keeps the newer name.
 */
public data class LearnerProfile(
    val id: String,
    val name: String,
    val createdAt: Instant,
    val updatedAt: Instant = createdAt,
) {
    init {
        require(name == name.trim() && name.isNotEmpty() && name.length <= PROFILE_NAME_MAX_LENGTH) {
            "a learner name is 1 to $PROFILE_NAME_MAX_LENGTH characters, trimmed and not blank: \"$name\""
        }
    }
}

/**
 * This text as a learner name: surrounding whitespace is dropped. [IllegalArgumentException] when what is left is
 * empty or longer than [PROFILE_NAME_MAX_LENGTH].
 */
public fun String.toProfileName(): String =
    trim().also {
        require(it.isNotEmpty() && it.length <= PROFILE_NAME_MAX_LENGTH) {
            "a learner name is 1 to $PROFILE_NAME_MAX_LENGTH characters and not blank: \"$this\""
        }
    }
