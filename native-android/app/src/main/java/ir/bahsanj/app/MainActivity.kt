package ir.bahsanj.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            MaterialTheme(
                colorScheme = lightColorScheme(background = Paper, surface = Surface, primary = Accent),
                typography = AppTypography
            ) {
                App()
            }
            }
        }
    }
}

// ----------------------------------------------------------------- وضعیت فرم (مثل FORM در app.js)

class FormState {
    var type by mutableStateOf("residential")
    var province by mutableStateOf("تهران")
    var floors by mutableStateOf("5")
    var units by mutableStateOf("4")
    var area by mutableStateOf("400")
    var structure by mutableStateOf("concrete")
    var quality by mutableStateOf("standard")
    val extras = mutableStateMapOf("elevator" to true, "parking" to true)
    val side = mutableStateMapOf("permit" to true, "engineering" to true, "insurance" to true, "contractor" to true)
    var escalate by mutableStateOf(true)
    var duration by mutableStateOf("18")
    var liveInfl by mutableStateOf(true)
    var manualInfl by mutableStateOf("40")
    var untilStage by mutableStateOf(Engine.STAGES.size - 1)
    var landPrice by mutableStateOf("0")
    var demolition by mutableStateOf(false)
    var demoArea by mutableStateOf("300")
    var demoMethod by mutableStateOf("machine")
    var demoRate by mutableStateOf("0")
}

/** عدد فارسی/عربی و ممیز فارسی را به عدد تبدیل می‌کند */
fun normNum(s: String): Double? {
    val map = "۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩"
    val sb = StringBuilder()
    s.forEach { c ->
        val i = map.indexOf(c)
        when {
            i >= 0 -> sb.append(if (i >= 10) i - 10 else i)
            c == '٫' -> sb.append('.')
            c == '،' || c == ',' -> Unit
            else -> sb.append(c)
        }
    }
    return sb.toString().trim().toDoubleOrNull()
}

fun validateStep(f: FormState, step: Int): String? = when (step) {
    0 -> {
        val fl = normNum(f.floors)
        val u = normNum(f.units)
        val a = normNum(f.area)
        when {
            fl == null || fl < 1 || fl > 40 -> "تعداد طبقات باید بین ۱ تا ۴۰ باشد."
            u == null || u < 1 || u > 300 -> "تعداد واحد باید بین ۱ تا ۳۰۰ باشد."
            a == null || a < 20 -> "متراژ کل باید حداقل ۲۰ متر مربع باشد."
            a / u < 25 || a / u > 1200 -> "میانگین متراژ هر واحد باید بین ۲۵ تا ۱۲۰۰ متر مربع باشد."
            else -> null
        }
    }
    2 -> {
        val d = normNum(f.duration)
        val m = normNum(f.manualInfl)
        when {
            d == null || d < 3 || d > 60 -> "مدت ساخت باید بین ۳ تا ۶۰ ماه باشد."
            !f.liveInfl && (m == null || m < 0 || m > 300) -> "نرخ تورم دستی باید بین ۰ تا ۳۰۰ درصد باشد."
            normNum(f.landPrice)?.let { it < 0 } == true -> "قیمت زمین نمی‌تواند منفی باشد."
            f.demolition && (normNum(f.demoArea) ?: 0.0) < 1 -> "زیربنای بنای موجود برای تخریب را وارد کن."
            else -> null
        }
    }
    else -> null
}

fun runEstimate(f: FormState, snap: Snapshot): Estimate {
    val inp = ProjectInput(
        units = normNum(f.units)!!.toInt(),
        floors = normNum(f.floors)!!.toInt(),
        totalArea = normNum(f.area)!!,
        duration = normNum(f.duration)!!.toInt(),
        province = f.province,
        quality = f.quality,
        structure = f.structure,
        type = f.type,
        useLiveInflation = f.liveInfl,
        annualInflation = normNum(f.manualInfl) ?: 0.0,
        escalateBase = f.escalate,
        extras = f.extras.toMap(),
        sideCosts = f.side.toMap(),
        nowMs = System.currentTimeMillis(),
        untilStage = if (f.untilStage >= Engine.STAGES.size - 1) null else f.untilStage,
        demolition = f.demolition,
        demoArea = normNum(f.demoArea) ?: 0.0,
        demoMethod = f.demoMethod,
        demoRate = normNum(f.demoRate) ?: 0.0,
        landPrice = normNum(f.landPrice) ?: 0.0
    )
    return Engine.estimate(inp, snap.market)
}

