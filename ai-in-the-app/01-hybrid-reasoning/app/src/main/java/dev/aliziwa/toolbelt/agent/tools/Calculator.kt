package dev.aliziwa.toolbelt.agent.tools

import dev.aliziwa.toolbelt.agent.Tool
import dev.aliziwa.toolbelt.agent.ToolException
import dev.aliziwa.toolbelt.agent.requireString
import dev.aliziwa.toolbelt.model.ToolParam
import dev.aliziwa.toolbelt.model.ToolSpec
import kotlinx.serialization.json.JsonObject
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Evaluates arithmetic the model sends: numbers, + - * /, parentheses and a leading minus.
 * Written by hand so no expression from the model can run anything but arithmetic.
 */
object Calculator {

    fun evaluate(expression: String): BigDecimal {
        val parser = Parser(expression)
        val value = parser.expression()
        parser.skipSpaces()
        if (!parser.atEnd()) throw ToolException("Unexpected '${parser.peek()}' at position ${parser.position} in '$expression'.")
        return value.stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }
    }

    /** Recursive descent: expression = term (('+'|'-') term)*; term = factor (('*'|'/') factor)*; factor = number | '(' expression ')' | '-' factor */
    private class Parser(private val text: String) {
        var position = 0

        fun atEnd() = position >= text.length
        fun peek(): Char = text[position]
        fun skipSpaces() {
            while (!atEnd() && text[position].isWhitespace()) position++
        }

        fun expression(): BigDecimal {
            var value = term()
            while (true) {
                skipSpaces()
                when {
                    !atEnd() && peek() == '+' -> { position++; value = value.add(term()) }
                    !atEnd() && peek() == '-' -> { position++; value = value.subtract(term()) }
                    else -> return value
                }
            }
        }

        fun term(): BigDecimal {
            var value = factor()
            while (true) {
                skipSpaces()
                when {
                    !atEnd() && peek() == '*' -> { position++; value = value.multiply(factor()) }
                    !atEnd() && peek() == '/' -> {
                        position++
                        val divisor = factor()
                        if (divisor.signum() == 0) throw ToolException("Division by zero.")
                        value = value.divide(divisor, 10, RoundingMode.HALF_UP)
                    }
                    else -> return value
                }
            }
        }

        fun factor(): BigDecimal {
            skipSpaces()
            if (atEnd()) throw ToolException("The expression ends too early.")
            return when (val c = peek()) {
                '-' -> { position++; factor().negate() }
                '(' -> {
                    position++
                    val inner = expression()
                    skipSpaces()
                    if (atEnd() || peek() != ')') throw ToolException("Missing ')'.")
                    position++
                    inner
                }
                else -> {
                    if (!c.isDigit() && c != '.') throw ToolException("Unexpected '$c' at position $position.")
                    val start = position
                    while (!atEnd() && (peek().isDigit() || peek() == '.')) position++
                    text.substring(start, position).toBigDecimalOrNull()
                        ?: throw ToolException("Not a number: '${text.substring(start, position)}'.")
                }
            }
        }
    }
}

class CalculatorTool : Tool {
    override val spec = ToolSpec(
        name = "calculator",
        description = "Evaluates an arithmetic expression with + - * / and parentheses. Use it for every sum or total.",
        parameters = listOf(ToolParam("expression", "string", "For example 24.50 * 2 + 8.00")),
    )

    override suspend fun run(input: JsonObject): String {
        val expression = input.requireString("expression")
        return Calculator.evaluate(expression).toPlainString()
    }
}
