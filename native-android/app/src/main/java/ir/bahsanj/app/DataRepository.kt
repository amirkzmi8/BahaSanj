package ir.bahsanj.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** داده‌ی زنده‌ای که اپ استفاده می‌کند (همان data.json که هر ۳ ساعت در GitHub Pages به‌روز می‌شود) */
data class Indicator(val title: String, val unit: String, val median: Double, val min: Double, val max: Double, val count: Int, val updated: String)

data class Snapshot(
    val market: Market,
    val inflationSourceUrl: String,
    val indicators: List<Indicator>,
    val source: Source
)

enum class Source { ONLINE, CACHED, BUNDLED }

object DataRepository {
    const val DATA_URL = "https://amirkzmi8.github.io/BahaSanj/data.json"
    private const val CACHE_FILE = "data-cache.json"
    private const val BUNDLED_FILE = "data.json"

    /**
     * ترتیب تلاش: اینترنت ← کش آخرین دریافت موفق ← فایل داخلی برنامه.
     * هیچ‌وقت برنامه با داده‌ی خالی باز نمی‌شود.
     */
    fun load(context: Context): Snapshot {
        runCatching { fetch() }.getOrNull()?.let { raw ->
            runCatching { File(context.filesDir, CACHE_FILE).writeText(raw) }
            parse(raw, Source.ONLINE)?.let { return it }
        }
        runCatching { File(context.filesDir, CACHE_FILE).readText() }.getOrNull()?.let { raw ->
            parse(raw, Source.CACHED)?.let { return it }
        }
        val bundled = context.assets.open(BUNDLED_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parse(bundled, Source.BUNDLED) ?: error("داده‌ی داخلی برنامه خراب است")
    }

    private fun fetch(): String {
        val conn = URL(DATA_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/json")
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
        val market = Market(
            annual = inf.getDouble("annual"),
            monthly = inf.getDouble("monthly")
        )
        val list = root.getJSONObject("materials").getJSONArray("indicators")
        val indicators = (0 until list.length()).map { i ->
            val o = list.getJSONObject(i)
            Indicator(
                title = o.getString("title"),
                unit = o.optString("unit"),
                median = o.optDouble("median", 0.0),
                min = o.optDouble("min", 0.0),
                max = o.optDouble("max", 0.0),
                count = o.optInt("n", 0),
                updated = o.optString("updated")
            )
        }
        Snapshot(
            market = market,
            inflationSourceUrl = inf.optString("source_url"),
            indicators = indicators,
            source = source
        )
    }.getOrNull()
}