// ----------------------------------------------------------------- ریشه‌ی برنامه

private val TABS = listOf("محاسبه", "برآورد", "قیمت‌ها", "راهنما", "درباره")
private val TAB_ICONS = listOf(IconCalc, IconResult, IconPrices, IconGuide, IconAbout)
/** ریز کارهای هر مرحله (به ترتیب STAGES در Engine). مبلغ مرحله بین این ریز کارها به‌طور مساوی تقسیم می‌شود. */
private val STAGE_ITEMS: List<List<String>> = listOf(
    listOf("استقرار دفتر، انبار و سرویس‌های موقت (آب و برق)", "حصارکشی و تابلوی کارگاه", "داربست و ماشین‌آلات اولیه", "نقشه‌برداری و تعیین محورها"),
    listOf("نقشه‌برداری گودبرداری و خط‌کشی", "گودبرداری با بیل‌مکانیکی", "حمل و دفع خاک و نخاله", "خاک‌ریزی و تراکم", "پایدارسازی جداره (شمع یا دیوار حائل)", "زهکشی و آب‌بندی موقت"),
    listOf("آرماتوربندی پی و کلاف‌ها", "قالب‌بندی پی", "بتن مگر و عایق رطوبتی زیر پی", "بتن‌ریزی پی و ترازکشی", "شناژ و کلاف‌های پی"),
    listOf("قالب‌بندی ستون‌ها و تیرها", "آرماتوربندی ستون و تیر", "بتن‌ریزی ستون و تیر", "قالب و آرماتور سقف", "بتن‌ریزی سقف و پمپ‌کاری", "باز کردن قالب و عمل‌آوری بتن"),
    listOf("دیوارچینی بلوک یا آجر", "کلاف‌بندی و جرزها", "عایق‌کاری رطوبتی و حرارتی", "اجرای بام و شیب‌بندی", "آب‌روها و پشت‌بام"),
    listOf("لوله‌کشی آب سرد و گرم", "فاضلاب و دفع آب", "کانال‌کشی هوا و تهویه", "رادیاتور یا فنکوئل و کلکتور", "آزمایش فشار و شستشوی لوله"),
    listOf("کابل‌کشی و لوله‌گذاری برق", "تابلو برق اصلی و فرعی", "نقاط روشنایی و پریز", "ارت و حفاظت برق", "آیفون و اعلام حریق (در صورت نیاز)"),
    listOf("اندود سیمانی دیوارها", "گچ‌کاری سقف و دیوار", "سفیدکاری و پوتی", "گوشه‌سازی و بندکشی", "زیرسازی کف برای کاشی"),
    listOf("کاشی و سرامیک کف", "کاشی دیوار حمام و آشپزخانه", "سنگ‌کاری نما یا پله", "کف‌پوش و بندکشی", "کاشی روشویی و سرویس بهداشتی"),
    listOf("کار نمای ساختمان (سنگ، کامپوزیت یا آجر)", "نصب درب‌های ورودی و داخلی", "نصب پنجره و شیشه", "نرده و راه‌پله", "کارهای آهنگری و فلزات"),
    listOf("آستری و پوشش اولیه دیوارها", "رنگ‌آمیزی داخلی", "رنگ‌آمیزی نما و فلزات", "رنگ سقف و کارهای تزئینی"),
    listOf("محوطه‌سازی و زیرسازی حیاط", "کف‌سازی پیاده‌رو و پارکینگ", "نظافت نهایی کارگاه", "تست و تحویل تأسیسات", "تحویل پروژه و اسناد پایان کار")
)

private val STEP_LABELS = listOf("پروژه", "ساخت", "زمان و تورم")

