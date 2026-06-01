package com.tslate.app.normalization

class TextNormalizer {
    
    // A basic dictionary for common Hinglish household phrases and colloquialisms
    private val dictionary = mapOf(
        "meko" to "mujhe",
        "mereko" to "mujhe",
        "tereko" to "tujhe",
        "apun" to "main",
        "achik" to "acche",
        "kya bolta" to "kya bol rahe ho",
        "kya bolti" to "kya bol rahi ho",
        "kidhar" to "kahan",
        "kaiko" to "kyon",
        "kisko" to "kise",
        "udhar" to "wahan",
        "idhar" to "yahan"
    )

    fun normalize(input: String): String {
        var text = input.trim()
        
        // Remove multiple spaces
        text = text.replace(Regex("\\s+"), " ")
        
        // Replace words based on dictionary
        val words = text.split(" ").toMutableList()
        for (i in words.indices) {
            val word = words[i]
            // We can match loosely by removing punctuation just for the map lookup
            val cleanWord = word.replace(Regex("[\\p{Punct}]"), "").lowercase()
            if (dictionary.containsKey(cleanWord)) {
                // simple replacement (Note: this is mostly for hinglish, for actual Hindi Devanagari we skip it)
                words[i] = dictionary[cleanWord]!!
            }
        }
        
        // Return sentence
        val normalized = words.joinToString(" ")
        if (normalized.isEmpty()) return ""
        return normalized
    }
}
