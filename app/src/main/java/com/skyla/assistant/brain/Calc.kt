package com.skyla.assistant.brain

import kotlin.math.pow
import kotlin.math.sqrt

object Calc {
    fun looksLikeMath(text: String): Boolean {
        val t = Words.normalizeNumbers(text)
        val hasNum = Regex("\\d").containsMatchIn(t)
        val hasOp = Regex("(\\bplus\\b|\\bminus\\b|\\btimes\\b|multiplied|divided|\\bover\\b|\\bsquared\\b|\\bcubed\\b|square root|power of|% of|percent of|[+*/^x×÷-]\\s*\\d)").containsMatchIn(t)
        return hasNum && hasOp
    }

    fun evaluate(text: String): Pair<String, Double>? {
        var t = Words.normalizeNumbers(text)
        t = t.replace(Regex("^(what is|what's|whats|calculate|compute|how much is|tell me|solve|what are)\\s+"), "")
        t = t.replace("?", "").trim()
        val spoken = t
        t = t.replace(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:%|percent) of\\s*(\\d+(?:\\.\\d+)?)"), "($1/100*$2)")
        t = t.replace(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:%|percent)"), "($1/100)")
        t = t.replace(Regex("square root of\\s*(\\d+(?:\\.\\d+)?)"), "s($1)")
        t = t.replace(Regex("(\\d+(?:\\.\\d+)?)\\s*squared"), "($1^2)")
        t = t.replace(Regex("(\\d+(?:\\.\\d+)?)\\s*cubed"), "($1^3)")
        t = t.replace(Regex("to the power of|raised to|power of|power"), "^")
        t = t.replace(Regex("multiplied by|times|into|×|\\bx\\b"), "*")
        t = t.replace(Regex("divided by|over|÷"), "/")
        t = t.replace(Regex("\\bplus\\b|\\band\\b"), "+")
        t = t.replace(Regex("\\bminus\\b|\\bless\\b"), "-")
        t = t.replace(Regex("[^0-9.+\\-*/^()s]"), "")
        if (t.isBlank()) return null
        return try {
            val v = Parser(t).parse()
            if (v.isNaN() || v.isInfinite()) null else spoken to v
        } catch (_: Throwable) {
            null
        }
    }

    fun format(v: Double): String {
        if (v == Math.floor(v) && kotlin.math.abs(v) < 1e15) return v.toLong().toString()
        val s = String.format(java.util.Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')
        return s
    }

    private class Parser(val s: String) {
        var i = 0
        fun parse(): Double {
            val v = expr()
            if (i < s.length) throw IllegalArgumentException("junk")
            return v
        }

        fun expr(): Double {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val r = term()
                v = if (op == '+') v + r else v - r
            }
            return v
        }

        fun term(): Double {
            var v = power()
            while (i < s.length && (s[i] == '*' || s[i] == '/')) {
                val op = s[i++]
                val r = power()
                v = if (op == '*') v * r else v / r
            }
            return v
        }

        fun power(): Double {
            val b = unary()
            if (i < s.length && s[i] == '^') {
                i++
                return b.pow(power())
            }
            return b
        }

        fun unary(): Double {
            if (i < s.length && s[i] == '-') {
                i++
                return -unary()
            }
            if (i < s.length && s[i] == '+') {
                i++
                return unary()
            }
            return atom()
        }

        fun atom(): Double {
            if (i < s.length && s[i] == 's') {
                i++
                return sqrt(atom())
            }
            if (i < s.length && s[i] == '(') {
                i++
                val v = expr()
                if (i < s.length && s[i] == ')') i++
                return v
            }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (start == i) throw IllegalArgumentException("number expected")
            return s.substring(start, i).toDouble()
        }
    }
}
