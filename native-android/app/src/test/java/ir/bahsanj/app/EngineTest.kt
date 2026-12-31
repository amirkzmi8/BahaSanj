package ir.bahsanj.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * مقادیر مرجع از اجرای web/engine.js با همین ورودی‌ها (Node).
 * اگر موتور را تغییر دادید، این مقادیر را هم از JS دوباره بگیرید.
 */
class EngineTest {
    private val now = java.time.Instant.parse("2026-12-31T00:00:00Z").toEpochMilli()
    private val market = Market(annual = 83.4, monthly = 6.3)
    private val input = ProjectInput(
        units = 8, floors = 5, totalArea = 600.0, duration = 18,
        province = "تهران", quality = "standard", structure = "concrete", type = "residential",
        useLiveInflation = true, escalateBase = true, nowMs = now
    )

    private fun near(expected: Double, actual: Double, tol: Double = 1.0) =
        assertEquals(expected, actual, tol)

    @Test
    fun basePerM2_matchesTable() {
        near(36.47, Engine.basePerM2(2), 1e-9)
        near(52.68, Engine.basePerM2(10), 1e-9)
        near(66.65, Engine.basePerM2(16), 1e-9)
    }

    @Test
    fun scaleFactor_singleUnitIsOne() {
        near(1.0, Engine.scaleFactor(1, 100.0), 1e-9)
    }

    @Test
    fun stageSharesSumToOne() {
        near(1.0, Engine.STAGES.sumOf { it.share }, 1e-12)
    }

    @Test
    fun reference_projectTotals() {
        val r = Engine.estimate(input, market)
        near(47_315_895_963.888855, r.total)
        near(75_352_102_631.01326, r.withInflation)
        near(68_873_211.01002745, r.perM2)
        near(0.9056760975906203, Engine.scaleFactor(8, 600.0), 1e-9)
    }

    @Test
    fun reference_inflationMonthly() {
        val r = Engine.estimate(input, market)
        near(5.184063425179275, r.monthlyRate, 1e-9)
        near(1_239_717_798.180494, r.stages[0].amount)
        near(75_352_102_631.01326, r.stages.last().cumInflated)
    }

    @Test
    fun reference_range() {
        val r = Engine.estimate(input, market)
        near(41_637_988_448.22219, r.rangeLow)
        near(54_413_280_358.472176, r.rangeHigh)
    }

    @Test
    fun reference_mixAndGroups() {
        val r = Engine.estimate(input, market)
        near(26_335_738_426.014297, r.mixMaterial)
        val byName = r.groups.associate { it.group to it.amount }
        near(6_198_588_990.902471, byName.getValue("زیرسازی"))
        near(13_843_515_413.015518, byName.getValue("نازک‌کاری"))
    }

    @Test
    fun reference_firstMonthInflatedPayment() {
        val r = Engine.estimate(input, market)
        near(2_547_659_268.752202, r.schedule[0].inflated)
    }

    @Test
    fun partialUntilLastStage_equalsFull() {
        val r = Engine.estimate(input.copy(untilStage = Engine.STAGES.size - 1), market)
        assertTrue(r.partial.isFull)
        near(47_315_895_963.88886, r.partial.noInflation)
    }

    @Test
    fun moreUnits_cheaperPerM2() {
        val small = Engine.estimate(input.copy(units = 4, totalArea = 400.0), market)
        val big = Engine.estimate(input.copy(units = 8, totalArea = 800.0), market)
        assertTrue(big.perM2 < small.perM2)
    }
}
