package dev.aliziwa.toolbelt.agent

import dev.aliziwa.toolbelt.agent.tools.Calculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CalculatorTest {

    private fun eval(expression: String) = Calculator.evaluate(expression).toPlainString()

    @Test
    fun `precedence and parentheses`() {
        assertEquals("57", eval("24.50 * 2 + 8"))
        assertEquals("65", eval("(24.50 + 8) * 2"))
        assertEquals("2", eval("10 / 5"))
        assertEquals("3.3333333333", eval("10 / 3"))
    }

    @Test
    fun `leading minus and spaces`() {
        assertEquals("-3", eval(" -1 - 2 "))
        assertEquals("1", eval("-(-1)"))
    }

    @Test
    fun `the demo job total`() {
        assertEquals("55.4", eval("12.20 * 2 + 31.00 * 1"))
    }

    @Test
    fun `division by zero is a tool error`() {
        val e = assertThrows(ToolException::class.java) { eval("1 / 0") }
        assertEquals("Division by zero.", e.message)
    }

    @Test
    fun `anything that is not arithmetic is refused`() {
        assertThrows(ToolException::class.java) { eval("Runtime.exec('rm')") }
        assertThrows(ToolException::class.java) { eval("1 +") }
        assertThrows(ToolException::class.java) { eval("(1 + 2") }
        assertThrows(ToolException::class.java) { eval("2 2") }
    }
}
