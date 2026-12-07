package com.docvault.feature.people.domain

import java.text.Normalizer
import java.time.Instant

/**
 * A family member (section 14): a label for sorting papers, not a profile.
 * @property colorHex `#RRGGBB`, from the category palette.
 * @property documentCount documents that belong to them (filled by list queries; 0 otherwise).
 */
data class Person(
    val id: Long = 0,
    val name: String,
    val colorHex: String,
    val sortOrder: Int = 0,
    val createdAt: Instant = Instant.EPOCH,
    val documentCount: Int = 0,
) {
    /** The first character of the name, upper-cased, for the initial circle. */
    val initial: String
        get() {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) return "?"
            return String(Character.toChars(trimmed.codePointAt(0))).uppercase()
        }
}

/** Thrown when a person's name is already used (names are unique, case-insensitive). */
class PersonNameTakenException(name: String) :
    IllegalArgumentException("A family member named \"$name\" already exists")

/**
 * Whose documents a screen shows (Home, Documents, Reminders; D102: per screen, not saved).
 * [Shared] = documents with no one set (D103).
 */
sealed interface PersonFilter {
    data object Everyone : PersonFilter
    data object Shared : PersonFilter
    data class Of(val personId: Long) : PersonFilter

    /** True when a document of [personId] (null = no one) passes this filter. */
    fun matches(personId: Long?): Boolean = when (this) {
        Everyone -> true
        Shared -> personId == null
        is Of -> personId == this.personId
    }

    /** [Everyone] when this points at a person who no longer exists. */
    fun validIn(people: List<Person>): PersonFilter =
        if (this is Of && people.none { it.id == personId }) Everyone else this

    companion object {
        fun of(personId: Long?, sharedOnly: Boolean): PersonFilter = when {
            personId != null -> Of(personId)
            sharedOnly -> Shared
            else -> Everyone
        }
    }
}

/** Matching family members' names against free text (search words, text read from files). */
object PersonNames {

    /** Lower case, accents removed ("Ánjali" → "anjali"), for comparisons only. */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase()

    /** The words of [text] after [normalize] (letters and digits only). */
    fun words(text: String): List<String> = normalize(text).split(NON_WORD).filter { it.isNotEmpty() }

    /** People with a name word that starts with [word] (search: "ri" finds Riya). */
    fun startingWith(word: String, people: List<Person>): List<Person> {
        val needle = normalize(word)
        if (needle.isEmpty()) return emptyList()
        return people.filter { person -> words(person.name).any { it.startsWith(needle) } }
    }

    /**
     * The one person whose name appears in [text] as whole words: the full name, or its first word
     * when that has at least [MIN_FIRST_NAME] letters. Null when nobody or more than one person
     * matches (the "For: …" suggestion, section 14).
     */
    fun findIn(text: String, people: List<Person>): Person? {
        if (text.isBlank() || people.isEmpty()) return null
        val textWords = words(text)
        if (textWords.isEmpty()) return null
        val joined = " " + textWords.joinToString(" ") + " "
        val wordSet = textWords.toHashSet()
        val matches = people.filter { person ->
            val nameWords = words(person.name)
            if (nameWords.isEmpty()) return@filter false
            val full = " " + nameWords.joinToString(" ") + " "
            full in joined || (nameWords.first().length >= MIN_FIRST_NAME && nameWords.first() in wordSet)
        }
        return matches.singleOrNull()
    }

    private const val MIN_FIRST_NAME = 3
    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val NON_WORD = Regex("[^\\p{L}\\p{Nd}]+")
}
