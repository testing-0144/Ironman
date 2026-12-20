package com.example

import com.example.ai.FreefallCoordinateGrounder
import com.example.ai.IntentRouter
import com.example.ai.IronmanIntentType
import com.example.ai.SemanticMemoryRetriever
import com.example.data.MemoryEntity
import com.example.ide.ConzyxDiagnosticsEngine
import com.example.ide.ConzyxDiffEngine
import com.example.ide.DiagnosticSeverity
import com.example.ide.DiffLineType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AllReposEngineTest {

    @Test
    fun conzyxDiagnostics_detectsUnclosedBraceAndTodoAndInvalidJson() {
        val kt = """
            class Sample {
                // TODO: add logging
                fun broken(x: Int {
                    println(x)
                }
        """.trimIndent()
        val diags = ConzyxDiagnosticsEngine.analyze("Sample.kt", kt)
        assertTrue(diags.any { it.severity == DiagnosticSeverity.ERROR })
        assertTrue(diags.any { it.message.contains("TODO") })

        val badJson = """{"a": [1, 2,}"""
        val jsonDiags = ConzyxDiagnosticsEngine.analyze("cfg.json", badJson)
        assertTrue(jsonDiags.any { it.severity == DiagnosticSeverity.ERROR })
    }

    @Test
    fun conzyxDiff_extractsCodeFenceAndComputesDiff() {
        val reply = "Here is the patch:\n```kotlin\nval a = 1\nval b = 2\n```\nDone."
        val extracted = ConzyxDiffEngine.extractFirstCodeBlock(reply)
        assertNotNull(extracted)
        assertTrue(extracted!!.contains("val b = 2"))

        val diff = ConzyxDiffEngine.computeDiff("val a = 1\nval b = 0", extracted)
        assertTrue(diff.any { it.type == DiffLineType.SAME && it.text == "val a = 1" })
        assertTrue(diff.any { it.type == DiffLineType.REMOVED && it.text == "val b = 0" })
        assertTrue(diff.any { it.type == DiffLineType.ADDED && it.text == "val b = 2" })
    }

    @Test
    fun minervaSemanticRetriever_ranksRelevantMemoryFirst() {
        val now = System.currentTimeMillis()
        val m1 = MemoryEntity(id = 1, title = "Coffee Preference", content = "Likes black espresso", category = "PREFERENCE", tags = "drink", importance = 4, timestamp = now)
        val m2 = MemoryEntity(id = 2, title = "Retrofit Auth Token", content = "Use Keystore encrypted bearer interceptor", category = "PROJECT", tags = "kotlin,android,security", importance = 5, timestamp = now)
        val ranked = SemanticMemoryRetriever.retrieve("keystore auth token android", listOf(m1, m2), topK = 2, nowMs = now)
        assertEquals(2L, ranked.first().memory.id)
        assertTrue(ranked.first().matchPercent > ranked.last().matchPercent)
    }

    @Test
    fun jiwaIntentRouter_classifiesSystemAndAutomationIntents() {
        val timer = IntentRouter.classify("set timer for 5 minutes")
        assertEquals(IronmanIntentType.SET_TIMER, timer.type)
        assertEquals("300", timer.primaryArg)

        val alarm = IntentRouter.classify("alarm at 7:30 pm")
        assertEquals(IronmanIntentType.SET_ALARM, alarm.type)
        assertEquals("19:30", alarm.primaryArg)

        assertEquals(IronmanIntentType.OPEN_IDE, IntentRouter.classify("open conzyx").type)
        assertEquals(IronmanIntentType.CALC, IntentRouter.classify("calc 12 * 8").type)
        assertEquals(IronmanIntentType.DIAL_NUMBER, IntentRouter.classify("call +91 9876543210").type)
        assertEquals(IronmanIntentType.MEMORY_SAVE, IntentRouter.classify("yaad rakh mera meeting 4 baje hai").type)
        assertEquals(IronmanIntentType.OPEN_URL, IntentRouter.classify("open github.com/sunmughan/Conzyx").type)
    }

    @Test
    fun freefallCoordinateGrounder_parsesPointAndBoundingBox() {
        val vlm = """
            Visible controls:
            "Login" [500, 800]
            Submit bbox [200, 400, 600, 500]
        """.trimIndent()
        val targets = FreefallCoordinateGrounder.parseTargets(vlm)
        assertEquals(2, targets.size)
        val (px, py) = targets[0].toScreenPixels(1080, 2400)
        assertEquals(540f, px, 1f)
        assertEquals(1920f, py, 1f)
        assertEquals(400, targets[1].normX)
        assertEquals(450, targets[1].normY)
    }
}