@Composable
fun App() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val form = remember { FormState() }
    var snap by remember { mutableStateOf<Snapshot?>(null) }
    var loading by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }
    var step by remember { mutableStateOf(0) }
    var err by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Estimate?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        loading = true
        notice = null
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { DataRepository.load(ctx) }
            snap = loaded
            notice = when (loaded.source) {
                Source.ONLINE -> "قیمت‌ها با موفقیت به‌روز شد."
                Source.CACHED -> "اتصال به اینترنت برقرار نشد؛ آخرین داده‌ی ذخیره‌شده نمایش داده می‌شود."
                Source.BUNDLED -> "اتصال به اینترنت برقرار نشد؛ داده‌ی داخلی برنامه نمایش داده می‌شود."
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Column(Modifier.fillMaxSize().background(Paper)) {
        Header()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
            ) {
                val s = snap
                when (tab) {
                    0 -> CalcTab(
                        form = form,
                        step = step,
                        err = err,
                        onStep = { step = it; err = null },
                        onRun = {
                            val all = listOf(0, 2).firstNotNullOfOrNull { st -> validateStep(form, st)?.let { st to it } }
                            if (all != null) {
                                step = all.first
                                err = all.second
                            } else if (s != null) {
                                result = runEstimate(form, s)
                                err = null
                                tab = 1
                            }
                        }
                    )
                    1 -> if (result == null || s == null) {
                        Spacer(Modifier.height(16.dp))
                        Note("هنوز برآوردی انجام نشده است. از تب «محاسبه» شروع کن.")
                    } else {
                        ResultTab(result!!, s)
                    }
                    2 -> if (s == null) Loading() else PricesTab(s, loading, notice) { refresh() }
                    3 -> GuideTab()
                    4 -> AboutTab()
                }
            }
        }
        TabBar(tab) { tab = it }
    }
}

@Composable
fun Loading() {
    Spacer(Modifier.height(16.dp))
    Note("در حال خواندن قیمت‌ها…")
}

@Composable
fun Header() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Paper)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.brand_logo),
            contentDescription = null,
            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Txt("بهاسنج", size = 17f, bold = true)
            Txt("برآورد هزینه ساخت", size = 11.5f, color = Muted)
        }
    }
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .padding(top = 6.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        TABS.forEachIndexed { i, label ->
            val on = i == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(i) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = TAB_ICONS[i],
                    contentDescription = label,
                    tint = if (on) Accent else Muted,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(2.dp))
                Txt(label, size = 11f, bold = on, color = if (on) Accent else Muted)
            }
        }
    }
}

// ----------------------------------------------------------------- تب محاسبه (سه مرحله)

