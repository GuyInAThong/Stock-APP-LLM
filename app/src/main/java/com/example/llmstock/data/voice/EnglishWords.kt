package com.example.llmstock.data.voice

internal val EnglishWords = SpokenWords(
    numbers = mapOf(
        "a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
        "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
        "eighteen" to 18, "nineteen" to 19
    ),
    tens = mapOf("twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60),
    tensJoiner = null,
    dozen = setOf("dozen"),
    half = setOf("half"),
    separators = setOf("and", "then", "plus"),
    leading = setOf("i", "we", "i've", "bought", "got", "have", "the", "some", "add", "also", "my"),
    ignored = setOf("that", "which", "they", "it", "will", "um", "uh", "please"),
    containers = setOf(
        "pack", "packs", "packet", "packets", "bag", "bags", "box", "boxes", "bottle", "bottles",
        "carton", "cartons", "can", "cans", "tin", "tins", "jar", "jars", "bunch", "bunches"
    ),
    of = setOf("of"),
    measures = setOf(
        "l", "litre", "litres", "liter", "liters", "ml", "kg", "kilo", "kilos", "g", "gram", "grams",
        "percent", "%"
    ),
    expiry = phrases("expires", "expire", "expiring", "expiry", "best before", "best by", "use by", "use before"),
    lasting = phrases("good for", "good until", "good till", "lasts", "last for"),
    dateFillers = setOf("date", "is", "on", "in", "by", "the", "within", "next", "this", "for", "until", "about"),
    relativeDays = mapOf(listOf("day", "after", "tomorrow") to 2, listOf("tomorrow") to 1, listOf("today") to 0),
    weekdays = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"),
    months = listOf(
        "january", "february", "march", "april", "may", "june", "july", "august", "september",
        "october", "november", "december"
    ),
    days = setOf("day", "days"),
    weeks = setOf("week", "weeks"),
    monthUnits = setOf("month", "months"),
    years = setOf("year", "years")
)
