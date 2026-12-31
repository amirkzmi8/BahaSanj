package ir.bahsanj.app

import java.time.Instant
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/*
 * ترجمه‌ی مستقیم web/engine.js به Kotlin.
 * هر تغییر در موتور باید در هر دو نسخه اعمال شود و نتایج با test_engine.js مقایسه شوند.
 * واحد مبالغ: تومان، مگر اینکه نام متغیر صراحتاً میلیون باشد.
 */

data class Choice(val key: String, val label: String, val factor: Double)
data class Extra(val key: String, val label: String, val pct: Double)
data class Stage(
    val key: String,
    val group: String,
    val label: String,
    val share: Double,
    val start: Double,
    val end: Double,
    val mix: DoubleArray
)

data class ProjectInput(
    val units: Int = 4,
    val floors: Int = 5,
    val totalArea: Double = 400.0,
    val duration: Int = 18,
    val province: String = "تهران",
    val quality: String = "standard",
    val structure: String = "concrete",
    val type: String = "residential",
    val useLiveInflation: Boolean = true,
    val annualInflation: Double = 0.0,
    val escalateBase: Boolean = true,
    val extras: Set<String> = emptySet(),
    val sideCosts: Map<String, Boolean> = emptyMap(),
    val nowMs: Long = System.currentTimeMillis(),
    val untilStage: Int? = null,
    val demolition: Boolean = false,
    val demoArea: Double = 0.0,
    val demoMethod: String = "machine",
    val demoRate: Double = 0.0,
    val landPrice: Double = 0.0
)

data class Market(val annual: Double, val monthly: Double)

data class ScheduleRow(val month: Int, val base: Double, val factor: Double, val inflated: Double, val cumInflated: Double)
data class StageRow(
    val stage: Stage,
    val amount: Double,
    val material: Double,
    val labor: Double,
    val equipment: Double,
    val cumTotal: Double,
    val cumInflated: Double,
    val monthStart: Int,
    val monthEnd: Int
)
data class GroupRow(val group: String, val share: Double, val amount: Double)
data class Partial(
    val label: String,
    val isFull: Boolean,
    val noInflation: Double,
    val withInflation: Double,
    val premium: Double,
    val durationMonths: Int,
    val perM2: Double,
    val perUnit: Double
)

data class Estimate(
    val units: Int,
    val totalArea: Double,
    val duration: Int,
    val baseToday: Double,
    val scaleSavingPct: Double,
    val perM2Core: Double,
    val perM2: Double,
    val direct: Double,
    val extras: List<Pair<String, Double>>,
    val side: List<Pair<String, Double>>,
    val total: Double,
    val withInflation: Double,
    val inflationPremium: Double,
    val inflationPct: Double,
    val monthlyRate: Double,
    val perM2WithInflation: Double,
    val demoCost: Double,
    val demoMonths: Int,
    val demoInflated: Double,
    val landPrice: Double,
    val projectNoInflation: Double,
    val projectWithInflation: Double,
    val rangeLow: Double,
    val rangeHigh: Double,
    val stages: List<StageRow>,
    val groups: List<GroupRow>,
    val mixMaterial: Double,
    val mixLabor: Double,
    val mixEquipment: Double,
    val schedule: List<ScheduleRow>,
    val partial: Partial
)

object Engine {
    private val FLOOR_TABLE = listOf(
        2.0 to 36.47, 5.0 to 43.69, 7.0 to 48.33, 10.0 to 52.68,
        12.0 to 56.79, 15.0 to 63.24, 16.0 to 66.65
    )
    private val BASE_DATE_MS: Long = Instant.parse("2026-10-01T00:00:00Z").toEpochMilli()

