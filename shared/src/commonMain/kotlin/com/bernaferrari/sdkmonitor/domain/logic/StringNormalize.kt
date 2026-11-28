package com.bernaferrari.sdkmonitor.domain.logic

/**
 * Diacritic-insensitive lowercase normalize for search.
 * Uses a simple NFD-style strip without java.text (commonMain-safe).
 */
object StringNormalize {
    fun normalize(input: String): String =
        input
            .lowercase()
            .let { stripCombining(it) }

    /** Returns matching ranges in the original UTF-16 string, including trailing accents. */
    fun matchRanges(
        text: String,
        query: String,
    ): List<IntRange> {
        val needle = normalize(query.trim())
        if (needle.isEmpty()) return emptyList()
        val normalized = normalize(text)
        if (!normalized.contains(needle)) return emptyList()

        val starts = mutableListOf<Int>()
        val ends = mutableListOf<Int>()
        var source = 0
        while (source < text.length) {
            val end =
                source +
                    if (text[source].isHighSurrogate() &&
                        text.getOrNull(source + 1)?.isLowSurrogate() == true
                    ) {
                        2
                    } else {
                        1
                    }
            val length = normalize(text.substring(source, end)).length
            if (length == 0 && ends.isNotEmpty()) {
                ends[ends.lastIndex] = end
            } else {
                repeat(length) {
                    starts += source
                    ends += end
                }
            }
            source = end
        }
        return buildList {
            var offset = 0
            while (true) {
                val match = normalized.indexOf(needle, offset)
                if (match == -1) break
                offset = match + needle.length
                add(starts[match] until ends[offset - 1])
            }
        }
    }

    private fun stripCombining(s: String): String =
        buildString(s.length) {
            for (ch in s) {
                if (ch.category != CharCategory.NON_SPACING_MARK) {
                    append(ch)
                }
            }
        }.let { result ->
            // Fast path: most Latin diacritics decompose; also map common precomposed leftovers.
            result
                .replace('à', 'a')
                .replace('á', 'a')
                .replace('â', 'a')
                .replace('ã', 'a')
                .replace('ä', 'a')
                .replace('å', 'a')
                .replace('è', 'e')
                .replace('é', 'e')
                .replace('ê', 'e')
                .replace('ë', 'e')
                .replace('ì', 'i')
                .replace('í', 'i')
                .replace('î', 'i')
                .replace('ï', 'i')
                .replace('ò', 'o')
                .replace('ó', 'o')
                .replace('ô', 'o')
                .replace('õ', 'o')
                .replace('ö', 'o')
                .replace('ù', 'u')
                .replace('ú', 'u')
                .replace('û', 'u')
                .replace('ü', 'u')
                .replace('ý', 'y')
                .replace('ÿ', 'y')
                .replace('ñ', 'n')
                .replace('ç', 'c')
        }
}