@Composable
fun CalcTab(
    form: FormState,
    step: Int,
    err: String?,
    onStep: (Int) -> Unit,
    onRun: () -> Unit
) {
    Spacer(Modifier.height(10.dp))
    Stepper(step) { onStep(it) }
    Spacer(Modifier.height(14.dp))

    when (step) {
        0 -> {
            FieldLabel("نوع کاربری")
            Spacer(Modifier.height(6.dp))
            SelectField(Engine.TYPE.map { it.key to it.label }, form.type) { form.type = it }
            Spacer(Modifier.height(12.dp))
            FieldLabel("استان")
            Spacer(Modifier.height(6.dp))
            SelectField(Engine.PROVINCES.keys.map { it to it }, form.province) { form.province = it }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    FieldLabel("تعداد طبقات")
                    Spacer(Modifier.height(6.dp))
                    NumberField(form.floors, { form.floors = it })
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel("تعداد واحد")
                    Spacer(Modifier.height(6.dp))
                    NumberField(form.units, { form.units = it })
                }
            }
            Spacer(Modifier.height(12.dp))
            FieldLabel("متراژ کل (متر مربع)")
            Spacer(Modifier.height(6.dp))
            NumberField(form.area, { form.area = it })
            Spacer(Modifier.height(8.dp))
            Hint("در حالت تک‌واحدی، ضریب مقیاس ۱ است و با افزایش تعداد واحد، برآورد هر متر کمتر می‌شود.")
        }
        1 -> {
            FieldLabel("کیفیت ساخت")
            Spacer(Modifier.height(6.dp))
            Seg(
                listOf("economy" to "اقتصادی", "standard" to "متعارف", "luxury" to "لوکس"),
                form.quality,
                { form.quality = it }
            )
            Spacer(Modifier.height(12.dp))
            FieldLabel("نوع سازه")
            Spacer(Modifier.height(6.dp))
            Seg(
                listOf("concrete" to "بتن‌آرمه", "steel" to "فلزی", "masonry" to "بنایی"),
                form.structure,
                { form.structure = it }
            )
            Spacer(Modifier.height(14.dp))
            FieldLabel("امکانات اختیاری")
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Engine.EXTRAS.forEach { ex ->
                    CheckLine(
                        label = ex.label,
                        sub = "+" + pct(ex.pct * 100),
                        checked = form.extras[ex.key] == true
                    ) { form.extras[ex.key] = it }
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel("هزینه‌های جانبی")
            Spacer(Modifier.height(6.dp))
            SwitchList {
                Engine.SIDE_COSTS.forEachIndexed { i, sc ->
                    if (i > 0) Divider()
                    SwitchRow(sc.label, pct(sc.pct * 100), form.side[sc.key] != false) { form.side[sc.key] = it }
                }
            }
        }
        2 -> {
            FieldLabel("مدت ساخت (ماه)")
            Spacer(Modifier.height(6.dp))
            NumberField(form.duration, { form.duration = it })
            Spacer(Modifier.height(12.dp))
            FieldLabel("نرخ تورم")
            Spacer(Modifier.height(6.dp))
            Seg(listOf(true to "زنده (از منابع)", false to "دستی"), form.liveInfl, { form.liveInfl = it })
            if (!form.liveInfl) {
                Spacer(Modifier.height(8.dp))
                FieldLabel("تورم سالانه (٪)")
                Spacer(Modifier.height(6.dp))
                NumberField(form.manualInfl, { form.manualInfl = it })
            }
            Spacer(Modifier.height(12.dp))
            SwitchList {
                SwitchRow("تعدیل پایه‌ی جدول تا امروز", null, form.escalate) { form.escalate = it }
            }
            Spacer(Modifier.height(12.dp))
            FieldLabel("برآورد تا مرحله")
            Spacer(Modifier.height(6.dp))
            SelectField(
                Engine.STAGES.mapIndexed { i, st -> i to st.label },
                form.untilStage
            ) { form.untilStage = it }
            Spacer(Modifier.height(12.dp))
            FieldLabel("قیمت زمین (تومان، اختیاری)")
            Spacer(Modifier.height(6.dp))
            NumberField(form.landPrice, { form.landPrice = it }, placeholder = "مثلاً ۵۰۰۰۰۰۰۰۰۰")
            Spacer(Modifier.height(6.dp))
            Hint("کل قیمت زمین به پول امروز. اگر نمی‌خواهی زمین در برآورد بیاید، صفر بگذار.")
            Spacer(Modifier.height(12.dp))
            SwitchList {
                SwitchRow("پروژه تخریب و نوسازی است (هزینه تخریب اضافه می‌شود)", null, form.demolition) { form.demolition = it }
            }
            if (form.demolition) {
                Spacer(Modifier.height(8.dp))
                FieldLabel("روش تخریب")
                Spacer(Modifier.height(6.dp))
                Seg(listOf("machine" to "ماشین‌آلات", "manual" to "دستی"), form.demoMethod, { form.demoMethod = it })
                Spacer(Modifier.height(10.dp))
                FieldLabel("زیربنای بنای موجود (متر مربع)")
                Spacer(Modifier.height(6.dp))
                NumberField(form.demoArea, { form.demoArea = it })
                Spacer(Modifier.height(10.dp))
                FieldLabel("نرخ تخریب هر متر (تومان)")
                Spacer(Modifier.height(6.dp))
                NumberField(form.demoRate, { form.demoRate = it }, placeholder = "خودکار")
                Spacer(Modifier.height(6.dp))
                Hint("نرخ خودکار: ماشینی ۹۰۰٬۰۰۰ و دستی ۱٬۶۰۰٬۰۰۰ تومان بر مترمربع (شامل بارگیری و حمل نخاله) + ۵٪ عوارض تخریب. مدت تخریب هم به زمان‌بندی اضافه می‌شود.")
            }
        }
    }

    if (err != null) {
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(RedSoft)
                .padding(12.dp)
        ) { Txt(err, size = 12.5f, color = Red, lineHeight = 20f) }
    }

    Spacer(Modifier.height(18.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (step > 0) {
            Btn("قبلی", primary = false, onClick = { onStep(step - 1) }, modifier = Modifier.weight(1f))
        }
        if (step < 2) {
            Btn("بعدی", primary = true, onClick = { onStep(step + 1) }, modifier = Modifier.weight(1f))
        } else {
            Btn("محاسبه برآورد", primary = true, onClick = onRun, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun Stepper(current: Int, onPick: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            STEP_LABELS.forEachIndexed { i, label ->
                val done = i < current
                val on = i == current
                Row(
                    modifier = Modifier.clickable { onPick(i) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (done || on) Accent else Line2),
                        contentAlignment = Alignment.Center
                    ) {
                        Txt("${faInt((i + 1).toDouble())}", size = 11f, bold = true, color = if (done || on) Color.White else Muted)
                    }
                    Spacer(Modifier.width(6.dp))
                    Txt(label, size = 12f, bold = on, color = if (on) AccentInk else Muted)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(Line2)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(((current + 1) / 3f))
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Accent)
            )
        }
    }
}

// ----------------------------------------------------------------- تب برآورد (نتیجه)

@Composable
fun ResultTab(r: Estimate, snap: Snapshot) {
    val (tv, tu) = money(r.total)
    val (wv, wu) = money(r.withInflation)
    Spacer(Modifier.height(10.dp))
    Hero(
        label = "برآورد کل ساخت (پول امروز، بدون تورم دوره)",
        value = "$tv $tu",
        exact = "دقیق: ${faInt(r.total)} تومان",
        sub = "بازه‌ی برآورد: ${moneyText(r.rangeLow)} تا ${moneyText(r.rangeHigh)} · ${faInt(r.duration.toDouble())} ماه ساخت"
    )
    Spacer(Modifier.height(12.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("هزینه‌ی هر متر (پایه)", faNum(r.perM2 / 1e6, 1), "میلیون تومان", modifier = Modifier.weight(1f))
        Stat("هزینه‌ی هر واحد", moneyText(r.perUnit), tone = "accent", modifier = Modifier.weight(1f))
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat(
            "با تورم دوره‌ی ساخت",
            "$wv $wu",
            tone = "warn",
            sub = "+${pct(r.inflationPct)} نسبت به پول امروز",
            modifier = Modifier.weight(1f)
        )
        Stat(
            "صرفه‌جویی مقیاس",
            pct(r.scaleSavingPct),
            sub = "از اثر تعداد واحد",
            modifier = Modifier.weight(1f)
        )
    }

    Hero(
        label = "جمع کل پروژه (ساخت + تخریب + زمین)",
        value = money(r.project.withInflation).let { "${it.first} ${it.second}" },
        exact = "دقیق: ${faInt(r.project.withInflation)} تومان",
        sub = "بدون تورم: ${moneyText(r.project.noInflation)} · اثر تورم: ${moneyText(r.project.premium)} · مدت کل: ${faInt(r.project.totalMonths.toDouble())} ماه"
    )
    Spacer(Modifier.height(10.dp))
    SectionTitle("زمین و تخریب", "خارج از هزینه ساخت")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat(
            "هزینه تخریب و حمل نخاله",
            if (r.demolition.on) moneyText(r.demolition.cost) else "—",
            tone = if (r.demolition.on) "warn" else "",
            sub = if (r.demolition.on) "${faInt(r.demolition.area)} متر · ${faInt(r.demolition.months.toDouble())} ماه" else "تخریب وارد نشده",
            modifier = Modifier.weight(1f)
        )
        Stat(
            "قیمت زمین",
            if (r.landPrice > 0) moneyText(r.landPrice) else "—",
            sub = if (r.landPrice > 0) "به پول امروز، بدون تورم" else "زمین وارد نشده",
            modifier = Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(10.dp))
    Card {
        Column {
            if (r.demolition.on) {
                FactorRow("تخریب و حمل نخاله", "${faInt(r.demolition.area)} متر × ${faInt(r.demolition.rate)} تومان + ${pct(r.demolition.permitPct * 100, 0)} عوارض", moneyText(r.demolition.cost))
                Divider()
                FactorRow("اثر تورم روی تخریب", "${faInt(r.demolition.months.toDouble())} ماه", moneyText(r.demolition.inflated - r.demolition.cost))
                Divider()
            }
            if (r.landPrice > 0) {
                FactorRow("قیمت زمین", "به پول امروز", moneyText(r.landPrice))
                Divider()
            }
            FactorRow("جمع کل پروژه (ساخت + تخریب + زمین)", "مدت کل با تخریب: ${faInt(r.project.totalMonths.toDouble())} ماه", moneyText(r.project.noInflation), mult = true)
            Divider()
            FactorRow("جمع کل با تورم", null, moneyText(r.project.withInflation))
        }
    }

    SectionTitle("تفکیک گروه‌های کاری", "درصد از کل فیزیکی")
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            r.groups.forEach { g ->
                BarRow(g.group, "${pct(g.share * 100)} · ${moneyText(g.amount)}", g.share * 100)
            }
        }
    }

    val mixSum = (r.mixMaterial + r.mixLabor + r.mixEquipment).takeIf { it > 0 } ?: 1.0
    SectionTitle("ترکیب هزینه", "مصالح، دستمزد، ماشین‌آلات")
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BarRow("مصالح", pct(r.mixMaterial / mixSum * 100), r.mixMaterial / mixSum * 100)
            BarRow("دستمزد", pct(r.mixLabor / mixSum * 100), r.mixLabor / mixSum * 100)
            BarRow("ماشین‌آلات", pct(r.mixEquipment / mixSum * 100), r.mixEquipment / mixSum * 100)
        }
    }

    SectionTitle("جریان پرداخت ماهانه", "پول امروز و با تورم")
    ScheduleChart(r.schedule)

    SectionTitle("برآورد تا «${r.partial.label}»")
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FactorRow("هزینه‌ی تا این مرحله (پول امروز)", null, moneyText(r.partial.noInflation), mult = true)
            FactorRow("با تورم تا این مرحله", null, moneyText(r.partial.withInflation))
            FactorRow("باقی‌مانده تا پایان پروژه", null, moneyText(r.partial.remainingToFull))
        }
    }

    SectionTitle("مراحل ساخت و ریز کارها", "۱۲ مرحله")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        r.stages.forEachIndexed { i, st ->
            val items = STAGE_ITEMS.getOrNull(i).orEmpty()
            Acc("${faInt((i + 1).toDouble())}. ${st.label}", open = false) {
                Txt(
                    "سهم: ${pct(st.share * 100)} · مبلغ: ${moneyText(st.amount)} · ماه ${faInt(st.monthStart.toDouble())} تا ${faInt(st.monthEnd.toDouble())}",
                    size = 12f, color = Muted, lineHeight = 20f
                )
                Txt("ریز کارهای این مرحله:", size = 12.5f, bold = true, color = Ink2)
                items.forEach { item ->
                    Txt("•  $item", size = 13f, color = Ink2, lineHeight = 24f)
                }
                Hint("مبلغ کل این مرحله بالاست؛ داده‌ی دقیق تفکیک مبلغ بین ریز کارها در دست نیست و برای آن عدد حدسی نمایش داده نمی‌شود.")
            }
        }
    }

    SectionTitle("ضرایب محاسبه")
    Card {
        Column {
            FactorRow("پایه‌ی جدول (طبقات)", "میانگین کشوری ${faNum(r.factors.baseTable, 2)} میلیون تومان", "")
            Divider()
            FactorRow("تعدیل پایه تا امروز", "تورم ماهانه ${pct(snap.inflation.monthly)}", "×${faNum(r.factors.escBase, 3)}", mult = true)
            Divider()
            FactorRow("کیفیت", null, "×${faNum(r.factors.quality, 2)}")
            Divider()
            FactorRow("سازه", null, "×${faNum(r.factors.structure, 2)}")
            Divider()
            FactorRow("منطقه", null, "×${faNum(r.factors.region, 2)}")
            Divider()
            FactorRow("کاربری", null, "×${faNum(r.factors.type, 2)}")
            Divider()
            FactorRow("مقیاس پروژه", "${faNum(r.units.toDouble())} واحد", "×${faNum(r.factors.scale, 3)}")
        }
    }

    if (r.extras.isNotEmpty() || r.side.isNotEmpty()) {
        SectionTitle("امکانات و هزینه‌های جانبی")
        Card {
            Column {
                r.extras.forEach { e ->
                    FactorRow(e.label, "+${pct(e.pct * 100)}", moneyText(e.amount))
                    Divider()
                }
                r.side.forEach { s ->
                    FactorRow(s.label, "+${pct(s.pct * 100)} از مستقیم", moneyText(s.amount))
                    Divider()
                }
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    Note(
        "این برآورد یک ابزار بودجه‌بندی اولیه است، نه فهرست‌بها یا قرارداد. برای قیمت قطعی، استعلام مستقیم از پیمانکار لازم است."
    )
}

// ----------------------------------------------------------------- تب قیمت‌ها

@Composable
fun PricesTab(snap: Snapshot, loading: Boolean, notice: String?, onRefresh: () -> Unit) {
    Spacer(Modifier.height(10.dp))
    val src = when (snap.source) {
        Source.ONLINE -> "به‌روز (آنلاین)"
        Source.CACHED -> "آخرین دریافت ذخیره‌شده"
        Source.BUNDLED -> "داده‌ی داخلی برنامه"
    }
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt("نرخ تورم سالانه", size = 12.5f, color = Muted)
            Txt(pct(snap.inflation.annual), size = 28f, bold = true)
            Txt(
                "ماهانه ${pct(snap.inflation.monthly)} · ماه ${snap.inflation.monthLabel}",
                size = 12f,
                color = Muted
            )
            Pill(src, ok = snap.source == Source.ONLINE)
        }
    }

    SectionTitle("قیمت مصالح", "میانه‌ی فروشندگان")
    Card(padding = 8.dp) {
        Column {
            snap.indicators.forEachIndexed { i, ind ->
                if (i > 0) Divider()
                Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Txt(ind.title, size = 13.5f, bold = true)
                        Txt("${faInt(ind.median)} تومان", size = 13.5f, bold = true)
                    }
                    Txt(
                        "${ind.unit} · بازه ${faInt(ind.min)} تا ${faInt(ind.max)} · ${faInt(ind.count.toDouble())} منبع",
                        size = 11.5f,
                        color = Muted,
                        lineHeight = 18f
                    )
                    if (ind.note.isNotEmpty()) Txt(ind.note, size = 11.5f, color = Muted, lineHeight = 18f)
                }
            }
        }
    }
    if (snap.materialsSource.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Hint("منبع: ${snap.materialsSource}")
    }
    Spacer(Modifier.height(12.dp))
    Btn(
        text = if (loading) "در حال به‌روزرسانی…" else "به‌روزرسانی قیمت‌ها",
        primary = true,
        onClick = { if (!loading) onRefresh() },
        modifier = Modifier.fillMaxWidth()
    )
    if (notice != null) {
        Spacer(Modifier.height(10.dp))
        Note(notice)
    }
}

