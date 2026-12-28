package com.andresp.aiultra

import com.andresp.aiultra.domain.AimAttempt
import com.andresp.aiultra.domain.CodeTools
import com.andresp.aiultra.domain.Density
import com.andresp.aiultra.domain.DragHit
import com.andresp.aiultra.domain.DragTraining
import com.andresp.aiultra.domain.Format
import com.andresp.aiultra.domain.GameValues
import com.andresp.aiultra.domain.HackLabContent
import com.andresp.aiultra.domain.LocalGuide
import com.andresp.aiultra.domain.TokenKind
import com.andresp.aiultra.domain.TouchMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {
    private fun attempts(rx: Float, ry: Float, n: Int = 6) = (1..n).map {
        val tx = 40f + it * 5
        val ty = -30f - it * 4
        AimAttempt(tx, ty, tx * rx, ty * ry, 300)
    }

    @Test fun gainIsNeutralAtMiddle() {
        assertEquals(1f, TouchMath.gain(500), 0.0001f)
        assertEquals(0.25f, TouchMath.gain(-50), 0.0001f)
        for (v in 0..1000) assertEquals(v, TouchMath.valueForGain(TouchMath.gain(v)))
    }

    @Test fun recommendationNeedsEnoughData() = assertNull(TouchMath.recommend(500, 500, attempts(1f, 1f, 4)))

    @Test fun overshootLowersAndUndershootRaises() {
        val r = TouchMath.recommend(500, 500, attempts(1.3f, 0.7f))!!
        assertTrue(r.x < 500)
        assertTrue(r.y > 500)
    }

    @Test fun preciseAimKeepsValues() {
        val r = TouchMath.recommend(620, 410, attempts(1f, 1f))!!
        assertEquals(620, r.x)
        assertEquals(410, r.y)
    }

    @Test fun extremesStayInRange() {
        val r = TouchMath.recommend(1000, 0, attempts(0.1f, 5f))!!
        assertTrue(r.x in 0..1000 && r.y in 0..1000)
    }

    @Test fun summaryAndScale() {
        val s = TouchMath.summarize(attempts(1f, 1f), 16f)
        assertEquals(6, s.hits)
        assertEquals(0, TouchMath.summarize(emptyList(), 16f).total)
        assertEquals(100, TouchMath.toGameScale(500, 200))
    }

    @Test fun sampleRate() {
        assertEquals(125f, TouchMath.sampleRate((0..100).map { it * 8L })!!, 0.5f)
        assertNull(TouchMath.sampleRate(listOf(1, 2, 3)))
    }

    @Test fun gameValuesStayInScale() {
        assertEquals(GameValues(100, 95, 90, 85, 60), GameValues.startingFrom(500, 500))
        assertEquals(200, GameValues.startingFrom(1000, 1000).general)
        assertEquals(0, GameValues.startingFrom(0, 0).sniper)
    }

    @Test fun dragScoring() {
        assertEquals(DragHit.HEAD, DragTraining.judge(5f, -5f))
        assertEquals(DragHit.BODY, DragTraining.judge(0f, 50f))
        assertEquals(DragHit.MISS, DragTraining.judge(0f, -30f))
        assertEquals(DragHit.MISS, DragTraining.judge(40f, 30f))
        assertEquals(100, DragTraining.points(DragHit.HEAD, 100))
        assertEquals(60, DragTraining.points(DragHit.HEAD, 5000))
    }

    @Test fun density() {
        val r = Density.parse("Physical density: 440\nOverride density: 400\n")!!
        assertEquals(400, r.current)
        assertEquals(440, Density.parse("Physical density: 440")!!.current)
        assertNull(Density.parse("error"))
        assertEquals(393, Density.toWidth(440, 1080))
        assertEquals(393, Density.toWidth(Density.toDpi(393, 1080), 1080))
        assertEquals(Density.toDpi(580, 1080), Density.toDpi(5000, 1080))
    }

    @Test fun bytes() {
        assertEquals("512 B", Format.bytes(512))
        assertEquals("1.5 GB", Format.bytes(1_610_612_736))
        assertEquals(0, Format.percent(5, 0))
    }

    @Test fun guideFindsTopics() {
        assertEquals("Free Fire: sensibilidad", LocalGuide.find("Mi mira se pasa del objetivo en Free Fire")!!.title)
        assertEquals("Bajones de FPS y lag", LocalGuide.find("Tengo bajones de FPS")!!.title)
        assertEquals("Call of Duty Mobile", LocalGuide.find("Controles para Call of Duty Mobile")!!.title)
        assertEquals("Depuración y ADB", LocalGuide.find("¿Para qué sirve ADB?")!!.title)
        assertEquals("Batería y temperatura", LocalGuide.find("mi batería se calienta")!!.title)
        assertNull(LocalGuide.find("receta de arepas"))
    }

    @Test fun tokenizer() {
        val code = "const a = 'let'; // 42"
        assertEquals(listOf(TokenKind.KEYWORD, TokenKind.STRING, TokenKind.COMMENT), CodeTools.tokenize(code).map { it.kind })
        HackLabContent.examples.forEach { e -> assertTrue(CodeTools.tokenize(e.code).all { it.end <= e.code.length }) }
    }

    @Test fun caesarRoundTrip() = assertEquals("Hola Mundo!", CodeTools.caesar(CodeTools.caesar("Hola Mundo!", 7), -7))

    @Test fun labsAcceptOnlyGoodAnswers() {
        val good = listOf("Juega limpio", "caballo-Rojo7lluvia", "214", "443", "^[a-z]{3,8}$")
        val bad = listOf("hola", "aaaaaaaaaaaaaaaaaaaaaaaaaaa", "215", "80", "[a-z]{3,8}")
        HackLabContent.labs.forEachIndexed { i, lab ->
            assertTrue(lab.title, lab.check(good[i]))
            assertFalse(lab.title, lab.check(bad[i]))
        }
        assertFalse(HackLabContent.labs[4].check("[a-z"))
        assertNotNull(HackLabContent.network)
    }
}
