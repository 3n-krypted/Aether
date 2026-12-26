package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.FormulaEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FormulaAnimTest {

    @Test
    fun animDefaultsToRestingOne() {
        val ctx = FormulaEvaluator.EvalContext()
        assertEquals("1", FormulaEvaluator.evaluateString("\$anim()\$", ctx))
        assertEquals("138", FormulaEvaluator.evaluateString("\$lerp(0, 138, anim())\$", ctx))
    }

    @Test
    fun lerpInterpolatesAndClampsProgress() {
        assertEquals(
            "0",
            FormulaEvaluator.evaluateString(
                "\$lerp(0, 138, anim())\$",
                FormulaEvaluator.EvalContext(animT = -0.25f)
            )
        )
        assertEquals(
            "80.04",
            FormulaEvaluator.evaluateString(
                "\$lerp(0, 138, anim())\$",
                FormulaEvaluator.EvalContext(animT = 0.58f)
            )
        )
        assertEquals(
            "138",
            FormulaEvaluator.evaluateString(
                "\$lerp(0, 138, anim())\$",
                FormulaEvaluator.EvalContext(animT = 1.5f)
            )
        )
    }

    @Test
    fun dataSlidingThumbFormulaSwitchesDirectionByState() {
        val formula = "\$if(nc(data)=1, lerp(0, 138, anim()), lerp(138, 0, anim()))\$"
        // Mid-transition turning ON (animT = 0.5) -> halfway from 0 to 138 = 69
        assertEquals(
            "69",
            FormulaEvaluator.evaluateString(
                formula,
                FormulaEvaluator.EvalContext(mobileDataEnabled = true, animT = 0.5f)
            )
        )
        // Resting ON (animT = 1.0) -> 138
        assertEquals(
            "138",
            FormulaEvaluator.evaluateString(
                formula,
                FormulaEvaluator.EvalContext(mobileDataEnabled = true, animT = 1.0f)
            )
        )
        // Start turning OFF (animT = 0.0) -> 138
        assertEquals(
            "138",
            FormulaEvaluator.evaluateString(
                formula,
                FormulaEvaluator.EvalContext(mobileDataEnabled = false, animT = 0.0f)
            )
        )
        // Resting OFF (animT = 1.0) -> 0
        assertEquals(
            "0",
            FormulaEvaluator.evaluateString(
                formula,
                FormulaEvaluator.EvalContext(mobileDataEnabled = false, animT = 1.0f)
            )
        )
    }

    @Test
    fun animFormulaIsMarkedDynamic() {
        assertFalse(FormulaEvaluator.isStaticOnly("\$anim()\$"))
        assertFalse(FormulaEvaluator.isStaticOnly("\$lerpColor(#FF000000, #FFFFFFFF, 0.5)\$"))
    }

    @Test
    fun lerpColorInterpolatesKeepingFullAlpha() {
        val formula = "\$lerpColor(#FFDCE1E8, #FF1B1E24, anim())\$"
        assertEquals(
            "#FFDCE1E8",
            FormulaEvaluator.evaluateString(formula, FormulaEvaluator.EvalContext(animT = 0f))
        )
        assertEquals(
            "#FF1B1E24",
            FormulaEvaluator.evaluateString(formula, FormulaEvaluator.EvalContext(animT = 1f))
        )
        val mid = FormulaEvaluator.evaluateString(formula, FormulaEvaluator.EvalContext(animT = 0.5f))
        assertEquals("#FF", mid.substring(0, 3))
        assertEquals("#FF7C8086", mid)
    }

    @Test
    fun flashlightAndToggleStateFormulasResolveCorrectly() {
        assertFalse(FormulaEvaluator.isStaticOnly("\$st(bedtime)\$"))
        assertEquals(
            "1",
            FormulaEvaluator.evaluateString(
                "\$nc(flashlight)\$",
                FormulaEvaluator.EvalContext(flashlightEnabled = true)
            )
        )
        assertEquals(
            "0",
            FormulaEvaluator.evaluateString(
                "\$nc(torch)\$",
                FormulaEvaluator.EvalContext(flashlightEnabled = false)
            )
        )
        assertEquals(
            "#FF1B1E24",
            FormulaEvaluator.evaluateString(
                "\$if(st(bedtime)=1, #FF1B1E24, #FFDCE1E8)\$",
                FormulaEvaluator.EvalContext(toggleStates = mapOf("bedtime" to true))
            )
        )
        // World clock hour formatting (21 UTC+8 -> +16 % 24 = 13 -> "13", +1 % 24 = 22 -> "22"; 17 UTC+8 -> +16 % 24 = 9 -> "09")
        val cal9 = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 17)
            set(java.util.Calendar.MINUTE, 5)
        }.time
        val londonExpr = "\$if(((df(H)+16)%24)<10, 0, )\$" + "\$((df(H)+16)%24)\$"
        assertEquals("09", FormulaEvaluator.evaluateString(londonExpr, FormulaEvaluator.EvalContext(now = cal9)))
        val cal21 = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 21)
            set(java.util.Calendar.MINUTE, 5)
        }.time
        assertEquals("13", FormulaEvaluator.evaluateString(londonExpr, FormulaEvaluator.EvalContext(now = cal21)))
    }

    @Test
    fun weatherCondAndSolarAngleFormulasEvaluateCleanly() {
        val clearCtx = FormulaEvaluator.EvalContext(weatherCond = "Clear", weatherIcon = "☀")
        val partlyCtx = FormulaEvaluator.EvalContext(weatherCond = "Partly Cloudy", weatherIcon = "⛅")
        val rainCtx = FormulaEvaluator.EvalContext(weatherCond = "Rain", weatherIcon = "🌧")
        assertEquals("1", FormulaEvaluator.evaluateString("\$if(wi(cond)=\"Clear\", 1, 0)\$", clearCtx))
        assertEquals("0", FormulaEvaluator.evaluateString("\$if(wi(cond)=\"Clear\", 1, 0)\$", rainCtx))
        assertEquals("1", FormulaEvaluator.evaluateString("\$if(wi(cond)=\"Partly Cloudy\", 1, 0)\$", partlyCtx))
        assertEquals("1", FormulaEvaluator.evaluateString("\$if(wi(icon)=\"🌧\", 1, 0)\$", rainCtx))
        assertEquals("1", FormulaEvaluator.evaluateString("\$if(\"⛅\"=\"⛅\", 1, 0)\$", partlyCtx))

        val noonAngle = FormulaEvaluator.evaluateFloat("\$(0.5*180)-90\$", FormulaEvaluator.EvalContext())
        assertEquals(0f, noonAngle!!, 0.01f)
        val dawnAngle = FormulaEvaluator.evaluateFloat("\$(0.0*180)-90\$", FormulaEvaluator.EvalContext())
        assertEquals(-90f, dawnAngle!!, 0.01f)
        val calMid = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 12)
            set(java.util.Calendar.MINUTE, 0)
        }.time
        val dfNoonAngle = FormulaEvaluator.evaluateFloat("\$((df(H)*60+df(m))/1440*180)-90\$", FormulaEvaluator.EvalContext(now = calMid))
        assertEquals(0f, dfNoonAngle!!, 0.01f)
    }
}