    val QUALITY = listOf(
        Choice("economy", "اقتصادی", 0.85),
        Choice("standard", "متعارف", 1.0),
        Choice("luxury", "لوکس", 1.45)
    )
    val STRUCTURE = listOf(
        Choice("concrete", "بتن‌آرمه (قاب خمشی)", 1.0),
        Choice("steel", "اسکلت فلزی", 0.97),
        Choice("masonry", "بنایی / باربر", 0.90)
    )
    val TYPE = listOf(
        Choice("residential", "مسکونی", 1.0),
        Choice("mixed", "مسکونی–تجاری", 1.06),
        Choice("commercial", "تجاری", 1.09),
        Choice("office", "اداری", 1.05),
        Choice("villa", "ویلایی", 0.98)
    )
    val PROVINCES: LinkedHashMap<String, Double> = linkedMapOf(
        "تهران" to 1.45, "البرز" to 1.25, "اصفهان" to 1.12, "قم" to 1.10, "گیلان" to 1.10,
        "مازندران" to 1.08, "فارس" to 1.05, "آذربایجان شرقی" to 1.05, "هرمزگان" to 1.05,
        "خوزستان" to 1.00, "یزد" to 1.00, "قزوین" to 1.00, "سمنان" to 1.00, "بوشهر" to 1.00,
        "خراسان رضوی" to 1.02, "مرکزی" to 0.97, "کرمان" to 0.95, "آذربایجان غربی" to 0.95,
        "همدان" to 0.92, "کرمانشاه" to 0.92, "زنجان" to 0.92, "گلستان" to 0.92, "اردبیل" to 0.90,
        "لرستان" to 0.90, "چهارمحال و بختیاری" to 0.90, "کهگیلویه و بویراحمد" to 0.88,
        "خراسان شمالی" to 0.90, "خراسان جنوبی" to 0.90, "سیستان و بلوچستان" to 0.85,
        "کردستان" to 0.87, "ایلام" to 0.86
    )
    val EXTRAS = listOf(
        Extra("elevator", "آسانسور", 0.035),
        Extra("parking", "پارکینگ / پیلوت", 0.045),
        Extra("roofgarden", "روف‌گاردن و فضای سبز بام", 0.025),
        Extra("pool", "استخر و سونای مشترک", 0.03),
        Extra("smart", "هوشمندسازی", 0.025),
        Extra("facade", "نمای خاص (سنگ/کامپوزیت)", 0.055)
    )
    val SIDE_COSTS = listOf(
        Extra("permit", "پروانه ساخت و عوارض شهرداری", 0.025),
        Extra("engineering", "طراحی، محاسبات و نظارت", 0.03),
        Extra("insurance", "بیمه و HSE کارگاه", 0.01),
        Extra("contractor", "سود و سربار پیمانکار", 0.08)
    )

    private val RAW_STAGES = listOf(
        Stage("setup", "زیرسازی", "تجهیز کارگاه و آماده‌سازی", 0.030, 0.00, 0.06, doubleArrayOf(0.35, 0.45, 0.20)),
        Stage("excavation", "زیرسازی", "گودبرداری، خاک‌ریزی و پایدارسازی", 0.045, 0.02, 0.13, doubleArrayOf(0.12, 0.30, 0.58)),
        Stage("foundation", "زیرسازی", "فونداسیون: آرماتوربندی و بتن‌ریزی", 0.075, 0.07, 0.20, doubleArrayOf(0.62, 0.26, 0.12)),
        Stage("structure", "اسکلت", "اسکلت: ستون، تیر و سقف", 0.220, 0.15, 0.40, doubleArrayOf(0.68, 0.22, 0.10)),
        Stage("masonry", "سفت‌کاری", "دیوارچینی، عایق‌کاری و بام", 0.090, 0.33, 0.58, doubleArrayOf(0.68, 0.29, 0.03)),
        Stage("mep_mech", "تأسیسات", "تأسیسات مکانیکی: لوله‌کشی، کانال، رادیاتور", 0.090, 0.30, 0.72, doubleArrayOf(0.72, 0.26, 0.02)),
        Stage("mep_elec", "تأسیسات", "تأسیسات برقی، روشنایی و تابلوها", 0.070, 0.34, 0.80, doubleArrayOf(0.75, 0.23, 0.02)),
        Stage("plaster", "نازک‌کاری", "اندود، گچ‌کاری و سفیدکاری", 0.080, 0.45, 0.80, doubleArrayOf(0.58, 0.40, 0.02)),
        Stage("tiling", "نازک‌کاری", "کاشی، سرامیک و سنگ‌کاری", 0.085, 0.55, 0.90, doubleArrayOf(0.72, 0.26, 0.02)),
        Stage("doors_facade", "نازک‌کاری", "در و پنجره، نما و شیشه", 0.120, 0.50, 0.92, doubleArrayOf(0.76, 0.22, 0.02)),
        Stage("painting", "نازک‌کاری", "نقاشی و رنگ‌آمیزی", 0.050, 0.80, 0.97, doubleArrayOf(0.60, 0.38, 0.02)),
        Stage("siteworks", "پایانی", "محوطه‌سازی، نظافت و تحویل", 0.045, 0.86, 1.00, doubleArrayOf(0.40, 0.45, 0.15))
    )

