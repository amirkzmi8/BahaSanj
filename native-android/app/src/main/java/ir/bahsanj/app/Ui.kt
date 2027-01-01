package ir.bahsanj.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import java.text.NumberFormat
import java.util.Locale
import ir.bahsanj.app.R

// ----------------------------------------------------------------- palette (از style.css)

val Paper = Color(0xFFF1F4F1)
val Surface = Color(0xFFFFFFFF)
val Ink = Color(0xFF13221E)
val Ink2 = Color(0xFF33443F)
val Muted = Color(0xFF63736E)
val Line = Color(0xFFDFE6E1)
val Line2 = Color(0xFFEDF1EE)
val Accent = Color(0xFF0E7C66)
val AccentInk = Color(0xFF0A5A4A)
val AccentSoft = Color(0xFFE2F1ED)
val AccentBorder = Color(0xFFBFE2D8)
val AccentChipBorder = Color(0xFF9FD3C5)
val Amber = Color(0xFFB4691A)
val AmberSoft = Color(0xFFFBEFDD)
val AmberBorder = Color(0xFFF0DBB8)
val AmberInk = Color(0xFF7A4A12)
val Red = Color(0xFFB23A26)
val RedSoft = Color(0xFFFBEAE6)
val SelRow = Color(0xFFE6F3EF)

private val FaFamily = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_bold, FontWeight.Bold)
)

val AppTypography = Typography(
    bodyLarge = TextStyle(fontFamily = FaFamily),
    bodyMedium = TextStyle(fontFamily = FaFamily),
    bodySmall = TextStyle(fontFamily = FaFamily),
    labelLarge = TextStyle(fontFamily = FaFamily),
    labelMedium = TextStyle(fontFamily = FaFamily),
    labelSmall = TextStyle(fontFamily = FaFamily),
    titleMedium = TextStyle(fontFamily = FaFamily),
    titleLarge = TextStyle(fontFamily = FaFamily)
)

// ----------------------------------------------------------------- format (همان قالب‌بندی app.js)

private val faLocale: NumberFormat = NumberFormat.getNumberInstance(Locale("fa", "IR"))

fun faNum(x: Double, digits: Int = 0): String {
    val f = NumberFormat.getNumberInstance(Locale("fa", "IR"))
    f.minimumFractionDigits = digits
    f.maximumFractionDigits = digits
    return f.format(x)
}

fun faInt(x: Double): String = faNum(Math.round(x).toDouble(), 0)
fun pct(x: Double, d: Int = 1): String = faNum(x, d) + "٪"

/** مثل money() در app.js: مقدار و واحد جدا */
fun money(n: Double): Pair<String, String> {
    val a = kotlin.math.abs(n)
    return when {
        a >= 1e12 -> faNum(n / 1e12, 2) to "هزار میلیارد تومان"
        a >= 1e9 -> faNum(n / 1e9, 1) to "میلیارد تومان"
        a >= 1e6 -> faNum(n / 1e6, 1) to "میلیون تومان"
        else -> faInt(n) to "تومان"
    }
}

fun moneyText(n: Double): String {
    val (v, u) = money(n)
    return "$v $u"
}

// ----------------------------------------------------------------- icons (همان مسیرهای SVG تب‌بار)

private fun strokeIcon(name: String, vararg paths: String): ImageVector {
    val b = Builder(name, 24.dp, 24.dp, 24f, 24f)
    paths.forEach { d ->
        b.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
    return b.build()
}

val IconCalc: ImageVector by lazy { strokeIcon("calc", "M4 20V10M10 20V4M16 20v-7M22 20H2") }
val IconResult: ImageVector by lazy { strokeIcon("result", "M5 3h14v18l-7-4-7 4V3z") }
val IconPrices: ImageVector by lazy { strokeIcon("prices", "M3 17l6-6 4 4 8-8M15 7h6v6") }
val IconGuide: ImageVector by lazy {
    strokeIcon("guide", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0", "M9.5 9a2.5 2.5 0 1 1 5 0c0 2-2.5 2-2.5 4M12 17.5v.01")
}
val IconAbout: ImageVector by lazy {
    strokeIcon("about", "M5.8 8a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0-6.4 0", "M3 20c0-3.3 2.7-5.5 6-5.5s6 2.2 6 5.5M16.5 11.2a3 3 0 1 0 0-6M18 20c0-2.4-.8-4.2-2.2-5.3")
}

// ----------------------------------------------------------------- primitives

@Composable
fun Txt(
    text: String,
    modifier: Modifier = Modifier,
    size: Float = 15f,
    bold: Boolean = false,
    color: Color = Ink,
    align: TextAlign? = null,
    lineHeight: Float = 0f
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontFamily = FaFamily,
        fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = align,
        lineHeight = if (lineHeight > 0f) lineHeight.sp else androidx.compose.ui.unit.TextUnit.Unspecified
    )
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    background: Color = Surface,
    borderColor: Color = Line,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(1.dp, shape, clip = false)
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .padding(padding)
    ) { content() }
}

