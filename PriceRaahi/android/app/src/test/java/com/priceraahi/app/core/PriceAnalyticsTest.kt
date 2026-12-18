package com.priceraahi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class PriceAnalyticsTest {
    private val day = TimeUnit.DAYS.toMillis(1)
    private val t0 = 1_700_000_000_000L
    private fun pts(vararg prices: Double) = prices.mapIndexed { i, p -> PricePoint(t0 + i * day, p) }

    @Test fun statsOverHistory() {
        val s = PriceAnalytics.stats(pts(1000.0, 900.0, 900.0, 950.0, 850.0))!!
        assertEquals(850.0, s.current, 0.0)
        assertEquals(950.0, s.previous!!, 0.0)
        assertEquals(850.0, s.lowest, 0.0)
        assertEquals(1000.0, s.highest, 0.0)
        assertEquals(920.0, s.average, 0.001)
        assertEquals(3, s.changes)
        assertEquals(5, s.observations)
        assertEquals(-10.526, s.movementPercent!!, 0.01)
        assertEquals(t0 + 4 * day, s.lowestAt)
    }

    @Test fun emptyAndSingle() {
        assertNull(PriceAnalytics.stats(emptyList()))
        val s = PriceAnalytics.stats(pts(500.0))!!
        assertNull(s.previous)
        assertNull(s.movementPercent)
    }

    @Test fun periodFilterAndDrops() {
        val now = t0 + 40 * day
        val p = listOf(PricePoint(t0, 100.0), PricePoint(t0 + 35 * day, 90.0), PricePoint(t0 + 39 * day, 95.0))
        assertEquals(2, PriceAnalytics.filter(p, Period.D7, now).size)
        assertEquals(3, PriceAnalytics.filter(p, Period.ALL, now).size)
        assertEquals(listOf(90.0), PriceAnalytics.dropEvents(p).map { it.price })
    }

    @Test fun discountMath() {
        val (amount, pct) = PriceAnalytics.discount(20499.0, 14999.0)!!
        assertEquals(5500.0, amount, 0.0)
        assertEquals(26.83, pct, 0.01)
        assertNull(PriceAnalytics.discount(100.0, 120.0))
    }

    @Test fun dealRules() {
        assertEquals(DealLabel.UNAVAILABLE, DealClassifier.classify(null, true, null).label)
        assertEquals(DealLabel.UNAVAILABLE, DealClassifier.classify(100.0, false, null).label)
        assertEquals(DealLabel.LEARNING, DealClassifier.classify(100.0, true, PriceAnalytics.stats(pts(100.0, 100.0))).label)
        val long = (0 until 20).map { PricePoint(t0 + it * day, if (it == 19) 800.0 else 1000.0) }
        assertEquals(DealLabel.EXCELLENT, DealClassifier.classify(800.0, true, PriceAnalytics.stats(long)).label)
        val short = pts(1000.0, 1000.0, 1000.0, 900.0)
        assertEquals(DealLabel.GOOD, DealClassifier.classify(900.0, true, PriceAnalytics.stats(short)).label) // lowest, but < 14 days
        assertEquals(DealLabel.AVERAGE, DealClassifier.classify(1000.0, true, PriceAnalytics.stats(pts(1000.0, 1000.0, 1000.0))).label)
        assertEquals(DealLabel.EXPENSIVE, DealClassifier.classify(1200.0, true, PriceAnalytics.stats(pts(1000.0, 1000.0, 1000.0, 1200.0))).label)
    }

    @Test fun alerts() {
        val ev = AlertEvaluator.evaluate(Snapshot(24999.0, true), Snapshot(21999.0, true), previousLowest = 23999.0, target = 21999.0)
        val types = ev.map { it.type }.toSet()
        assertEquals(setOf(AlertType.TARGET_REACHED, AlertType.PRICE_DROPPED, AlertType.NEW_LOWEST), types)
        // already below target last time: no repeat target alert
        assertTrue(AlertEvaluator.evaluate(Snapshot(21000.0, true), Snapshot(21000.0, true), 21000.0, 21999.0).isEmpty())
        assertEquals(listOf(AlertType.BACK_IN_STOCK), AlertEvaluator.evaluate(Snapshot(null, false), Snapshot(500.0, true), null, null).map { it.type })
        assertEquals(listOf(AlertType.UNAVAILABLE), AlertEvaluator.evaluate(Snapshot(500.0, true), Snapshot(null, false), 500.0, null).map { it.type })
        assertEquals(listOf(AlertType.PRICE_INCREASE), AlertEvaluator.evaluate(Snapshot(1000.0, true), Snapshot(1150.0, true), 1000.0, null).map { it.type })
    }

    @Test fun moneyFormat() {
        assertEquals("₹1,24,999", Money.format(124999.0))
        assertEquals("₹999", Money.format(999.0))
        assertEquals("₹1,299.50", Money.format(1299.5))
    }
}
