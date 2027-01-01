package ir.bahsanj.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Indicator(
    val title: String,
    val unit: String,
    val median: Double,
    val min: Double,
    val max: Double,
    val count: Int,
    val updated: String,
    val source: String,
    val note: String
)

data class Inflation(
    val annual: Double,
    val point: Double,
    val monthly: Double,
    val monthLabel: String,
    val fallback: Boolean
)

data class AutoInfo(
    val enabled: Boolean,
    val intervalHours: Int,
    val nightly: String,
    val runs: Int,
    val lastEpoch: Double,
    val nextEpoch: Double
)

data class Snapshot(
    val inflation: Inflation,
    val indicators: List<Indicator>,
    val materialsSource: String,
    val index: Double,
    val auto: AutoInfo?,
    val source: Source
) {
    val market: Market get() = Market(inflation.annual, inflation.monthly)
}

enum class Source { ONLINE, CACHED, BUNDLED }

object DataRepository {
    const val DATA_URL = "https://amirkzmi8.github.io/BahaSanj/data.json"
    private const val CACHE_FILE = "data-cache.json"
    private const val BUNDLED_FILE = "data.json"

    /**
     * ترتیب تلاش: اینترنت ← کش آخرین دریافت موفق ← فایل داخلی برنامه.
     * برنامه هیچ‌وقت با داده‌ی خالی باز نمی‌شود.
     */
    fun load(context: Context): Snapshot {
        runCatching { fetch() }.getOrNull()?.let { raw ->
            parse(raw, Source.ONLINE)?.let {
                runCatching { File(context.filesDir, CACHE_FILE).writeText(raw) }
                return it
            }
        }
        runCatching { File(context.filesDir, CACHE_FILE).readText() }.getOrNull()?.let { raw ->
            parse(raw, Source.CACHED)?.let { return it }
        }
        val bundled = context.assets.open(BUNDLED_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parse(bundled, Source.BUNDLED) ?: error("داده‌ی داخلی برنامه خراب است")
    }

    private fun fetch(): String {
        // پارامتر زمانی و بدون کش: GitHub Pages نسخه‌ی قدیمی را نگه نمی‌دارد
        val conn = URL("$DATA_URL?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.useCaches = false
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("Cache-Control", "no-cache")
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(raw: String, source: Source): Snapshot? = runCatching {
        val root = JSONObject(raw)
        val inf = root.getJSONObject("inflation")
        val inflation = Inflation(
            annual = inf.getDouble("annual"),
            point = inf.optDouble("point", inf.getDouble("annual")),
            monthly = inf.getDouble("monthly"),
            monthLabel = inf.optString("month_label"),
            fallback = inf.optBoolean("fallback", false)
        )
        val mats = root.getJSONObject("materials")
        val list = mats.getJSONArray("indicators")
        val indicators = (0 until list.length()).map { i ->
            val o = list.getJSONObject(i)
            Indicator(
                title = o.getString("title"),
                unit = o.optString("unit"),
                median = o.optDouble("median", 0.0),
                min = o.optDouble("min", 0.0),
                max = o.optDouble("max", 0.0),
                count = o.optInt("n", 0),
                updated = o.optString("updated"),
                source = o.optString("source"),
                note = o.optString("note")
            )
        }
        val auto = root.optJSONObject("auto")?.let { a ->
            AutoInfo(
                enabled = a.optBoolean("enabled", false),
                intervalHours = a.optInt("interval_hours", 3),
                nightly = a.optString("nightly", "03:10"),
                runs = a.optInt("runs", 0),
                lastEpoch = a.optDouble("last", 0.0),
                nextEpoch = a.optDouble("next", 0.0)
            )
        }
        Snapshot(
            inflation = inflation,
            indicators = indicators,
            materialsSource = mats.optString("source"),
            index = root.optDouble("index", 1.0),
            auto = auto,
            source = source
        )
    }.getOrNull()
}
