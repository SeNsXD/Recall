package com.recall.app.ask

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale

data class MathEvaluation(val expression: String, val result: String)

/**
 * On-device safe math expression parser and evaluator for Echo.
 * Handles arithmetic (+, -, *, /), exponents (^), square roots, percentages (X% of Y, X + Y%),
 * natural language words (plus, minus, times, divided by), and parentheses.
 */
object EchoMathCalculator {

    private val prefixRegex = Regex(
        "^(?:(?:please\\s+)?(?:what(?:'s|\\s+is)|how\\s+much\\s+is|calculate|compute|solve|eval|evaluate|math\\s*[:\\-]?)\\s+)",
        RegexOption.IGNORE_CASE
    )

    fun evaluate(raw: String): MathEvaluation? {
        val trimmed = raw.trim().trimEnd('.', '?', '!', '=')
        if (trimmed.length > 120 || trimmed.isBlank()) return null
        // Dates (10/11/2024) and serial or phone style numbers (9876-543-210) are not calculations.
        if (Regex("\\b\\d{1,4}[-/.]\\d{1,2}[-/.]\\d{2,4}\\b").containsMatchIn(trimmed)) return null
        if (Regex("\\d+-\\d+-\\d+").containsMatchIn(trimmed)) return null

        // Strip polite/lead-in question words
        var expr = prefixRegex.replace(trimmed, "").trim()
        val displayExpr = expr

        // Handle square root
        expr = Regex("(?:square\\s+root\\s+of|sqrt)\\s*\\(?([0-9]+(?:\\.[0-9]+)?)\\)?", RegexOption.IGNORE_CASE)
            .replace(expr) { "(${it.groupValues[1]}^0.5)" }

        // Natural language words to operators
        expr = Regex("\\bmultiplied\\s+by\\b|\\btimes\\b", RegexOption.IGNORE_CASE).replace(expr, "*")
        expr = Regex("\\bdivided\\s+by\\b|\\bover\\b", RegexOption.IGNORE_CASE).replace(expr, "/")
        expr = Regex("\\bplus\\b", RegexOption.IGNORE_CASE).replace(expr, "+")
        expr = Regex("\\bminus\\b", RegexOption.IGNORE_CASE).replace(expr, "-")
        expr = Regex("\\bto\\s+the\\s+power\\s+of\\b", RegexOption.IGNORE_CASE).replace(expr, "^")

        // Percentage handling: "15% of 250" or "15 percent of 250"
        expr = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(?:%|percent)\\s+of\\s+([0-9]+(?:\\.[0-9]+)?)", RegexOption.IGNORE_CASE)
            .replace(expr) { "(${it.groupValues[1]}*${it.groupValues[2]}/100)" }

        // "500 - 15%" -> "500 - (500 * 15 / 100)"
        expr = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*([+\\-])\\s*([0-9]+(?:\\.[0-9]+)?)\\s*(?:%|percent)", RegexOption.IGNORE_CASE)
            .replace(expr) { "${it.groupValues[1]} ${it.groupValues[2]} (${it.groupValues[1]}*${it.groupValues[3]}/100)" }

        // "25%" -> "(25/100)"
        expr = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(?:%|percent)", RegexOption.IGNORE_CASE)
            .replace(expr) { "(${it.groupValues[1]}/100)" }

        // Replace letter 'x' with '*' if between numbers (e.g. "5 x 10")
        expr = Regex("(?<=[0-9\\)])\\s*[xX×]\\s*(?=[0-9\\(])").replace(expr, "*")

        // Filter: Must contain at least one math operator to prevent interpreting bare numbers or text as math
        if (!Regex("[+\\-*/^]").containsMatchIn(expr)) return null

        // Must ONLY contain digits, operators, dots, parentheses, and spaces
        if (Regex("[^0-9.+\\-*/^()\\s]").containsMatchIn(expr)) return null

        return try {
            val parser = Parser(expr)
            val value = parser.parse()
            if (value.isNaN() || value.isInfinite()) {
                MathEvaluation(displayExpr, "Undefined")
            } else {
                val formatted = formatNumber(value)
                MathEvaluation(displayExpr, formatted)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun formatNumber(value: Double): String {
        return try {
            val bd = BigDecimal(value, MathContext(10, RoundingMode.HALF_UP))
                .setScale(6, RoundingMode.HALF_UP)
                .stripTrailingZeros()
            bd.toPlainString()
        } catch (_: Exception) {
            if (value == value.toLong().toDouble()) {
                value.toLong().toString()
            } else {
                String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
            }
        }
    }

    private class Parser(private val input: String) {
        private var pos = 0
        private val length = input.length

        fun parse(): Double {
            val result = parseExpression()
            skipWhitespace()
            if (pos < length) throw IllegalArgumentException("Unexpected character: ${input[pos]}")
            return result
        }

        private fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                skipWhitespace()
                if (pos >= length) break
                val op = input[pos]
                if (op != '+' && op != '-') break
                pos++
                val right = parseTerm()
                left = if (op == '+') left + right else left - right
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parseFactor()
            while (true) {
                skipWhitespace()
                if (pos >= length) break
                val op = input[pos]
                if (op != '*' && op != '/') break
                pos++
                val right = parseFactor()
                left = if (op == '*') left * right else left / right
            }
            return left
        }

        private fun parseFactor(): Double {
            val base = parseUnary()
            skipWhitespace()
            if (pos < length && input[pos] == '^') {
                pos++
                val exponent = parseFactor() // right-associative
                return Math.pow(base, exponent)
            }
            return base
        }

        private fun parseUnary(): Double {
            skipWhitespace()
            if (pos < length) {
                if (input[pos] == '+') {
                    pos++
                    return parseUnary()
                }
                if (input[pos] == '-') {
                    pos++
                    return -parseUnary()
                }
            }
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            if (pos >= length) throw IllegalArgumentException("Unexpected end of expression")
            if (input[pos] == '(') {
                pos++
                val expr = parseExpression()
                skipWhitespace()
                if (pos >= length || input[pos] != ')') throw IllegalArgumentException("Missing closing parenthesis")
                pos++
                return expr
            }

            val start = pos
            while (pos < length && (input[pos].isDigit() || input[pos] == '.')) {
                pos++
            }
            if (start == pos) throw IllegalArgumentException("Expected number at position $pos")
            return input.substring(start, pos).toDouble()
        }

        private fun skipWhitespace() {
            while (pos < length && input[pos].isWhitespace()) pos++
        }
    }
}