@Composable
fun SectionTitle(title: String, hint: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Txt(title, size = 15.5f, bold = true)
        if (hint != null) Txt(hint, size = 11.5f, color = Muted)
    }
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface)
            .border(1.dp, Line, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Txt(text, size = 12f, color = Muted, lineHeight = 20f)
    }
}

@Composable
fun Pill(text: String, ok: Boolean = false) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (ok) AccentSoft else Line2)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Txt(text, size = 11.5f, color = if (ok) AccentInk else Ink2)
    }
}

@Composable
fun Stat(
    label: String,
    value: String,
    unit: String = "",
    tone: String = "",
    sub: String? = null,
    modifier: Modifier = Modifier
) {
    val bg = when (tone) {
        "accent" -> AccentSoft
        "warn" -> AmberSoft
        else -> Surface
    }
    val border = when (tone) {
        "accent" -> AccentBorder
        "warn" -> AmberBorder
        else -> Line
    }
    val valueColor = when (tone) {
        "accent" -> AccentInk
        "warn" -> AmberInk
        else -> Ink
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(15.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Txt(label, size = 11.5f, color = Muted, lineHeight = 18f)
        Row(verticalAlignment = Alignment.Bottom) {
            Txt(value, size = 17.5f, bold = true, color = valueColor)
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Txt(unit, size = 11f, color = Muted)
            }
        }
        if (sub != null) Txt(sub, size = 11.5f, color = Muted, lineHeight = 18f)
    }
}

@Composable
fun Hero(label: String, value: String, exact: String, sub: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(18.dp), clip = false)
            .clip(RoundedCornerShape(18.dp))
            .background(Surface)
            .border(1.dp, Line, RoundedCornerShape(18.dp))
            .height(IntrinsicSize.Min)
    ) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(Accent))
        Column(Modifier.padding(16.dp).weight(1f)) {
            Txt(label, size = 12.5f, color = Muted, lineHeight = 20f)
            Row(verticalAlignment = Alignment.Bottom) {
                Txt(value, size = 31f, bold = true, lineHeight = 40f)
            }
            Txt(exact, size = 11.5f, color = Color(0xFF8A9994))
            Txt(sub, size = 12.5f, color = Muted, lineHeight = 20f)
        }
    }
}


@Composable
fun Btn(text: String, primary: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, small: Boolean = false) {
    val shape = RoundedCornerShape(if (small) 11.dp else 14.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (primary) Accent else Surface)
            .border(1.dp, if (primary) Accent else Line, shape)
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (small) 14.dp else 18.dp,
                vertical = if (small) 9.dp else 14.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Txt(
            text,
            size = if (small) 12.5f else 15f,
            bold = primary,
            color = if (primary) Color.White else Ink2
        )
    }
}

@Composable
fun FieldLabel(text: String, muted: String? = null) {
    Row {
        Txt(text, size = 13.5f, bold = true, color = Ink2)
        if (muted != null) {
            Spacer(Modifier.width(4.dp))
            Txt(muted, size = 13.5f, color = Muted)
        }
    }
}

@Composable
fun Hint(text: String) {
    Txt(text, size = 12f, color = Muted, lineHeight = 20f)
}

@Composable
fun NumberField(value: String, onChange: (String) -> Unit, placeholder: String = "") {
    val shape = RoundedCornerShape(13.dp)
    BasicTextField(
        value = value,
        onValueChange = { onChange(it) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
        textStyle = TextStyle(color = Ink, fontSize = 15.5f.sp, fontWeight = FontWeight.Normal),
        cursorBrush = SolidColor(Accent),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(shape)
                    .background(Surface)
                    .border(1.dp, Line, shape)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) Txt(placeholder, size = 15.5f, color = Muted)
                inner()
            }
        }
    )
}

@Composable
fun <T> SelectField(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(13.dp)
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(shape)
                .background(Surface)
                .border(1.dp, Line, shape)
                .clickable { open = true }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Txt(options.firstOrNull { it.first == selected }?.second ?: "", size = 15.5f)
            Txt("▾", size = 13f, color = Muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (k, label) ->
                DropdownMenuItem(
                    text = { Txt(label, size = 14f, bold = k == selected, color = if (k == selected) AccentInk else Ink) },
                    onClick = {
                        onSelect(k)
                        open = false
                    }
                )
            }
        }
    }
}

@Composable
fun <T> Seg(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, wide: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(Line2)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (k, label) ->
            val on = k == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) Surface else Color.Transparent)
                    .clickable { onSelect(k) }
                    .padding(vertical = if (wide) 11.dp else 9.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Txt(label, size = 13.5f, bold = on, color = if (on) AccentInk else Ink2, align = TextAlign.Center)
            }
        }
    }
}

@Composable
fun ChipBtn(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (on) AccentSoft else Surface)
            .border(1.dp, if (on) AccentChipBorder else Line, RoundedCornerShape(99.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Txt(label, size = 13f, bold = on, color = if (on) AccentInk else Ink2)
    }
}