// ----------------------------------------------------------------- تب راهنما

@Composable
fun GuideTab() {
    Spacer(Modifier.height(10.dp))
    Acc("عدد پایه از کجا می‌آید؟", open = true) {
        Txt(
            "پایه محاسبه، جدول شماره ۱۰ سازمان نظام مهندسی ساختمان برای سال ۱۴۰۵ است: میانگین کشوری هزینه ساخت ساختمان‌های متعارف به تفکیک گروه طبقات. این ارقام بدون هزینه‌های جانبی هستند و جنبه استعلامی دارند.",
            size = 13f, color = Ink2, lineHeight = 24f
        )
        Table(
            headers = listOf("تعداد طبقات", "میلیون تومان بر م²"),
            rows = listOf(2, 5, 7, 10, 12, 15, 16).map { f ->
                listOf("${faInt(f.toDouble())} طبقه", faNum(Engine.basePerM2(f), 2))
            }
        )
    }
    Acc("ضریب‌های پروژه", open = false) {
        Txt(
            "کیفیت: اقتصادی ×${faNum(Engine.QUALITY[0].factor, 2)} · متعارف ×${faNum(Engine.QUALITY[1].factor, 2)} · لوکس ×${faNum(Engine.QUALITY[2].factor, 2)}",
            size = 13f, color = Ink2, lineHeight = 24f
        )
        Txt(
            "نوع سازه: بتن‌آرمه ×${faNum(Engine.STRUCTURE[0].factor, 2)} · فلزی ×${faNum(Engine.STRUCTURE[1].factor, 2)} · بنایی ×${faNum(Engine.STRUCTURE[2].factor, 2)}",
            size = 13f, color = Ink2, lineHeight = 24f
        )
        Txt(
            "ضریب منطقه‌ای: هزینه ساخت در تهران و استان‌های برخوردار بیشتر و در استان‌های کم‌برخوردار کمتر از میانگین کشوری است.",
            size = 13f, color = Ink2, lineHeight = 24f
        )
        Table(
            headers = listOf("استان", "ضریب"),
            rows = Engine.PROVINCES.entries.sortedByDescending { it.value }.map { listOf(it.key, "×${faNum(it.value, 2)}") }
        )
    }
    Acc("تعداد واحد بیشتر، چرا ارزان‌تر می‌شود؟", open = false) {
        Txt(
            "بخشی از هزینه‌ها به تعداد واحدها وابسته نیست: تجهیز کارگاه، ماشین‌آلات، دفتر فنی، انبارش و سرپرستی. هرچه پروژه بزرگ‌تر باشد این‌ها روی واحد بیشتری پخش می‌شود. ضریب مقیاس تا کف ۰٫۸۴ پایین می‌آید؛ یعنی حداکثر ۱۶ درصد ارزان‌تر.",
            size = 13f, color = Ink2, lineHeight = 24f
        )
    }
    Acc("تورم چطور حساب می‌شود؟", open = false) {
        Txt(
            "دو چیز جدا محاسبه می‌شود: تعدیل پایه تا امروز با تورم ماهانه، و تورم دوره‌ی ساخت که هزینه روی ۱۲ مرحله پخش می‌شود و هر پرداخت ماهانه با نرخ مرکب جلو می‌رود. نرخ سالانه به نرخ ماهانه مرکب تبدیل می‌شود.",
            size = 13f, color = Ink2, lineHeight = 24f
        )
    }
    Acc("برآورد تا هر مرحله (ساخت نیمه‌کاره)", open = false) {
        Txt(
            "در فرم مرحله‌ی سوم می‌توانی مشخص کنی تا کدام مرحله پیش می‌روی. اپ هزینه‌ی فیزیکی مراحل تا همان نقطه را جمع می‌زند و تورم را فقط برای مدت همان بخش اعمال می‌کند.",
            size = 13f, color = Ink2, lineHeight = 24f
        )
    }
    Acc("قیمت‌های زنده", open = false) {
        Txt(
            "قیمت مصالح پایه از منابع آنلاین خوانده می‌شود و میانه‌ی قیمت فروشندگان برای هر کالا محاسبه می‌شود. نرخ تورم از گزارش مرکز آمار ایران خوانده می‌شود. اگر دریافت زنده ممکن نباشد، آخرین مقدار معتبر ذخیره‌شده استفاده می‌شود.",
            size = 13f, color = Ink2, lineHeight = 24f
        )
    }
    Acc("محدودیت‌ها و هشدار", open = false) {
        Txt(
            "این اپ یک ابزار برآورد و بودجه‌بندی اولیه است، نه فایل محاسباتی سازه یا قرارداد پیمانکاری. قیمت زمین، تأمین مالی، خسارت تأخیر و تغییرات ناگهانی بازار در آن نیست. برای قیمت قطعی، فهرست‌بها یا استعلام مستقیم از پیمانکار لازم است.",
            size = 13f, color = Ink2, lineHeight = 24f
        )
    }
}

