package com.bernaferrari.sdkmonitor.domain.logic

import com.bernaferrari.sdkmonitor.domain.TrackedVersion

data class RestoreSummary(
    val added: Int,
    val skipped: Int,
)

sealed class HistoryCsvException(
    message: String,
) : Exception(message) {
    class Invalid(
        message: String,
    ) : HistoryCsvException(message)

    class TooLarge(
        message: String,
    ) : HistoryCsvException(message)
}

object HistoryCsv {
    const val HEADER = "packageName,versionId,version,versionName,lastUpdateTime,targetSdk"
    const val MAX_BYTES = 8 * 1024 * 1024
    const val MAX_RECORDS = 50_000
    private val PackagePattern = Regex("[A-Za-z0-9_.]{1,255}")
    private val HeaderFields = HEADER.split(',')

    /** Writes history rows. versionId is file-local and monotonic only to preserve same-time ordering. */
    fun write(
        versions: List<TrackedVersion>,
        generatedOn: String,
        out: Appendable,
    ) {
        out.append("# SDK Monitor Data Export\n# Generated on: ").append(generatedOn).append('\n')
        out
            .append("# Total Versions: ")
            .append(versions.size.toString())
            .append("\n#\n")
            .append(HEADER)
            .append('\n')
        versions.forEachIndexed { index, v ->
            out
                .append(v.packageName)
                .append(',')
                .append((versions.size - index).toString())
                .append(',')
                .append(v.versionCode.toString())
                .append(',')
            quote(v.versionName, out)
            out
                .append(',')
                .append(v.lastUpdateTime.toString())
                .append(',')
                .append(v.targetSdk.toString())
                .append('\n')
        }
    }

    private fun quote(
        value: String,
        out: Appendable,
    ) {
        out.append('"')
        value.forEach { if (it == '"') out.append("\"\"") else out.append(it) }
        out.append('"')
    }

    fun parse(text: String): List<TrackedVersion> {
        if (text.encodeToByteArray().size > MAX_BYTES) throw HistoryCsvException.TooLarge("Export exceeds 8 MiB")
        val p = CsvParser(skipPreamble(text.removePrefix("\uFEFF")))
        val rows = mutableListOf<TrackedVersion>()
        var sawHeader = false
        while (!p.end()) {
            val row = p.row()
            if (!sawHeader) {
                if (row != HeaderFields) throw HistoryCsvException.Invalid("Bad CSV header")
                sawHeader = true
                continue
            }
            if (row.size != 6) throw HistoryCsvException.Invalid("History rows must have exactly 6 fields")
            if (rows.size >= MAX_RECORDS) throw HistoryCsvException.TooLarge("Export exceeds 50000 records")
            rows += parseRecord(row)
        }
        if (!sawHeader) throw HistoryCsvException.Invalid("Missing CSV header")
        return rows
    }

    private fun parseRecord(r: List<String>): TrackedVersion {
        val pkg = r[0]
        if (!PackagePattern.matches(pkg)) throw HistoryCsvException.Invalid("Invalid package name")
        val id = num(r[1], signed = true)
        val code = num(r[2], signed = true)
        val time = num(r[4])
        val sdk = num(r[5]).toIntExact()
        if (time < 0 || sdk < 0) throw HistoryCsvException.Invalid("Negative timestamp or SDK")
        return TrackedVersion(
            versionId = id,
            versionCode = code,
            packageName = pkg,
            versionName = r[3],
            lastUpdateTime = time,
            targetSdk = sdk,
        )
    }

    private fun skipPreamble(text: String): String {
        var position = 0
        while (position < text.length) {
            var end = position
            while (end < text.length && text[end] != '\n' && text[end] != '\r') end++
            val line = text.substring(position, end)
            val next =
                when {
                    end >= text.length -> end
                    text[end] == '\n' -> end + 1
                    end + 1 < text.length && text[end + 1] == '\n' -> end + 2
                    else -> throw HistoryCsvException.Invalid("Bare carriage return")
                }
            if (line.isNotEmpty() && !line.startsWith("#")) break
            position = next
        }
        return text.substring(position)
    }

    private fun num(
        s: String,
        signed: Boolean = false,
    ): Long =
        try {
            if (s.isEmpty() || (!signed && s.startsWith('-'))) throw NumberFormatException()
            s.toLong()
        } catch (e: Exception) {
            throw HistoryCsvException.Invalid("Malformed number")
        }

    private fun Long.toIntExact(): Int =
        if (this in
            Int.MIN_VALUE..Int.MAX_VALUE
        ) {
            toInt()
        } else {
            throw HistoryCsvException.Invalid("Number overflow")
        }

    private class CsvParser(
        val s: String,
    ) {
        var i = 0

        fun end(): Boolean {
            skipLineBreaks()
            return i >= s.length
        }

        private fun skipLineBreaks() {
            while (i < s.length) {
                when {
                    s[i] == '\n' -> i++
                    s[i] == '\r' && i + 1 < s.length && s[i + 1] == '\n' -> i += 2
                    s[i] == '\r' -> throw HistoryCsvException.Invalid("Bare carriage return")
                    else -> return
                }
            }
        }

        fun row(): List<String> {
            val out = ArrayList<String>(6)
            while (true) {
                if (out.size >= 6) throw HistoryCsvException.Invalid("Too many fields")
                out += field()
                if (i >= s.length) return out
                when (s[i]) {
                    ',' -> {
                        i++
                        if (i >= s.length || s[i] == '\n' || s[i] == '\r') return out + ""
                    }

                    '\n' -> {
                        i++
                        return out
                    }

                    '\r' -> {
                        if (i + 1 >= s.length || s[i + 1] != '\n') throw HistoryCsvException.Invalid("Bare carriage return")
                        i += 2
                        return out
                    }

                    else -> {
                        throw HistoryCsvException.Invalid("Trailing junk after quote")
                    }
                }
            }
        }

        private fun field(): String {
            if (i >= s.length) return ""
            if (s[i] != '"') {
                val st = i
                while (i < s.length && s[i] != ',' && s[i] != '\n' && s[i] != '\r') {
                    if (s[i] == '"') throw HistoryCsvException.Invalid("Quote in unquoted field")
                    i++
                }
                return s.substring(st, i)
            }
            i++
            val b = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                if (c == '"') {
                    if (i < s.length && s[i] == '"') {
                        b.append('"')
                        i++
                    } else {
                        return b.toString()
                    }
                } else {
                    b.append(c)
                }
            }
            throw HistoryCsvException.Invalid("Unterminated quoted field")
        }
    }
}