    // سهم‌ها نرمال می‌شوند تا جمعشان دقیقاً ۱ شود
    val STAGES: List<Stage> = run {
        val s = RAW_STAGES.sumOf { it.share }
        RAW_STAGES.map { it.copy(share = it.share / s) }
    }

    private val DEMO_RATE = mapOf("manual" to 1_600_000.0, "machine" to 900_000.0)

    // ---------------------------------------------------------------- helpers

    /** گرد کردن مثل Math.round در JS (نیمه‌ها به سمت بالا) */
    private fun jsRound(x: Double): Double = floor(x + 0.5)

    private fun clamp(x: Double, a: Double, b: Double): Double = max(a, min(b, x))

    fun basePerM2(floorsIn: Int): Double {
        val floors = clamp(floorsIn.toDouble(), 1.0, 40.0)
        val first = FLOOR_TABLE.first()
        if (floors <= first.first) {
            return max(30.0, first.second - (first.first - floors) * 1.3)
        }
        val last = FLOOR_TABLE.last()
        if (floors >= last.first) {
            return last.second + min(floors - last.first, 10.0) * 2.6
        }
        for (i in 1 until FLOOR_TABLE.size) {
            val a = FLOOR_TABLE[i - 1]
            val b = FLOOR_TABLE[i]
            if (floors <= b.first) {
                val t = (floors - a.first) / (b.first - a.first)
                return a.second + t * (b.second - a.second)
            }
        }
        return last.second
    }

    fun scaleFactor(unitsIn: Int, totalAreaIn: Double): Double {
        val units = max(1.0, unitsIn.toDouble())
        val totalArea = max(1.0, totalAreaIn)
        val avg = totalArea / units
        val nEff = units * (avg / 100.0).pow(0.35)
        val f = 0.84 + 0.16 * nEff.pow(-0.45)
        return clamp(f, 0.84, 1.06)
    }

    fun monthsSinceBase(nowMs: Long): Double =
        clamp((nowMs - BASE_DATE_MS).toDouble() / (30.4375 * 86_400_000.0), 0.0, 14.0)

    fun weightsFor(stages: List<Stage>, durationMonths: Int): DoubleArray {
        val t = max(1, durationMonths)
        val w = DoubleArray(t)
        val sumRaw = stages.sumOf { it.share }
        val sum = if (sumRaw == 0.0) 1.0 else sumRaw
        for (st in stages) {
            val share = st.share / sum
            val a = jsRound(st.start * t).toInt()
            var b = max(a + 1, jsRound(st.end * t).toInt())
            b = min(t, b)
            val cnt = b - a
            if (cnt <= 0) {
                w[t - 1] += share
                continue
            }
            for (m in a until b) w[m] += share / cnt
        }
        val s0 = w.sum()
        val s = if (s0 == 0.0) 1.0 else s0
        return DoubleArray(t) { w[it] / s }
    }