// ----------------------------------------------------------------- تب درباره

@Composable
fun AboutTab() {
    val ctx = LocalContext.current
    Spacer(Modifier.height(10.dp))
    Card(padding = 22.dp) {
        Image(
            painter = painterResource(R.drawable.brand_logo),
            contentDescription = null,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.height(10.dp))
        Txt("گروه سازنده", size = 12.5f, color = Muted)
        Txt("رونیا سازه", size = 30f, bold = true)
        Txt("طراحی و توسعه‌ی ابزارهای کاربردی برای صنعت ساختمان", size = 12.5f, color = Muted, lineHeight = 20f)
    }

    SectionTitle("تیم ما")
    Card(padding = 8.dp) {
        Column {
            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Txt("گروه رونیا سازه", size = 13.5f, bold = true)
                    Txt("ایده، مدل محاسبه و توسعه‌ی بهاسنج", size = 11.5f, color = Muted)
                }
                Txt("تیم فنی", size = 12f, color = Accent, bold = true)
            }
            Divider()
            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Txt("امیرحسین میرکاظمی", size = 13.5f, bold = true)
                    Txt("ناظر پایه دو نظام مهندسی · علاقه‌مند به حوزه IT در صنعت ساختمان", size = 11.5f, color = Muted, lineHeight = 18f)
                }
                Txt("سرپرست", size = 12f, color = Accent, bold = true)
            }
        }
    }

    SectionTitle("درباره‌ی من")
    Note(
        "امیرحسین میرکاظمی هستم؛ ناظر پایه دو سازمان نظام مهندسی ساختمان. سال‌ها در کارگاه‌های ساخت‌وساز بوده‌ام و دیده‌ام که بزرگ‌ترین دغدغه‌ی هر پروژه «این ساختمان چقدر تمام می‌شود؟» است. بهاسنج را با همین هدف ساختم: عددی قابل اتکا، بر پایه‌ی جدول رسمی ۱۴۰۵ و قیمت‌های روز مصالح."
    )

    SectionTitle("ارتباط با ما")
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:amirkazemi8@gmail.com?subject=بهاسنج"))
                    ctx.startActivity(i)
                },
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Txt("پشتیبانی بهاسنج", size = 13.5f, bold = true)
            Txt("amirkazemi8@gmail.com", size = 12.5f, color = AccentInk, bold = true)
        }
    }

    SectionTitle("نسخه‌ی اپلیکیشن")
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Txt("نسخه", size = 13.5f)
            Txt("2.0.0", size = 13.5f, bold = true)
        }
    }
}
