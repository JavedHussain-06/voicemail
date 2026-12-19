package com.personal.voicemail.contacts

/**
 * Speed dial: keys 2 to 9 (1 is voicemail), each holding one number. A person is on at most one key, whichever of
 * their numbers it holds. "Person" means a contact's numbers together; a number with no contact stands alone.
 */
object SpeedDialRules {
    val KEYS = 2..9

    /** What makes two written numbers the same line: the last ten digits. Codes such as *121# are kept whole. */
    fun line(number: String): String {
        val kept = number.filter { it.isDigit() || it == '*' || it == '#' }
        return if (kept.all { it.isDigit() }) kept.takeLast(10) else kept
    }

    fun sameLine(a: String, b: String) = line(a).isNotEmpty() && line(a) == line(b)

    private fun holds(number: String, numbers: Collection<String>) = numbers.any { sameLine(it, number) }

    /** The key that holds one of [numbers], if any. */
    fun keyOf(map: Map<Int, String>, numbers: Collection<String>): Int? =
        map.keys.sorted().firstOrNull { holds(map.getValue(it), numbers) }

    /** True if [key] is taken by someone who is not the person with [numbers]. */
    fun takenByOther(map: Map<Int, String>, key: Int, numbers: Collection<String>): Boolean =
        map[key]?.let { !holds(it, numbers) } == true

    /** Puts [number] on [key], replacing whoever was there, and takes this person off every other key. */
    fun assign(map: Map<Int, String>, key: Int, number: String, personNumbers: Collection<String>): Map<Int, String> {
        if (key !in KEYS || line(number).isEmpty()) return map
        return remove(map, personNumbers + number) + (key to number)
    }

    /** Takes this person off every key. */
    fun remove(map: Map<Int, String>, personNumbers: Collection<String>): Map<Int, String> =
        map.filterValues { !holds(it, personNumbers) }

    /** Keeps only the lowest key of each person, for assignments made before the one-key rule. */
    fun withoutRepeats(map: Map<Int, String>, personOf: (String) -> Any = ::line): Map<Int, String> {
        val seen = HashSet<Any>()
        return map.keys.filter { it in KEYS }.sorted()
            .filter { line(map.getValue(it)).isNotEmpty() && seen.add(personOf(map.getValue(it))) }
            .associateWith { map.getValue(it) }
    }
}
