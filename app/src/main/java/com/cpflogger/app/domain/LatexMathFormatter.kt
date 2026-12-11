package com.cpflogger.app.domain

/**
 * Pure-Kotlin LaTeX to Unicode mathematical typography & structured fraction parser.
 * Zero WebView overhead; handles inline `$...$` and display `$$...$$` formulas found across
 * SongSong calculation docs (\frac, \text, \times, \div, subscripts/superscripts, Greek/math symbols).
 */
sealed interface MathNode {
    data class Plain(val text: String) : MathNode
    data class Fraction(val numerator: String, val denominator: String) : MathNode
}

object LatexMathFormatter {

    private val SUBSCRIPTS = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
        'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
        'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
        'v' to 'ᵥ', 'x' to 'ₓ',
    )

    private val SUPERSCRIPTS = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'n' to 'ⁿ', 'i' to 'ⁱ',
    )

    fun toInlineUnicode(latex: String): String {
        var s = latex.trim()
        s = replaceFractionsInline(s)
        s = replaceCommonCommands(s)
        return s.replace(Regex("\\s+"), " ").trim()
    }

    /** Parses a display LaTeX expression into a sequence of plain text & visual stacked fractions. */
    fun parseDisplayNodes(latex: String): List<MathNode> {
        val raw = latex.trim()
        val nodes = mutableListOf<MathNode>()
        var i = 0
        val plainBuf = StringBuilder()

        fun flushPlain() {
            if (plainBuf.isNotEmpty()) {
                val cleaned = replaceCommonCommands(plainBuf.toString()).replace(Regex("\\s+"), " ").trim()
                if (cleaned.isNotEmpty()) nodes += MathNode.Plain(cleaned)
                plainBuf.clear()
            }
        }

        while (i < raw.length) {
            if (raw.startsWith("\\frac", i)) {
                val afterCmd = skipSpaces(raw, i + 5)
                val (num, afterNum) = extractBraced(raw, afterCmd)
                val beforeDen = skipSpaces(raw, afterNum)
                val (den, afterDen) = extractBraced(raw, beforeDen)
                if (num != null && den != null) {
                    flushPlain()
                    nodes += MathNode.Fraction(
                        numerator = toInlineUnicode(num),
                        denominator = toInlineUnicode(den),
                    )
                    i = afterDen
                    continue
                }
            }
            plainBuf.append(raw[i])
            i++
        }
        flushPlain()
        return nodes
    }

    private fun replaceFractionsInline(input: String): String {
        var s = input
        var guard = 0
        while ("\\frac" in s && guard++ < 16) {
            val idx = s.indexOf("\\frac")
            val afterCmd = skipSpaces(s, idx + 5)
            val (num, afterNum) = extractBraced(s, afterCmd)
            val beforeDen = skipSpaces(s, afterNum)
            val (den, afterDen) = extractBraced(s, beforeDen)
            if (num != null && den != null) {
                val cleanNum = replaceCommonCommands(num).trim()
                val cleanDen = replaceCommonCommands(den).trim()
                val rep = if (cleanNum.contains(' ') || cleanDen.contains(' ')) {
                    "($cleanNum) / ($cleanDen)"
                } else {
                    "$cleanNum / $cleanDen"
                }
                s = s.substring(0, idx) + rep + s.substring(afterDen)
            } else {
                break
            }
        }
        return s
    }

    private fun replaceCommonCommands(input: String): String {
        var s = input
        // Unwrap \text{...}, \mathrm{...}, \mathbf{...}
        val textWrap = Regex("\\\\(?:text|mathrm|mathbf|operatorname)\\{([^{}]*)\\}")
        var guard = 0
        while (textWrap.containsMatchIn(s) && guard++ < 16) {
            s = textWrap.replace(s) { it.groupValues[1] }
        }
        // Handle \sqrt{...}
        s = Regex("\\\\sqrt\\{([^{}]*)\\}").replace(s) { "√(${it.groupValues[1]})" }

        // Basic LaTeX math symbols
        val symbols = listOf(
            "\\times" to "×",
            "\\cdot" to "·",
            "\\div" to "÷",
            "\\approx" to "≈",
            "\\leq" to "≤",
            "\\le" to "≤",
            "\\geq" to "≥",
            "\\ge" to "≥",
            "\\neq" to "≠",
            "\\pm" to "±",
            "\\to" to "→",
            "\\rightarrow" to "→",
            "\\quad" to "   ",
            "\\qquad" to "     ",
            "\\," to " ",
            "\\%" to "%",
            "\\alpha" to "α",
            "\\beta" to "β",
            "\\Delta" to "Δ",
            "\\Sigma" to "Σ",
        )
        for ((k, v) in symbols) {
            s = s.replace(k, v)
        }

        // Superscripts: ^{...} or ^x
        s = Regex("\\^\\{([^{}]+)\\}").replace(s) { m ->
            val inner = m.groupValues[1]
            if (inner.all { it in SUPERSCRIPTS }) inner.map { SUPERSCRIPTS[it]!! }.joinToString("") else "^($inner)"
        }
        s = Regex("\\^([0-9ni+-])").replace(s) { m ->
            SUPERSCRIPTS[m.groupValues[1][0]]?.toString() ?: m.value
        }

        // Subscripts: _{...} or _x
        s = Regex("_\\{([^{}]+)\\}").replace(s) { m ->
            val inner = m.groupValues[1]
            if (inner.all { it in SUBSCRIPTS }) inner.map { SUBSCRIPTS[it]!! }.joinToString("") else "($inner)"
        }
        s = Regex("_([0-9a-zA-Z])").replace(s) { m ->
            val ch = m.groupValues[1][0]
            SUBSCRIPTS[ch]?.toString() ?: "_$ch"
        }

        // Clean stray braces
        s = s.replace("{", "").replace("}", "")
        return s
    }

    private fun skipSpaces(s: String, start: Int): Int {
        var i = start
        while (i < s.length && s[i].isWhitespace()) i++
        return i
    }

    private fun extractBraced(s: String, start: Int): Pair<String?, Int> {
        if (start >= s.length || s[start] != '{') return null to start
        var depth = 0
        var i = start
        while (i < s.length) {
            if (s[i] == '{') depth++
            else if (s[i] == '}') {
                depth--
                if (depth == 0) {
                    return s.substring(start + 1, i) to (i + 1)
                }
            }
            i++
        }
        return null to start
    }
}