@Composable
fun CheckLine(label: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Surface)
            .border(1.dp, Line, RoundedCornerShape(15.dp))
            .clickable { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(checkedColor = Accent)
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Txt(label, size = 13.5f, lineHeight = 22f)
            if (sub != null) Txt(sub, size = 11.5f, color = Muted, lineHeight = 18f)
        }
    }
}

@Composable
fun SwitchRow(label: String, pctText: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Txt(label, size = 13.5f, lineHeight = 22f)
            if (pctText != null) Txt(pctText, size = 12f, color = Muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Accent,
                checkedThumbColor = Color.White,
                checkedBorderColor = Accent
            )
        )
    }
}

@Composable
fun SwitchList(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(15.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface)
            .border(1.dp, Line, shape)
    ) { content() }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line2))
}

@Composable
fun BarRow(label: String, rightText: String, widthPct: Double) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Txt(label, size = 12.5f)
            Txt(rightText, size = 12.5f)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(Line2)
        ) {
            Box(
                Modifier
                    .fillMaxWidth((kotlin.math.max(2.0, kotlin.math.min(100.0, widthPct)) / 100.0).toFloat())
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Accent)
            )
        }
    }
}

@Composable
fun FactorRow(label: String, sub: String?, value: String, mult: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Txt(label, size = 13f, color = Ink2)
            if (sub != null) Txt(sub, size = 11f, color = Muted)
        }
        Txt(value, size = 13.5f, bold = true, color = if (mult) AccentInk else Ink)
    }
}

@Composable
fun Acc(title: String, open: Boolean, body: @Composable () -> Unit) {
    var expanded by remember(title) { mutableStateOf(open) }
    val shape = RoundedCornerShape(15.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface)
            .border(1.dp, Line, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Txt(title, size = 13.5f, bold = true)
            Txt(if (expanded) "−" else "+", size = 18f, color = Muted)
        }
        if (expanded) {
            Column(Modifier.padding(start = 15.dp, end = 15.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                body()
            }
        }
    }
}

// ----------------------------------------------------------------- chart (نمودار پرداخت ماهانه)

@Composable
fun ScheduleChart(rows: List<ScheduleRow>) {
    val n = rows.size
    if (n == 0) return
    val max = rows.maxOf { it.inflated }.takeIf { it > 0 } ?: 1.0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Surface)
            .border(1.dp, Line, RoundedCornerShape(15.dp))
            .padding(12.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(180.dp)) {
            val h = size.height
            val w = size.width
            val slot = w / n
            val barW = slot * 0.62f
            val usable = h - 4f
            drawLine(Line, Offset(0f, h - 1f), Offset(w, h - 1f), strokeWidth = 1f)
            rows.forEachIndexed { i, m ->
                val x = i * slot + (slot - barW) / 2f
                val hAll = usable * (m.inflated / max).toFloat()
                val hBase = usable * (m.base / max).toFloat()
                drawRect(Accent, Offset(x, h - hAll), Size(barW, hAll))
                drawRect(AccentBorder, Offset(x, h - hBase), Size(barW, hBase))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Txt("ماه ${faInt(1.0)}", size = 11f, color = Muted)
            Txt("ماه ${faInt(n.toDouble())}", size = 11f, color = Muted)
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            LegendDot(AccentBorder, "پرداخت به پول امروز")
            Spacer(Modifier.width(14.dp))
            LegendDot(Accent, "مبلغ اسمی با تورم")
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(5.dp))
        Txt(label, size = 11.5f, color = Muted)
    }
}

// ----------------------------------------------------------------- table

@Composable
fun Table(headers: List<String>, rows: List<List<String>>, boldLast: Boolean = false, highlight: Int = -1) {
    val colW = 96.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScrollCompat()
    ) {
        Row(Modifier.padding(vertical = 8.dp)) {
            headers.forEachIndexed { i, h ->
                Box(Modifier.width(if (i == 0) 150.dp else colW), contentAlignment = if (i == 0) Alignment.CenterStart else Alignment.CenterEnd) {
                    Txt(h, size = 11.5f, color = Muted, align = if (i == 0) TextAlign.Start else TextAlign.End)
                }
            }
        }
        Divider()
        rows.forEachIndexed { ri, r ->
            val isSel = ri == highlight
            val isTotal = boldLast && ri == rows.size - 1
            Row(
                Modifier
                    .background(if (isSel) SelRow else Color.Transparent)
                    .padding(vertical = 8.dp)
            ) {
                r.forEachIndexed { i, c ->
                    Box(Modifier.width(if (i == 0) 150.dp else colW), contentAlignment = if (i == 0) Alignment.CenterStart else Alignment.CenterEnd) {
                        Txt(
                            c,
                            size = 12.5f,
                            bold = isSel || isTotal,
                            color = Ink,
                            align = if (i == 0) TextAlign.Start else TextAlign.End
                        )
                    }
                }
            }
            Divider()
        }
    }
}

// ----------------------------------------------------------------- scroll helper

@Composable
fun Modifier.horizontalScrollCompat(): Modifier =
    this.then(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()))