    fun monthWeights(durationMonths: Int): DoubleArray = weightsFor(STAGES, durationMonths)

    /** جریان پرداخت ماهانه با تورم مرکب ماهانه rM */
    private fun inflateSchedule(total: Double, weights: DoubleArray, rM: Double): Pair<List<ScheduleRow>, Double> {
        var cum = 0.0
        var inflated = 0.0
        val rows = ArrayList<ScheduleRow>()
        if (rM == 0.0 || rM.isNaN()) {
            for (k in weights.indices) {
                val p0 = total * weights[k]
                cum += p0
                rows.add(ScheduleRow(k + 1, p0, 1.0, p0, cum))
            }
            return rows to total
        }
        for (m in weights.indices) {
            val pmt = total * weights[m]
            val factor = (1 + rM).pow(m + 0.5)
            cum += pmt
            inflated += pmt * factor
            rows.add(ScheduleRow(m + 1, pmt, factor, pmt * factor, inflated))
        }
        return rows to inflated
    }

    // ---------------------------------------------------------------- main

    fun estimate(inp: ProjectInput, market: Market): Estimate {
        val units = max(1, inp.units)
        val floors = clamp(inp.floors.toDouble(), 1.0, 40.0).toInt()
        val totalArea = if (inp.totalArea > 0) inp.totalArea else units * 100.0
        val duration = clamp(inp.duration.toDouble(), 1.0, 120.0).toInt()
        var annual = if (inp.useLiveInflation) market.annual else inp.annualInflation
        if (annual.isNaN() || annual < 0) annual = 0.0

        val province = if (PROVINCES.containsKey(inp.province)) inp.province else "تهران"
        val q = QUALITY.firstOrNull { it.key == inp.quality } ?: QUALITY[1]
        val s = STRUCTURE.firstOrNull { it.key == inp.structure } ?: STRUCTURE[0]
        val ty = TYPE.firstOrNull { it.key == inp.type } ?: TYPE[0]
        val region = PROVINCES.getValue(province)

        val baseTable = basePerM2(floors)
        val monthsBase = monthsSinceBase(inp.nowMs)
        val escMonthly = market.monthly / 100.0
        val escBase = if (inp.escalateBase) (1 + escMonthly).pow(monthsBase) else 1.0
        val baseToday = baseTable * escBase

        val sf = scaleFactor(units, totalArea)
        var extrasPct = 0.0
        val extrasChosen = EXTRAS.filter { inp.extras.contains(it.key) }
        extrasChosen.forEach { extrasPct += it.pct }

        val perM2Core = baseToday * q.factor * s.factor * region * ty.factor * sf
        val perM2 = perM2Core * (1 + extrasPct)
        val direct = perM2 * totalArea * 1e6
        val extrasRows = extrasChosen.map {
            it.key to baseToday * q.factor * s.factor * region * ty.factor * sf * it.pct * totalArea * 1e6
        }

        var sidePct = 0.0
        val sideChosen = SIDE_COSTS.filter { inp.sideCosts[it.key] != false }
        sideChosen.forEach { sidePct += it.pct }
        val sideRows = sideChosen.map { it.key to direct * it.pct }
        val total = direct * (1 + sidePct)

        // تخریب
        val demoOn = inp.demolition
        val demoMethod = if (inp.demoMethod == "manual") "manual" else "machine"
        val demoArea = if (demoOn) max(1.0, if (inp.demoArea > 0) inp.demoArea else totalArea) else 0.0
        val demoRate = if (inp.demoRate > 0) inp.demoRate else DEMO_RATE.getValue(demoMethod)
        val demoBase = demoArea * demoRate
        val demoCost = demoBase * 1.05
        val demoMonths = if (demoOn) clamp(ceil(demoArea / 800.0), 1.0, 4.0).toInt() else 0

        val landPrice = max(0.0, inp.landPrice)
        val rM = (1 + annual / 100.0).pow(1.0 / 12.0) - 1

        // مرحله‌ها
        var cumShare = 0.0
        val stageRows = STAGES.map { st ->
            cumShare += st.share
            val amount = direct * st.share
            val mEnd = max(1, jsRound(st.end * duration).toInt())
            val idx = STAGES.indexOf(st)
            val cumTotal = direct * cumShare * (1 + sidePct)
            val cumInfl = inflateSchedule(cumTotal, weightsFor(STAGES.subList(0, idx + 1), mEnd), rM).second
            StageRow(
                stage = st,
                amount = amount,
                material = amount * st.mix[0],
                labor = amount * st.mix[1],
                equipment = amount * st.mix[2],
                cumTotal = cumTotal,
                cumInflated = cumInfl,
                monthStart = max(1, jsRound(st.start * duration).toInt() + 1),
                monthEnd = max(1, jsRound(st.end * duration).toInt())
            )
        }

        val groups = LinkedHashMap<String, GroupRow>()
        stageRows.forEach { r ->
            val g = groups[r.stage.group] ?: GroupRow(r.stage.group, 0.0, 0.0)
            groups[r.stage.group] = GroupRow(g.group, g.share + r.stage.share, g.amount + r.amount)
        }

        val mixMaterial = stageRows.sumOf { it.material }
        val mixLabor = stageRows.sumOf { it.labor }
        val mixEquipment = stageRows.sumOf { it.equipment }

        var w = monthWeights(duration)
        if (demoMonths > 0) {
            w = DoubleArray(demoMonths) { 0.0 } + w
        }
        val (schedule, inflated) = inflateSchedule(total, w, rM)
        val premium = inflated - total
        val demoInflated = if (demoCost > 0) demoCost * (1 + rM).pow(demoMonths / 2.0) else 0.0

        // برآورد تا یک مرحله
        val untilIdx = inp.untilStage?.let { clamp(it.toDouble(), 0.0, (STAGES.size - 1).toDouble()).toInt() }
            ?: (STAGES.size - 1)
        val incl = STAGES.subList(0, untilIdx + 1)
        val inclShare = incl.sumOf { it.share }
        val partDirect = direct * inclShare
        val partTotal = partDirect * (1 + sidePct)
        val partDuration = max(1, jsRound(STAGES[untilIdx].end * duration).toInt())
        val partInflated = inflateSchedule(partTotal, weightsFor(incl, partDuration), rM).second
        val isFull = untilIdx == STAGES.size - 1
        val withInfl = (if (isFull) inflated else partInflated) + demoInflated
        val noInfl = partTotal + demoCost
        val partial = Partial(
            label = STAGES[untilIdx].label,
            isFull = isFull,
            noInflation = noInfl,
            withInflation = withInfl,
            premium = withInfl - noInfl,
            durationMonths = partDuration,
            perM2 = noInfl / totalArea,
            perUnit = noInfl / units
        )

        return Estimate(
            units = units,
            totalArea = totalArea,
            duration = duration,
            baseToday = baseToday,
            scaleSavingPct = (1 - sf) * 100,
            perM2Core = perM2Core * 1e6,
            perM2 = perM2 * 1e6,
            direct = direct,
            extras = extrasRows,
            side = sideRows,
            total = total,
            withInflation = inflated,
            inflationPremium = premium,
            inflationPct = if (total > 0) premium / total * 100 else 0.0,
            monthlyRate = rM * 100,
            perM2WithInflation = inflated / totalArea,
            demoCost = demoCost,
            demoMonths = demoMonths,
            demoInflated = demoInflated,
            landPrice = landPrice,
            projectNoInflation = total + demoCost + landPrice,
            projectWithInflation = inflated + demoInflated + landPrice,
            rangeLow = total * 0.88,
            rangeHigh = total * 1.15,
            stages = stageRows,
            groups = groups.values.toList(),
            mixMaterial = mixMaterial,
            mixLabor = mixLabor,
            mixEquipment = mixEquipment,
            schedule = schedule,
            partial = partial
        )
    }
}
