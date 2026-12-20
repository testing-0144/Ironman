package com.example

import com.example.ai.ToolRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IronmanToolTest {
    @Test
    fun calculatorEvaluatesPrecedenceCorrectly() {
        val result = ToolRegistry.evaluateArithmetic("(24 * 2) + 12 / 3")
        assertTrue(result.success)
        assertEquals("(24 * 2) + 12 / 3 = 52", result.output)
    }

    @Test
    fun calculatorRejectsDivisionByZero() {
        val result = ToolRegistry.evaluateArithmetic("10 / 0")
        assertFalse(result.success)
        assertTrue(result.output.contains("Division by zero", ignoreCase = true))
    }

    @Test
    fun buildSearchUrlEncodesSpacesProperly() {
        val url = ToolRegistry.buildSearchUrl("ironman android assistant")
        assertEquals(
            "https://www.google.com/search?q=ironman+android+assistant",
            url
        )
    }
}
