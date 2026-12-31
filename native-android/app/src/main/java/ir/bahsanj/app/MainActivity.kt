package ir.bahsanj.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxWidth()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        BahaSanjScreen()
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------- formatting

private val faFormat: NumberFormat = NumberFormat.getNumberInstance(Locale("fa", "IR"))

private fun num(x: Double, digits: Int = 0): String {
    faFormat.maximumFractionDigits = digits
    faFormat.minimumFractionDigits = 0
    return faFormat.format(x)
}

/** تومان به میلیارد */
private fun billion(toman: Double): String = num(toman / 1e9, 2) + " میلیارد تومان"

/** میلیون تومان */
private fun million(toman: Double): String = num(toman / 1e6, 1) + " میلیون"

private fun pct(x: Double): String = num(x, 1) + "٪"

// ----------------------------------------------------------------- screen

private data class Form(
    val units: String = "8",
    val floors: String = "5",
    val area: String = "600",
    val duration: String = "18",
    val province: String = "تهران",
    val quality: String = "standard",
    val structure: String = "concrete",
    val type: String = "residential",
    val liveInflation: Boolean = true,
    val manualInflation: String = "40",
    val extras: Set<String> = emptySet(),
    val sideOff: Set<String> = emptySet(),
    val demolition: Boolean = false,
    val demoArea: String = "",
    val demoMethod: String = "machine",
    val landPrice: String = "",
    val untilStage: Int = -1
)

private fun Form.toInput(): ProjectInput? {
    val u = units.toIntOrNull() ?: return null
    val f = floors.toIntOrNull() ?: return null
    val a = area.replace(",", "").toDoubleOrNull() ?: return null
    val d = duration.toIntOrNull() ?: return null
    if (u < 1 || f < 1 || a <= 0 || d < 1) return null
    return ProjectInput(
        units = u,
        floors = f,
        totalArea = a,
        duration = d,
        province = province,
        quality = quality,
        structure = structure,
        type = type,
        useLiveInflation = liveInflation,
        annualInflation = manualInflation.toDoubleOrNull() ?: 0.0,
        extras = extras,
        sideCosts = SIDE_KEYS.associateWith { !sideOff.contains(it) },
        untilStage = if (untilStage < 0) null else untilStage,
        demolition = demolition,
        demoArea = demoArea.toDoubleOrNull() ?: 0.0,
        demoMethod = demoMethod,
        landPrice = landPrice.replace(",", "").toDoubleOrNull() ?: 0.0
    )
}

private val SIDE_KEYS = Engine.SIDE_COSTS.map { it.key }

@Composable
private fun BahaSanjScreen() {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf<Snapshot?>(null) }
    var form by remember { mutableStateOf(Form()) }

    LaunchedEffect(Unit) {
        snapshot = withContext(Dispatchers.IO) { DataRepository.load(context) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("بهاسنج", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            "برآورد هزینه‌ی تمام‌شده‌ی ساخت با قیمت‌های آنلاین مصالح و دستمزد",
            style = MaterialTheme.typography.bodyMedium
        )

        val snap = snapshot
        if (snap == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.height(24.dp))
                Spacer(Modifier.height(0.dp))
                Text("  در حال دریافت قیمت‌ها…")
            }
            return@Column
        }

        SourceBadge(snap)

        Section("مشخصات پروژه") {
            NumberField("تعداد واحد", form.units) { form = form.copy(units = it) }
            NumberField("تعداد طبقات روی زمین", form.floors) { form = form.copy(floors = it) }
            NumberField("زیربنای کل (متر مربع)", form.area) { form = form.copy(area = it) }
            NumberField("مدت ساخت (ماه)", form.duration) { form = form.copy(duration = it) }
            ChoiceRow("استان / منطقه", Engine.PROVINCES.keys.toList(), form.province, { it }) {
                form = form.copy(province = it)
            }
            ChoiceRow("کیفیت", Engine.QUALITY.map { it.key to it.label }, form.quality) { form = form.copy(quality = it) }
            ChoiceRow("نوع سازه", Engine.STRUCTURE.map { it.key to it.label }, form.structure) { form = form.copy(structure = it) }
            ChoiceRow("کاربری", Engine.TYPE.map { it.key to it.label }, form.type) { form = form.copy(type = it) }
        }

        Section("امکانات اضافی") {
            Engine.EXTRAS.forEach { e ->
                CheckRow(e.label, form.extras.contains(e.key)) {
                    form = form.copy(extras = if (it) form.extras + e.key else form.extras - e.key)
                }
            }
        }

        Section("هزینه‌های جانبی (پیش‌فرض: همه فعال)") {
            Engine.SIDE_COSTS.forEach { c ->
                CheckRow(c.label, !form.sideOff.contains(c.key)) {
                    form = form.copy(sideOff = if (it) form.sideOff - c.key else form.sideOff + c.key)
                }
            }
        }

        Section("تخریب و زمین (اختیاری)") {
            SwitchRow("تخریب بنای قدیمی", form.demolition) { form = form.copy(demolition = it) }
            if (form.demolition) {
                NumberField("متراژ تخریب (متر مربع)", form.demoArea) { form = form.copy(demoArea = it) }
                ChoiceRow("روش تخریب", listOf("machine" to "ماشینی", "manual" to "دستی"), form.demoMethod) {
                    form = form.copy(demoMethod = it)
                }
            }
            NumberField("قیمت زمین (تومان، اختیاری)", form.landPrice) { form = form.copy(landPrice = it) }
        }

        Section("تورم") {
            SwitchRow("استفاده از نرخ تورم زنده (${pct(snap.market.annual)} سالانه)", form.liveInflation) {
                form = form.copy(liveInflation = it)
            }
            if (!form.liveInflation) {
                NumberField("نرخ تورم سالانه (٪)", form.manualInflation) { form = form.copy(manualInflation = it) }
            }
        }

        Section("تا کدام مرحله؟ (برآورد جزئی)") {
            RadioRow("کل پروژه", form.untilStage < 0) { form = form.copy(untilStage = -1) }
            Engine.STAGES.forEachIndexed { i, st ->
                RadioRow(st.label, form.untilStage == i) { form = form.copy(untilStage = i) }
            }
        }

        val input = form.toInput()
        if (input == null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "اعداد را کامل و معتبر وارد کنید.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.error
                )
            }
        } else {
            val result = Engine.estimate(
                input,
                Market(snap.market.annual, snap.market.monthly)
            )
            Results(result, snap)
        }

        MaterialsSection(snap)
        Text(
            "این برآورد جایگزین نظر کارشناسی مهندس یا پیمانکار نیست. قیمت‌ها از منابع آنلاین و به‌روزرسانی هر ۳ ساعت است.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SourceBadge(snap: Snapshot) {
    val label = when (snap.source) {
        Source.ONLINE -> "قیمت‌ها: به‌روز (آنلاین)"
        Source.CACHED -> "قیمت‌ها: آخرین دریافت ذخیره‌شده (آفلاین)"
        Source.BUNDLED -> "قیمت‌ها: داده‌ی داخلی برنامه (آفلاین)"
    }
    Text(label, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) where T : Any {
    Text(title, style = MaterialTheme.typography.labelLarge)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { opt ->
            FilterChip(
                selected = opt == selected,
                onClick = { onSelect(opt) },
                label = { Text(labelOf(opt)) }
            )
        }
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit
) {
    ChoiceRow(title, options, options.firstOrNull { it.first == selectedKey } ?: options.first(), { it.second }) {
        onSelect(it.first)
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, modifier = Modifier.padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label)
    }
}

