package dev.cleanroom.launcher.search

/** One phone number of a contact. [label] is the type label (mobile, home, ...). */
class PhoneNumber(val number: String, val label: String, val superPrimary: Boolean)

/** Which number a call or message button uses (spec 07 §2.4). */
sealed interface PhoneChoice {
    class Use(val number: String) : PhoneChoice
    class Pick(val numbers: List<PhoneNumber>) : PhoneChoice
    object None : PhoneChoice

    companion object {
        fun of(numbers: List<PhoneNumber>): PhoneChoice {
            val distinct = numbers.distinctBy { it.number.filter { c -> c.isDigit() || c == '+' } }
            return when {
                distinct.isEmpty() -> None
                distinct.any { it.superPrimary } -> Use(distinct.first { it.superPrimary }.number)
                distinct.size == 1 -> Use(distinct[0].number)
                else -> Pick(distinct)
            }
        }
    }
}