// ----------------------------------------------------------------- results

@Composable
private fun Results(r: Estimate, snap: Snapshot) {
    Section("نتیجه‌ی برآورد") {
        Text("قیمت ثابت (بدون تورم)", style = MaterialTheme.typography.labelLarge)
        Text(billion(r.projectNoInflation), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("با احتساب تورم در مدت ${num(r.duration.toDouble())} ماه", style = MaterialTheme.typography.labelLarge)
        Text(billion(r.projectWithInflation), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("اختلاف تورم: ${billion(r.inflationPremium)} (${pct(r.inflationPct)})")
        Text("بازه‌ی محتمل: ${billion(r.rangeLow)} تا ${billion(r.rangeHigh)}")
        Text("هر متر مربع: ${million(r.perM2)} تومان (بدون تورم)")
        Text("صرفه‌جویی مقیاس: ${pct(r.scaleSavingPct)} | نرخ تورم ماهانه: ${pct(r.monthlyRate)}")
    }

    Section("برآورد تا مرحله‌ی انتخابی") {
        val p = r.partial
        Text(if (p.isFull) "کل پروژه" else p.label, fontWeight = FontWeight.Bold)
        Text("بدون تورم: ${billion(p.noInflation)}")
        Text("با تورم: ${billion(p.withInflation)}")
        Text("مدت: ${num(p.durationMonths.toDouble())} ماه | هر متر: ${million(p.perM2)} تومان")
    }

    Section("ریز هزینه‌ها بر اساس گروه") {
        r.groups.forEach { g ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(g.group)
                Text("${pct(g.share * 100)} | ${billion(g.amount)}")
            }
        }
        Text(
            "سهم مصالح: ${billion(r.mixMaterial)} | دستمزد: ${billion(r.mixLabor)} | ماشین‌آلات: ${billion(r.mixEquipment)}",
            style = MaterialTheme.typography.bodySmall
        )
    }

    Section("مراحل ساخت") {
        r.stages.forEach { s ->
            Column {
                Text(s.stage.label, fontWeight = FontWeight.Medium)
                Text(
                    "${billion(s.amount)} | ماه ${num(s.monthStart.toDouble())} تا ${num(s.monthEnd.toDouble())} | با تورم تجمعی: ${billion(s.cumInflated)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    if (r.extras.isNotEmpty() || r.side.isNotEmpty() || r.demoCost > 0 || r.landPrice > 0) {
        Section("هزینه‌های اضافه") {
            r.extras.forEach { (key, amount) ->
                val label = Engine.EXTRAS.first { it.key == key }.label
                Text("$label: ${billion(amount)}")
            }
            r.side.forEach { (key, amount) ->
                val label = Engine.SIDE_COSTS.first { it.key == key }.label
                Text("$label: ${billion(amount)}")
            }
            if (r.demoCost > 0) Text("تخریب (${num(r.demoMonths.toDouble())} ماه): ${billion(r.demoCost)}")
            if (r.landPrice > 0) Text("قیمت زمین: ${billion(r.landPrice)}")
        }
    }
}

@Composable
private fun MaterialsSection(snap: Snapshot) {
    Section("قیمت امروز مصالح") {
        snap.indicators.forEach { i ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(i.title, modifier = Modifier.padding(end = 8.dp))
                Text("${num(i.median)} تومان / ${i.unit}")
            }
        }
        if (snap.indicators.isEmpty()) Text("داده‌ای برای نمایش نیست.")
    }
}
